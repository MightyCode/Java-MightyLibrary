package io.github.mightycode.mightylib.saves;

import io.github.mightycode.mightylib.algorithms.OutputCapture;
import io.github.mightycode.mightylib.main.ManualExecutor;
import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.main.PlayerDataTestAccess;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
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
    private GameSaves saves;
    private boolean diskRefuses;

    private GameSaves saves() {
        if (saves == null) {
            PlayerData data = PlayerDataTestAccess.withDisk(folder, executor, () -> diskRefuses);
            saves = new GameSaves(data, save -> beforeWrite.accept(save));
        }
        return saves;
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
        put("b.json", save(100));
        play("a", 1);
        done(saves().write());
        RuntimeException[] failure = {new IllegalArgumentException("broken on purpose (test)")};
        SavedObject<Bag> bag = SavedObject.of("game:bag", Bag::new, Bag::FromJson, value -> {
            if (failure[0] != null)
                throw failure[0];
            return value.toJson();
        });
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
                each -> unchecked(() -> each.load("b")), GameSaves::close);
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
}
