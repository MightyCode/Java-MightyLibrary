package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.renderer._2D.light.PointLight2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.InvertEffect2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffects2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.main.WindowConfig;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.main.WindowView;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/*
 * The GPU time of the frame in the statistics, measured around the light image and the screen effects, which have their
 * own measure at the same time; each window has its queries, freed with it.
 */
@MightySceneTest(config = SceneRunnerTest.Config.class)
class FrameGpuTimeGLTest {
    public static final class LitScene extends Scene {
        private RectangleRenderer shape;
        private ScreenEffects2D effects;

        @Override
        public void launch(String[] args) {
            shape = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
            shape.setColorMode(new Color4f(0.8f, 0.6f, 0.4f, 1f));
            shape.setSizePix(200, 120);
            enableLighting2D().setAmbient(new Color4f(0.3f, 0.3f, 0.3f, 1f))
                    .add(new PointLight2D(100f, 100f).setPosition(50f, 50f));
            effects = enableScreenEffects2D();
            effects.add(new InvertEffect2D());
        }

        @Override
        public void display() {
            setVirtualScene();
            clear();
            shape.display();
            effects.apply();
            setAndDisplayRealScene();
        }

        @Override
        public void unload() {
            super.unload();
            shape.unload();
        }
    }

    // The statistics of one more frame, once the GPU gave the three times: they come a few frames late
    private static JSONObject measured(SceneRunner runner) {
        JSONObject stats = null;
        for (int frame = 0; frame < 200; ++frame) {
            stats = runner.countersOf(() -> runner.frames(1));
            if (stats.getDouble("frameGpuMs") >= 0 && stats.getJSONObject("lights2D").getDouble("imageGpuMs") >= 0
                    && stats.getJSONObject("screenEffects2D").getDouble("gpuMs") >= 0)
                return stats;
        }
        return fail("A GPU time is missing: " + stats);
    }

    private static int queries(SceneRunner runner) {
        return runner.leakSnapshot().get("gl.QueryObject");
    }

    @Test
    void theFrameIsMeasuredAroundTheLightAndTheEffects(SceneRunner runner) {
        runner.start(LitScene::new).untilLoaded();
        runner.frames(3);
        JSONObject stats = measured(runner);
        // An ERROR of the log (a measure inside another one) fails the test by the kit
        assertEquals(runner.engine().engine().stats().getFrameGpuMs(), stats.getDouble("frameGpuMs"), 0.001);
        runner.toEmptyScene();
    }

    @Test
    void aSecondWindowHasItsQueriesFreedWithIt(SceneRunner runner) {
        runner.start(LitScene::new).untilLoaded();
        runner.frames(3);
        Map<String, Integer> before = runner.leakSnapshot();
        WindowContext tool = runner.scene().context().getContext()
                .openWindow(new WindowConfig("Tool").setSize(64, 64), new WindowView() {});
        runner.frames(3);
        assertEquals(before.get("gl.QueryObject") + 8, queries(runner), "two stamps by frame, four frames");
        measured(runner);

        tool.getContext().closeWindow(tool);
        runner.frames(2);
        runner.assertNoLeak(before);
        measured(runner);
        runner.toEmptyScene();
    }
}
