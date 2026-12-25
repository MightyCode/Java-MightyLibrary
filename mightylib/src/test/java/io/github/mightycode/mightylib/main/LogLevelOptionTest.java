package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.algorithms.OutputCapture;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.internal.LogLevels;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class LogLevelOptionTest {
    @AfterEach
    void clearProperty() {
        System.clearProperty(EngineConfig.LOG_LEVEL_PROPERTY);
        System.clearProperty(EngineConfig.LOG_FILE_PROPERTY);
    }

    @Test
    void parse() {
        LogLevels levels = LogLevels.Parse("test", " info , resources=debug,gl = WARN ");
        assertEquals(ELogLevel.INFO, levels.global());
        assertEquals(Map.of("resources", ELogLevel.DEBUG, "gl", ELogLevel.WARNING), levels.categories());

        assertNull(LogLevels.Parse("test", "gl=debug").global());
        assertTrue(LogLevels.Parse("test", "").categories().isEmpty());
    }

    @Test
    void anInvalidItemIsAWarningTheOthersApply() {
        LogLevels[] levels = new LogLevels[1];
        String err = OutputCapture.errorsOf(() -> levels[0] = LogLevels.Parse("prop", "verbose,gl=debug,=info,sound=loud"));

        assertNull(levels[0].global());
        assertEquals(Map.of("gl", ELogLevel.DEBUG), levels[0].categories());
        assertTrue(err.contains("prop : invalid item ->verbose<-"), err);
        assertTrue(err.contains("->=info<-"), err);
        assertTrue(err.contains("->sound=loud<-"), err);
    }

    @Test
    void theLaunchOptionWinsOverTheConfiguration() {
        EngineConfig config = new EngineConfig();
        assertEquals(Logger.DEFAULT_LEVEL, config.getLogLevel());
        assertTrue(config.getCategoryLogLevels().isEmpty());

        config.setLogLevel(ELogLevel.WARNING).setLogLevel("gl", ELogLevel.DEBUG).setLogLevel("sound", ELogLevel.ERROR);
        assertEquals(ELogLevel.WARNING, config.getLogLevel());
        assertEquals(Map.of("gl", ELogLevel.DEBUG, "sound", ELogLevel.ERROR), config.getCategoryLogLevels());
        config.setLogLevel("sound", null);
        assertEquals(Map.of("gl", ELogLevel.DEBUG), config.getCategoryLogLevels());

        System.setProperty(EngineConfig.LOG_LEVEL_PROPERTY, "debug,gl=error,input=info");
        assertEquals(ELogLevel.DEBUG, config.getLogLevel());
        assertEquals(Map.of("gl", ELogLevel.ERROR, "input", ELogLevel.INFO), config.getCategoryLogLevels());

        // Without a global level, the option keeps the configured one
        System.setProperty(EngineConfig.LOG_LEVEL_PROPERTY, "input=info");
        assertEquals(ELogLevel.WARNING, config.getLogLevel());
    }

    @Test
    void theKitLogsTheProblemsOnlyUnlessAskedForMore() {
        EngineConfig config = new EngineConfig();
        assertEquals(ELogLevel.WARNING, config.getLogLevel(true));
        System.setProperty(EngineConfig.LOG_LEVEL_PROPERTY, "gl=debug");
        assertEquals(ELogLevel.WARNING, config.getLogLevel(true), "no global level in the option");
        System.setProperty(EngineConfig.LOG_LEVEL_PROPERTY, "debug");
        assertEquals(ELogLevel.DEBUG, config.getLogLevel(true));

        System.clearProperty(EngineConfig.LOG_LEVEL_PROPERTY);
        config.setLogLevel(ELogLevel.INFO);
        assertEquals(ELogLevel.INFO, config.getLogLevel(true), "set by the game");
    }

    @Test
    void theLogFileIsOnExceptInTheKitUnlessSet() {
        EngineConfig config = new EngineConfig();
        assertTrue(config.isLogFile());
        assertFalse(config.isLogFile(true));
        config.setLogFile(true);
        assertTrue(config.isLogFile(true));
        config.setLogFile(false);
        assertFalse(config.isLogFile());

        System.setProperty(EngineConfig.LOG_FILE_PROPERTY, "TRUE");
        assertTrue(config.isLogFile(true));
        System.setProperty(EngineConfig.LOG_FILE_PROPERTY, "maybe");
        String err = OutputCapture.errorsOf(() -> assertFalse(config.isLogFile()));
        assertTrue(err.contains(EngineConfig.LOG_FILE_PROPERTY + " : unknown value ->maybe<-"), err);
    }

    @Test
    void anInvalidOptionIsReportedOnceAndKeepsTheConfiguration() {
        EngineConfig config = new EngineConfig().setLogLevel(ELogLevel.WARNING);
        System.setProperty(EngineConfig.LOG_LEVEL_PROPERTY, "loud");
        String err = OutputCapture.errorsOf(() -> {
            assertEquals(ELogLevel.WARNING, config.getLogLevel());
            assertTrue(config.getCategoryLogLevels().isEmpty());
        });
        assertEquals(1, OutputCapture.lines(err), err);
    }
}
