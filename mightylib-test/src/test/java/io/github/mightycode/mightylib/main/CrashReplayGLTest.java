package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.replay.Replay;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.test.KeptEngineClosed;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.junit.jupiter.api.parallel.Isolated;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The run of a game that fails, by the real loop (MainLoop.run): kept in the folder of the player, then played again in
// another run of the program, up to the same exception
@Tag("gl")
@ExtendWith(KeptEngineClosed.class)
// As SaveOnExitGLTest: its windows on the thread of GLFW, its engine alone
@Isolated
@Execution(ExecutionMode.SAME_THREAD)
class CrashReplayGLTest {
    @TempDir
    Path player;

    private final List<String> failures = new ArrayList<>();
    private EngineFailure failure;

    // Fails on a draw: never at the same tick from one run to the next
    private final class UnluckyScene extends Scene {
        private int tick;

        @Override
        public void update() {
            super.update();
            ++tick;
            int draw = engine().random().game().nextInt(40);
            if (tick > 20 && draw == 0) {
                failures.add(tick + " at " + engine().time().currentTime());
                throw new IllegalStateException("unlucky");
            }
        }
    }

    // Asks for the replay, then leaves the place to it
    private static final class PlayingScene extends Scene {
        private final Replay replay;

        private PlayingScene(Replay replay) { this.replay = replay; }

        @Override
        public void update() {
            super.update();
            engine().replays().play(replay);
        }
    }

    private void run(boolean recording, Replay replay) {
        EngineConfig config = new EngineConfig()
                .setProjectName("crash replay")
                .setResourcesFolder(Paths.get("target", "no-game-folder").toString())
                .setPlayerDataFolder(player.toString())
                .setLogFile(false)
                .setReplayRecording(recording)
                .setDisplay(new DisplaySettings(EWindowMode.WINDOWED).setVsync(false))
                .setFailureHandler(found -> failure = found)
                .setStartScene(() -> replay == null ? new UnluckyScene() : new PlayingScene(replay))
                .addPlugin(new IPlugin() {
                    @Override
                    public String namespace() { return "test"; }

                    @Override
                    public void register(EngineRegistry registry) {
                        registry.scenes().register(registry.id("unlucky"), UnluckyScene.class, UnluckyScene::new,
                                "Fails one day");
                    }
                });
        Engine engine = new Engine(config);
        engine.setUnderTest(false);
        engine.setHiddenWindows(true);
        engine.setRealDevicesIgnored(true);
        // The handler is called in a packaged game only
        System.setProperty(EngineConfig.ERROR_DIALOG_PROPERTY, "true");
        try {
            assertEquals(ListError.UNCAUGHT_EXCEPTION, MainLoop.run(engine));
        } finally {
            System.clearProperty(EngineConfig.ERROR_DIALOG_PROPERTY);
        }
    }

    @Test
    void theRunOfAFailureFailsAgain() throws IOException {
        run(true, null);
        assertNotNull(failure.replay());
        assertEquals(player.resolve("replays"), failure.replay().getParent());
        Replay replay = Replay.Read(failure.replay());
        assertEquals("test:unlucky", replay.scene());
        assertTrue(replay.failure().contains("unlucky"), replay.failure());

        run(true, replay);
        assertEquals(2, failures.size());
        assertEquals(failures.get(0), failures.get(1));
        assertTrue(failures.get(0).startsWith(replay.ticks() + " at "), failures.get(0) + " " + replay);
        // A replay that fails is not one more file
        assertNull(failure.replay());
    }

    @Test
    void nothingIsKeptWithoutRecording() {
        run(false, null);
        assertNull(failure.replay());
    }
}
