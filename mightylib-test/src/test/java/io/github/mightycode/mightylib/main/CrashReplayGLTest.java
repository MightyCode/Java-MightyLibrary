package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.replay.Replay;
import io.github.mightycode.mightylib.saves.GameSave;
import io.github.mightycode.mightylib.saves.SavedValues;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.test.KeptEngineClosed;
import org.json.JSONObject;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.junit.jupiter.api.parallel.Isolated;

import java.io.IOException;
import java.nio.file.Files;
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

    // Plays its own run again, then the player closes the game in the middle of it
    private final class LeftScene extends Scene {
        private int tick;

        @Override
        public void launch(String[] args) {
            engine().saves().setWriteOnExit(true).create("slot1").section("game").values().setInt("x", 1);
        }

        @Override
        public void onSaving(GameSave save) {
            save.section("game").values().setInt("scene", launches);
        }

        @Override
        public void update() {
            super.update();
            ++tick;
            if (tick == 1)
                ++launches;
            if (launches == 1 && tick == 10) {
                engine().replays().play(engine().replays().take());
            } else if (launches == 2 && tick == 5) {
                assertTrue(engine().replays().isPlaying());
                engine().saves().current().section("game").values().setInt("x", 2);
                engine().saves().setWriteOnExit(false);
                sceneManager().exit(0);
            }
        }

        @Override
        public void unload() {
            engine().playerData().write("unloaded.txt", String.valueOf(launches));
            super.unload();
        }
    }

    private int launches;

    @Test
    void theGameClosedDuringAReplayKeepsTheSaveOfThePlayer() throws IOException {
        Engine engine = engine(config(true).setStartScene(LeftScene::new));
        assertEquals(0, MainLoop.run(engine));
        assertEquals(2, launches);
        JSONObject json = new JSONObject(Files.readString(player.resolve("saves/slot1.json")));
        SavedValues values = GameSave.FromJson(json).section("game").values();
        assertEquals(1, values.getInt("x", 0));
        // Neither the values of the scene replayed, nor what it writes when it is unloaded
        assertEquals(0, values.getInt("scene", 0));
        assertEquals("1", Files.readString(player.resolve("unloaded.txt")));
    }

    private EngineConfig config(boolean recording) {
        return new EngineConfig()
                .setProjectName("crash replay")
                .setResourcesFolder(Paths.get("target", "no-game-folder").toString())
                .setPlayerDataFolder(player.toString())
                .setLogFile(false)
                .setReplayRecording(recording)
                .setDisplay(new DisplaySettings(EWindowMode.WINDOWED).setVsync(false));
    }

    private static Engine engine(EngineConfig config) {
        Engine engine = new Engine(config);
        engine.setUnderTest(false);
        engine.setHiddenWindows(true);
        engine.setRealDevicesIgnored(true);
        return engine;
    }

    private void run(boolean recording, Replay replay) {
        EngineConfig config = config(recording)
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
        Engine engine = engine(config);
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
