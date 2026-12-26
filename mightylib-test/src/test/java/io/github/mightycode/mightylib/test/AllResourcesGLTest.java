package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.particles.Particles2D;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.particles.ParticleEffectData;
import org.junit.jupiter.api.Test;

import java.util.function.Supplier;

import static io.github.mightycode.mightylib.test.BatchPictures.inScene;
import static org.junit.jupiter.api.Assertions.*;

/** With AllResourcesMethod, what the game draws is on the card before its first scene: nothing appears late. */
@MightySceneTest(config = AllResourcesGLTest.Config.class, sources = "src/test/resources/late-loading")
class AllResourcesGLTest {
    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return new SceneRunnerTest.Config().get()
                    .setResourcesLoadingMethod(new Resources.AllResourcesMethod());
        }
    }

    // Nothing used its texture before: no batch, no renderer
    @Test
    void anEffectBornInAGameIsDrawnAtItsFirstImage(SceneRunner runner) {
        inScene(runner, scene -> {
            Particles2D particles;
            try (Views.Scope ignored = Views.enter(scene)) {
                particles = new Particles2D();
                particles.burst(Views.engine().resources().getResource(ParticleEffectData.class, "lateSpark"), 100, 100);
            }
            assertTrue(runner.captureDrawing(particles::display).drawnPixels() > 0);
            try (Views.Scope ignored = Views.enter(scene)) {
                particles.unload();
            }
        });
    }
}
