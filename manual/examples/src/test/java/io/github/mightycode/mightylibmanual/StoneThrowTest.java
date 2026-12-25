package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

// The example of the guide "From the menu to the result": the menu, a throw held, the hint, the same wind again
@MightySceneTest(config = StoneThrowTest.Config.class)
class StoneThrowTest {
    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return StoneThrow.config().setResourcesFolder(Paths.get("target", "no-game-folder").toString());
        }
    }

    private static StoneThrow start(SceneRunner runner) {
        runner.start(StoneThrow::new).untilLoaded().frames(2);
        StoneThrow scene = (StoneThrow) runner.scene();
        assertEquals("Stone throw", scene.shown());
        runner.press(StoneThrow.THROW, 1).frames(3);
        assertEquals(StoneThrow.EPhase.AIM, scene.phase());
        return scene;
    }

    private static void throwIt(SceneRunner runner, StoneThrow scene, int ticks) {
        runner.press(StoneThrow.THROW, ticks).frames(ticks + 3);
        assertEquals(StoneThrow.EPhase.RESULT, scene.phase());
    }

    @Test
    void theSameWindGivesTheSameThrow(SceneRunner runner) {
        StoneThrow scene = start(runner);
        int wind = scene.wind();
        throwIt(runner, scene, 60);
        float distance = scene.distance();
        // 59 ticks held after the press, out of the second and a half of the whole strength
        assertEquals(Math.max(0, 59 / 60f / 1.5f * 60 + wind), distance, 0.1f);
        assertTrue(scene.shown().startsWith("Thrown at "));

        runner.press(StoneThrow.THROW, 1).frames(3);
        assertEquals(wind, scene.wind());
        throwIt(runner, scene, 60);
        assertEquals(distance, scene.distance());

        // The last entry, by the top of the menu
        runner.press(StoneThrow.UP, 1).frames(2).press(StoneThrow.THROW, 1).frames(3);
        assertEquals(StoneThrow.EPhase.TITLE, scene.phase());
    }

    @Test
    void aStrongerThrowGoesFartherUpToAnEnd(SceneRunner runner) {
        StoneThrow scene = start(runner);
        throwIt(runner, scene, 95);
        float full = scene.distance();
        runner.press(StoneThrow.THROW, 1).frames(3);
        throwIt(runner, scene, 200);
        assertEquals(full, scene.distance());
        runner.press(StoneThrow.THROW, 1).frames(3);
        throwIt(runner, scene, 30);
        assertTrue(scene.distance() < full);
    }

    // The key that validated the menu, kept down, throws nothing
    @Test
    void onlyAPressOfTheAimThrows(SceneRunner runner) {
        runner.start(StoneThrow::new).untilLoaded().frames(2);
        StoneThrow scene = (StoneThrow) runner.scene();
        runner.press(StoneThrow.THROW, 30).frames(40);
        assertEquals(StoneThrow.EPhase.AIM, scene.phase());
        assertTrue(scene.shown().endsWith("strength 0"), scene.shown());
    }

    // A charge lost without a release seen (a modal window, the console): the next one starts from nothing
    @Test
    void aNewPressForgetsTheStrengthOfTheLastOne(SceneRunner runner) {
        StoneThrow scene = start(runner);
        runner.press(StoneThrow.THROW, 60).frames(50);
        runner.inputs().setBlocked(true);
        runner.frames(20);
        runner.inputs().setBlocked(false);
        assertEquals(StoneThrow.EPhase.AIM, scene.phase());
        throwIt(runner, scene, 2);
        assertEquals(Math.max(0, 1 / 60f / 1.5f * 60 + scene.wind()), scene.distance(), 0.1f);
    }

    @Test
    void aPlayerWhoDoesNothingIsTold(SceneRunner runner) {
        StoneThrow scene = start(runner);
        runner.frames(280);
        assertTrue(scene.shown().startsWith("Wind"), scene.shown());
        runner.frames(40);
        assertEquals("Hold the key, then let go", scene.shown());
        runner.press(StoneThrow.THROW, 1).frames(2);
        assertNotEquals("Hold the key, then let go", scene.shown());
    }
}
