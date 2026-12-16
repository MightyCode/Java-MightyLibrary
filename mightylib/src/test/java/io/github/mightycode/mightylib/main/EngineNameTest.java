package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The name of an engine: the one of its configuration, unique among the running engines (suffix #2, #3...), freed at
// its shutdown; the array of the running engines follows the starts and stops
class EngineNameTest {
    private final List<Engine> started = new ArrayList<>();

    @TempDir
    Path resources;

    @AfterEach
    void stop() {
        for (Engine engine : started)
            stop(engine);
    }

    private static void stop(Engine engine) {
        if (!"stopping".equals(engine.describe().getString("state")))
            engine.shutdown(ListError.NO_ERROR);
    }

    private Engine start(EngineConfig config, Path player) {
        Engine engine = new Engine(config.setResourcesFolder(resources.toString())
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
    void theNameIsTheProjectNameByDefault() {
        EngineConfig config = new EngineConfig().setProjectName("game");
        assertEquals("game", config.getName());
        assertEquals("game", new Engine(config).name());
    }

    @Test
    void theNameOfTheConfigurationIsUsed(@TempDir Path player) {
        Engine engine = start(new EngineConfig().setProjectName("game").setName("server"), player);
        assertEquals("server", engine.name());
        assertEquals("server", engine.describe().getString("name"));
        assertEquals("game", engine.describe().getString("project"));
    }

    @Test
    void aBlankNameIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> new EngineConfig().setName(" "));
    }

    @Test
    void twoEnginesOfTheSameProjectGetTwoNames(@TempDir Path playerA, @TempDir Path playerB,
                                               @TempDir Path playerC) {
        Engine first = start(new EngineConfig().setProjectName("game"), playerA);
        Engine second = start(new EngineConfig().setProjectName("game"), playerB);
        Engine third = start(new EngineConfig().setProjectName("other").setName("game"), playerC);

        assertEquals("game", first.name());
        assertEquals("game#2", second.name());
        assertEquals("game#3", third.name());
    }

    @Test
    void theNameOfAStoppedEngineIsFreedAndKeptByIt(@TempDir Path playerA, @TempDir Path playerB,
                                                    @TempDir Path playerC, @TempDir Path playerD) {
        Engine first = start(new EngineConfig().setProjectName("game"), playerA);
        Engine second = start(new EngineConfig().setProjectName("game"), playerB);
        stop(first);
        // Kept after the shutdown
        assertEquals("game", first.name());

        // The first free one
        Engine third = start(new EngineConfig().setProjectName("game"), playerC);
        assertEquals("game", third.name());
        Engine fourth = start(new EngineConfig().setProjectName("game"), playerD);
        assertEquals("game#3", fourth.name());
        assertEquals("game#2", second.name());
    }

    @Test
    void theArrayOfTheRunningEnginesFollowsTheStartsAndStops(@TempDir Path playerA, @TempDir Path playerB) {
        Engine[] before = EngineProcess.runningEnginesArray();
        Engine first = start(new EngineConfig(), playerA);
        Engine second = start(new EngineConfig(), playerB);

        Engine[] both = EngineProcess.runningEnginesArray();
        assertEquals(Arrays.asList(first, second), Arrays.asList(both).subList(before.length, both.length));

        stop(first);
        Engine[] after = EngineProcess.runningEnginesArray();
        assertFalse(Arrays.asList(after).contains(first));
        assertTrue(Arrays.asList(after).contains(second));
        // A new array: the one read before is unchanged
        assertTrue(Arrays.asList(both).contains(first));
    }
}
