package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.algorithms.OutputCapture;
import io.github.mightycode.mightylib.main.ManualExecutor;
import io.github.mightycode.mightylib.main.PlayerDataTestAccess;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.saves.GameSave;
import io.github.mightycode.mightylib.saves.GameSaves;
import io.github.mightycode.mightylib.saves.GameSavesTestAccess;
import io.github.mightycode.mightylib.saves.SaveDeclaration;
import io.github.mightycode.mightylib.saves.SaveSummary;
import io.github.mightycode.mightylib.utils.enginecommand.CommandOwner;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.Commands;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

// The command saves: the save played, the slots whatever their state, a write and a delete answered once done
class SavesGenComTest {
    @TempDir
    Path folder;

    private final ManualExecutor executor = new ManualExecutor();
    private final Commands commands = new Commands(ECommandLevel.DEV, ECommandLevel.DEV);
    private GameSaves saves;

    @BeforeEach
    void setUp() throws IOException {
        saves = GameSavesTestAccess.of(PlayerDataTestAccess.withExecutor(folder, executor));
        commands.register(new SavesGenCom(() -> saves), CommandOwner.Plugin(Identifier.ENGINE_NAMESPACE));
        Files.createDirectories(folder.resolve("saves"));
    }

    private void put(String name, String content) throws IOException {
        Files.writeString(folder.resolve("saves").resolve(name), content);
    }

    // The warnings of a damage kept out of the output; the operations asked are done
    private CommandResult execute(String line) {
        CommandResult[] result = new CommandResult[1];
        OutputCapture.errorsOf(() -> {
            result[0] = commands.execute(line);
            executor.runAll();
        });
        return result[0].isDeferred() ? result[0].getDeferred().join() : result[0];
    }

    private static CommandResult ok(CommandResult result) {
        assertTrue(result.isSuccess(), result.getMessage());
        return result;
    }

    @Test
    void theSavePlayedAndTheExit() {
        CommandResult none = ok(execute("saves"));
        assertEquals("No save played\nWritten when the game stops: no", none.getMessage());
        assertTrue(none.getData().isNull("current"));
        assertTrue(none.getData().isNull("exitSlot"));
        assertFalse(execute("saves show").isSuccess());
        assertFalse(execute("saves write").isSuccess());

        saves.create("slot1").section("game").values().setInt("coins", 3);
        saves.setWriteOnExit(true).setExitSlot("auto");
        CommandResult played = ok(execute("saves"));
        assertTrue(played.getMessage().startsWith("Save played: slot1"), played.getMessage());
        assertTrue(played.getMessage().endsWith("yes, in auto"), played.getMessage());
        assertEquals("slot1", played.getData().getString("current"));
        assertEquals("auto", played.getData().getString("exitSlot"));
        assertTrue(played.getData().getBoolean("writeOnExit"));
        assertEquals("game", played.getData().getJSONArray("sections").getString(0));
        JSONObject shown = ok(execute("saves show")).getData();
        assertTrue(saves.current().toJson().similar(shown.getJSONObject("save")));
    }

    @Test
    void everySlotIsListedWithItsState() throws IOException {
        assertEquals("No slot(s)", ok(execute("saves list")).getMessage());
        String save = new GameSave().toJson().toString();
        put("a.json", save);
        put("b.json", "{");
        put("b.json.bak", save);
        put("c.json", "{");
        put("d.json", "{\"format\": 2}");
        saves.load("a");

        CommandResult list = ok(execute("saves list"));
        assertTrue(list.getMessage().startsWith("4 slot(s)\n  a  valid, no date, time played 0:00:00, played\n  b  backup: "), list.getMessage());
        JSONArray slots = list.getData().getJSONArray("slots");
        assertEquals("BACKUP", slots.getJSONObject(1).getString("state"));
        assertTrue(slots.getJSONObject(0).isNull("problem"));
        String problem = slots.getJSONObject(3).getString("problem");
        assertTrue(list.getMessage().endsWith("  d  too_recent: " + problem), list.getMessage());
        assertTrue(slots.getJSONObject(3).isNull("namespace"), "the file itself");
        assertFalse(slots.getJSONObject(0).getBoolean("original"));
        assertTrue(slots.getJSONObject(0).getBoolean("current"));
        assertFalse(slots.getJSONObject(1).getBoolean("current"));

        assertEquals("BACKUP", ok(execute("saves show b")).getData().getString("state"));
        CommandResult damaged = execute("saves show c");
        assertFalse(damaged.isSuccess());
        assertEquals("DAMAGED", damaged.getData().getString("state"));
        assertFalse(execute("saves show none").isSuccess());
        assertFalse(execute("saves show NUL").isSuccess());
    }

    @Test
    void theSummariesAreShown() throws IOException {
        assertTrue(ok(execute("saves")).getData().isNull("summary"));
        saves = GameSavesTestAccess.of(PlayerDataTestAccess.withExecutor(folder, executor), List.of(
                new SaveDeclaration("game", 2, List.of(), Map.of(1, save -> {
                    throw new IllegalStateException("broken on purpose (test)");
                }))));
        SaveSummary summary = saves.create("slot1").summary().setPlayTime(3723.9).setGameVersion("1.2.0");
        summary.values("game").setString("room", "Cave");
        ok(execute("saves write"));
        assertTrue(ok(execute("saves")).getMessage().contains("time played 1:02:03, version 1.2.0"));
        JSONObject played = ok(execute("saves")).getData().getJSONObject("summary");
        assertEquals("slot1", played.getString("slot"));
        assertEquals("Cave", played.getJSONObject("values").getJSONObject("game").getString("room"));

        // Refused, its summary shown all the same; the format of a later engine has none that is known
        String content = Files.readString(folder.resolve("saves/slot1.json"));
        put("failed.json", content.replace("\"version\": 2", "\"version\": 1"));
        put("format.json", "{\"format\": 2}");
        put("later.json", content.replace("\"version\": 2", "\"version\": 3"));
        JSONArray slots = ok(execute("saves list")).getData().getJSONArray("slots");
        String[] states = { "FAILED", "TOO_RECENT", "TOO_RECENT", "VALID" };
        for (int i = 0; i < states.length; ++i) {
            JSONObject slot = slots.getJSONObject(i);
            assertEquals(states[i], slot.getString("state"), slot::toString);
            assertEquals(i == 1, slot.isNull("summary"), slot::toString);
            if (i == 1)
                continue;
            assertEquals(summary.date().toString(), slot.getJSONObject("summary").getString("date"));
            assertEquals(3723.9, slot.getJSONObject("summary").getDouble("playTime"));
            assertEquals("1.2.0", slot.getJSONObject("summary").getString("version"));
            assertEquals("slot1", slot.getJSONObject("summary").getString("slot"));
        }
    }

    @Test
    void thePluginsTakenOutAreNamed() throws IOException {
        saves = GameSavesTestAccess.of(PlayerDataTestAccess.withExecutor(folder, executor),
                List.of(new SaveDeclaration("game", 1, List.of(), Map.of())));
        GameSave modded = new GameSave();
        modded.section("game").values().setInt("n", 1);
        put("plain.json", modded.toJson().toString());
        modded.section("herbs").values().setInt("n", 1);
        put("modded.json", modded.toJson().toString());
        JSONObject later = modded.toJson();
        later.getJSONObject("sections").getJSONObject("game").put("version", 9);
        put("later.json", later.toString());
        put("z.json", "{");

        CommandResult list = ok(execute("saves list"));
        JSONArray slots = list.getData().getJSONArray("slots");
        for (int i = 0; i < slots.length(); ++i) {
            JSONObject slot = slots.getJSONObject(i);
            boolean mod = List.of("modded", "later").contains(slot.getString("slot"));
            assertEquals(mod ? List.of("herbs") : List.of(), slot.getJSONArray("missingPlugins").toList(), slot::toString);
        }
        assertTrue(list.getMessage().contains("without its plugin(s) herbs"), list.getMessage());

        CommandResult shown = ok(execute("saves show modded"));
        assertEquals(List.of("herbs"), shown.getData().getJSONArray("missingPlugins").toList());
        assertTrue(shown.getMessage().startsWith("modded (valid, without its plugin(s) herbs)"), shown.getMessage());
        assertTrue(ok(execute("saves show plain")).getMessage().startsWith("plain (valid)"));
    }

    @Test
    void aWriteAndADeleteAreAnsweredOnceDone() {
        saves.create("slot1");
        assertEquals("slot1", ok(execute("saves write")).getData().getString("slot"));
        assertTrue(Files.exists(folder.resolve("saves/slot1.json")));

        CommandResult deleted = ok(execute("saves delete slot1"));
        assertTrue(deleted.getMessage().contains("played no more"), deleted.getMessage());
        assertFalse(Files.exists(folder.resolve("saves/slot1.json")));
        assertFalse(saves.hasCurrent());
        assertFalse(execute("saves delete slot1").isSuccess(), "empty");
        assertFalse(execute("saves delete ../x").isSuccess());
    }

    @Test
    void aWriteThatFailsIsAnError() throws IOException {
        saves.create("slot1");
        // A folder in the place of the file
        Files.createDirectories(folder.resolve("saves/slot1.json"));
        CommandResult failed = execute("saves write");
        assertFalse(failed.isSuccess());
        assertEquals("slot1", failed.getData().getString("slot"));
    }

    @Test
    void theSlotsAreProposed() throws IOException {
        put("first.json", "{");
        put("second.json", "{");
        assertEquals(List.of("first"), commands.complete("saves show f").getCandidates());
        assertEquals(List.of("first", "second"), commands.complete("saves delete ").getCandidates());
    }

    @Test
    void reservedToTheDeveloper() {
        assertEquals(ECommandLevel.DEV, new SavesGenCom(() -> saves).getLevel());
    }

    @Test
    void theOriginalOfAConvertedSaveIsRestored() throws IOException {
        SaveDeclaration game = new SaveDeclaration("game", 2, List.of(), Map.of(1, save -> save.values().setInt("n", 2)));
        SaveDeclaration mod = new SaveDeclaration("mod", 1, List.of(), Map.of());
        saves = GameSavesTestAccess.of(PlayerDataTestAccess.withExecutor(folder, executor), List.of(game, mod));
        GameSave old = new GameSave();
        old.section("game").values().setInt("n", 1);
        put("a.json", old.toJson().toString());
        JSONObject later = old.toJson();
        later.getJSONObject("sections").put("mod", new JSONObject("{\"version\": 5, \"values\": {}, \"objects\": {}}"));
        put("b.json", later.toString());
        saves.load("a");
        assertFalse(execute("saves restore a").isSuccess(), "not written yet");
        ok(execute("saves write"));

        JSONArray slots = ok(execute("saves list")).getData().getJSONArray("slots");
        assertTrue(slots.getJSONObject(0).getBoolean("original"));
        assertEquals("mod", slots.getJSONObject(1).getString("namespace"));
        assertEquals("mod", execute("saves show b").getData().getString("namespace"));

        CommandResult restored = ok(execute("saves restore a"));
        assertTrue(restored.getMessage().contains("played no more"), restored.getMessage());
        assertEquals(old.toJson().toString(), Files.readString(folder.resolve("saves/a.json")));
        assertFalse(execute("saves restore b").isSuccess());
        assertFalse(execute("saves restore ../x").isSuccess());
    }
}
