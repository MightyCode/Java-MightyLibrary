package io.github.mightycode.mightylib.saves;

import io.github.mightycode.mightylib.algorithms.OutputCapture;
import io.github.mightycode.mightylib.main.ManualExecutor;
import io.github.mightycode.mightylib.main.PlayerDataTestAccess;
import io.github.mightycode.mightylib.main.ProjectVersion;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.RejectedExecutionException;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

// The slots of a menu: filled by the workers, each state, the one to go on with
class SlotListTest {
    @TempDir
    Path folder;

    // The writes of the player data, then the reading of the lists: each when the test says
    private final ManualExecutor disk = new ManualExecutor();
    private final List<Runnable> tasks = new ArrayList<>();
    private List<SaveDeclaration> declarations = List.of();
    private GameSaves saves;

    private GameSaves saves() {
        if (saves == null)
            saves = new GameSaves(PlayerDataTestAccess.withExecutor(folder, disk), declarations,
                    ProjectVersion.unknown(), tasks::add, save -> {});
        return saves;
    }

    private void put(String name, String content) throws IOException {
        Files.createDirectories(folder.resolve("saves"));
        Files.writeString(folder.resolve("saves").resolve(name), content);
    }

    private static GameSave save(String date) {
        GameSave save = new GameSave();
        save.section("game").values().setInt("coins", 1);
        save.summary().setDate(date == null ? null : Instant.parse(date)).values("game").setString("room", "Cave");
        return save;
    }

    private void put(String name, GameSave save) throws IOException {
        put(name, save.toJson().toString());
    }

    private static String later(GameSave save) {
        JSONObject json = save.toJson();
        json.getJSONObject("sections").getJSONObject("game").put("version", 9);
        return json.toString();
    }

    // The warnings of what is damaged kept out of the output
    private void runAll() {
        OutputCapture.errorsOf(() -> {
            while (!tasks.isEmpty())
                tasks.remove(0).run();
        });
    }

    private SlotList readAll() {
        SlotList list = saves().readList();
        runAll();
        assertTrue(list.isDone());
        return list;
    }

    private static List<String> names(SlotList list) {
        return list.entries().stream().map(SlotEntry::name).collect(Collectors.toList());
    }

    private static List<Boolean> ready(SlotList list) {
        return list.entries().stream().map(SlotEntry::isReady).collect(Collectors.toList());
    }

    // ---- Filling ----

    @Test
    void withoutSaveItIsDoneOnceTheFolderIsRead() {
        SlotList list = saves().readList();
        assertFalse(list.isDone());
        assertEquals(List.of(), list.entries());
        runAll();
        assertTrue(list.isDone());
        assertNull(list.failure());
        assertEquals(List.of(), list.entries());
        assertTrue(list.latest().isEmpty());
    }

    @Test
    void theNamesThenEachSlotInAnyOrder() throws IOException {
        for (String slot : List.of("c", "a", "d", "b"))
            put(slot + ".json", save(null));
        SlotList list = saves().readList();
        assertEquals(1, tasks.size());
        tasks.remove(0).run();
        assertEquals(List.of("a", "b", "c", "d"), names(list));
        assertEquals(List.of(false, false, false, false), ready(list));
        List<SlotEntry> before = list.entries();
        assertThrows(IllegalStateException.class, () -> before.get(0).state());
        assertThrows(IllegalStateException.class, () -> before.get(0).summary());
        assertThrows(UnsupportedOperationException.class, () -> before.remove(0));

        // Two at most, the last asked first
        for (int left = 4; left > 0; --left) {
            assertTrue(tasks.size() <= 2, tasks.size() + " tasks");
            assertFalse(list.isDone());
            tasks.remove(tasks.size() - 1).run();
            assertEquals(left - 1, ready(list).stream().filter(ready -> !ready).count());
        }
        assertTrue(list.isDone());
        runAll();
        assertEquals(List.of("a", "b", "c", "d"), names(list));
        assertEquals(List.of(false, false, false, false),
                before.stream().map(SlotEntry::isReady).collect(Collectors.toList()), "a snapshot");
    }

    // Refused by the system, broken, deleted since the names were read
    @Test
    void theSlotsThatFailDoNotStopTheList() {
        SlotList list = SlotList.Start(new SlotList.ISource() {
            @Override
            public List<String> names() { return List.of("a", "b", "c"); }

            @Override
            public SlotEntry read(String name) throws IOException {
                if (name.equals("a"))
                    throw new IOException("refused (test)");
                if (name.equals("b"))
                    throw new IllegalStateException("broken on purpose (test)");
                return SlotEntry.Of(name, SaveResult.Without(ESaveState.ABSENT, null, null), null, List.of());
            }
        }, tasks::add);
        runAll();
        assertTrue(list.isDone());
        assertEquals(List.of("a", "b"), names(list), "c was deleted meanwhile");
        for (SlotEntry entry : list.entries()) {
            assertTrue(entry.isReady());
            assertNotNull(entry.failure());
            assertThrows(IllegalStateException.class, entry::state);
            assertFalse(entry.hasSummary());
        }
        assertTrue(list.latest().isEmpty());
    }

    @Test
    void aFolderThatCannotBeReadIsAFailure() {
        for (Exception problem : List.of(new IOException("refused (test)"), new IllegalStateException("broken (test)"))) {
            SlotList list = SlotList.Start(new SlotList.ISource() {
                @Override
                public List<String> names() throws IOException {
                    if (problem instanceof IOException)
                        throw (IOException) problem;
                    throw (RuntimeException) problem;
                }

                @Override
                public SlotEntry read(String name) { return fail(name); }
            }, tasks::add);
            runAll();
            assertTrue(list.isDone());
            assertNotNull(list.failure());
            assertEquals(List.of(), list.entries());
        }
    }

    // Several kinds of saves in the folder: those of the others are not even opened
    @Test
    void onlyTheSlotsAcceptedAreReadAndListed() throws IOException {
        put("game-1.json", save("2026-01-01T00:00:00Z"));
        put("game-2.json", save("2026-01-02T00:00:00Z"));
        put("other.json", save("2026-02-01T00:00:00Z"));
        put("other-damaged.json", "{");
        List<String> asked = new ArrayList<>();
        SlotList list = saves().readList(slot -> {
            asked.add(slot);
            return slot.startsWith("game-");
        });
        assertEquals(List.of(), asked, "on a worker");
        tasks.remove(0).run();
        assertEquals(4, asked.size());
        assertEquals(List.of("game-1", "game-2"), names(list));
        assertEquals(List.of(false, false), ready(list), "the filter comes before any reading");
        assertEquals("", OutputCapture.errorsOf(() -> {
            while (!tasks.isEmpty())
                tasks.remove(0).run();
        }), "the damaged one is not read");
        assertTrue(list.isDone());
        assertEquals("game-2", list.latest().orElseThrow().name());
        assertEquals("other", readAll().latest().orElseThrow().name());

        assertThrows(NullPointerException.class, () -> saves().readList(null));
    }

    @Test
    void aFilterThatThrowsIsAFailure() throws IOException {
        put("a.json", save(null));
        SlotList list = saves().readList(slot -> {
            throw new IllegalStateException("broken on purpose (test)");
        });
        runAll();
        assertTrue(list.isDone());
        assertTrue(list.failure().getMessage().contains("broken on purpose"), list.failure()::toString);
        assertEquals(List.of(), list.entries());
    }

    // The engine stops while the menu is shown: no error, the list stays as it is
    @Test
    void theStopOfTheWorkersCutsTheList() throws IOException {
        put("a.json", save(null));
        List<Runnable> first = new ArrayList<>();
        SlotList list = SlotList.Start(new SlotList.ISource() {
            @Override
            public List<String> names() { return List.of("a"); }

            @Override
            public SlotEntry read(String name) { return fail(name); }
        }, task -> {
            if (!first.isEmpty())
                throw new RejectedExecutionException("stopped (test)");
            first.add(task);
        });
        first.get(0).run();
        assertFalse(list.isDone());
        assertEquals(List.of("a"), names(list));
    }

    @Test
    void theOperationsWaitingAreSeen() throws IOException {
        put("a.json", save(null));
        put("b.json", save(null));
        saves().delete("a");
        saves().create("c").summary().values("game").setString("room", "Tower");
        saves().write();
        assertFalse(Files.exists(folder.resolve("saves/c.json")), "the test itself");

        SlotList list = readAll();
        assertEquals(List.of("b", "c"), names(list));
        assertEquals("Tower", list.entries().get(1).summary().values("game").getString("room", ""));
        assertNotNull(list.entries().get(1).summary().date());
        disk.runAll();
        assertEquals(List.of("b", "c"), names(readAll()));
    }

    // ---- States ----

    @Test
    void whatEachSlotHolds() throws IOException {
        declarations = List.of(new SaveDeclaration("game", 1, List.of(), Map.of()));
        put("backup.json", "{");
        put("backup.json.bak", save("2026-01-01T00:00:00Z"));
        put("damaged.json", "[]");
        put("format.json", "{\"format\": 2}");
        put("section.json", later(save("2026-01-02T00:00:00Z")));
        put("valid.json", save("2026-01-03T00:00:00Z"));
        Files.createDirectories(folder.resolve("saves/refused.json"));

        Map<String, SlotEntry> entries = readAll().entries().stream()
                .collect(Collectors.toMap(SlotEntry::name, entry -> entry));
        assertEquals(ESaveState.VALID, entries.get("valid").state());
        assertNull(entries.get("valid").problem());
        assertEquals("Cave", entries.get("valid").summary().values("game").getString("room", ""));
        assertEquals(ESaveState.BACKUP, entries.get("backup").state());
        assertEquals(Instant.parse("2026-01-01T00:00:00Z"), entries.get("backup").summary().date());
        assertNotNull(entries.get("backup").problem());

        SlotEntry section = entries.get("section");
        assertEquals(ESaveState.TOO_RECENT, section.state());
        assertEquals("game", section.namespace());
        assertEquals("Cave", section.summary().values("game").getString("room", ""));
        SlotEntry format = entries.get("format");
        assertEquals(ESaveState.TOO_RECENT, format.state());
        assertNull(format.namespace());
        assertFalse(format.hasSummary());
        assertThrows(IllegalStateException.class, format::summary);

        assertEquals(ESaveState.DAMAGED, entries.get("damaged").state());
        assertFalse(entries.get("damaged").hasSummary());
        // A folder in the place of the file: no slot of the list, but refused when it is asked
        assertFalse(entries.containsKey("refused"));

        assertEquals(ESaveState.ABSENT, saves().readSummary("nothing").state());
        assertThrows(IOException.class, () -> saves().readSummary("refused"));
        assertThrows(IllegalArgumentException.class, () -> saves().readSummary("../a"));
    }

    // What a menu says before the save is played
    @Test
    void thePluginsTakenOutAreNamed() throws IOException {
        declarations = List.of(new SaveDeclaration("game", 1, List.of(), Map.of()));
        GameSave modded = save("2026-01-01T00:00:00Z");
        modded.section("herbs").values().setInt("n", 1);
        modded.section("empty");
        put("modded.json", modded);
        put("later.json", later(modded));
        put("plain.json", save("2026-01-01T00:00:00Z"));
        put("damaged.json", "{");
        put("format.json", "{\"format\": 2}");
        SlotList list = saves().readList();
        tasks.remove(0).run();
        assertEquals(List.of(), list.entries().get(0).missingPlugins(), "not read yet");
        runAll();

        Map<String, SlotEntry> entries = list.entries().stream()
                .collect(Collectors.toMap(SlotEntry::name, entry -> entry));
        assertEquals(List.of("herbs"), entries.get("modded").missingPlugins());
        assertEquals(ESaveState.TOO_RECENT, entries.get("later").state());
        assertEquals(List.of("herbs"), entries.get("later").missingPlugins());
        for (String none : List.of("plain", "damaged", "format"))
            assertEquals(List.of(), entries.get(none).missingPlugins(), none);
        assertThrows(UnsupportedOperationException.class, () -> entries.get("modded").missingPlugins().clear());
    }

    @Test
    void noCodeOfTheGameRuns() throws IOException {
        SavedObject<Bag> bag = SavedObject.of("game:bag", Bag::new, json -> fail("read"), Bag::toJson);
        GameSave old = save("2026-01-01T00:00:00Z");
        old.set(bag, new Bag());
        put("old.json", old);
        declarations = List.of(new SaveDeclaration("game", 2, List.of(bag), Map.of(1, save -> fail("converted"))));
        SlotEntry entry = readAll().entries().get(0);
        assertEquals(ESaveState.VALID, entry.state());
        assertEquals("Cave", entry.summary().values("game").getString("room", ""));
    }

    // ---- The one to go on with ----

    @Test
    void theLatestThatCanBePlayed() throws IOException {
        declarations = List.of(new SaveDeclaration("game", 1, List.of(), Map.of()));
        put("a.json", save("2026-01-02T00:00:00Z"));
        put("b.json", save("2026-01-03T00:00:00Z"));
        put("c.json", save("2026-01-01T00:00:00Z"));
        put("none.json", save(null));
        put("later.json", later(save("2026-02-01T00:00:00Z")));
        SlotList list = saves().readList();
        assertTrue(list.latest().isEmpty());
        tasks.remove(0).run();
        assertTrue(list.latest().isEmpty(), "nothing read yet");
        runAll();
        assertEquals("b", list.latest().orElseThrow().name());

        put("copy.json.bak", save("2026-01-04T00:00:00Z"));
        assertEquals("copy", readAll().latest().orElseThrow().name());
    }

    @Test
    void theExitIsTheLatestAndSaysWhereItGoesOn() throws IOException {
        saves().setNow(() -> Instant.parse("2026-01-01T00:00:00Z"));
        saves().create("slot1");
        saves().write();
        saves().setNow(() -> Instant.parse("2026-01-01T00:00:05Z"));
        saves().writeCopy("auto", false);
        saves().close();
        SlotEntry latest = readAll().latest().orElseThrow();
        assertEquals("auto", latest.name());
        saves().load(latest.name(), latest.summary().slot());
        assertEquals("slot1", saves().currentSlot());
    }
}
