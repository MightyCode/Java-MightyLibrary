package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.renderer._2D.batch.EBatch2DMode;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.scenes.transition.ScreenFade2D;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static io.github.mightycode.mightylib.test.BatchPictures.inScene;
import static org.junit.jupiter.api.Assertions.*;

/** A ScreenFade2D drawn over the whole screen at its opacity, batched or alone; nothing once idle. */
@MightySceneTest(config = SceneRunnerTest.Config.class)
class ScreenFade2DGLTest {
    @ParameterizedTest
    @EnumSource(value = EBatch2DMode.class, names = {"OFF", "ORPHAN"})
    void theColorCoversTheScreenAtItsOpacity(EBatch2DMode mode, SceneRunner runner) {
        inScene(runner, scene -> {
            ScreenFade2D fade = new ScreenFade2D().setColor(1f, 0f, 0f).play(1f, 1f, null);
            try (Views.Scope ignored = Views.enter(scene)) {
                Views.engine().setBatch2DMode(mode);
                try {
                    fade.update(0.5f);
                    CapturedDrawing half = runner.captureDrawing(0x000000, fade::draw);
                    int red = (half.image().rgb(10, 10) >> 16) & 0xFF;
                    assertTrue(red > 100 && red < 155, "half covered: " + Integer.toHexString(red));
                    int corner = half.image().rgb(half.width() - 1, half.height() - 1) & 0xFFFFFF;
                    assertEquals(half.image().rgb(10, 10) & 0xFFFFFF, corner, "the whole screen");

                    fade.update(0.5f);
                    assertEquals(ScreenFade2D.EState.COVERED, fade.state());
                    CapturedDrawing covered = runner.captureDrawing(0x000000, fade::draw);
                    assertEquals(0xFF0000, covered.image().rgb(10, 10) & 0xFFFFFF, "covered");

                    fade.cancel();
                    CapturedDrawing idle = runner.captureDrawing(0x000000, fade::draw);
                    assertEquals(0, idle.drawnPixels(), "idle");
                } finally {
                    fade.release();
                }
            }
        });
    }
}
