package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.EngineLog;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.enginecommand.CommandOwner;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.Commands;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.internal.LogFile;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The command changes the log of its engine: the one bound to the thread of each test (a fresh one, not started)
@ExtendWith(BareEngineExtension.class)
class LogGenComTest {
    private LogFile file;
    private final Commands commands = newCommands();

    private Commands newCommands() {
        Commands created = new Commands(ECommandLevel.DEV, ECommandLevel.DEV);
        created.register(new LogGenCom(() -> file), CommandOwner.Plugin(Identifier.ENGINE_NAMESPACE));
        return created;
    }

    @AfterEach
    void reset() {
        if (file != null)
            file.uninstall();
    }

    private static EngineLog log() {
        return Engine.current().log();
    }

    @Test
    void theLogFile(@TempDir Path player) {
        CommandResult none = commands.execute("log file");
        assertTrue(none.isSuccess(), none.getMessage());
        assertEquals("No log file", none.getMessage());
        assertFalse(none.getData().getBoolean("enabled"));

        file = new LogFile(5, 1000);
        file.install(log(), player);
        file.onLog(new LogEntry(ELogLevel.ERROR, "test", "x".repeat(990), null, "main", null, Instant.now()));
        JSONObject data = commands.execute("log file").getData();
        assertTrue(data.getBoolean("enabled"));
        assertEquals(player.resolve("logs").resolve("latest.log").toString(), data.getString("path"));
        assertEquals(1000, data.getLong("maxBytes"));
        assertTrue(data.getBoolean("full"));
        assertTrue(commands.execute("log file").getMessage().endsWith("full: nothing more is written"));
    }

    @Test
    void listTheThresholds() {
        log().setLevel("gl", ELogLevel.DEBUG);
        CommandResult result = commands.execute("log level");
        assertTrue(result.isSuccess(), result.getMessage());
        assertEquals("Global threshold: info\n  gl: debug", result.getMessage());

        JSONObject data = result.getData();
        assertEquals("info", data.getString("global"));
        assertEquals("debug", data.getJSONObject("categories").getString("gl"));
        assertTrue(data.getJSONArray("known").toList().contains(Logger.CATEGORY_RESOURCES));
    }

    @Test
    void setGlobalAndCategoryThresholds() {
        CommandResult global = commands.execute("log level warning");
        assertTrue(global.isSuccess(), global.getMessage());
        assertEquals(ELogLevel.WARNING, log().getLevel());

        CommandResult category = commands.execute("log level debug --category gl");
        assertTrue(category.isSuccess(), category.getMessage());
        assertEquals("Threshold of gl: debug", category.getMessage());
        assertEquals(ELogLevel.DEBUG, log().getLevel("gl"));
        assertEquals(ELogLevel.WARNING, log().getLevel("sound"));

        // A category no message used yet: its messages may come later
        assertTrue(commands.execute("log level error --category mymod").isSuccess());
        assertEquals(ELogLevel.ERROR, log().getLevel("mymod"));
    }

    @Test
    void resetOneCategoryOrAll() {
        log().setLevel(ELogLevel.WARNING);
        log().setLevel("gl", ELogLevel.DEBUG);
        log().setLevel("sound", ELogLevel.ERROR);

        CommandResult one = commands.execute("log level reset --category gl");
        assertTrue(one.isSuccess(), one.getMessage());
        assertEquals(ELogLevel.WARNING, log().getLevel("gl"));
        assertEquals(ELogLevel.ERROR, log().getLevel("sound"));

        assertTrue(commands.execute("log level reset").isSuccess());
        assertEquals(Logger.DEFAULT_LEVEL, log().getLevel());
        assertTrue(log().categoryLevels().isEmpty());
    }

    @Test
    void anInvalidLevelIsRefused() {
        CommandResult result = commands.execute("log level verbose");
        assertFalse(result.isSuccess());
        assertEquals(Logger.DEFAULT_LEVEL, log().getLevel());
    }

    @Test
    void completionOfTheLevelsAndTheKnownCategories() {
        assertTrue(commands.complete("log level ").getCandidates()
                .containsAll(List.of("reset", "debug", "info", "warning", "error")));
        log().setLevel("mymod", ELogLevel.DEBUG);
        assertTrue(commands.complete("log level debug --category ").getCandidates()
                .containsAll(List.of(Logger.CATEGORY_GL, Logger.CATEGORY_RESOURCES, "mymod")));
    }
}
