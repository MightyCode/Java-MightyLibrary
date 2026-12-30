package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.test.CapturedImage;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import org.junit.jupiter.api.Test;

import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The acceptance test of the zones of ambient light, in a game seen from above: several zones at once, one over
// another, the fade from a room to the next, a light in them. Read on a white ground: a pixel is its light, in sRGB
@MightySceneTest(config = DarkCellarTest.Config.class)
class DarkCellarTest {
    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return new ManualTestConfig().get().setWindowSize(320, 180).setVirtualSize(320, 180);
        }
    }

    private static int red(CapturedImage image, int x, int y) {
        return (image.rgb(x, y) >> 16) & 0xFF;
    }

    private static void assertLight(CapturedImage image, int x, int y, double level, String where) {
        assertEquals(level * 255, red(image, x, y), 2, where);
    }

    @Test
    void eachRoomHasItsAmbientLight(SceneRunner runner) {
        runner.start(DarkCellar::new).untilLoaded().frames(2);
        CapturedImage house = runner.capture();
        assertLight(house, 10, 90, 0.7, "the garden");
        assertLight(house, 30, 40, 0.6, "the kitchen, out of the light of the lantern");
        assertLight(house, 190, 90, 0.1, "the far side of the corridor");
        assertLight(house, 280, 130, 0, "the cellar");
        assertLight(house, 240, 65, 0.5, "under the well");
        assertLight(house, 19, 40, 0.7, "sharp on the garden");
        assertLight(house, 199, 90, 0.1, "sharp on the door of the cellar");
        assertLight(house, 200, 90, 0, "sharp on the door of the cellar");
    }

    @Test
    void theCorridorFadesFromTheKitchen(SceneRunner runner) {
        runner.start(DarkCellar::new).untilLoaded().frames(2);
        CapturedImage house = runner.capture();
        assertLight(house, 120, 40, 0.6, "at the door, the light of the kitchen, not the one of the garden");
        int before = red(house, 120, 40);
        for (int x = 121; x < 172; ++x) {
            int here = red(house, x, 40);
            assertTrue(here <= before, "darker and darker, " + x);
            assertTrue(before - here < 12, "without a step, " + x + ": " + before + " to " + here);
            before = here;
        }
        assertLight(house, 171, 40, 0.1, "at the end of the fade");
    }

    @Test
    void theLanternLightsTheRoomItIsIn(SceneRunner runner) {
        runner.start(DarkCellar::new).untilLoaded().frames(2);
        ((DarkCellar) runner.scene()).movePlayer(260, 115);
        runner.frames(2);
        CapturedImage house = runner.capture();
        assertTrue(red(house, 280, 119) > 80, "the cellar around the lantern: " + red(house, 280, 119));
        assertLight(house, 215, 40, 0, "black out of its reach");
        assertLight(house, 90, 90, 0.6, "the kitchen it left");
    }
}
