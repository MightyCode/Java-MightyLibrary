package io.github.mightycode.mightylib.saves;

import io.github.mightycode.mightylib.main.ESafeState;
import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.main.SafeContent;
import io.github.mightycode.mightylib.main.SafeFile;
import io.github.mightycode.mightylib.main.internal.PlayerFolders;
import io.github.mightycode.mightylib.saves.internal.SavesAccess;
import io.github.mightycode.mightylib.utils.Logger;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * The slots of the saves of the player and the save played ({@code Engine.saves()}). A slot is a file of the folder of
 * the player, "saves/slot1.json" for "slot1", its last valid version kept next to it. At most one save is played,
 * kept from a scene to the next; none in a menu.
 *
 * <p>The name of a slot has 1 to 32 characters among a-z 0-9 _ -, and is not one that Windows reserves ("con"); the
 * title the player gives is something else. Another name is an IllegalArgumentException.
 *
 * <p>Before each write, the scenes put their last values in the save played (Scene.onSaving), then the plugins
 * (EngineRegistry.lifecycle().onSaving). If one of them throws, nothing is written: an ERROR, and the future fails.
 * What replaces the save played, writes or deletes can't be called there (IllegalStateException).
 *
 * <p>The futures complete on a worker, and fail as the ones of {@link SafeFile}: the version before is then still
 * there. Main thread, except list, exists and read: any thread.
 */
public final class GameSaves {
    static final String FOLDER = "saves";
    static final String EXTENSION = ".json";
    // The copy of a file whose write was cut, or that was lost: still a save
    private static final String BACKUP = EXTENSION + ".bak";
    private static final Pattern SLOT = Pattern.compile("[a-z0-9_-]{1,32}");

    private final PlayerData data;
    private final Consumer<GameSave> beforeWrite;
    // Both null when no save is played
    private GameSave current;
    private String currentSlot;
    // The write that put it in the place of another save in its slot; null when there was none, or once it is done
    private CompletableFuture<Void> replacement;
    // beforeWrite runs
    private boolean preparing;
    private boolean writeOnExit;
    // Null: the slot of the save played
    private String exitSlot;

    // The engine: its scenes and plugins complete the save
    GameSaves(PlayerData data, Consumer<GameSave> beforeWrite) {
        this.data = Objects.requireNonNull(data, "data");
        this.beforeWrite = Objects.requireNonNull(beforeWrite, "beforeWrite");
    }

    static {
        SavesAccess.setSaves(new Access());
    }

    private static final class Access implements SavesAccess.ISavesAccess {
        @Override
        public GameSaves create(PlayerData data, Consumer<GameSave> beforeWrite) {
            return new GameSaves(data, beforeWrite);
        }

        @Override
        public void writeOnExit(GameSaves saves) { saves.exit(); }

        @Override
        public String playedText(GameSaves saves) {
            return saves.current == null ? null : saves.current.toJson().toString();
        }

        @Override
        public Object replace(GameSaves saves, String slot, String text) {
            Played replaced = new Played(saves);
            saves.play(text == null ? null : slot, text == null ? null : GameSave.FromJson(new JSONObject(text)));
            return replaced;
        }

        @Override
        public void restore(GameSaves saves, Object replaced) {
            Played played = (Played) replaced;
            saves.play(played.slot, played.save);
            saves.replacement = played.replacement;
            saves.writeOnExit = played.writeOnExit;
            saves.exitSlot = played.exitSlot;
        }
    }

    // The save played, put aside by a replay
    private static final class Played {
        private final String slot;
        private final GameSave save;
        private final CompletableFuture<Void> replacement;
        private final boolean writeOnExit;
        private final String exitSlot;

        private Played(GameSaves saves) {
            slot = saves.currentSlot;
            save = saves.current;
            replacement = saves.replacement;
            writeOnExit = saves.writeOnExit;
            exitSlot = saves.exitSlot;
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
        Set<String> slots = new TreeSet<>();
        for (String path : data.list(FOLDER)) {
            String name = path.substring(FOLDER.length() + 1);
            String slot = name.endsWith(EXTENSION) ? withoutEnd(name, EXTENSION)
                    : name.endsWith(BACKUP) ? withoutEnd(name, BACKUP) : null;
            if (slot != null && isSlot(slot) && exists(slot))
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
     * Reads a slot without playing its save; nothing changes on the disk. It blocks for the time of the reading.
     *
     * @throws IOException if the system refuses to read the file: neither empty nor damaged, the save may be whole
     */
    public SaveResult read(String slot) throws IOException {
        SafeContent content = file(slot).read();
        Optional<byte[]> bytes = content.bytes();
        if (bytes.isEmpty())
            return new SaveResult(content.state() == ESafeState.ABSENT ? ESaveState.ABSENT : ESaveState.DAMAGED, null);

        JSONObject json = SaveFormat.Parse(bytes.get());
        // Also for the copy of a damaged file: an older save is never given in the place of a later one
        if (SaveFormat.Of(json) > SaveFormat.CURRENT)
            return new SaveResult(ESaveState.TOO_RECENT, null);
        return new SaveResult(content.state() == ESafeState.BACKUP ? ESaveState.BACKUP : ESaveState.VALID,
                GameSave.FromJson(json));
    }

    private SafeFile file(String slot) {
        return data.safeFile(FOLDER + "/" + checked(slot) + EXTENSION, SaveFormat.CHECK);
    }

    private static boolean isSlot(String name) {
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
     * @throws IllegalStateException if the slot is not empty, a damaged save or one of a later version included:
     *                               {@link #delete} it first, once the player agreed
     */
    public GameSave create(String slot) {
        refuseWhilePreparing("create");
        refuseOccupied(slot);
        play(slot, new GameSave());
        return current;
    }

    /**
     * Reads a slot and plays its save, if the result has one; otherwise the save played stays the same.
     *
     * @throws IOException as {@link #read}
     */
    public SaveResult load(String slot) throws IOException {
        refuseWhilePreparing("load");
        SaveResult result = read(slot);
        if (result.hasSave())
            play(slot, result.save());
        return result;
    }

    private void play(String slot, GameSave save) {
        currentSlot = slot;
        current = save;
        replacement = null;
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

    // ---- Writing ----

    /** Writes the save played in its slot. @throws IllegalStateException when no save is played */
    public CompletableFuture<Void> write() {
        refuseWhilePreparing("write");
        requireCurrent();
        return write(currentSlot, false, false);
    }

    /**
     * Writes the save played in another slot, which becomes its own: the next writes go there, the slot it leaves
     * keeps its last version. In its own slot, the same as {@link #write()}.
     *
     * @param replace true to write over the save of a slot that is not empty: its copy is deleted, and it is lost once
     *                the new one is written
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
        String content;
        preparing = true;
        try {
            beforeWrite.accept(current);
            content = current.toJson().toString(2);
        } catch (RuntimeException e) {
            String message = "The save of the slot " + slot + " is not written: its last values can't be put in it";
            Logger.Error(Logger.CATEGORY_PLAYER_DATA, message, e);
            return CompletableFuture.failedFuture(new IllegalStateException(message, e));
        } finally {
            preparing = false;
        }

        // The save replaced must not become the copy of another game: neither now, nor at the next write if this one fails
        boolean replaces = replace || (slot.equals(currentSlot) && isReplacementToDo());
        CompletableFuture<Void> written = replaces ? file(slot).replace(content) : file(slot).write(content);
        if (move)
            currentSlot = slot;
        if (slot.equals(currentSlot))
            replacement = replaces ? written : null;
        return written;
    }

    // Not done yet, or failed: the slot may still hold the other save
    private boolean isReplacementToDo() {
        return replacement != null && (!replacement.isDone() || replacement.isCompletedExceptionally());
    }

    /**
     * Deletes a slot and its copy, whatever their state; an empty one completes normally. The slot of the save played:
     * it is played no more ({@link #close}).
     */
    public CompletableFuture<Void> delete(String slot) {
        refuseWhilePreparing("delete");
        SafeFile file = file(slot);
        // Else the next write would bring it back
        if (slot.equals(currentSlot))
            close();
        return file.delete();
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
     * replaced without a question, except a save of a later version of the game, which stays (WARNING). {@code null},
     * the default: the slot of the save played.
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
        if (!slot.equals(currentSlot) && isKeptAtExit(slot))
            return;
        // A failure is already in the log
        CompletableFuture<Void> ignored = write(slot, false, false);
    }

    // The slot given by the game holds what must not be written over
    private boolean isKeptAtExit(String slot) {
        String problem;
        try {
            if (read(slot).state() != ESaveState.TOO_RECENT)
                return false;
            problem = "it holds a save of a later version of the game";
        } catch (IOException e) {
            problem = "it can't be read (" + e + ")";
        }
        Logger.Warn(Logger.CATEGORY_PLAYER_DATA, "The save played is not written in the slot " + slot
                + " at the exit: " + problem);
        return true;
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
