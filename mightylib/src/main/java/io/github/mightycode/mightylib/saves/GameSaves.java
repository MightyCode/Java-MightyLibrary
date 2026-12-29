package io.github.mightycode.mightylib.saves;

import io.github.mightycode.mightylib.main.ESafeState;
import io.github.mightycode.mightylib.main.IContentCheck;
import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.main.ProjectVersion;
import io.github.mightycode.mightylib.main.SafeContent;
import io.github.mightycode.mightylib.main.SafeFile;
import io.github.mightycode.mightylib.main.internal.PlayerFolders;
import io.github.mightycode.mightylib.saves.internal.SavesAccess;
import io.github.mightycode.mightylib.utils.Logger;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * The slots of the saves of the player and the save played ({@code Engine.saves()}). A slot is a file of the folder of
 * the player, "saves/slot1.json" for "slot1", its last valid version kept next to it. At most one save is played,
 * kept from a scene to the next; none in a menu.
 *
 * <p>The name of a slot has 1 to 32 characters among a-z 0-9 _ -, and is not one that Windows reserves ("con"); the
 * title the player gives is something else. Another name is an IllegalArgumentException.
 *
 * <p>A save of an older version of the game or of one of its mods is converted when it is read (EngineRegistry.saves).
 * The first write over it keeps the file as it was, "saves/slot1.before-update.json": one by slot, that
 * {@link #restoreOriginal} puts back.
 *
 * <p>Before each write, the summary of the save played ({@link GameSave#summary}) takes its date, the version of the
 * game and the slot it is played in, then the scenes put their last values in the save played (Scene.onSaving), then
 * the plugins (EngineRegistry.lifecycle().onSaving). If one of them throws, nothing is written: an ERROR, and the
 * future fails. What replaces the save played, writes or deletes can't be called there (IllegalStateException).
 *
 * <p>The futures complete on a worker, and fail as the ones of {@link SafeFile}: the version before is then still
 * there. Main thread, except list, exists, hasOriginal, read, readList and readSummary: any thread.
 */
public final class GameSaves {
    static final String FOLDER = "saves";
    static final String EXTENSION = ".json";
    // The copy of a file whose write was cut, or that was lost: still a save
    private static final String BACKUP = EXTENSION + ".bak";
    // The file as it was before the conversion of its save. The point: never taken for a slot
    private static final String ORIGINAL = ".before-update" + EXTENSION;
    private static final Pattern SLOT = Pattern.compile("[a-z0-9_-]{1,32}");

    // Seconds. What a tick counts at most in the time played: the computer slept, or the game was stopped by a debugger
    private static final double LONGEST_TICK = 1;

    private final PlayerData data;
    private final SaveDeclarations declarations;
    private final ProjectVersion version;
    private final Executor workers;
    private final Consumer<GameSave> beforeWrite;
    // Both null when no save is played
    private GameSave current;
    private String currentSlot;
    // The write that put it in the place of another save in its slot; null when there was none, or once it is done
    private CompletableFuture<Void> replacement;
    // By slot, the file to keep at the first write over it, as it was before a conversion: the slot of the save played,
    // and the one it was read from, that the next exit writes over. Taken out once it is kept
    private Map<String, Original> originals = new HashMap<>();
    // beforeWrite runs
    private boolean preparing;
    private boolean writeOnExit;
    // Null: the slot of the save played
    private String exitSlot;
    private boolean playTimeCounted = true;
    // The game failed: what the save played holds may be half changed
    private boolean failed;
    private Supplier<Instant> now = Instant::now;
    // The one of the last write; null before
    private Instant lastDate;

    // The engine: what its plugins declare; its workers read the list; its scenes and plugins complete the save
    GameSaves(PlayerData data, List<SaveDeclaration> declarations, ProjectVersion version, Executor workers,
              Consumer<GameSave> beforeWrite) {
        this.data = Objects.requireNonNull(data, "data");
        this.declarations = new SaveDeclarations(declarations);
        this.version = Objects.requireNonNull(version, "version");
        this.workers = Objects.requireNonNull(workers, "workers");
        this.beforeWrite = Objects.requireNonNull(beforeWrite, "beforeWrite");
    }

    // Tests: the date of the writes
    void setNow(Supplier<Instant> now) {
        this.now = now;
    }

    // The file of a slot before a conversion, and its write apart, null when not asked yet
    private static final class Original {
        private final byte[] content;
        private CompletableFuture<Void> write;

        private Original(byte[] content) {
            this.content = content;
        }
    }

    static {
        SavesAccess.setSaves(new Access());
    }

    private static final class Access implements SavesAccess.ISavesAccess {
        @Override
        public GameSaves create(PlayerData data, List<SaveDeclaration> declarations, ProjectVersion version,
                                Executor workers, Consumer<GameSave> beforeWrite) {
            return new GameSaves(data, declarations, version, workers, beforeWrite);
        }

        @Override
        public void tick(GameSaves saves, double realSeconds) { saves.tick(realSeconds); }

        @Override
        public void writeOnExit(GameSaves saves) { saves.exit(); }

        @Override
        public void fail(GameSaves saves) { saves.failed = true; }

        @Override
        public SaveResult read(GameSaves saves, String content) { return saves.readContent(content); }

        @Override
        public String playedText(GameSaves saves) {
            return saves.current == null ? null : saves.current.toJson().toString();
        }

        @Override
        public Object replace(GameSaves saves, String slot, String text) {
            Played replaced = new Played(saves);
            if (text == null) {
                saves.play(null, null);
                return replaced;
            }
            // Converted, when the game that recorded it was an older one
            SaveResult read = saves.readContent(text);
            if (!read.hasSave())
                throw new IllegalArgumentException(read.toString());
            saves.play(slot, read.save());
            return replaced;
        }

        @Override
        public void restore(GameSaves saves, Object replaced) {
            Played played = (Played) replaced;
            saves.play(played.slot, played.save);
            saves.replacement = played.replacement;
            saves.originals = played.originals;
            saves.writeOnExit = played.writeOnExit;
            saves.exitSlot = played.exitSlot;
            saves.playTimeCounted = played.playTimeCounted;
        }
    }

    // The save played, put aside by a replay
    private static final class Played {
        private final String slot;
        private final GameSave save;
        private final CompletableFuture<Void> replacement;
        private final Map<String, Original> originals;
        private final boolean writeOnExit;
        private final String exitSlot;
        private final boolean playTimeCounted;

        private Played(GameSaves saves) {
            slot = saves.currentSlot;
            save = saves.current;
            replacement = saves.replacement;
            originals = saves.originals;
            writeOnExit = saves.writeOnExit;
            exitSlot = saves.exitSlot;
            playTimeCounted = saves.playTimeCounted;
        }
    }

    // ---- Slots ----

    /**
     * The names of the slots that are not empty, sorted: those of a damaged save or of a later version of the game
     * too ({@link #read}).
     *
     * @throws IOException if the folder of the saves can't be read
     */
    public List<String> list() throws IOException {
        return list(slot -> true);
    }

    // The slots refused are not even looked for on the disk
    private List<String> list(Predicate<String> accepted) throws IOException {
        Set<String> slots = new TreeSet<>();
        for (String path : data.list(FOLDER)) {
            String name = path.substring(FOLDER.length() + 1);
            String slot = name.endsWith(EXTENSION) ? withoutEnd(name, EXTENSION)
                    : name.endsWith(BACKUP) ? withoutEnd(name, BACKUP) : null;
            if (slot != null && isSlot(slot) && accepted.test(slot) && exists(slot))
                slots.add(slot);
        }
        return new ArrayList<>(slots);
    }

    private static String withoutEnd(String name, String end) {
        return name.substring(0, name.length() - end.length());
    }

    /** False for an empty slot, or one being deleted; true if something is there, whatever its state. */
    public boolean exists(String slot) {
        return file(slot).exists();
    }

    /**
     * Reads a slot without playing its save; nothing changes on the disk. It blocks for the time of the reading, that of
     * the objects the plugins declared included.
     *
     * @throws IOException if the system refuses to read the file: neither empty nor damaged, the save may be whole
     */
    public SaveResult read(String slot) throws IOException {
        SaveContent parsed = new SaveContent(declarations);
        SafeContent content = file(slot, parsed).read();
        Optional<byte[]> bytes = content.bytes();
        if (bytes.isEmpty())
            return without(content.state());

        return SaveReading.Read(slot, parsed, bytes.get(), content.state() == ESafeState.BACKUP, declarations);
    }

    // The two states of a file without content
    private static SaveResult without(ESafeState state) {
        return state == ESafeState.ABSENT ? SaveResult.Without(ESaveState.ABSENT, null, null)
                : SaveResult.Without(ESaveState.DAMAGED, null, "Neither the file nor its copy is a save");
    }

    /**
     * The slots with the summary of their saves, for a menu: returns at once, the list is then filled by the workers,
     * two at most. The writes and deletions asked before are seen, even if they are not done yet.
     */
    public SlotList readList() {
        return readList(slot -> true);
    }

    /**
     * As {@link #readList()}, with only the slots whose name is accepted, for a game that keeps several kinds of saves:
     * the others are neither read nor listed, {@link SlotList#latest} included. The filter is called on a worker, before
     * any reading; if it throws, the list is empty and done, with a {@link SlotList#failure}.
     */
    public SlotList readList(Predicate<String> slots) {
        Objects.requireNonNull(slots, "slots");
        return SlotList.Start(new SlotList.ISource() {
            @Override
            public List<String> names() throws IOException { return list(slots); }

            @Override
            public SlotEntry read(String name) throws IOException { return readSummary(name); }
        }, workers);
    }

    /**
     * Reads the summary of one slot (ABSENT when it is empty), without converting its save nor reading its objects. It
     * blocks for the time of the reading.
     *
     * @throws IOException as {@link #read}
     */
    public SlotEntry readSummary(String slot) throws IOException {
        SaveContent parsed = new SaveContent(declarations);
        ESafeState state = file(slot, parsed).read().state();
        if (state != ESafeState.VALID && state != ESafeState.BACKUP)
            return SlotEntry.Of(slot, without(state), null, List.of());
        return SaveReading.ReadSummary(slot, parsed, state == ESafeState.BACKUP, declarations);
    }

    // Without file: the test kit
    private SaveResult readContent(String content) {
        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
        SaveContent parsed = new SaveContent(declarations);
        try {
            parsed.check(bytes);
        } catch (RuntimeException | StackOverflowError e) {
            return SaveResult.Without(ESaveState.DAMAGED, null, "Not a save: " + e);
        }
        return SaveReading.Read("given as a text", parsed, bytes, false, declarations);
    }

    private SafeFile file(String slot) {
        return file(slot, SaveFormat.CHECK);
    }

    // Read only: a check of its own for each reading
    private SafeFile file(String slot, IContentCheck check) {
        return data.safeFile(FOLDER + "/" + checked(slot) + EXTENSION, check);
    }

    static boolean isSlot(String name) {
        return SLOT.matcher(name).matches() && !PlayerFolders.isReserved(name);
    }

    private static String checked(String slot) {
        if (slot == null || !isSlot(slot))
            throw new IllegalArgumentException("Invalid name of a slot ->" + slot
                    + "<- (1 to 32 characters among a-z 0-9 _ -, not a name reserved by Windows)");
        return slot;
    }

    // ---- Save played ----

    /**
     * Plays a new game in an empty slot: nothing is on the disk before the first write.
     *
     * @throws IllegalStateException if the slot is not empty, whatever the state of its save (damaged, of a later version
     *                               ...): {@link #delete} it first, once the player agreed
     */
    public GameSave create(String slot) {
        refuseWhilePreparing("create");
        refuseOccupied(slot);
        play(slot, GameSave.Create(declarations));
        return current;
    }

    /**
     * Reads a slot and plays its save, if the result has one; otherwise the save played stays the same.
     *
     * @throws IOException as {@link #read}
     */
    public SaveResult load(String slot) throws IOException {
        return load(slot, slot);
    }

    /**
     * Reads a slot and plays its save in another one: "Continue" from the slot of the exit ({@link #setExitSlot}),
     * {@code load("auto", summary.slot())} when the summary has one, whose next writes go back to the slot of the
     * player. The slot played may be empty, damaged or hold this same game: its last version becomes its copy at the
     * first write, as at any write. Nothing is written before.
     *
     * @throws IllegalStateException if the slot played holds another game, or a save that this version of the game can't
     *                               read (TOO_RECENT, FAILED): it would be lost. Nothing changes: the player agrees to
     *                               {@link #delete} it, or the game plays the save in another slot
     * @throws IOException           as {@link #read}, for one slot or the other; nothing changes
     */
    public SaveResult load(String slot, String playedSlot) throws IOException {
        refuseWhilePreparing("load");
        checked(playedSlot);
        SaveResult result = read(slot);
        if (!result.hasSave())
            return result;

        byte[] ofPlayedSlot = playedSlot.equals(slot) ? null : originalOfPlayed(playedSlot, result.save());
        play(playedSlot, result.save());
        if (result.original() != null)
            originals.put(slot, new Original(result.original()));
        if (ofPlayedSlot != null)
            originals.put(playedSlot, new Original(ofPlayedSlot));
        return result;
    }

    // What the first write of this save in this slot must keep: the file of the slot, not the one the save was read
    // from, which is kept for its own slot. Null for nothing
    private byte[] originalOfPlayed(String playedSlot, GameSave save) throws IOException {
        SaveResult held = read(playedSlot);
        if (held.state() == ESaveState.TOO_RECENT || held.state() == ESaveState.FAILED)
            throw new IllegalStateException("The slot " + playedSlot + " holds a save that this version of the game "
                    + "can't read (" + held.problem() + "): it would be lost");
        // The slot of a game deleted, then taken by another one
        if (held.hasSave() && IsAnotherGame(held.save(), save))
            throw new IllegalStateException("The slot " + playedSlot + " holds another game: it would be lost");
        return held.original();
    }

    private void play(String slot, GameSave save) {
        currentSlot = slot;
        current = save;
        replacement = null;
        // Not cleared: a replay puts back the one of the save it replaced
        originals = new HashMap<>();
    }

    /** True when a save is played. */
    public boolean hasCurrent() {
        return current != null;
    }

    /** The save played. @throws IllegalStateException when none is */
    public GameSave current() {
        requireCurrent();
        return current;
    }

    /** The slot of the save played. @throws IllegalStateException when none is */
    public String currentSlot() {
        requireCurrent();
        return currentSlot;
    }

    /** Plays no save any more (back to the menu); writes nothing. */
    public void close() {
        refuseWhilePreparing("close");
        play(null, null);
    }

    // ---- Time played ----

    /**
     * Whether the time played of the save played advances ({@link SaveSummary#playTime}), true by default: real time, a
     * slow motion included, but not while the clock of the game is paused (GameTime.game). A tick counts for one second
     * at most, whatever it lasted (computer asleep). False for a menu that keeps a save played, or a game that counts
     * the time itself.
     */
    public GameSaves setPlayTimeCounted(boolean playTimeCounted) {
        this.playTimeCounted = playTimeCounted;
        return this;
    }

    /** See {@link #setPlayTimeCounted}. */
    public boolean isPlayTimeCounted() {
        return playTimeCounted;
    }

    private void tick(double realSeconds) {
        if (current != null && playTimeCounted)
            current.summary().setPlayTime(current.summary().playTime() + Math.min(realSeconds, LONGEST_TICK));
    }

    // ---- Writing ----

    /**
     * Writes the save played in its slot. After a failure of the game (an exception that stops it), whose state may be
     * half changed, nothing is written any more, even from the unload of a scene: a WARNING, and the future fails.
     *
     * @throws IllegalStateException when no save is played
     */
    public CompletableFuture<Void> write() {
        refuseWhilePreparing("write");
        requireCurrent();
        return write(currentSlot, false, false);
    }

    /**
     * Writes the save played in another slot, which becomes its own: the next writes go there, the slot it leaves
     * keeps its last version. In its own slot, the same as {@link #write()}.
     *
     * @param replace true to write over the save of a slot that is not empty: its copy and its original are deleted, and
     *                it is lost once the new one is written
     * @throws IllegalStateException when no save is played, or if the slot is not empty and replace is false
     */
    public CompletableFuture<Void> writeAs(String slot, boolean replace) {
        refuseWhilePreparing("writeAs");
        return writeElsewhere(slot, replace, true);
    }

    /** The same as {@link #writeAs}, but the save played keeps its slot. */
    public CompletableFuture<Void> writeCopy(String slot, boolean replace) {
        refuseWhilePreparing("writeCopy");
        return writeElsewhere(slot, replace, false);
    }

    private CompletableFuture<Void> writeElsewhere(String slot, boolean replace, boolean move) {
        requireCurrent();
        if (checked(slot).equals(currentSlot))
            return write(slot, false, false);

        if (!replace)
            refuseOccupied(slot);
        return write(slot, replace && exists(slot), move);
    }

    private CompletableFuture<Void> write(String slot, boolean replace, boolean move) {
        if (failed) {
            String refusal = "The save played is not written in the slot " + slot + ": the game failed, what the save "
                    + "holds may be half changed";
            Logger.Warn(Logger.CATEGORY_PLAYER_DATA, refusal);
            return CompletableFuture.failedFuture(new IllegalStateException(refusal));
        }

        String content;
        SaveSummary summary = current.summary();
        String slotBefore = summary.slot();
        Instant dateBefore = summary.date();
        String versionBefore = summary.gameVersion();
        preparing = true;
        try {
            // Where it is played once written: the slot at the exit, or the one of a copy, is not its own
            summary.setSlot(move ? slot : currentSlot);
            summary.setDate(nextDate());
            if (version.isKnown())
                summary.setGameVersion(version.full());
            beforeWrite.accept(current);
            content = current.toJson().toString(2);
        } catch (RuntimeException e) {
            // Still those of its last write
            summary.setSlot(slotBefore);
            summary.setDate(dateBefore).setGameVersion(versionBefore);
            String message = "The save of the slot " + slot + " is not written: its last values can't be put in it";
            Logger.Error(Logger.CATEGORY_PLAYER_DATA, message, e);
            return CompletableFuture.failedFuture(new IllegalStateException(message, e));
        } finally {
            preparing = false;
        }

        // The save replaced must not become the copy of another game: neither now, nor at the next write if this one fails
        boolean replaces = replace || (slot.equals(currentSlot) && isReplacementToDo());
        if (replaces || (!originals.containsKey(slot) && !exists(slot))) {
            // As its copy: it belongs to the save replaced, or to one deleted before. A failure is already in the log
            CompletableFuture<Void> ignored = deleteOriginal(slot);
        } else {
            keepOriginal(slot);
        }
        CompletableFuture<Void> written = replaces ? file(slot).replace(content) : file(slot).write(content);
        if (move) {
            // The slot it leaves still holds it
            originals.remove(currentSlot);
            currentSlot = slot;
        }
        if (slot.equals(currentSlot))
            replacement = replaces ? written : null;
        return written;
    }

    // Later than the one of the write before, even in the same millisecond or if the clock went back: the last save
    // written is the one a menu goes on with
    private Instant nextDate() {
        Instant date = now.get().truncatedTo(ChronoUnit.MILLIS);
        if (lastDate != null && !date.isAfter(lastDate))
            date = lastDate.plusMillis(1);
        lastDate = date;
        return date;
    }

    // Not done yet, or failed: the slot may still hold the other save
    private boolean isReplacementToDo() {
        return replacement != null && (!replacement.isDone() || replacement.isCompletedExceptionally());
    }

    /**
     * Deletes a slot, its copy and its original ({@link #hasOriginal}), whatever their state; an empty one completes
     * normally. The slot of the save played: it is played no more ({@link #close}).
     *
     * <p>A game deleted by the player is also in the slot of the exit when it was the last one played
     * ({@link #setExitSlot}, {@link SaveSummary#slot}): delete it too, or "Continue" would bring the game back.
     */
    public CompletableFuture<Void> delete(String slot) {
        refuseWhilePreparing("delete");
        SafeFile file = file(slot);
        // Else the next write would bring it back
        if (slot.equals(currentSlot))
            close();
        // allOf wraps the failure in a CompletionException, the other futures give the IOException itself
        CompletableFuture<Void> deleted = new CompletableFuture<>();
        CompletableFuture<Void> ignored = CompletableFuture.allOf(file.delete(), deleteOriginal(slot))
                .whenComplete((nothing, failure) -> {
                    if (failure == null)
                        deleted.complete(null);
                    else
                        deleted.completeExceptionally(failure.getCause() == null ? failure : failure.getCause());
                });
        return deleted;
    }

    // ---- Before a conversion ----

    private static String original(String slot) {
        return FOLDER + "/" + checked(slot) + ORIGINAL;
    }

    /**
     * True when the slot has the file of its save as it was before its last conversion to a newer version of the game.
     * It stays until the slot is deleted, replaced ({@link #writeAs}, {@link #writeCopy}) or converted again; the write
     * at the exit deletes it only over another game. False while the file of the slot still waits for a conversion,
     * failed or not written yet: nothing older is to put back. It reads the file: not for each frame.
     */
    public boolean hasOriginal(String slot) {
        if (!data.exists(original(slot)))
            return false;
        try {
            return !isToConvert(slot);
        } catch (IOException e) {
            // Kept all the same: restoreOriginal gives the failure
            return true;
        }
    }

    // The original kept is then the one of a conversion before: put back, it would cost all that was played since
    private boolean isToConvert(String slot) throws IOException {
        SaveContent parsed = new SaveContent(declarations);
        ESafeState state = file(slot, parsed).read().state();
        return (state == ESafeState.VALID || state == ESafeState.BACKUP)
                && SaveReading.IsToConvert(parsed, declarations);
    }

    /**
     * Puts back the file of a slot as it was before its last conversion: for a player whose save was badly converted,
     * once the game is corrected, or who comes back to the older version of the game. The last version written becomes
     * the copy of the slot. If its save is played, it is played no more ({@link #close}), even if the future fails then:
     * what was not written is lost, load it again. The original stays.
     *
     * @throws IllegalStateException if the slot has no original to put back ({@link #hasOriginal})
     * @throws IOException           if the system refuses to read it, or the file of the slot; nothing changes
     */
    public CompletableFuture<Void> restoreOriginal(String slot) throws IOException {
        refuseWhilePreparing("restoreOriginal");
        byte[] content = data.read(original(slot))
                .orElseThrow(() -> new IllegalStateException("The slot " + slot + " has no original to restore"));
        if (isToConvert(slot))
            throw new IllegalStateException("The file of the slot " + slot + " still waits for its conversion: its "
                    + "original is the one of a conversion before");
        CompletableFuture<Void> restored = file(slot).write(content);
        // Else the next write would replace it. Refused at once (an original damaged since): nothing changes
        if (slot.equals(currentSlot) && !restored.isCompletedExceptionally())
            close();
        return restored;
    }

    // With the write over the file of the slot, if it was converted. Until it is done, the copy of the slot has the same
    // content: asked again if it failed
    private void keepOriginal(String slot) {
        Original original = originals.get(slot);
        if (original == null || (original.write != null && !original.write.isDone()))
            return;
        if (original.write != null && !original.write.isCompletedExceptionally()) {
            originals.remove(slot);
            return;
        }
        String path = original(slot);
        original.write = data.write(path, original.content);
        CompletableFuture<Void> ignored = original.write.whenComplete((nothing, failure) -> {
            if (failure != null)
                Logger.Error(Logger.CATEGORY_PLAYER_DATA, "The save before its conversion is not kept in " + path
                        + ": asked again at the next write, if the save is still played", failure);
        });
    }

    private CompletableFuture<Void> deleteOriginal(String slot) {
        originals.remove(slot);
        String path = original(slot);
        return data.exists(path) ? data.delete(path) : CompletableFuture.completedFuture(null);
    }

    // ---- Exit of the game ----

    /**
     * Whether the save played is also written when the game stops (window closed, exit asked, Ctrl+C, end of the
     * session), false by default. It is written first, the scene still whole; not after a failure of the game, whose
     * state may be half changed, nor when the game calls System.exit itself instead of asking the exit to its scene
     * manager. It may change at any time: false during a fight that must not be saved.
     */
    public GameSaves setWriteOnExit(boolean writeOnExit) {
        this.writeOnExit = writeOnExit;
        return this;
    }

    /** See {@link #setWriteOnExit}. */
    public boolean isWriteOnExit() {
        return writeOnExit;
    }

    /**
     * The slot written when the game stops, for a save apart from those of the player ("auto"): what it holds is
     * replaced without a question, another game too, with its copy and its original (one slot by game, "slot1-exit",
     * loses none), except a save that this version of the game can't read (TOO_RECENT, FAILED), which stays (WARNING).
     * {@code null}, the default: the slot of the save played. {@link #load(String, String)} plays it again in the slot
     * of the player.
     */
    public GameSaves setExitSlot(String slot) {
        exitSlot = slot == null ? null : checked(slot);
        return this;
    }

    /** See {@link #setExitSlot}; {@code null} for the slot of the save played. */
    public String exitSlot() {
        return exitSlot;
    }

    // The engine stops without failure, nothing is unloaded yet. The engine waits for the write at the end of its stop
    private void exit() {
        if (!writeOnExit || current == null)
            return;

        String slot = exitSlot == null ? currentSlot : exitSlot;
        boolean replace = false;
        if (!slot.equals(currentSlot)) {
            SaveResult held = replacedAtExit(slot);
            if (held == null)
                return;
            // Neither the copy nor the original of another game stays with this one
            replace = held.hasSave() && IsAnotherGame(held.save(), current);
        }
        // A failure is already in the log
        CompletableFuture<Void> ignored = write(slot, replace, false);
    }

    // What the slot given by the game holds, null if it must not be written over
    private SaveResult replacedAtExit(String slot) {
        String problem;
        try {
            SaveResult held = read(slot);
            // Whole saves, that another version of the game reads
            if (held.state() != ESaveState.TOO_RECENT && held.state() != ESaveState.FAILED)
                return held;
            problem = "it holds a save that this version of the game can't read (" + held.problem() + ")";
        } catch (IOException e) {
            problem = "it can't be read (" + e + ")";
        }
        Logger.Warn(Logger.CATEGORY_PLAYER_DATA, "The save played is not written in the slot " + slot
                + " at the exit: " + problem);
        return null;
    }

    private static boolean IsAnotherGame(GameSave save, GameSave other) {
        return !save.summary().id().equals(other.summary().id());
    }

    private void requireCurrent() {
        if (current == null)
            throw new IllegalStateException("No save is played: create or load one first");
    }

    private void refuseOccupied(String slot) {
        if (exists(slot))
            throw new IllegalStateException("The slot " + slot + " is not empty: its save would be lost");
    }

    private void refuseWhilePreparing(String method) {
        if (preparing)
            throw new IllegalStateException("GameSaves." + method + " called from onSaving, while the save is written");
    }

    @Override
    public String toString() {
        return current == null ? "GameSaves (no save played)" : "GameSaves (" + currentSlot + ": " + current + ")";
    }
}
