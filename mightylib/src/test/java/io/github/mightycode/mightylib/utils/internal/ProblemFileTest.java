package io.github.mightycode.mightylib.utils.internal;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The problems of the Logger channel written as JSON lines in the file of the system property (tools/scenario.py)
@ExtendWith(BareEngineExtension.class)
class ProblemFileTest {
    private static final String CATEGORY = "problem-file-test";

    private final ProblemFile file = new ProblemFile();

    @AfterEach
    void stop() {
        file.uninstall();
        System.clearProperty(ProblemFile.PROPERTY);
    }

    @Test
    void eachProblemIsOneJsonLineUntilUninstall(@TempDir Path folder) throws IOException {
        Path path = folder.resolve("problems.jsonl");
        System.setProperty(ProblemFile.PROPERTY, path.toString());
        file.install(Engine.current().log());

        Logger.Error(CATEGORY, "first", new IllegalStateException("cause"));
        Logger.Warn(CATEGORY, "second");
        // Not problems
        Logger.Info(CATEGORY, "information");
        Engine.current().log().setLevel(CATEGORY, ELogLevel.DEBUG);
        try {
            Logger.Debug(CATEGORY, "detail");
        } finally {
            Engine.current().log().setLevel(CATEGORY, null);
        }
        // Read while the engine runs
        assertEquals(2, Files.readAllLines(path, StandardCharsets.UTF_8).size());
        // A threshold of the channel hides no problem from the tools
        assertTrue(file.receivesAllProblems());

        file.uninstall();
        Logger.Error(CATEGORY, "after the uninstall");

        List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);
        assertEquals(2, lines.size(), lines.toString());
        JSONObject first = new JSONObject(lines.get(0));
        assertEquals("ERROR", first.getString("level"));
        assertEquals(CATEGORY, first.getString("category"));
        assertEquals("first", first.getString("message"));
        assertEquals("java.lang.IllegalStateException: cause", first.getString("error"));
        assertEquals(Thread.currentThread().getName(), first.getString("thread"));
        assertEquals(Engine.current().name(), first.getString("engine"));

        JSONObject second = new JSONObject(lines.get(1));
        assertEquals("WARNING", second.getString("level"));
        assertFalse(second.has("error"));
    }

    // An entry of a thread of the game, given to the engine without being its own
    @Test
    void theEngineOfAnEntryWithoutEngineIsNull(@TempDir Path folder) throws IOException {
        Path path = folder.resolve("problems.jsonl");
        System.setProperty(ProblemFile.PROPERTY, path.toString());
        file.install(Engine.current().log());

        file.onLog(new LogEntry(ELogLevel.WARNING, CATEGORY, "from the game", null, "game-thread", null, Instant.now()));

        JSONObject line = new JSONObject(Files.readAllLines(path, StandardCharsets.UTF_8).get(0));
        assertTrue(line.isNull("engine"));
        assertEquals("game-thread", line.getString("thread"));
    }
}
