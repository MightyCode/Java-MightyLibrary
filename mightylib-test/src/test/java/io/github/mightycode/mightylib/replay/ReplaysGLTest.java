package io.github.mightycode.mightylib.replay;

import io.github.mightycode.mightylib.integrations.links.LinkService;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.saves.GameSaves;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

// A whole small game (RainScene) recorded and played again: the same run, what makes it differ, and what the player
// keeps meanwhile
@MightySceneTest(config = ReplaysGLTest.Config.class)
class ReplaysGLTest {
    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return new EngineConfig().setResourcesFolder(Paths.get("target", "no-game-folder").toString())
                    .addPlugin(new IPlugin() {
                        @Override
                        public String namespace() { return "test_rain"; }

                        @Override
                        public void register(EngineRegistry registry) {
                            registry.options().register(RainScene.DROPS);
                            registry.scenes().register(Identifier.parse("test_rain:rain"), RainScene.class, RainScene::new, "Drops and a cart");
                        }
                    });
        }
    }

    @TempDir
    Path folder;

    private SceneRunner runner;

    @BeforeEach
    void setUp(SceneRunner runner) throws IOException {
        this.runner = runner;
        RainScene.reset();
        runner.record();
        runner.toEmptyScene();
        saves().close();
        saves().delete(RainScene.SLOT).join();
        runner.engine().engine().options().resetAll();
        runner.start("test_rain:rain").untilLoaded();
    }

    @AfterEach
    void tearDown() {
        RainScene.reset();
        replays().setSpeed(1);
        replays().setRecording(false);
        runner.releaseInputs().toEmptyScene();
        saves().close();
    }

    private Replays replays() { return runner.engine().engine().replays(); }

    private GameSaves saves() { return runner.engine().engine().saves(); }

    private RainScene rain() { return (RainScene) runner.scene(); }

    private void play(long seed, int ticks) {
        Random random = new Random(seed);
        for (int tick = 0; tick < ticks; ++tick) {
            if (random.nextInt(10) == 0)
                runner.key(random.nextBoolean() ? GLFW_KEY_LEFT : GLFW_KEY_RIGHT, 1 + random.nextInt(20));
            if (random.nextInt(60) == 0)
                runner.click(GLFW_MOUSE_BUTTON_LEFT, random.nextInt(200), 50);
            // Ticks of any length, as on a real machine
            runner.engine().advance(random.nextInt(8) / 1000f);
            runner.ticks(1);
        }
    }

    // The state of the game at the end, not only what the replay compares
    private String state() {
        return rain().score + " " + rain().dug() + " " + rain().place + " " + rain().ticks + " "
                + runner.engine().engine().time().currentTime() + " "
                + runner.engine().engine().random().game().state() + " " + saves().current() + " "
                + saves().current().summary().playTime();
    }

    @ParameterizedTest
    @ValueSource(longs = { 1, 2, 3 })
    void theSameGameAgain(long seed) {
        play(seed, 600);
        String state = state();
        assertTrue(rain().score > 0, state);
        RainScene played = rain();

        ReplayReport report = runner.assertReplayable(null);
        assertNotSame(played, rain());
        assertEquals(state, state());
        assertEquals(report.replay().ticks(), report.checkedTicks());
        assertEquals(List.of(), report.warnings());
    }

    // From a file, twice: nothing of a replay stays for the next one
    @Test
    void theSameGameFromItsFile() throws IOException {
        play(4, 300);
        String state = state();
        Path file = folder.resolve("deep/run.replay");
        replays().take().write(file);

        for (int i = 0; i < 2; ++i) {
            ReplayReport report = runner.replay(Replay.Read(file));
            assertTrue(report.isIdentical() && report.isComplete(), report::toString);
            assertEquals(state, state());
        }
    }

    @Test
    void aDrawOutsideOfTheEngineIsTold() {
        RainScene.unseeded = true;
        play(1, 200);
        ReplayReport report = runner.replay(replays().take());
        assertFalse(report.isIdentical());
        assertTrue(report.isComplete());
        assertTrue(report.differences().contains("entities"), report::toString);
        // The first drop comes before
        assertTrue(report.firstDifference() > 1 && report.firstDifference() < 100, report::toString);
        // The time and the draws stay the same
        assertFalse(report.differences().contains("clock"), report::toString);
    }

    // Opens a page at its third tick
    static final class LinkScene extends Scene {
        static final List<String> OPENED = new ArrayList<>();
        static final List<Boolean> ANSWERS = new ArrayList<>();

        private int ticks;

        @Override
        public void update() {
            super.update();
            if (++ticks == 3)
                ANSWERS.add(new LinkService(engine(), OPENED::add).open("https://example.org"));
        }
    }

    // The browser of the player isn't started again, the scene gets the same answer
    @Test
    void aLinkIsNotOpenedAgain() {
        LinkScene.OPENED.clear();
        LinkScene.ANSWERS.clear();
        runner.start(LinkScene::new).untilLoaded();
        play(1, 10);
        assertEquals(List.of("https://example.org"), LinkScene.OPENED);

        assertTrue(runner.replay(replays().take(), LinkScene::new).isIdentical());
        assertEquals(List.of(true, true), LinkScene.ANSWERS);
        assertEquals(1, LinkScene.OPENED.size());
    }

    @Test
    void theCheckOfTheSceneCounts() {
        play(2, 100);
        Replay replay = replays().take();
        replays().play(replay);
        runner.untilLoaded();
        while (replays().isPlaying() && replays().report().ticks() < 50)
            runner.ticks(1);
        rain().score += 5;
        runner.ticks(1);
        assertEquals(List.of(RainScene.SCORE.toString()), replays().report().differences());
        assertEquals(51, replays().report().firstDifference());
        replays().stop();
    }

    @Test
    void aTileChangedOutsideOfTheGameIsTold() {
        play(2, 100);
        replays().play(replays().take());
        runner.untilLoaded();
        while (replays().isPlaying() && replays().report().ticks() < 50)
            runner.ticks(1);
        rain().dig(39);
        runner.ticks(1);
        assertEquals(List.of("tiles"), replays().report().differences());
        assertEquals(51, replays().report().firstDifference());
        replays().stop();
    }

    @Test
    void aZoneChangedOutsideOfTheGameIsTold() {
        play(2, 100);
        replays().play(replays().take());
        runner.untilLoaded();
        while (replays().isPlaying() && replays().report().ticks() < 50)
            runner.ticks(1);
        rain().shelter.setEnabled(false);
        runner.ticks(1);
        assertEquals(List.of("zones"), replays().report().differences());
        assertEquals(51, replays().report().firstDifference());
        replays().stop();
    }

    // The save of the start is in the replay: the tiles it had changed come back, not those of the end
    @Test
    void theTilesOfTheSaveComeBack() {
        play(2, 300);
        runner.start("test_rain:rain").untilLoaded();
        int before = rain().dugAtLaunch;
        assertTrue(before > 0);
        play(3, 300);
        assertTrue(rain().dug() > before, rain().dug() + " " + before);
        String state = state();

        runner.assertReplayable(null);
        assertEquals(before, rain().dugAtLaunch);
        assertEquals(state, state());
    }

    // Recorded with a save and an option that are no longer those of the player: they come back with the next scene
    @Test
    void thePlayerKeepsTheirSaveAndTheirOptions() throws IOException {
        runner.engine().engine().options().set(RainScene.DROPS, 5);
        runner.start("test_rain:rain").untilLoaded();
        play(3, 400);
        Replay replay = replays().take();
        String state = state();
        int best = saves().current().section("test_rain").values().getInt("best", 0);
        assertTrue(best > 0);

        runner.toEmptyScene();
        saves().close();
        saves().delete(RainScene.SLOT).join();
        saves().create("mine").section("test_rain").values().setInt("best", 1000);
        // A menu that keeps the save of the player without counting its time
        saves().setPlayTimeCounted(false).current().summary().setPlayTime(3600);
        saves().write().join();
        runner.engine().engine().options().reset(RainScene.DROPS);

        assertTrue(runner.replay(replay).isIdentical());
        assertEquals(state, state());
        assertTrue(saves().isPlayTimeCounted());
        assertTrue(saves().current().summary().playTime() > 0);
        assertEquals(RainScene.SLOT, saves().currentSlot());
        assertEquals(5, runner.engine().engine().options().get(RainScene.DROPS));

        runner.toEmptyScene();
        assertEquals("mine", saves().currentSlot());
        assertEquals(1000, saves().current().section("test_rain").values().getInt("best", 0));
        assertEquals(3600, saves().current().summary().playTime());
        assertFalse(saves().isPlayTimeCounted());
        saves().setPlayTimeCounted(true);
        assertTrue(runner.engine().engine().options().isDefault(RainScene.DROPS));
        assertEquals(List.of("mine"), saves().list());
        saves().close();
        saves().delete("mine").join();
    }

    @Test
    void theControlComesBackAtTheEnd() {
        play(1, 50);
        runner.replay(replays().take());
        float place = rain().place;
        runner.keyHold(GLFW_KEY_RIGHT).ticks(30);
        assertTrue(rain().place > place + 20, place + " " + rain().place);
        // The scene of a replay is not recorded
        assertNull(replays().take());
    }

    @Test
    void untilATickTheGameIsPausedThere() {
        play(1, 100);
        replays().play(replays().take(), 40);
        runner.untilLoaded();
        while (replays().isPlaying())
            runner.ticks(1);
        assertEquals(40, replays().report().ticks());
        assertFalse(replays().report().isComplete());
        assertTrue(runner.engine().engine().time().game().isPaused());
        runner.engine().engine().time().game().resume();
    }

    @Test
    void atTheDoubleSpeedTwoTicksForOne() {
        play(1, 100);
        replays().setSpeed(2);
        replays().play(replays().take());
        runner.untilLoaded();
        int before = replays().report().ticks();
        runner.ticks(10);
        assertEquals(before + 20, replays().report().ticks());
        replays().stop();
    }

    // Its pause, its scale, its options: nothing of the replay in the next scene
    @Test
    void nothingOfTheReplayInTheNextScene() {
        play(1, 100);
        Replay replay = replays().take();
        long seed = runner.engine().engine().random().seed();
        runner.engine().engine().random().setSeed(seed + 1);
        replays().play(replay, 40);
        runner.untilLoaded();
        while (replays().isPlaying())
            runner.ticks(1);
        runner.engine().engine().time().game().setScale(0.25f);
        // As the page of the options of the scene, whose value was the same at the start
        runner.engine().engine().options().set(RainScene.DROPS, 4);

        runner.toEmptyScene();
        assertFalse(runner.engine().engine().time().game().isPaused());
        assertEquals(1, runner.engine().engine().time().game().scale());
        assertEquals(seed + 1, runner.engine().engine().random().seed());
        assertTrue(runner.engine().engine().options().isDefault(RainScene.DROPS));
        runner.engine().resetRandom();
    }

    // The recorded scene left by itself: the replay stays there, with the save it had
    @Test
    void theReplayStaysInItsSceneAtItsEnd() {
        rain().leavesAt = 50;
        play(1, 49);
        RainScene played = rain();
        runner.ticks(1);
        assertSame(played, rain());
        runner.ticks(1);
        assertNotSame(played, runner.scene());
        runner.untilLoaded();
        Replay replay = replays().previousTake();
        assertEquals(50, replay.ticks());

        replays().play(replay);
        runner.untilLoaded();
        rain().leavesAt = 50;
        while (replays().isPlaying())
            runner.ticks(1);
        RainScene replayed = rain();
        runner.ticks(3);
        assertSame(replayed, runner.scene());
        assertTrue(replays().report().isIdentical());
    }

    @Test
    void fasterItIsTheSame() {
        play(5, 300);
        replays().setSpeed(10);
        assertTrue(runner.assertReplayable(null).isIdentical());
        assertTrue(rain().ticks >= 300);
    }

    @Test
    void theCommand() {
        play(1, 60);
        assertTrue(runner.execute("replay").getData().getJSONObject("take").getInt("ticks") >= 60);
        assertTrue(runner.execute("replay save first").isSuccess());
        assertTrue(runner.execute("replay list").getMessage().contains("first"));
        assertEquals("test_rain:rain", runner.execute("replay info first").getData().getString("scene"));
        assertFalse(runner.execute("replay info none").isSuccess());
        assertFalse(runner.execute("replay stop").isSuccess());

        assertTrue(runner.execute("replay play first").isSuccess());
        assertFalse(runner.execute("replay play first").isSuccess());
        runner.untilLoaded();
        assertFalse(runner.execute("replay save second").isSuccess());
        while (replays().isPlaying())
            runner.frames(1);
        assertTrue(runner.execute("replay").getData().getJSONObject("report").getBoolean("identical"));
    }

    @Test
    void aDamagedFileIsRefused() throws IOException {
        play(1, 60);
        Path file = folder.resolve("run.replay");
        replays().take().write(file);
        byte[] bytes = Files.readAllBytes(file);
        Files.write(file, Arrays.copyOf(bytes, bytes.length / 2));
        assertThrows(IOException.class, () -> Replay.Read(file));
        for (int at = 0; at < bytes.length; at += 37) {
            byte[] changed = bytes.clone();
            changed[at] ^= 0x55;
            Files.write(file, changed);
            // The time in the header of GZIP is free
            try {
                Replay.Read(file);
                assertTrue(at >= 8 && at < 18, "byte " + at);
            } catch (IOException e) {
                assertNotNull(e.getMessage());
            }
        }
    }
}
