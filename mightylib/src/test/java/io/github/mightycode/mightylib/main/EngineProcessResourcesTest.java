package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.console.internal.LogCapture;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.internal.ProblemFile;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

// The resources of the process used by one engine at a time: folder of the player, debug port, standard input,
// standard streams captured by a console, problem file
class EngineProcessResourcesTest {
    private final List<Engine> started = new ArrayList<>();
    private final List<LogEntry> warnings = new CopyOnWriteArrayList<>();
    private final List<LogEntry> informations = new CopyOnWriteArrayList<>();
    private final ILogListener listener = entry -> {
        if (entry.level() == ELogLevel.WARNING)
            warnings.add(entry);
        if (entry.level() == ELogLevel.INFO)
            informations.add(entry);
    };

    @AfterEach
    void stop() {
        Logger.RemoveListener(listener);
        for (Engine engine : started)
            stop(engine);
        System.clearProperty(ProblemFile.PROPERTY);
        System.clearProperty(EngineConfig.SOUND_PROPERTY);
    }

    private static void stop(Engine engine) {
        if (!"stopping".equals(engine.describe().getString("state")))
            assertEquals(ListError.NO_ERROR, engine.shutdown(ListError.NO_ERROR));
    }

    // Without window, silent sound, on this thread
    private Engine start(Path resources, Path player) {
        return start(new EngineConfig(), resources, player);
    }

    private Engine start(EngineConfig config, Path resources, Path player) {
        return start(config, resources, player, true);
    }

    // Not under test: as a game (problem file of the property), the sound silenced by the property
    private Engine start(EngineConfig config, Path resources, Path player, boolean underTest) {
        Engine engine = new Engine(config
                .setResourcesFolder(resources.toString())
                .setPlayerDataFolder(player.toString())
                .setLogFile(false));
        if (underTest)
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

            assertTrue(EngineProcess.claimDiscord(first));
            assertTrue(EngineProcess.claimDiscord(first));
            assertFalse(EngineProcess.claimDiscord(second));

            EngineProcess.releaseResources(first);
            assertTrue(EngineProcess.claimDebugPort(second, 7777));
            assertTrue(EngineProcess.claimStandardInput(second));
            assertTrue(EngineProcess.claimDiscord(second));
        } finally {
            EngineProcess.releaseResources(first);
            EngineProcess.releaseResources(second);
        }
    }

    private List<String> informations(String start) {
        List<String> found = new ArrayList<>();
        for (LogEntry entry : informations) {
            if (entry.message().startsWith(start))
                found.add(entry.message());
        }
        return found;
    }

    @Test
    void theStandardStreamsAreCapturedByTheConsoleOfOneEngine(@TempDir Path resources, @TempDir Path playerA,
                                                             @TempDir Path playerB, @TempDir Path playerC) {
        Logger.AddListener(listener);
        Engine first = start(new EngineConfig().setCommandAccess(ECommandLevel.USER)
                .setLogLevel(ELogLevel.INFO), resources, playerA);
        assertTrue(LogCapture.isInstalled());
        assertTrue(informations("The standard streams are captured").isEmpty());

        Engine second = start(new EngineConfig().setCommandAccess(ECommandLevel.USER)
                .setLogLevel(ELogLevel.INFO), resources, playerB);
        assertEquals(List.of("The standard streams are captured by the console of the engine " + first.name()
                + ": the console of " + second.name() + " shows the messages of its log only"),
                informations("The standard streams are captured"));
        assertNotNull(second.consoleLog());

        // The shutdown of the second keeps the capture of the first
        stop(second);
        assertTrue(LogCapture.isInstalled());
        stop(first);
        assertFalse(LogCapture.isInstalled());

        // Released at the shutdown of the first
        start(new EngineConfig().setCommandAccess(ECommandLevel.USER)
                .setLogLevel(ELogLevel.INFO), resources, playerC);
        assertTrue(LogCapture.isInstalled());
        assertEquals(1, informations("The standard streams are captured").size());
    }

    @Test
    void theProblemFileIsWrittenByOneEngine(@TempDir Path resources, @TempDir Path playerA, @TempDir Path playerB,
                                            @TempDir Path playerC, @TempDir Path folder) throws Exception {
        Path problems = folder.resolve("problems.jsonl");
        System.setProperty(ProblemFile.PROPERTY, problems.toString());
        System.setProperty(EngineConfig.SOUND_PROPERTY, "silent");
        Logger.AddListener(listener);
        Engine first = start(new EngineConfig(), resources, playerA, false);
        Engine second = start(new EngineConfig(), resources, playerB, false);
        assertEquals(List.of("The problem file is written by the engine " + first.name() + ": no problem file for "
                + second.name()), informations("The problem file"));

        try (Engine.Activation ignored = second.activate()) {
            Logger.Warn("process-test", "problem of the second");
        }
        try (Engine.Activation ignored = first.activate()) {
            Logger.Warn("process-test", "problem of the first");
        }
        List<String> lines = Files.readAllLines(problems, StandardCharsets.UTF_8);
        assertEquals(1, lines.size(), lines.toString());
        assertTrue(lines.get(0).contains("problem of the first"), lines.get(0));

        // Released at the shutdown of the first: the next engine writes it again
        stop(first);
        start(new EngineConfig(), resources, playerC, false);
        assertEquals(1, informations("The problem file").size());
    }

    @Test
    void theInformationOfTheProblemFileFollowsTheThresholdsOfTheGame(@TempDir Path resources, @TempDir Path playerA,
                                                                     @TempDir Path playerB, @TempDir Path folder) {
        System.setProperty(ProblemFile.PROPERTY, folder.resolve("problems.jsonl").toString());
        System.setProperty(EngineConfig.SOUND_PROPERTY, "silent");
        Logger.AddListener(listener);
        start(new EngineConfig(), resources, playerA, false);
        // The game asks for the problems only: the information that it has no problem file is dropped
        start(new EngineConfig().setLogLevel(ELogLevel.WARNING), resources, playerB, false);
        assertTrue(informations("The problem file").isEmpty());
    }
}
