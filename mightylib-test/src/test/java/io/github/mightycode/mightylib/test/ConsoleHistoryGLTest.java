package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

// The history of the in-game console kept between the sessions in console-history.txt of the player folder: only the
// lines typed in the console, recalled by up in the next session
@MightySceneTest(config = SceneRunnerTest.Config.class)
class ConsoleHistoryGLTest {
    private static final String FILE = "console-history.txt";

    private static EngineConfig config(Path player) {
        return new SceneRunnerTest.Config().get().setCommandAccess(ECommandLevel.USER)
                .setPlayerDataFolder(player.toString());
    }

    // The console opened by its key over an empty scene
    private static SceneRunner openConsole(TestEngine engine) {
        SceneRunner runner = engine.scenes().start(() -> new Scene() {}).untilLoaded();
        runner.key(GLFW_KEY_GRAVE_ACCENT, 1).frames(2);
        assertEquals("OVERLAY", state(runner).getString("mode"));
        return runner;
    }

    // The state of the console (command "console")
    private static JSONObject state(SceneRunner runner) {
        CommandResult result = runner.execute("console");
        assertTrue(result.isSuccess(), result.getMessage());
        return result.getData();
    }

    private static void typeLine(SceneRunner runner, String line) {
        runner.text(line).frames(1);
        runner.key(GLFW_KEY_ENTER, 1).frames(2);
    }

    @Test
    void aLineTypedIsRecalledByTheNextSession(@TempDir Path player) throws IOException {
        try (TestEngine engine = MightyTest.withWindow(config(player)).start()) {
            SceneRunner runner = openConsole(engine);
            typeLine(runner, "help");
            // A command of the API is not typed in the console
            assertTrue(runner.execute("engines").isSuccess());
        }

        assertEquals("help\n", Files.readString(player.resolve(FILE), StandardCharsets.UTF_8));

        try (TestEngine engine = MightyTest.withWindow(config(player)).start()) {
            SceneRunner runner = openConsole(engine);
            runner.key(GLFW_KEY_UP, 1).frames(2);
            assertEquals("help", state(runner).getString("input"));
        }
    }

    @Test
    void theHistoryCommandShowsAndClearsIt(@TempDir Path player) throws IOException {
        try (TestEngine engine = MightyTest.withWindow(config(player)).start()) {
            SceneRunner runner = openConsole(engine);
            CommandResult empty = runner.execute("console history");
            assertTrue(empty.isSuccess(), empty.getMessage());
            assertEquals(0, empty.getData().getJSONArray("lines").length());

            typeLine(runner, "help");
            typeLine(runner, "engines");
            typeLine(runner, "stats");
            CommandResult last = runner.execute("console history 2");
            assertTrue(last.isSuccess(), last.getMessage());
            assertEquals("engines\nstats", last.getMessage());
            assertEquals(List.of("help", "engines", "stats"), last.getData().getJSONArray("lines").toList());

            // Typed in the console: the command that clears is not kept either
            typeLine(runner, "console history clear");
            assertEquals(0, runner.execute("console history").getData().getJSONArray("lines").length());
        }

        assertEquals("", Files.readString(player.resolve(FILE), StandardCharsets.UTF_8));
    }

    @Test
    void noFileForASizeZero(@TempDir Path player) {
        try (TestEngine engine = MightyTest.withWindow(config(player).setConsoleHistorySize(0)).start()) {
            SceneRunner runner = openConsole(engine);
            typeLine(runner, "help");
            runner.key(GLFW_KEY_UP, 1).frames(2);
            assertEquals("", state(runner).getString("input"));
        }

        assertFalse(Files.exists(player.resolve(FILE)));
    }

    @Test
    void theHistoryCommandRefusedForASizeZero(@TempDir Path player) {
        try (TestEngine engine = MightyTest.withWindow(config(player).setConsoleHistorySize(0)).start()) {
            SceneRunner runner = engine.scenes();
            for (String line : new String[]{"console history", "console history clear"}) {
                CommandResult result = runner.execute(line);
                assertFalse(result.isSuccess(), line);
                assertEquals("The console keeps no history", result.getMessage());
            }
        }
    }
}
