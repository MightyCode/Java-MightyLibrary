package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The command engines lists the engines of the process, without window
class EnginesGenComTest {
    private final List<Engine> started = new ArrayList<>();

    @AfterEach
    void stop() {
        for (Engine engine : started)
            engine.shutdown(ListError.NO_ERROR);
    }

    private Engine start(String project, Path resources, Path player) {
        Engine engine = new Engine(new EngineConfig().setProjectName(project)
                .setResourcesFolder(resources.toString())
                .setPlayerDataFolder(player.toString())
                .setLogFile(false)
                .setCommandAccess(ECommandLevel.DEV));
        // Silent sound
        engine.setUnderTest(false);
        started.add(engine);
        assertEquals(ListError.NO_ERROR, engine.setupHeadless(new HeadlessEngineTest.RecordingSink()));
        return engine;
    }

    @Test
    void twoEnginesAreListedWithTheirStateAndSound(@TempDir Path resources, @TempDir Path playerA,
                                                   @TempDir Path playerB) {
        Engine first = start("first-game", resources, playerA);
        first.config().setProjectVersion("1.2.0");
        start("second-game", resources, playerB);

        CommandResult result;
        try (Engine.Activation ignored = first.activate()) {
            result = first.commands().execute("engines");
        }

        assertTrue(result.isSuccess(), result.getMessage());
        assertTrue(result.getMessage().startsWith("2 engine(s)"), result.getMessage());
        JSONArray engines = result.getData().getJSONArray("engines");
        assertEquals(2, engines.length());

        JSONObject a = engines.getJSONObject(0);
        assertEquals("first-game", a.getString("project"));
        assertEquals("1.2.0", a.getString("version"));
        assertEquals("unknown", engines.getJSONObject(1).getString("version"));
        assertTrue(a.getBoolean("current"));
        assertEquals("running", a.getString("state"));
        assertTrue(a.getBoolean("headless"));
        assertEquals(0, a.getInt("windows"));
        assertEquals("silent", a.getString("sound"));
        assertTrue(a.isNull("debugPort"));
        assertEquals(Thread.currentThread().getName(), a.getString("thread"));
        assertEquals(playerA.toAbsolutePath().normalize().toString(), a.getString("playerData"));

        JSONObject b = engines.getJSONObject(1);
        assertEquals("second-game", b.getString("project"));
        assertFalse(b.getBoolean("current"));
        assertTrue(result.getMessage().contains("* first-game: running"), result.getMessage());
        assertTrue(result.getMessage().contains("  second-game: running"), result.getMessage());
        assertEquals("first-game", a.getString("name"));
        assertEquals("second-game", b.getString("name"));
    }

    @Test
    void theNameIsListedWithTheProjectWhenTheyDiffer(@TempDir Path resources, @TempDir Path playerA,
                                                      @TempDir Path playerB) {
        Engine first = start("game", resources, playerA);
        start("game", resources, playerB);

        CommandResult result;
        try (Engine.Activation ignored = first.activate()) {
            result = first.commands().execute("engines");
        }

        JSONArray engines = result.getData().getJSONArray("engines");
        assertEquals("game", engines.getJSONObject(0).getString("name"));
        assertEquals("game#2", engines.getJSONObject(1).getString("name"));
        assertEquals("game", engines.getJSONObject(1).getString("project"));
        assertTrue(result.getMessage().contains("* game: running"), result.getMessage());
        assertTrue(result.getMessage().contains("  game#2 (game): running"), result.getMessage());
    }
}
