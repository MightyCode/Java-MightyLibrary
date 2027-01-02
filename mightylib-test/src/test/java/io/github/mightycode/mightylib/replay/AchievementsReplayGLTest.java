package io.github.mightycode.mightylib.replay;

import io.github.mightycode.mightylib.achievements.Achievement;
import io.github.mightycode.mightylib.achievements.EngineAchievements;
import io.github.mightycode.mightylib.achievements.PlayerCounter;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import io.github.mightycode.mightylib.test.TestEngine;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

// A replay starts from the achievements of its recording, and unlocks nothing for real
@MightySceneTest(config = AchievementsReplayGLTest.Config.class)
class AchievementsReplayGLTest {
    private static final PlayerCounter TICKS = PlayerCounter.of("test_prizes:ticks");
    private static final Achievement EIGHT = Achievement.counted("test_prizes:eight", TICKS, 8);
    private static final Achievement FIRST = Achievement.of("test_prizes:first");

    private static final String FILE = "achievements/test_prizes.json";

    private static final List<Achievement> TOLD = new ArrayList<>();

    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return new EngineConfig().setResourcesFolder(Paths.get("target", "no-game-folder").toString())
                    .addPlugin(new IPlugin() {
                        @Override
                        public String namespace() { return "test_prizes"; }

                        @Override
                        public void register(EngineRegistry registry) {
                            registry.achievements().register(EIGHT, FIRST).onUnlocked(TOLD::add);
                        }
                    });
        }
    }

    // Counts its ticks, and behaves by what the player has
    static final class CountingScene extends Scene {
        final List<String> seen = new ArrayList<>();

        @Override
        public void update() {
            super.update();
            EngineAchievements achievements = engine().achievements();
            achievements.unlock(FIRST);
            achievements.add(TICKS, 1);
            seen.add(achievements.value(TICKS) + " " + achievements.isUnlocked(EIGHT));
        }

        @Override
        public void unload() {
            super.unload();
            engine().achievements().add(TICKS, 100);
        }
    }

    private SceneRunner runner;

    @BeforeEach
    void setUp(SceneRunner runner) {
        this.runner = runner;
        runner.toEmptyScene();
        command("achievement suspend off");
        command("achievement reset --all");
        TOLD.clear();
        runner.record();
    }

    @AfterEach
    void tearDown() {
        runner.engine().engine().replays().setRecording(false);
        runner.toEmptyScene();
    }

    private EngineAchievements achievements() { return runner.engine().engine().achievements(); }

    private void command(String line) {
        assertTrue(runner.engine().engine().commands().execute(line).isSuccess(), line);
    }

    private List<String> seen() { return List.copyOf(((CountingScene) runner.scene()).seen); }

    @Test
    void theReplayStartsFromTheRecordedStateAndLeavesTheRealOne() {
        achievements().add(TICKS, 5);
        runner.start(CountingScene::new).untilLoaded().ticks(4);
        Replay replay = runner.engine().engine().replays().take();
        List<String> recorded = seen();
        assertEquals(List.of(FIRST, EIGHT), TOLD);

        // The player went on since
        runner.toEmptyScene();
        command("achievement reset --all");
        achievements().add(TICKS, 2);
        achievements().setSuspended(true);
        TOLD.clear();

        ReplayReport report = runner.replay(replay, CountingScene::new);
        assertEquals(List.of(), report.warnings());
        assertEquals(recorded, seen());
        assertTrue(achievements().isUnlocked(EIGHT));
        assertFalse(achievements().isSuspended());

        runner.toEmptyScene();
        assertEquals(List.of(), TOLD);
        assertEquals(2, achievements().value(TICKS));
        assertFalse(achievements().isUnlocked(FIRST));
        assertTrue(achievements().isSuspended());
    }

    @Test
    void anEngineStoppedInAReplayKeepsTheRealOnes(@TempDir Path player) throws IOException {
        try (TestEngine engine = MightyTest.withWindow(new Config().get().setPlayerDataFolder(player.toString()))
                .start()) {
            SceneRunner scenes = engine.scenes().record();
            scenes.start(CountingScene::new).untilLoaded().ticks(4);
            Replay replay = engine.engine().replays().take();
            scenes.toEmptyScene();
            assertTrue(engine.execute("achievement reset --all").isSuccess());
            engine.run(() -> engine.engine().achievements().add(TICKS, 2));
            scenes.replay(replay, CountingScene::new);
        }
        JSONObject kept = new JSONObject(Files.readString(player.resolve(FILE)));
        assertEquals(2, kept.getJSONObject("counters").getInt("ticks"), kept.toString());
        assertEquals(0, kept.getJSONObject("unlocked").length(), kept.toString());
    }

    @Test
    void theEndOfASceneWritesWhatItCounted() throws IOException {
        runner.start(CountingScene::new).untilLoaded().ticks(1);
        achievements().add(TICKS, 50);
        long counted = achievements().value(TICKS);
        runner.toEmptyScene();
        String written = runner.engine().engine().playerData().readString(FILE).orElseThrow();
        assertEquals(counted + 100, new JSONObject(written).getJSONObject("counters").getLong("ticks"));
    }

    @Test
    void aReplayMadeBeforeTheAchievementsIsReadWithoutAny() {
        runner.start(CountingScene::new).untilLoaded().ticks(3);
        Replay replay = runner.engine().engine().replays().take();
        JSONObject header = replay.header.toJson();
        header.remove("achievements");
        Replay old = new Replay(ReplayHeader.FromJson(header), replay.start, replay.tape);
        ReplayReport report = runner.replay(old, CountingScene::new);
        assertEquals(1, report.warnings().size());
        assertTrue(report.warnings().get(0).contains("achievements"), report.warnings().toString());
        assertEquals("1 false", seen().get(0));
    }
}
