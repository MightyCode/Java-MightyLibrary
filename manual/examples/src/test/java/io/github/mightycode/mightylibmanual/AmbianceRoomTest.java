package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.BloomEffect2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffects2D;
import io.github.mightycode.mightylib.main.EScaleMode;
import io.github.mightycode.mightylib.main.ESurfaceResolution;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.test.CapturedImage;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import org.joml.Vector2i;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

// The example of the full screen effects runs with its shader and its table (assets/ambiance of its jar): the world
// changes with the ambiance, the interface never does; the kit fails the test on an ERROR or a leak
@MightySceneTest(config = AmbianceRoomTest.Config.class)
class AmbianceRoomTest {
    // Pixels of the window per virtual pixel, for the fine surface
    private static final int SCALE = 2;

    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return AmbianceRoom.config().setResourcesFolder(Paths.get("target", "no-game-folder").toString());
        }
    }

    private static int red(int rgb) {
        return (rgb >> 16) & 0xFF;
    }

    private static int blue(int rgb) {
        return rgb & 0xFF;
    }

    @Test
    void theAmbianceChangesTheWorldAndNotTheInterface(SceneRunner runner) {
        runner.start(AmbianceRoom::new).untilLoaded().frames(3);
        AmbianceRoom scene = (AmbianceRoom) runner.scene();
        ScreenEffects2D effects = scene.screenEffects2D();
        CapturedImage calm = runner.capture();

        scene.setDanger(true);
        assertTrue(effects.isTransitioning());
        effects.transitionTo(effects.preset(), 0);
        assertFalse(effects.isTransitioning());
        runner.frames(2);
        assertTrue(effects.lastPasses() >= 3, "the haze, the grading and the vignette: " + effects.lastPasses());
        CapturedImage danger = runner.capture();
        int x = danger.width() / 2;
        int y = danger.height() / 2;
        assertTrue(red(danger.rgb(x, y)) - blue(danger.rgb(x, y)) > red(calm.rgb(x, y)) - blue(calm.rgb(x, y)) + 20,
                "redder: " + Integer.toHexString(calm.rgb(x, y)) + " to " + Integer.toHexString(danger.rgb(x, y)));

        int barX = danger.width() * 40 / 320;
        int barY = danger.height() * 12 / 180;
        assertEquals(calm.rgb(barX, barY), danger.rgb(barX, barY), "the life bar");
        scene.lightning();
        runner.frames(1);
        assertEquals(calm.rgb(barX, barY), runner.capture().rgb(barX, barY), "the life bar under the lightning");
    }

    // At a point of the world, with an effect and without it
    private static int[] withAndWithout(SceneRunner runner, String effect, int x, int y) {
        ScreenEffects2D effects = runner.scene().screenEffects2D();
        int[] colors = new int[2];
        for (int i = 0; i < 2; ++i) {
            effects.effect(effect).setEnabled(i == 0);
            runner.frames(2);
            CapturedImage image = runner.capture();
            colors[i] = image.rgb(image.width() * x / 320, image.height() * y / 180);
        }
        effects.effect(effect).setEnabled(true);
        return colors;
    }

    @Test
    void theLampGlowsAndTheEdgesSoftenInDanger(SceneRunner runner) {
        runner.start(AmbianceRoom::new).untilLoaded().frames(3);
        AmbianceRoom scene = (AmbianceRoom) runner.scene();
        ScreenEffects2D effects = scene.screenEffects2D();
        assertEquals(2, effects.lastPasses(), "calm: the grading and the vignette, the others have nothing to do");

        scene.setDanger(true);
        effects.transitionTo(effects.preset(), 0);
        runner.frames(2);
        // 6 pixels right of the lamp, over the wall
        int[] glow = withAndWithout(runner, BloomEffect2D.NAME, 196, 65);
        assertTrue(red(glow[0]) > red(glow[1]), Integer.toHexString(glow[1]) + " to " + Integer.toHexString(glow[0]));
        // The background 5 pixels under the wall takes some of its light, from the surfaces of the effect
        int[] soft = withAndWithout(runner, AmbianceRoom.Dream.NAME, 120, 145);
        assertTrue(red(soft[0]) > red(soft[1]), Integer.toHexString(soft[1]) + " to " + Integer.toHexString(soft[0]));
    }

    // The mean of a component over the pixels of the window that show this virtual pixel
    private static double mean(CapturedImage image, int x, int y, int shift) {
        double sum = 0;
        for (int i = 0; i < SCALE * SCALE; ++i)
            sum += (image.rgb(x * SCALE + i % SCALE, y * SCALE + i / SCALE) >> shift) & 0xFF;
        return sum / (SCALE * SCALE);
    }

    // Its effects count in virtual pixels, without a line for it: as fine as the window, the same image
    @Test
    void theAmbianceIsTheSameOnASurfaceAsFineAsTheWindow(SceneRunner runner) {
        runner.start(AmbianceRoom::new).untilLoaded().frames(3);
        AmbianceRoom scene = (AmbianceRoom) runner.scene();
        WindowContext window = scene.context();
        EScaleMode mode = window.getWindow().getInfo().getScaleMode();
        Vector2i size = window.getWindow().getInfo().getSizeCopy();
        scene.setDanger(true);
        scene.screenEffects2D().transitionTo(scene.screenEffects2D().preset(), 0);
        runner.frames(2);
        // The waves and the beat of the vignette stand still
        runner.engine().run(() -> runner.engine().engine().time().game().pause());
        try {
            window.setScaleMode(EScaleMode.INTEGER);
            runner.engine().run(() -> window.getWindow().setSize(320 * SCALE, 180 * SCALE));
            runner.frames(2);
            CapturedImage virtual = runner.capture();
            int passes = scene.screenEffects2D().lastPasses();
            window.setSurfaceResolution(ESurfaceResolution.WINDOW);
            runner.frames(2);
            CapturedImage fine = runner.capture();
            assertEquals(SCALE, window.getWindow().getInfo().getSurfaceScale());
            assertEquals(passes + 2, scene.screenEffects2D().lastPasses(),
                    "the bloom cuts the fine image, the dream reads it reduced");
            for (int y = 0; y < 180; ++y) {
                for (int x = 0; x < 320; ++x) {
                    for (int shift = 0; shift <= 16; shift += 8)
                        assertEquals(mean(virtual, x, y, shift), mean(fine, x, y, shift), 3, "pixel " + x + "," + y);
                }
            }
        } finally {
            window.setSurfaceResolution(ESurfaceResolution.VIRTUAL);
            window.setScaleMode(mode);
            runner.engine().run(() -> {
                window.getWindow().setSize(size.x, size.y);
                runner.engine().engine().time().game().resume();
            });
            runner.frames(2);
        }
    }
}
