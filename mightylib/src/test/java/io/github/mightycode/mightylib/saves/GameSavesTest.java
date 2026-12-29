package io.github.mightycode.mightylib.saves;

import io.github.mightycode.mightylib.algorithms.OutputCapture;
import io.github.mightycode.mightylib.entities.EntityId;
import io.github.mightycode.mightylib.main.ManualExecutor;
import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.main.PlayerDataTestAccess;
import io.github.mightycode.mightylib.main.ProjectVersion;
import io.github.mightycode.mightylib.resources.map.MapLayer;
import io.github.mightycode.mightylib.resources.map.TileLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapInstance;
import io.github.mightycode.mightylib.saves.internal.SavesAccess;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.joml.Vector2i;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

// The slots and the save played: what is listed, read, refused and written, on a disk that works when the test says
class GameSavesTest {
    private static final String LATER = "{\"format\": 2, \"anything\": true}";

    @TempDir
    Path folder;

    private final ManualExecutor executor = new ManualExecutor();
    // What the scenes put in the save before each write
    private Consumer<GameSave> beforeWrite = save -> {};
    // What the plugins declare, and the version of the game that reads it (restart)
    private List<SaveDeclaration> declarations = List.of();
    private GameSaves saves;
    private boolean diskRefuses;
    private ProjectVersion version = ProjectVersion.of("1.2.0");
    private Instant now = Instant.parse("2026-12-29T15:04:05.123456Z");

    private GameSaves saves() {
        if (saves == null) {
            PlayerData data = PlayerDataTestAccess.withDisk(folder, executor, () -> diskRefuses);
            saves = new GameSaves(data, declarations, version, executor, save -> beforeWrite.accept(save));
            saves.setNow(() -> now);
        }
        return saves;
    }

    // Another version of the game, with these plugins, on the same disk
    private GameSaves restart(SaveDeclaration... plugins) {
        declarations = List.of(plugins);
        saves = null;
        return saves();
    }

    // On the disk, by another program
    private void put(String name, String content) throws IOException {
        Files.createDirectories(folder.resolve("saves"));
        Files.writeString(folder.resolve("saves").resolve(name), content);
    }

    private String disk(String name) throws IOException {
        Path file = folder.resolve("saves").resolve(name);
        return Files.exists(file) ? Files.readString(file) : null;
    }

    // A save that only its coins tell from another
    private static String save(int coins) {
        GameSave save = new GameSave();
        save.section("game").values().setInt("coins", coins);
        return save.toJson().toString(2);
    }

    private static int coins(GameSave save) {
        return save.section("game").values().getInt("coins", -1);
    }

    private int coinsOnDisk(String name) throws IOException {
        String content = disk(name);
        return content == null ? -1 : coins(GameSave.FromJson(new JSONObject(content)));
    }

    private void play(String slot, int coins) {
        saves().create(slot).section("game").values().setInt("coins", coins);
    }

    private void done(CompletableFuture<Void> future) {
        executor.runAll();
        future.join();
    }

    private static List<LogEntry> logged(Runnable action) {
        List<LogEntry> entries = new CopyOnWriteArrayList<>();
        ILogListener listener = entries::add;
        Logger.AddListener(listener);
        try {
            OutputCapture.errorsOf(action);
        } finally {
            Logger.RemoveListener(listener);
        }
        return entries.stream().filter(entry -> Logger.CATEGORY_PLAYER_DATA.equals(entry.category()))
                .collect(Collectors.toList());
    }

    // Reads, the warnings of a damage kept out of the output
    private SaveResult read(String slot) {
        SaveResult[] result = new SaveResult[1];
        OutputCapture.errorsOf(() -> result[0] = assertDoesNotThrow(() -> saves().read(slot)));
        return result[0];
    }

    private void assertState(ESaveState state, String slot) {
        SaveResult result = read(slot);
        assertEquals(state, result.state());
        assertEquals(state == ESaveState.VALID || state == ESaveState.BACKUP, result.hasSave());
        if (!result.hasSave())
            assertThrows(IllegalStateException.class, result::save);
        assertEquals(state != ESaveState.ABSENT, saves().exists(slot));
    }

    // ---- Slots ----

    @Test
    void theNamesOfTheSlots() {
        for (String name : List.of("slot1", "auto", "a", "my_save-2", "x".repeat(32)))
            assertFalse(saves().exists(name));
        for (String name : new String[]{null, "", "Slot", "a b", "a.b", "../a", "a/b", "é", "x".repeat(33), "con",
                "nul", "com1", "lpt9"}) {
            assertThrows(IllegalArgumentException.class, () -> saves().exists(name), name);
            assertThrows(IllegalArgumentException.class, () -> saves().read(name), name);
            assertThrows(IllegalArgumentException.class, () -> saves().create(name), name);
            assertThrows(IllegalArgumentException.class, () -> saves().delete(name), name);
        }
        play("a", 1);
        assertThrows(IllegalArgumentException.class, () -> saves().writeAs("A", true));
        assertThrows(IllegalArgumentException.class, () -> saves().writeCopy("A", true));
    }

    @Test
    void theListSeesTheCopiesAndTheOperationsWaiting() throws IOException {
        assertEquals(List.of(), saves().list(), "no folder yet");
        put("b.json", save(1));
        put("copy.json.bak", save(1));
        put("damaged.json", "{");
        put("later.json", LATER);
        put("gone.json.invalid", "{");
        put("Upper.json", save(1));
        put("notes.txt", "");
        assertEquals(List.of("b", "copy", "damaged", "later"), saves().list());

        play("a", 1);
        assertEquals(List.of("b", "copy", "damaged", "later"), saves().list(), "nothing written yet");
        CompletableFuture<Void> written = saves().write();
        CompletableFuture<Void> deleted = saves().delete("b");
        CompletableFuture<Void> copyDeleted = saves().delete("copy");
        List<String> expected = List.of("a", "damaged", "later");
        assertEquals(expected, saves().list(), "the operations waiting are seen");
        done(CompletableFuture.allOf(written, deleted, copyDeleted));
        assertEquals(expected, saves().list());
    }

    @Test
    void whatEachSlotHolds() throws IOException {
        put("valid.json", save(1));
        put("valid.json.bak", save(0));
        put("cut.json", save(2).substring(0, 40));
        put("cut.json.bak", save(1));
        put("other.json", "{\"some\": \"json\"}");
        put("other.json.bak", save(3));
        put("lost.json.bak", save(4));
        put("both.json", "{");
        put("both.json.bak", "{");
        assertState(ESaveState.VALID, "valid");
        assertEquals(1, coins(read("valid").save()));
        assertState(ESaveState.BACKUP, "cut");
        assertEquals(1, coins(read("cut").save()));
        assertState(ESaveState.BACKUP, "other");
        assertEquals(3, coins(read("other").save()), "a JSON that is not a save");
        assertState(ESaveState.BACKUP, "lost");
        assertState(ESaveState.DAMAGED, "both");
        assertState(ESaveState.ABSENT, "none");
        assertFalse(saves().hasCurrent(), "reading plays nothing");
    }

    @Test
    void anOlderCopyIsNeverGivenInThePlaceOfALaterSave() throws IOException {
        put("a.json", LATER);
        put("a.json.bak", save(1));
        assertState(ESaveState.TOO_RECENT, "a");
        put("b.json", "{");
        put("b.json.bak", LATER);
        assertState(ESaveState.TOO_RECENT, "b");
        assertEquals(LATER, disk("a.json"));
    }

    // A folder in the place of the file: refused by the system, neither absent nor damaged
    @Test
    void aFileTheSystemRefusesIsNotAnEmptySlot() throws IOException {
        Files.createDirectories(folder.resolve("saves/a.json"));
        assertThrows(IOException.class, () -> saves().read("a"));
        assertThrows(IOException.class, () -> saves().load("a"));
    }

    // ---- Save played ----

    @Test
    void aNewGameIsPlayedAndWrittenWhenAsked() throws IOException {
        assertFalse(saves().hasCurrent());
        assertThrows(IllegalStateException.class, () -> saves().current());
        assertThrows(IllegalStateException.class, () -> saves().currentSlot());
        assertThrows(IllegalStateException.class, () -> saves().write());
        assertThrows(IllegalStateException.class, () -> saves().writeAs("b", true));
        assertThrows(IllegalStateException.class, () -> saves().writeCopy("b", true));

        GameSave save = saves().create("a");
        assertSame(save, saves().current());
        assertEquals("a", saves().currentSlot());
        executor.runAll();
        assertNull(disk("a.json"));
        // Still empty: another new game may take its place
        assertNotSame(save, saves().create("a"));

        play("a", 5);
        done(saves().write());
        assertEquals(5, coinsOnDisk("a.json"));
        saves().close();
        assertFalse(saves().hasCurrent());

        assertEquals(ESaveState.VALID, saves().load("a").state());
        assertEquals(5, coins(saves().current()));
        saves().current().section("game").values().setInt("coins", 6);
        done(saves().write());
        assertEquals(6, coinsOnDisk("a.json"));
        assertEquals(5, coinsOnDisk("a.json.bak"));
    }

    @Test
    void anOccupiedSlotIsNeverTakenByANewGame() throws IOException {
        put("valid.json", save(1));
        put("damaged.json", "{");
        put("later.json", LATER);
        put("copy.json.bak", save(1));
        for (String slot : List.of("valid", "damaged", "later", "copy")) {
            assertThrows(IllegalStateException.class, () -> saves().create(slot), slot);
            assertFalse(saves().hasCurrent());
            // Once the player agreed; the delete does not have to be done yet
            CompletableFuture<Void> deleted = saves().delete(slot);
            play(slot, 7);
            CompletableFuture<Void> written = saves().write();
            done(CompletableFuture.allOf(deleted, written));
            assertEquals(7, coinsOnDisk(slot + ".json"));
            assertNull(disk(slot + ".json.bak"), slot);
            saves().close();
        }
    }

    @Test
    void aFailedLoadKeepsTheSavePlayed() throws IOException {
        put("damaged.json", "{");
        put("later.json", LATER);
        play("a", 1);
        GameSave played = saves().current();
        for (String slot : List.of("damaged", "later", "none")) {
            OutputCapture.errorsOf(() -> assertFalse(assertDoesNotThrow(() -> saves().load(slot)).hasSave()));
            assertSame(played, saves().current());
            assertEquals("a", saves().currentSlot());
        }
    }

    // The damaged file is put aside by the next write, the copy it was read from stays the copy
    @Test
    void aSaveReadFromItsCopyIsWrittenAgain() throws IOException {
        put("a.json", "{");
        put("a.json.bak", save(1));
        OutputCapture.errorsOf(() -> {
            assertEquals(ESaveState.BACKUP, assertDoesNotThrow(() -> saves().load("a")).state());
            saves().current().section("game").values().setInt("coins", 2);
            done(saves().write());
        });
        assertEquals(2, coinsOnDisk("a.json"));
        assertEquals(1, coinsOnDisk("a.json.bak"));
        assertEquals("{", disk("a.json.invalid"));
    }

    @Test
    void writeAsMovesTheSavePlayed() throws IOException {
        put("b.json", save(100));
        put("b.json.bak", save(99));
        play("a", 1);
        done(saves().write());
        assertThrows(IllegalStateException.class, () -> saves().writeAs("b", false));
        assertEquals("a", saves().currentSlot());

        saves().current().section("game").values().setInt("coins", 2);
        done(saves().writeAs("b", true));
        assertEquals("b", saves().currentSlot());
        assertEquals(2, coinsOnDisk("b.json"));
        assertNull(disk("b.json.bak"), "the save replaced is the copy of no other");
        assertEquals(1, coinsOnDisk("a.json"), "the slot left keeps its version");

        saves().current().section("game").values().setInt("coins", 3);
        done(saves().write());
        assertEquals(3, coinsOnDisk("b.json"));
        assertEquals(2, coinsOnDisk("b.json.bak"));
        done(saves().writeAs("c", false));
        assertEquals("c", saves().currentSlot());
    }

    @Test
    void aReplacementThatFailsKeepsTheOtherSaveWhichNeverBecomesTheCopy() throws IOException {
        put("b.json", save(100));
        put("b.json.bak", save(99));
        play("a", 1);
        diskRefuses = true;
        CompletableFuture<Void> moved = saves().writeAs("b", true);
        logged(executor::runAll);
        assertTrue(moved.isCompletedExceptionally());
        assertEquals("b", saves().currentSlot());
        assertEquals(100, coinsOnDisk("b.json"));

        diskRefuses = false;
        done(saves().write());
        assertEquals(1, coinsOnDisk("b.json"));
        assertNull(disk("b.json.bak"));
        saves().current().section("game").values().setInt("coins", 2);
        done(saves().write());
        assertEquals(1, coinsOnDisk("b.json.bak"), "its own versions are kept again");
    }

    @Test
    void writeCopyKeepsTheSlot() throws IOException {
        put("b.json", save(100));
        play("a", 1);
        assertThrows(IllegalStateException.class, () -> saves().writeCopy("b", false));
        done(saves().writeCopy("b", true));
        assertEquals("a", saves().currentSlot());
        assertEquals(1, coinsOnDisk("b.json"));
        assertNull(disk("b.json.bak"));
        assertNull(disk("a.json"));
    }

    // Its own versions are not another game: the last one stays the copy
    @Test
    void itsOwnSlotIsAnOrdinaryWrite() throws IOException {
        play("a", 1);
        done(saves().write());
        saves().current().section("game").values().setInt("coins", 2);
        done(saves().writeAs("a", false));
        assertEquals(1, coinsOnDisk("a.json.bak"));
        saves().current().section("game").values().setInt("coins", 3);
        done(saves().writeCopy("a", true));
        assertEquals(3, coinsOnDisk("a.json"));
        assertEquals(2, coinsOnDisk("a.json.bak"));
    }

    @Test
    void deletingTheSlotPlayedClosesTheSave() throws IOException {
        play("a", 1);
        done(saves().write());
        done(saves().delete("other"));
        assertTrue(saves().hasCurrent());
        done(saves().delete("a"));
        assertFalse(saves().hasCurrent());
        assertNull(disk("a.json"));
        assertEquals(List.of(), saves().list());
    }

    // ---- Played in another slot than the one read ----

    // The game of the slot "slot1" written in "auto" at the exit, 10 coins later
    private void exitInAuto(int coins) {
        play("slot1", coins);
        done(saves().write());
        saves().current().section("game").values().setInt("coins", coins + 10);
        saves().setWriteOnExit(true).setExitSlot("auto");
        SavesAccess.saves().writeOnExit(saves());
        executor.runAll();
        saves().close();
    }

    @Test
    void theSaveOfTheExitGoesOnInItsSlot() throws IOException {
        exitInAuto(1);
        String auto = disk("auto.json");
        String slot = saves().read("auto").save().summary().slot();
        assertEquals("slot1", slot);

        assertEquals(ESaveState.VALID, saves().load("auto", slot).state());
        assertEquals("slot1", saves().currentSlot());
        assertEquals(11, coins(saves().current()));
        assertEquals(1, coinsOnDisk("slot1.json"), "nothing written yet");
        done(saves().write());
        assertEquals(11, coinsOnDisk("slot1.json"));
        assertEquals(1, coinsOnDisk("slot1.json.bak"));
        assertEquals(auto, disk("auto.json"));

        saves().current().section("game").values().setInt("coins", 20);
        SavesAccess.saves().writeOnExit(saves());
        executor.runAll();
        assertEquals(20, coinsOnDisk("auto.json"));
        assertEquals("slot1", summaryOnDisk("auto.json").slot());
        assertEquals(11, coinsOnDisk("slot1.json"));
    }

    @Test
    void theSlotPlayedMayBeEmptyOrDamaged() throws IOException {
        exitInAuto(1);
        done(saves().delete("slot1"));
        saves().load("auto", "slot1");
        done(saves().write());
        assertEquals(11, coinsOnDisk("slot1.json"));

        put("slot1.json", "{");
        put("slot1.json.bak", "[");
        logged(() -> {
            assertDoesNotThrow(() -> saves().load("auto", "slot1"));
            done(saves().write());
        });
        assertEquals(11, coinsOnDisk("slot1.json"));
        assertEquals("{", disk("slot1.json.invalid"));
    }

    // The save played before stays, and so do the files
    private void assertPlayRefused(String content) throws IOException {
        String auto = disk("auto.json");
        put("slot1.json", content);
        saves().create("before");
        logged(() -> assertThrows(IllegalStateException.class, () -> saves().load("auto", "slot1")));
        assertEquals("before", saves().currentSlot());
        executor.runAll();
        assertEquals(content, disk("slot1.json"));
        assertEquals(auto, disk("auto.json"));
        saves().close();
    }

    @Test
    void anotherGameInTheSlotPlayedIsNeverLost() throws IOException {
        exitInAuto(1);
        done(saves().delete("slot1"));
        assertPlayRefused(save(100));
        assertPlayRefused(LATER);

        // Only its copy is left: another game all the same
        done(saves().delete("slot1"));
        put("slot1.json.bak", save(100));
        logged(() -> assertThrows(IllegalStateException.class, () -> saves().load("auto", "slot1")));
        assertFalse(saves().hasCurrent());

        done(saves().delete("slot1"));
        assertEquals(ESaveState.VALID, saves().load("auto", "slot1").state());
    }

    @Test
    void aSaveTheGameFailsToReadInTheSlotPlayedStays() throws IOException {
        exitInAuto(1);
        String broken = new JSONObject(disk("slot1.json")).toString();
        // In the version 2, only the save of the exit is converted without failure
        restart(converted("game", List.of(), save -> {
            if (save.values().getInt("coins", 0) == 1)
                throw new IllegalStateException("broken on purpose (test)");
        }));
        assertPlayRefused(broken);
    }

    @Test
    void aSlotTheSystemRefusesOrANameThatIsNoneChangesNothing() throws IOException {
        exitInAuto(1);
        done(saves().delete("slot1"));
        Files.createDirectories(folder.resolve("saves/slot1.json"));
        play("before", 5);
        logged(() -> assertThrows(IOException.class, () -> saves().load("auto", "slot1")));
        for (String name : new String[]{ null, "", "con", "../a" })
            assertThrows(IllegalArgumentException.class, () -> saves().load("auto", name));
        assertEquals("before", saves().currentSlot());
    }

    @Test
    void withoutSaveToReadNothingIsPlayed() throws IOException {
        put("slot1.json", save(100));
        assertEquals(ESaveState.ABSENT, saves().load("auto", "slot1").state());
        assertFalse(saves().hasCurrent());
    }

    // The original is the file of the slot written over, not the one that was read
    @Test
    void theFileOfTheSlotPlayedIsTheOriginalKept() throws IOException {
        exitInAuto(1);
        String slot = disk("slot1.json");
        restart(converted("game", List.of(), save -> {}));
        saves().load("auto", "slot1");
        done(saves().write());
        assertEquals(slot, disk("slot1.before-update.json"));
        assertNull(disk("auto.before-update.json"));
        assertEquals(1, new JSONObject(disk("auto.json")).getJSONObject("sections").getJSONObject("game")
                .getInt("version"));

        // Already converted: its original stays the one of its conversion
        saves().load("auto", "slot1");
        done(saves().write());
        assertEquals(slot, disk("slot1.before-update.json"));
    }

    // The newest progress of the player before a conversion is there, not in the slot played
    @Test
    void theFileReadIsKeptTooWhenTheExitWritesOverIt() throws IOException {
        exitInAuto(1);
        String auto = disk("auto.json");
        restart(converted("game", List.of(), save -> {}));
        saves().setWriteOnExit(true).setExitSlot("auto");
        saves().load("auto", "slot1");
        for (int i = 0; i < 3; ++i) {
            SavesAccess.saves().writeOnExit(saves());
            executor.runAll();
            assertEquals(auto, disk("auto.before-update.json"));
        }
        // The slot played is not written yet: it keeps its own at its first write
        assertNull(disk("slot1.before-update.json"));
        String slot = disk("slot1.json");
        done(saves().write());
        assertEquals(slot, disk("slot1.before-update.json"));

        assertTrue(saves().hasOriginal("auto"));
        done(saves().restoreOriginal("auto"));
        assertEquals(auto, disk("auto.json"));
    }

    @Test
    void theOriginalOfTheFileReadGoesWithItsSlot() throws IOException {
        exitInAuto(1);
        restart(converted("game", List.of(), save -> {}));
        saves().load("auto", "slot1");
        done(saves().delete("auto"));
        done(saves().writeCopy("auto", false));
        assertNull(disk("auto.before-update.json"));

        // Moved elsewhere, the save still knows the file it was read from
        exitAgain();
        String auto = disk("auto.json");
        saves().load("auto", "slot1");
        done(saves().writeAs("slot2", false));
        saves().setWriteOnExit(true).setExitSlot("auto");
        SavesAccess.saves().writeOnExit(saves());
        executor.runAll();
        assertEquals(auto, disk("auto.before-update.json"));
        assertNull(disk("slot1.before-update.json"));
        assertNull(disk("slot2.before-update.json"));
    }

    // Put back, the original of the other game would be played in the place of this one
    @Test
    void nothingOfAnotherGameStaysInTheSlotOfTheExit() throws IOException {
        exitInAuto(1);
        restart(converted("game", List.of(), save -> {}));
        saves().setWriteOnExit(true).setExitSlot("auto");
        saves().load("auto", "slot1");
        SavesAccess.saves().writeOnExit(saves());
        executor.runAll();
        assertNotNull(disk("auto.before-update.json"));
        assertNotNull(disk("auto.json.bak"));

        play("slot2", 5);
        SavesAccess.saves().writeOnExit(saves());
        executor.runAll();
        assertEquals(5, coinsOnDisk("auto.json"));
        assertNull(disk("auto.json.bak"));
        assertNull(disk("auto.before-update.json"));
        assertFalse(saves().hasOriginal("auto"));

        // The same game again: its last version is its copy
        saves().current().section("game").values().setInt("coins", 6);
        SavesAccess.saves().writeOnExit(saves());
        executor.runAll();
        assertEquals(6, coinsOnDisk("auto.json"));
        assertEquals(5, coinsOnDisk("auto.json.bak"));
    }

    // The same game written in "auto" by the version before
    private void exitAgain() throws IOException {
        JSONObject old = new JSONObject(disk("auto.json"));
        old.getJSONObject("sections").getJSONObject("game").put("version", 1);
        put("auto.json", old.toString());
        saves().close();
    }

    // ---- Before each write ----

    @Test
    void theLastValuesArePutInTheSaveBeforeEachWrite() throws IOException {
        play("a", 1);
        beforeWrite = save -> save.section("game").values().setInt("coins", coins(save) + 10);
        done(saves().write());
        assertEquals(11, coinsOnDisk("a.json"));
        done(saves().writeCopy("b", false));
        assertEquals(21, coinsOnDisk("b.json"));
        done(saves().writeAs("c", false));
        assertEquals(31, coinsOnDisk("c.json"));
    }

    // ---- Summary ----

    private SaveSummary summaryOnDisk(String name) throws IOException {
        return GameSave.FromJson(new JSONObject(disk(name))).summary();
    }

    @Test
    void theSummaryIsFilledBeforeTheScenesAndThePlugins() throws IOException {
        play("a", 1);
        assertNull(saves().current().summary().date());
        List<String> seen = new ArrayList<>();
        beforeWrite = save -> seen.add(save.summary().slot() + " " + save.summary().date() + " "
                + save.summary().gameVersion());
        done(saves().write());
        assertEquals(List.of("a 2026-12-29T15:04:05.123Z 1.2.0"), seen);
        assertEquals(Instant.parse("2026-12-29T15:04:05.123Z"), summaryOnDisk("a.json").date());

        // Changed or taken out for this write only
        beforeWrite = save -> save.summary().setDate(null).setGameVersion("beta");
        done(saves().write());
        assertNull(summaryOnDisk("a.json").date());
        assertEquals("beta", summaryOnDisk("a.json").gameVersion());
        beforeWrite = save -> {};
        now = Instant.parse("2027-01-01T00:00:00Z");
        done(saves().write());
        assertEquals(now, summaryOnDisk("a.json").date());
        assertEquals("1.2.0", summaryOnDisk("a.json").gameVersion());
    }

    @Test
    void aGameWithoutVersionLeavesTheOneOfTheSummary() throws IOException {
        version = ProjectVersion.unknown();
        play("a", 1);
        done(saves().write());
        assertNull(summaryOnDisk("a.json").gameVersion());
        saves().current().summary().setGameVersion("mine");
        done(saves().write());
        assertEquals("mine", summaryOnDisk("a.json").gameVersion());
    }

    @Test
    void theSummaryKeepsTheSlotWhereItIsPlayed() throws IOException {
        play("a", 1);
        done(saves().writeCopy("b", false));
        assertEquals("a", summaryOnDisk("b.json").slot());
        done(saves().writeAs("c", false));
        assertEquals("c", summaryOnDisk("c.json").slot());
        assertEquals(summaryOnDisk("b.json").id(), summaryOnDisk("c.json").id(), "the same game");
        saves().create("d");
        assertNotEquals(summaryOnDisk("c.json").id(), saves().current().summary().id());
    }

    @Test
    void aSaveNotWrittenKeepsTheSummaryOfItsLastWrite() {
        play("a", 1);
        done(saves().write());
        Instant before = saves().current().summary().date();
        now = Instant.parse("2027-01-01T00:00:00Z");
        beforeWrite = save -> {
            save.summary().setGameVersion("beta");
            throw new IllegalStateException("broken on purpose (test)");
        };
        logged(() -> assertTrue(saves().writeAs("b", false).isCompletedExceptionally()));
        SaveSummary summary = saves().current().summary();
        assertEquals("a", summary.slot());
        assertEquals(before, summary.date());
        assertEquals("1.2.0", summary.gameVersion());
    }

    // The checks of the file read it too: told once
    @Test
    void aWrongSummaryNeverRefusesTheSave() throws IOException {
        put("a.json", new JSONObject(save(7)).put("summary", new JSONObject("{\"date\": 5, \"playTime\": \"long\"}"))
                .toString());
        SaveResult[] result = new SaveResult[1];
        List<LogEntry> entries = logged(() -> result[0] = assertDoesNotThrow(() -> saves().read("a")));
        assertEquals(ESaveState.VALID, result[0].state());
        assertEquals(7, coins(result[0].save()));
        assertEquals(1, entries.size(), entries.toString());
        assertEquals(ELogLevel.WARNING, entries.get(0).level());
        assertTrue(entries.get(0).message().contains("date, playTime"), entries.toString());
    }

    @Test
    void aSummaryOfAnotherTypeNeverRefusesTheSaveButItsAbsenceDoes() throws IOException {
        for (Object wrong : new Object[]{ JSONObject.NULL, new JSONArray(), "text", 3 }) {
            put("a.json", new JSONObject(save(7)).put("summary", wrong).toString());
            SaveResult[] result = new SaveResult[1];
            List<LogEntry> entries = logged(() -> result[0] = assertDoesNotThrow(() -> saves().read("a")));
            assertEquals(ESaveState.VALID, result[0].state(), wrong.toString());
            assertEquals(7, coins(result[0].save()));
            assertEquals(1, entries.size(), entries.toString());
        }
        JSONObject cut = new JSONObject(save(7));
        cut.remove("summary");
        put("a.json", cut.toString());
        assertState(ESaveState.DAMAGED, "a");
    }

    // In the same millisecond, or once the clock went back: "Continue" takes the last one
    @Test
    void eachWriteIsDatedAfterTheOneBefore() throws IOException {
        play("b", 1);
        done(saves().write());
        done(saves().writeCopy("a", false));
        now = now.minusSeconds(60);
        done(saves().writeCopy("c", false));
        assertEquals(Instant.parse("2026-12-29T15:04:05.123Z"), summaryOnDisk("b.json").date());
        assertEquals(Instant.parse("2026-12-29T15:04:05.124Z"), summaryOnDisk("a.json").date());
        assertEquals(Instant.parse("2026-12-29T15:04:05.125Z"), summaryOnDisk("c.json").date());
    }

    private void assertNothingWritten(Runnable change) throws IOException {
        List<LogEntry> entries = logged(change);
        assertEquals(1, entries.size(), entries.toString());
        assertEquals(ELogLevel.ERROR, entries.get(0).level());
        executor.runAll();
        assertEquals(1, coinsOnDisk("a.json"));
        assertEquals(100, coinsOnDisk("b.json"));
        assertEquals("a", saves().currentSlot());
    }

    private static void assertFailed(CompletableFuture<Void> future) {
        CompletionException failure = assertThrows(CompletionException.class, future::join);
        assertInstanceOf(IllegalStateException.class, failure.getCause());
    }

    @Test
    void nothingIsWrittenWhenTheLastValuesCannotBePut() throws IOException {
        put("b.json", save(100));
        play("a", 1);
        done(saves().write());
        beforeWrite = save -> {
            save.section("game").values().setInt("coins", 2);
            throw new IllegalArgumentException("broken on purpose (test)");
        };
        assertNothingWritten(() -> assertFailed(saves().write()));
        assertNothingWritten(() -> assertFailed(saves().writeAs("b", true)));
        assertNothingWritten(() -> assertFailed(saves().writeCopy("b", true)));

        beforeWrite = save -> {};
        done(saves().write());
        assertEquals(2, coinsOnDisk("a.json"), "the next write works");
    }

    @Test
    void nothingIsWrittenWhenAnObjectCannotBe() throws IOException {
        RuntimeException[] failure = {null};
        SavedObject<Bag> bag = SavedObject.of("game:bag", Bag::new, Bag::FromJson, value -> {
            if (failure[0] != null)
                throw failure[0];
            return value.toJson();
        });
        put("b.json", save(100));
        restart(plugin("game", 1, bag));
        play("a", 1);
        done(saves().write());
        failure[0] = new IllegalArgumentException("broken on purpose (test)");
        saves().current().get(bag).items.add("key");
        saves().current().section("game").values().setInt("coins", 2);
        assertNothingWritten(() -> assertFailed(saves().write()));
        assertNothingWritten(() -> assertFailed(saves().writeAs("b", true)));

        failure[0] = null;
        done(saves().write());
        assertEquals(2, coinsOnDisk("a.json"));
        assertEquals(List.of("key"), GameSave.FromJson(new JSONObject(disk("a.json"))).get(bag).items);
    }

    @Test
    void whatChangesTheSavePlayedIsRefusedWhileItIsWritten() throws IOException {
        put("b.json", save(100));
        play("a", 1);
        done(saves().write());
        List<Consumer<GameSaves>> calls = List.of(GameSaves::write, each -> each.writeAs("c", false),
                each -> each.writeCopy("c", false), each -> each.delete("a"), each -> each.create("c"),
                each -> unchecked(() -> each.load("b")), GameSaves::close,
                each -> unchecked(() -> each.restoreOriginal("a")));
        for (Consumer<GameSaves> call : calls) {
            beforeWrite = save -> call.accept(saves());
            assertNothingWritten(() -> assertFailed(saves().write()));
        }
    }

    private interface IReading {
        void run() throws IOException;
    }

    private static void unchecked(IReading reading) {
        try {
            reading.run();
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    // ---- Plugins ----

    private static final SavedObject<Bag> BAG = SavedObject.of("game:bag", Bag::new, Bag::FromJson, Bag::toJson);

    private static SaveDeclaration plugin(String namespace, int version, SavedObject<?>... objects) {
        Map<Integer, ISaveUpgrade> upgrades = new HashMap<>();
        for (int from = 1; from < version; from++)
            upgrades.put(from, save -> {});
        return new SaveDeclaration(namespace, version, List.of(objects), upgrades);
    }

    // A save whose sections have these versions, "game", 1, "mod", 2
    private static String sections(Object... versions) {
        JSONObject json = new GameSave().toJson();
        for (int i = 0; i < versions.length; i += 2)
            json.getJSONObject("sections").put((String) versions[i], new JSONObject().put("version", versions[i + 1])
                    .put("values", new JSONObject().put("from", versions[i + 1])).put("objects", new JSONObject()));
        return json.toString(2);
    }

    // Reads a slot refused for this plugin, null for the file; its file and its copy do not change
    private String refused(ESaveState state, String namespace, String slot) throws IOException {
        String before = disk(slot + ".json");
        GameSave played = saves().hasCurrent() ? saves().current() : null;
        SaveResult[] result = new SaveResult[1];
        List<LogEntry> entries = logged(() -> result[0] = assertDoesNotThrow(() -> saves().load(slot)));
        assertEquals(state, result[0].state());
        assertEquals(namespace, result[0].namespace());
        assertFalse(result[0].hasSave());
        assertSame(played, saves().hasCurrent() ? saves().current() : null);
        assertEquals(state == ESaveState.FAILED ? List.of(ELogLevel.ERROR) : List.of(),
                entries.stream().map(LogEntry::level).collect(Collectors.toList()));
        assertThrows(IllegalStateException.class, () -> saves().create(slot));
        executor.runAll();
        assertEquals(before, disk(slot + ".json"));
        return result[0].problem();
    }

    @Test
    void theObjectsOfAPluginAreWrittenAndReadAgain() throws IOException {
        restart(plugin("game", 1, BAG));
        saves().create("a").get(BAG).items.add("key");
        done(saves().write());
        saves().current().get(BAG).items.add("lamp");
        done(saves().write());

        SaveResult result = restart(plugin("game", 1, BAG)).load("a");
        assertEquals(ESaveState.VALID, result.state());
        assertNull(result.namespace());
        assertNull(result.problem());
        assertEquals(List.of("key", "lamp"), saves().current().get(BAG).items);
    }

    // It would be read in the middle of the game
    @Test
    void anObjectNothingDeclaresIsRefused() {
        SavedObject<Bag> same = SavedObject.of("game:bag", Bag::new, Bag::FromJson, Bag::toJson);
        SavedObject<Bag> other = SavedObject.of("other:bag", Bag::new, Bag::FromJson, Bag::toJson);
        GameSave save = restart(plugin("game", 1, BAG)).create("a");
        assertNotNull(save.get(BAG));
        for (SavedObject<Bag> object : List.of(same, other)) {
            String message = assertThrows(IllegalStateException.class, () -> save.get(object)).getMessage();
            assertTrue(message.contains("registry.saves()"), message);
            assertThrows(IllegalStateException.class, () -> save.set(object, new Bag()));
        }
    }

    // The states of the entities belong to no section: the version of each plugin that saw them is written
    @Test
    void theSectionsOfThePluginsAreAlwaysThere() throws IOException {
        restart(plugin("game", 3), plugin("mod", 1));
        saves().create("a");
        done(saves().write());
        JSONObject sections = new JSONObject(disk("a.json")).getJSONObject("sections");
        assertEquals(Set.of("game", "mod"), sections.keySet());
        assertEquals(3, sections.getJSONObject("game").getInt("version"));

        // A mod added since is born in its version
        restart(plugin("game", 3), plugin("mod", 1), plugin("new", 5)).load("a");
        assertEquals(5, saves().current().section("new").version());
        assertEquals(1, saves().current().section("nobody").version());
    }

    @Test
    void aSectionOfALaterVersionRefusesTheSave() throws IOException {
        put("a.json", sections("game", 3, "mod", 1));
        put("a.json.bak", sections("game", 1));
        put("b.json", sections("game", 2, "mod", 2));
        put("c.json", LATER);
        restart(plugin("game", 2), plugin("mod", 1));
        String problem = refused(ESaveState.TOO_RECENT, "game", "a");
        assertTrue(problem.contains("version 3") && problem.contains("(2)"), problem);
        refused(ESaveState.TOO_RECENT, "mod", "b");
        assertTrue(refused(ESaveState.TOO_RECENT, null, "c").contains("format"));

        // A plugin that declares nothing is in version 1
        restart(plugin("game", 1), plugin("mod", 1));
        refused(ESaveState.TOO_RECENT, "game", "b");
    }

    @Test
    void theSectionOfAPluginTakenOutIsKept() throws IOException {
        SavedObject<Bag> modBag = SavedObject.of("mod:bag", Bag::new, Bag::FromJson, Bag::toJson);
        GameSave save = restart(plugin("game", 1), plugin("mod", 4, modBag)).create("a");
        save.get(modBag).items.add("key");
        save.section("mod").values().setInt("n", 7);
        done(saves().write());
        JSONObject before = new JSONObject(disk("a.json")).getJSONObject("sections").getJSONObject("mod");

        restart(plugin("game", 1)).load("a");
        saves().current().section("game").values().setInt("coins", 1);
        done(saves().write());
        done(saves().write());
        assertTrue(before.similar(new JSONObject(disk("a.json")).getJSONObject("sections").getJSONObject("mod")));

        restart(plugin("game", 1), plugin("mod", 4, modBag)).load("a");
        assertEquals(List.of("key"), saves().current().get(modBag).items);
    }

    // Only those that left something: every plugin has its section, even empty
    @Test
    void thePluginsTakenOutThatLeftSomethingAreNamed() throws IOException {
        SavedObject<Bag> modBag = SavedObject.of("objects:bag", Bag::new, Bag::FromJson, Bag::toJson);
        SaveDeclaration[] all = { plugin("game", 1), plugin("values", 3), plugin("objects", 1, modBag),
                plugin("nothing", 1) };
        GameSave save = restart(all).create("a");
        save.section("values").values().setInt("n", 7);
        save.get(modBag).items.add("key");
        save.section("own-name").values().setInt("n", 1);
        done(saves().write());
        assertEquals(List.of("own-name"), read("a").missingPlugins(), "a section named otherwise than its plugin");

        restart(plugin("game", 1), plugin("added", 2));
        SaveResult without = saves().load("a");
        assertEquals(List.of("objects", "own-name", "values"), without.missingPlugins());
        assertThrows(UnsupportedOperationException.class, () -> without.missingPlugins().clear());
        done(saves().write());
        assertEquals(List.of("objects", "own-name", "values"), read("a").missingPlugins(), "kept by the write");

        // Back, one after the other
        restart(plugin("game", 1), plugin("values", 3));
        assertEquals(List.of("objects", "own-name"), read("a").missingPlugins());
        restart(all);
        assertEquals(List.of("own-name"), read("a").missingPlugins());
    }

    @Test
    void withoutSaveNoPluginIsMissing() throws IOException {
        put("a.json", sections("game", 3, "mod", 1));
        restart(plugin("game", 2));
        assertEquals(ESaveState.TOO_RECENT, read("a").state());
        assertEquals(List.of(), read("a").missingPlugins());
        assertEquals(List.of("mod"), saves().readSummary("a").missingPlugins(), "its summary is there");
        assertEquals(List.of(), read("none").missingPlugins());
    }

    // Known in the menu, not in the middle of the game; the copy is not read in its place
    @Test
    void anObjectThatCannotBeReadRefusesTheSave() throws IOException {
        restart(plugin("game", 1, BAG)).create("a").get(BAG).items.add("key");
        done(saves().write());
        saves().current().get(BAG).items.add("lamp");
        done(saves().write());

        for (RuntimeException failure : new RuntimeException[]{null, new IllegalArgumentException("on purpose (test)")}) {
            restart(plugin("game", 1, SavedObject.of("game:bag", Bag::new, json -> {
                if (failure != null)
                    throw failure;
                return null;
            }, Bag::toJson)));
            String problem = refused(ESaveState.FAILED, "game", "a");
            assertTrue(problem.contains("game:bag"), problem);
        }
        SavedObject<Bag> missing = SavedObject.of("game:bag", Bag::new, json -> {
            throw new NoClassDefFoundError("on purpose (test)");
        }, Bag::toJson);
        restart(plugin("game", 1, missing));
        refused(ESaveState.FAILED, "game", "a");
        restart(plugin("game", 1, BAG)).load("a");
        assertEquals(List.of("key", "lamp"), saves().current().get(BAG).items, "the corrected game");
    }

    @Test
    void theOtherStatesSayWhatIsWrong() throws IOException {
        put("copy.json", "{");
        put("copy.json.bak", save(1));
        put("damaged.json", "{");
        assertNull(read("none").problem());
        assertNotNull(read("copy").problem());
        assertNotNull(read("damaged").problem());
        for (String slot : List.of("none", "copy", "damaged"))
            assertNull(read(slot).namespace());
    }

    // ---- Conversions ----

    // The steps in their order, the first one from the version 1
    private static SaveDeclaration converted(String namespace, List<SavedObject<?>> objects, ISaveUpgrade... steps) {
        Map<Integer, ISaveUpgrade> upgrades = new HashMap<>();
        for (int i = 0; i < steps.length; i++)
            upgrades.put(i + 1, steps[i]);
        return new SaveDeclaration(namespace, steps.length + 1, objects, upgrades);
    }

    // 1: the coins and a list of keys; 2: "coins" is "gold", the keys are in an object; 3: that object is the bag
    private static final ISaveUpgrade GOLD_AND_KEYS = save -> {
        save.values().setInt("gold", save.values().getInt("coins", 0)).remove("coins");
        save.setObject("keys", new JSONObject().put("items", new JSONArray(List.of(save.values().getString("key", "")))));
        save.states().renameMap("room", "hall");
    };
    private static final ISaveUpgrade BAG_OF_KEYS = save -> {
        assertTrue(save.object("bag").isEmpty());
        JSONObject keys = save.object("keys").orElseThrow();
        keys.getJSONArray("items").put("lamp");
        save.setObject("bag", keys).removeObject("keys").removeObject("absent");
        save.states().move(new EntityId("hall", 1), new EntityId("hall", 9));
        save.states().tiles("hall").moveLayer(3, 4);
    };

    @Test
    void anOldSaveIsConvertedStepByStep() throws IOException {
        GameSave old = restart(plugin("game", 1)).create("a");
        old.section("game").values().setInt("coins", 12).setString("key", "red");
        old.states().of(new EntityId("room", 1)).setBool("on", true);
        TileMap room = new TileMap("room", "room.tmj");
        room.setLayers(new Vector2i(2, 2), List.of(new TileLayer(new Vector2i(2, 2), new MapLayer.Attributes().id(3))));
        new TileMapInstance(room, old.states().tiles("room")).setTileType(0, 1, 0, -1);
        done(saves().write());
        String before = disk("a.json");

        SaveResult result = restart(converted("game", List.of(BAG), GOLD_AND_KEYS, BAG_OF_KEYS)).load("a");
        assertEquals(ESaveState.VALID, result.state());
        GameSave save = result.save();
        assertEquals(3, save.section("game").version());
        assertEquals(12, save.section("game").values().getInt("gold", 0));
        assertFalse(save.section("game").values().has("coins"));
        assertEquals(List.of("red", "lamp"), save.get(BAG).items);
        assertTrue(save.states().of(new EntityId("hall", 9)).getBool("on", false));
        assertTrue(new JSONArray("[{\"layer\": 4, \"cells\": [1, 0]}]").similar(save.states().tiles("hall").toJson()));
        assertEquals(before, disk("a.json"), "nothing on the disk before the first write");

        done(saves().write());
        JSONObject section = new JSONObject(disk("a.json")).getJSONObject("sections").getJSONObject("game");
        assertEquals(3, section.getInt("version"));
        assertEquals(Set.of("bag"), section.getJSONObject("objects").keySet());

        // Already converted: no step
        ISaveUpgrade never = step -> fail("converted twice");
        assertEquals(ESaveState.VALID, restart(converted("game", List.of(BAG), never, never)).load("a").state());
        assertEquals(List.of("red", "lamp"), saves().current().get(BAG).items);
    }

    @Test
    void onlyTheStepsFromTheVersionOfTheSaveAreDone() throws IOException {
        put("a.json", sections("game", 2));
        List<Integer> steps = new ArrayList<>();
        restart(converted("game", List.of(), save -> steps.add(1), save -> steps.add(2), save -> steps.add(3)));
        assertTrue(saves().load("a").hasSave());
        assertEquals(List.of(2, 3), steps);
    }

    @Test
    void aStepThatFailsRefusesTheSave() throws IOException {
        put("a.json", sections("game", 1, "mod", 1));
        put("a.json.bak", sections("game", 1));
        ISaveUpgrade broken = save -> {
            save.values().clear();
            throw new IllegalArgumentException("broken on purpose (test)");
        };
        restart(converted("game", List.of(), save -> save.values().setInt("n", 1)), converted("mod", List.of(), broken));
        String problem = refused(ESaveState.FAILED, "mod", "a");
        assertTrue(problem.contains("version 1") && problem.contains("broken on purpose"), problem);
        // A name that no object can have, not an absent object
        restart(converted("game", List.of(), save -> save.object("game:bag")));
        refused(ESaveState.FAILED, "game", "a");
        // The corrected game
        restart(converted("game", List.of(), save -> save.values().setInt("n", 1)));
        assertEquals(1, saves().load("a").save().section("game").values().getInt("n", 0));
    }

    @Test
    void noStepIsDoneWhenAnySectionIsTooRecent() throws IOException {
        put("a.json", sections("game", 1, "mod", 2));
        restart(converted("game", List.of(), save -> fail("the save is refused first")), plugin("mod", 1));
        refused(ESaveState.TOO_RECENT, "mod", "a");
    }

    // The object of a plugin is read once every plugin is converted
    @Test
    void thePluginsAreConvertedInTheirOrder() throws IOException {
        put("a.json", sections("mod", 1, "game", 1));
        List<String> calls = new ArrayList<>();
        SavedObject<Bag> traced = SavedObject.of("game:bag", Bag::new, json -> {
            calls.add("bag");
            return Bag.FromJson(json);
        }, Bag::toJson);
        restart(converted("game", List.of(traced), save -> {
            calls.add("game");
            save.setObject("bag", new Bag().toJson());
        }), converted("mod", List.of(), save -> calls.add("mod")));
        assertTrue(saves().load("a").hasSave());
        assertEquals(List.of("game", "mod", "bag"), calls);
    }

    @Test
    void aModComesAndGoesBetweenVersions() throws IOException {
        restart(plugin("game", 1)).create("a");
        done(saves().write());
        // Added in version 2: nothing to convert
        restart(plugin("game", 1), converted("mod", List.of(), save -> fail("a new section"))).load("a");
        assertEquals(2, saves().current().section("mod").version());
        saves().current().section("mod").values().setInt("n", 1);
        done(saves().write());
        // Taken out, then back two versions later
        restart(plugin("game", 1)).load("a");
        done(saves().write());
        ISaveUpgrade twice = save -> save.values().setInt("n", save.values().getInt("n", 0) * 2);
        restart(plugin("game", 1), converted("mod", List.of(), save -> fail("done"), twice, twice)).load("a");
        assertEquals(4, saves().current().section("mod").values().getInt("n", 0));
    }

    // ---- Original kept before a conversion ----

    private static final String KEPT = "a.before-update.json";

    // The slot "a" in version 1 with these coins, played by a game in version 2 that adds 1000 to them; returns its file
    private String loadConverted(int coins) throws IOException {
        String old = save(coins);
        put("a.json", old);
        restart(converted("game", List.of(), save ->
                save.values().setInt("coins", save.values().getInt("coins", 0) + 1000)));
        assertEquals(coins + 1000, coins(saves().load("a").save()));
        return old;
    }

    @Test
    void theFirstWriteOfAConvertedSaveKeepsItsFile() throws IOException {
        String old = loadConverted(1);
        executor.runAll();
        assertNull(disk(KEPT));
        assertFalse(saves().hasOriginal("a"));

        CompletableFuture<Void> written = saves().write();
        assertTrue(saves().hasOriginal("a"), "seen while it waits");
        done(written);
        assertEquals(old, disk(KEPT));
        assertEquals(1001, coinsOnDisk("a.json"));
        // The copy only keeps it until the next write
        saves().current().section("game").values().setInt("coins", 1002);
        done(saves().write());
        assertEquals(1001, coinsOnDisk("a.json.bak"));
        done(saves().write());
        assertEquals(old, disk(KEPT));
        assertEquals(List.of("a"), saves().list(), "not a slot");
        assertThrows(IllegalArgumentException.class, () -> saves().read("a.before-update"));

        // The next version of the game replaces it
        String second = disk("a.json");
        restart(converted("game", List.of(), save -> fail("done"), save -> {})).load("a");
        done(saves().write());
        assertEquals(second, disk(KEPT));
    }

    @Test
    void aSaveThatWasNotConvertedKeepsNothing() throws IOException {
        put("a.json", save(1));
        saves().load("a");
        done(saves().write());
        play("b", 1);
        done(saves().write());
        assertFalse(saves().hasOriginal("a"));
        assertFalse(saves().hasOriginal("b"));
    }

    // Its file is the copy of a damaged one
    @Test
    void theOriginalIsWhatWasRead() throws IOException {
        String copy = save(1);
        put("a.json.bak", copy);
        put("a.json", "{");
        restart(converted("game", List.of(), save -> {}));
        OutputCapture.errorsOf(() -> {
            assertEquals(ESaveState.BACKUP, assertDoesNotThrow(() -> saves().load("a")).state());
            done(saves().write());
        });
        assertEquals(copy, disk(KEPT));
    }

    @Test
    void theOriginalIsAskedAgainWhenItFailed() throws IOException {
        String old = loadConverted(1);
        diskRefuses = true;
        CompletableFuture<Void> failed = saves().write();
        List<LogEntry> entries = logged(executor::runAll);
        assertTrue(failed.isCompletedExceptionally());
        assertTrue(entries.stream().anyMatch(entry -> entry.level() == ELogLevel.ERROR
                && entry.message().contains(KEPT)), entries.toString());
        assertEquals(old, disk("a.json"));

        diskRefuses = false;
        done(saves().write());
        assertEquals(old, disk(KEPT));
    }

    @Test
    void anotherSlotHasNoOriginal() throws IOException {
        String old = loadConverted(1);
        done(saves().writeCopy("b", false));
        assertFalse(saves().hasOriginal("b"));
        assertFalse(saves().hasOriginal("a"), "nothing written there yet");
        done(saves().write());
        assertEquals(old, disk(KEPT), "still the first write of its slot");

        old = loadConverted(2);
        Files.delete(folder.resolve("saves").resolve(KEPT));
        done(saves().writeAs("c", false));
        done(saves().write());
        assertFalse(saves().hasOriginal("c"));
        assertFalse(saves().hasOriginal("a"));
        assertEquals(old, disk("a.json"), "the slot it left has its file");
    }

    @Test
    void theOriginalGoesWithItsSave() throws IOException {
        loadConverted(1);
        done(saves().write());
        done(saves().delete("a"));
        assertNull(disk(KEPT));
        assertFalse(saves().hasOriginal("a"));

        loadConverted(1);
        done(saves().write());
        play("b", 5);
        CompletableFuture<Void> replaced = saves().writeCopy("a", true);
        assertFalse(saves().hasOriginal("a"));
        done(replaced);
        assertNull(disk(KEPT));

        loadConverted(1);
        done(saves().write());
        play("b", 5);
        done(saves().writeAs("a", true));
        assertNull(disk(KEPT));
        assertThrows(IllegalStateException.class, () -> saves().restoreOriginal("a"));
    }

    @Test
    void theOriginalIsRestored() throws IOException {
        String old = loadConverted(1);
        assertThrows(IllegalStateException.class, () -> saves().restoreOriginal("a"), "nothing written yet");
        done(saves().write());
        saves().current().section("game").values().setInt("coins", 1500);
        done(saves().write());

        CompletableFuture<Void> restored = saves().restoreOriginal("a");
        assertFalse(saves().hasCurrent(), "its next write would replace it");
        done(restored);
        assertEquals(old, disk("a.json"));
        assertEquals(1500, coinsOnDisk("a.json.bak"));
        assertEquals(old, disk(KEPT));

        // Another save played stays, and the corrected game converts the slot again
        put("a.json", save(1500).replace("\"version\": 1", "\"version\": 2"));
        play("b", 5);
        done(saves().restoreOriginal("a"));
        assertEquals("b", saves().currentSlot());
        assertEquals(1001, coins(saves().load("a").save()));
    }

    // Put back, it would cost all that was played in the version between
    @Test
    void theOriginalOfAConversionBeforeIsNotRestored() throws IOException {
        String first = loadConverted(1);
        done(saves().write());
        String second = disk("a.json");

        restart(converted("game", List.of(), save -> {}, save -> {
            throw new IllegalArgumentException("broken on purpose (test)");
        }));
        refused(ESaveState.FAILED, "game", "a");
        assertFalse(saves().hasOriginal("a"));
        assertThrows(IllegalStateException.class, () -> saves().restoreOriginal("a"));
        executor.runAll();
        assertEquals(second, disk("a.json"));
        assertEquals(first, disk(KEPT));

        // Corrected: the file it converts is the original, once written
        restart(converted("game", List.of(), save -> {}, save -> {})).load("a");
        assertFalse(saves().hasOriginal("a"));
        done(saves().write());
        assertTrue(saves().hasOriginal("a"));
        done(saves().restoreOriginal("a"));
        assertEquals(second, disk("a.json"));
    }

    // Back to the version before: the file is too recent, its original is for this game
    @Test
    void theOriginalIsRestoredByTheOlderGame() throws IOException {
        String old = loadConverted(1);
        done(saves().write());
        restart(plugin("game", 1));
        assertState(ESaveState.TOO_RECENT, "a");
        assertTrue(saves().hasOriginal("a"));
        done(saves().restoreOriginal("a"));
        assertEquals(old, disk("a.json"));
        assertState(ESaveState.VALID, "a");
    }

    // Its deletion failed, or another program took the slot out
    @Test
    void aNewGameDoesNotTakeTheOriginalOfAnotherSave() throws IOException {
        put(KEPT, save(1));
        play("a", 5);
        done(saves().write());
        assertNull(disk(KEPT));
        assertEquals(5, coinsOnDisk("a.json"));
    }

    @Test
    void aFailedDeletionGivesTheExceptionOfTheDisk() throws IOException {
        play("a", 1);
        done(saves().write());
        // Not empty, in the place of the copy: the system refuses to delete it
        Files.createDirectories(folder.resolve("saves").resolve("a.json.bak").resolve("inside"));
        List<Throwable> failures = new ArrayList<>();
        CompletableFuture<Void> ignored = saves().delete("a").whenComplete((nothing, failure) -> failures.add(failure));
        logged(executor::runAll);
        assertEquals(1, failures.size());
        assertInstanceOf(IOException.class, failures.get(0));
    }

    @Test
    void anOriginalDamagedSinceChangesNothing() throws IOException {
        loadConverted(1);
        done(saves().write());
        String converted = disk("a.json");
        put(KEPT, "{");
        List<LogEntry> entries = logged(() -> assertTrue(assertDoesNotThrow(() -> saves().restoreOriginal("a"))
                .isCompletedExceptionally()));
        assertEquals(1, entries.size(), entries.toString());
        assertEquals("a", saves().currentSlot());
        executor.runAll();
        assertEquals(converted, disk("a.json"));
    }
}
