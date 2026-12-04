package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

// The resources of the process used by one engine at a time: folder of the player, debug port, standard input
class EngineProcessResourcesTest {
    private final List<Engine> started = new ArrayList<>();
    private final List<LogEntry> warnings = new CopyOnWriteArrayList<>();
    private final ILogListener listener = entry -> {
        if (entry.level() == ELogLevel.WARNING)
            warnings.add(entry);
    };

    @AfterEach
    void stop() {
        Logger.RemoveListener(listener);
        for (Engine engine : started)
            engine.shutdown(ListError.NO_ERROR);
    }

    // Without window, silent sound, on this thread
    private Engine start(Path resources, Path player) {
        Engine engine = new Engine(new EngineConfig()
                .setResourcesFolder(resources.toString())
                .setPlayerDataFolder(player.toString())
                .setLogFile(false));
        engine.setUnderTest(false);
        started.add(engine);
        assertEquals(ListError.NO_ERROR, engine.setupHeadless(new HeadlessEngineTest.RecordingSink()));
        return engine;
    }

    private List<String> playerDataWarnings() {
        List<String> found = new ArrayList<>();
        for (LogEntry entry : warnings) {
            if (entry.message().contains("is used by another running engine"))
                found.add(entry.message());
        }
        return found;
    }

    @Test
    void aSecondEngineOnTheSameFolderOfThePlayerIsAWarningUntilTheFirstStops(@TempDir Path resources,
                                                                              @TempDir Path player) {
        Logger.AddListener(listener);
        Engine first = start(resources, player);
        assertTrue(playerDataWarnings().isEmpty());

        // The same folder written another way
        Engine second = start(resources, player.resolve("sub").resolve(".."));
        assertEquals(1, playerDataWarnings().size());

        assertEquals(ListError.NO_ERROR, first.shutdown(ListError.NO_ERROR));
        assertEquals(ListError.NO_ERROR, second.shutdown(ListError.NO_ERROR));
        started.clear();
        // Released at their shutdown
        start(resources, player);
        assertEquals(1, playerDataWarnings().size());
    }

    @Test
    void aDebugPortAndTheStandardInputBelongToOneEngineUntilItsShutdown() {
        Engine first = new Engine(new EngineConfig());
        Engine second = new Engine(new EngineConfig());
        try {
            assertTrue(EngineProcess.claimDebugPort(first, 7777));
            assertTrue(EngineProcess.claimDebugPort(first, 7777));
            assertFalse(EngineProcess.claimDebugPort(second, 7777));
            assertTrue(EngineProcess.claimDebugPort(second, 7778));

            assertTrue(EngineProcess.claimStandardInput(first));
            assertFalse(EngineProcess.claimStandardInput(second));

            EngineProcess.releaseResources(first);
            assertTrue(EngineProcess.claimDebugPort(second, 7777));
            assertTrue(EngineProcess.claimStandardInput(second));
        } finally {
            EngineProcess.releaseResources(first);
            EngineProcess.releaseResources(second);
        }
    }
}
