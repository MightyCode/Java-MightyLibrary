package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.algorithms.OutputCapture;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.saves.GameSave;
import io.github.mightycode.mightylib.saves.GameSaves;
import io.github.mightycode.mightylib.saves.SaveSummary;
import io.github.mightycode.mightylib.saves.SavedObject;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.LogEntry;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

// The save played written by the stop of the engine, without window; with a scene: SaveOnExitGLTest of the kit
class SaveOnExitTest {
    private static final String LATER = "{\"format\": 2}";

    @TempDir
    Path folder;

    private final List<String> events = new ArrayList<>();
    private Runnable onSaving = () -> {};
    private Consumer<EngineRegistry> declare = registry -> {};

    private final IPlugin plugin = new IPlugin() {
        @Override
        public String namespace() { return "test"; }

        @Override
        public void register(EngineRegistry registry) {
            declare.accept(registry);
            registry.lifecycle().onSaving(save -> {
                events.add("saving");
                onSaving.run();
            }).onShutdown(() -> events.add("shutdown"));
        }
    };

    // Runs an engine: the save played has 5 coins; returns the messages from WARNING
    private List<LogEntry> run(Consumer<Engine> game) {
        return run(game, "1.0");
    }

    private List<LogEntry> run(Consumer<Engine> game, String version) {
        System.setProperty(EngineConfig.SOUND_PROPERTY, "silent");
        Engine engine;
        try {
            engine = new Engine(new EngineConfig().setResourcesFolder(folder.resolve("resources").toString())
                    .setPlayerDataFolder(folder.toString()).setLogFile(false).setMaxThreads(1).addPlugin(plugin)
                    .setProjectVersion(version));
            assertEquals(ListError.NO_ERROR, engine.setupHeadless(new HeadlessEngineTest.RecordingSink()));
        } finally {
            System.clearProperty(EngineConfig.SOUND_PROPERTY);
        }
        OutputCapture.errorsOf(() -> {
            game.accept(engine);
            assertEquals(ListError.NO_ERROR, engine.shutdown(ListError.NO_ERROR));
        });
        return Stream.of(ELogLevel.WARNING, ELogLevel.ERROR)
                .flatMap(level -> engine.problems().last(level, 10).stream())
                .filter(entry -> "playerData".equals(entry.category())).collect(Collectors.toList());
    }

    private static GameSaves play(Engine engine) {
        engine.saves().create("slot1").section("game").values().setInt("coins", 5);
        return engine.saves();
    }

    private String disk(String slot) throws IOException {
        Path file = folder.resolve("saves").resolve(slot + ".json");
        return Files.exists(file) ? Files.readString(file) : null;
    }

    private void put(String slot, String content) throws IOException {
        Files.createDirectories(folder.resolve("saves"));
        Files.writeString(folder.resolve("saves").resolve(slot + ".json"), content);
    }

    private int coins(String slot) throws IOException {
        String content = disk(slot);
        assertNotNull(content, slot);
        return GameSave.FromJson(new JSONObject(content)).section("game").values().getInt("coins", -1);
    }

    private SaveSummary summary(String slot) throws IOException {
        return GameSave.FromJson(new JSONObject(disk(slot))).summary();
    }

    // The plugin, called last, changes what the engine filled
    @Test
    void theSummaryIsFilledByTheEngineThenThePlugins() throws IOException {
        List<SaveSummary> played = new ArrayList<>();
        onSaving = () -> played.get(0).setGameVersion(played.get(0).gameVersion() + "-modded");
        run(engine -> played.add(play(engine).setWriteOnExit(true).current().summary()), "3.1");
        assertEquals("3.1-modded", summary("slot1").gameVersion());
        assertNotNull(summary("slot1").date());

        onSaving = () -> played.get(1).setDate(null);
        run(engine -> {
            assertDoesNotThrow(() -> engine.saves().load("slot1"));
            played.add(engine.saves().setWriteOnExit(true).current().summary());
        }, "3.2");
        assertNull(summary("slot1").date());
        assertEquals("3.2", summary("slot1").gameVersion());
    }

    @Test
    void offByDefault() throws IOException {
        assertEquals(List.of(), run(engine -> assertFalse(play(engine).isWriteOnExit())));
        assertNull(disk("slot1"));
        assertEquals(List.of("shutdown"), events);
    }

    @Test
    void writtenBeforeTheHooksOfTheShutdown() throws IOException {
        assertEquals(List.of(), run(engine -> play(engine).setWriteOnExit(true)));
        assertEquals(5, coins("slot1"));
        assertEquals(List.of("saving", "shutdown"), events);
    }

    @Test
    void nothingToWriteWithoutSavePlayed() {
        assertEquals(List.of(), run(engine -> play(engine).setWriteOnExit(true).close()));
        assertEquals(List.of("shutdown"), events);
        assertFalse(Files.exists(folder.resolve("saves")));
    }

    @Test
    void neverAfterAFailureOfTheEngine() throws IOException {
        run(engine -> {
            play(engine).setWriteOnExit(true);
            engine.setFailed();
        });
        assertNull(disk("slot1"));
        assertEquals(List.of("shutdown"), events);
    }

    // The unload of a scene that writes by itself, after an exception
    @Test
    void noWriteAskedByTheGameAfterAFailureOfTheEngine() throws IOException {
        String previous = new GameSave().toJson().toString();
        put("slot2", previous);
        List<LogEntry> problems = run(engine -> {
            GameSaves saves = play(engine);
            engine.setFailed();
            assertTrue(saves.write().isCompletedExceptionally());
            assertTrue(saves.writeAs("slot2", true).isCompletedExceptionally());
            assertTrue(saves.writeCopy("slot3", false).isCompletedExceptionally());
            assertEquals("slot1", saves.currentSlot());
            assertNull(saves.current().summary().date());
        });
        assertNull(disk("slot1"));
        assertEquals(previous, disk("slot2"));
        assertNull(disk("slot3"));
        assertEquals(List.of(ELogLevel.WARNING, ELogLevel.WARNING, ELogLevel.WARNING),
                problems.stream().map(LogEntry::level).collect(Collectors.toList()));
        assertEquals(List.of("shutdown"), events);
    }

    @Test
    void anotherSlotGivenByTheGame() throws IOException {
        for (String occupant : new String[]{null, "{", new GameSave().toJson().toString()}) {
            Files.deleteIfExists(folder.resolve("saves/auto.json"));
            if (occupant != null)
                put("auto", occupant);
            run(engine -> assertEquals("auto", play(engine).setWriteOnExit(true).setExitSlot("auto").exitSlot()));
            assertEquals(5, coins("auto"), occupant);
            assertEquals("slot1", summary("auto").slot(), "where it is played");
            assertNull(disk("slot1"));
        }
        // Back to the slot played
        run(engine -> play(engine).setWriteOnExit(true).setExitSlot("auto").setExitSlot(null));
        assertEquals(5, coins("slot1"));
    }

    @Test
    void aLaterSaveInTheSlotOfTheExitStays() throws IOException {
        put("auto", LATER);
        List<LogEntry> problems = run(engine -> play(engine).setWriteOnExit(true).setExitSlot("auto"));
        assertEquals(LATER, disk("auto"));
        assertNull(disk("slot1"));
        assertEquals(1, problems.size(), problems.toString());
        assertEquals(ELogLevel.WARNING, problems.get(0).level());
        assertEquals(List.of("shutdown"), events);
    }

    // Whole: a corrected version of the game reads it
    @Test
    void aSaveTheGameFailsToReadStaysInTheSlotOfTheExit() throws IOException {
        SavedObject<Object> broken = SavedObject.of("test:broken", Object::new, json -> {
            throw new IllegalArgumentException("broken on purpose (test)");
        }, value -> new JSONObject());
        declare = registry -> registry.saves().object(broken);
        GameSave save = new GameSave();
        save.get(broken);
        String previous = save.toJson().toString();
        put("auto", previous);
        List<LogEntry> problems = run(engine -> play(engine).setWriteOnExit(true).setExitSlot("auto"));
        assertEquals(previous, disk("auto"));
        assertEquals(List.of(ELogLevel.WARNING, ELogLevel.ERROR),
                problems.stream().map(LogEntry::level).collect(Collectors.toList()));
        assertEquals(List.of("shutdown"), events);
    }

    // Neither empty nor damaged: maybe a whole save
    @Test
    void aSlotOfTheExitThatCannotBeReadStays() throws IOException {
        Files.createDirectories(folder.resolve("saves/auto.json"));
        List<LogEntry> problems = run(engine -> play(engine).setWriteOnExit(true).setExitSlot("auto"));
        assertEquals(1, problems.size(), problems.toString());
        assertEquals(ELogLevel.WARNING, problems.get(0).level());
    }

    @Test
    void aSaveThatCannotBeCompletedKeepsThePreviousOneAndTheStopGoesOn() throws IOException {
        String previous = new GameSave().toJson().toString();
        put("auto", previous);
        onSaving = () -> {
            throw new IllegalStateException("broken on purpose (test)");
        };
        List<LogEntry> problems = run(engine -> play(engine).setWriteOnExit(true).setExitSlot("auto"));
        assertEquals(previous, disk("auto"));
        assertEquals(1, problems.size(), problems.toString());
        assertEquals(ELogLevel.ERROR, problems.get(0).level());
        assertEquals(List.of("saving", "shutdown"), events);
    }

    // A class of a mod missing, an endless recursion: the engine is still released
    @Test
    void anErrorOfTheGameDoesNotCutTheStop() throws IOException {
        onSaving = () -> {
            throw new NoClassDefFoundError("broken on purpose (test)");
        };
        run(engine -> play(engine).setWriteOnExit(true));
        assertNull(disk("slot1"));
        assertEquals(List.of("saving", "shutdown"), events);
    }

    // The first write of a converted save may be the one of the exit; the slot of the exit keeps its own
    @Test
    void theOriginalOfAConvertedSaveIsKeptByTheWriteOfTheExit() throws IOException {
        declare = registry -> registry.saves().version(2).upgrade(1, save -> {});
        GameSave old = new GameSave();
        old.section("test").values().setInt("n", 1);
        put("slot1", old.toJson().toString());
        put("auto", old.toJson().toString());
        put("auto.before-update", "the original of auto");
        assertEquals(List.of(), run(engine -> {
            assertTrue(assertDoesNotThrow(() -> engine.saves().load("slot1")).hasSave());
            engine.saves().setWriteOnExit(true);
        }));
        assertEquals(old.toJson().toString(), disk("slot1.before-update"));
        assertEquals(2, GameSave.FromJson(new JSONObject(disk("slot1"))).section("test").version());

        run(engine -> {
            assertTrue(assertDoesNotThrow(() -> engine.saves().load("slot1")).hasSave());
            engine.saves().setWriteOnExit(true).setExitSlot("auto");
        });
        assertEquals(2, GameSave.FromJson(new JSONObject(disk("auto"))).section("test").version());
        assertEquals("the original of auto", disk("auto.before-update"));
    }
}
