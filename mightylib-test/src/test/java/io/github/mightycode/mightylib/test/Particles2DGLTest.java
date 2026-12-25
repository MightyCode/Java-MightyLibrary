package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.particles.ParticleEffect;
import io.github.mightycode.mightylib.graphics.particles.ParticleEmitter;
import io.github.mightycode.mightylib.graphics.particles.ParticleOptions;
import io.github.mightycode.mightylib.graphics.particles.Particles2D;
import io.github.mightycode.mightylib.graphics.renderer.EBlendMode;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.EBatch2DMode;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.resources.particles.ParticleEffectData;
import io.github.mightycode.mightylib.test.BatchPictures.Capture;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import static io.github.mightycode.mightylib.test.BatchPictures.inScene;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The particles of a scene, in its 2D batch: the pixels of an opaque one, of a transparent one, of an additive one
// and of a turned one, in every batched mode; one draw per group; culled out of the view; nothing kept after unload
// (the leak check of the kit)
@MightySceneTest(config = SceneRunnerTest.Config.class)
class Particles2DGLTest {
    private static final int SIZE = 40;

    private static ParticleEffectData square(Vector4f color, EBlendMode blend) {
        return new ParticleEffectData("square", ParticleEffect.of(ParticleEmitter.builder().burst(1).lifetime(1000)
                .size(SIZE).color(color).blend(blend).build()));
    }

    private static int red(int rgb) {
        return rgb >> 16 & 0xFF;
    }

    private static int green(int rgb) {
        return rgb >> 8 & 0xFF;
    }

    private static int blue(int rgb) {
        return rgb & 0xFF;
    }

    @Test
    void theParticlesAreDrawnWithTheirColorTheirBlendAndTheirTurn(SceneRunner runner) {
        inScene(runner, scene -> {
            Particles2D particles;
            try (Views.Scope ignored = Views.enter(scene)) {
                particles = new Particles2D();
                particles.burst(square(new Vector4f(1, 0, 0, 1), EBlendMode.ALPHA), 100, 100);
                particles.burst(square(new Vector4f(0, 1, 0, 0.5f), EBlendMode.ALPHA), 200, 100);
                particles.burst(square(new Vector4f(0.2f, 0.2f, 0.2f, 1), EBlendMode.ADDITIVE), 300, 100);
                particles.burst(square(new Vector4f(1, 1, 1, 1), EBlendMode.ALPHA), 400, 100,
                        new ParticleOptions().rotation((float) (Math.PI / 4)));
                // Far out of the view
                particles.burst(square(new Vector4f(1, 1, 1, 1), EBlendMode.ALPHA), -5000, -5000);
            }
            // The material of each emitter is made at its first draw, its program sent with the time of the frames
            runner.frames(2);
            try (Views.Scope ignored = Views.enter(scene)) {
                new Capture(runner).draw(particles::display);
            }
            runner.frames(8);
            try (Views.Scope ignored = Views.enter(scene)) {
                Capture capture = new Capture(runner);
                for (EBatch2DMode mode : EBatch2DMode.values()) {
                    if (!mode.isBatched())
                        continue;
                    Views.engine().setBatch2DMode(mode);
                    CapturedDrawing drawing = capture.draw(particles::display);
                    CapturedImage image = drawing.image();
                    int background = drawing.background();
                    String where = mode + ": ";

                    assertEquals(0xFF0000, image.rgb(100, 100), where + "the opaque one");
                    assertEquals(0xFF0000, image.rgb(100 - SIZE / 2 + 2, 100 + SIZE / 2 - 2), where + "its corner");
                    assertEquals(background, image.rgb(100 - SIZE / 2 - 2, 100), where + "out of it");

                    int half = image.rgb(200, 100);
                    assertTrue(red(half) < red(background) && green(half) > green(background)
                                    && green(half) < 255 && blue(half) < blue(background),
                            where + "half green over the background: " + Integer.toHexString(half));

                    int added = image.rgb(300, 100);
                    assertTrue(red(added) > red(background) && green(added) > green(background)
                                    && blue(added) > blue(background),
                            where + "light added to the background: " + Integer.toHexString(added));

                    // Turned by an eighth of a turn: a diamond, wider than the square on its axes, cut at its corners
                    assertEquals(0xFFFFFF, image.rgb(400, 100), where + "the turned one");
                    assertEquals(0xFFFFFF, image.rgb(400 + SIZE * 6 / 10, 100), where + "the point of the diamond");
                    assertEquals(0xFFFFFF, image.rgb(400, 100 + SIZE * 6 / 10), where + "the point of the diamond");
                    assertEquals(background, image.rgb(400 + SIZE * 45 / 100, 100 + SIZE * 45 / 100),
                            where + "the corner of the square it was");

                    // One draw per group seen; the one out of the view writes nothing
                    assertEquals(4, scene.batch2D().lastFrameDraws(), where + "draws");
                    assertEquals(4, particles.drawnCount(), where + "particles written");
                    assertEquals(5, particles.aliveCount());
                }
                Views.engine().setBatch2DMode(EBatch2DMode.ORPHAN);
                particles.unload();
                assertEquals(0, capture.draw(particles::display).drawnPixels(), "nothing left to draw");
            }
        });
    }
}
