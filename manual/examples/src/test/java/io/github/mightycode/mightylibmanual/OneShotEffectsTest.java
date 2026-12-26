package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.graphics.particles.ParticleFrame2D;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.animation.AnimationClip;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The effects of the page about animations, without window: placed, moved, carried, then gone at the end of their clip
class OneShotEffectsTest {
    @Test
    void theEffectsPlayOnceThenLeave() {
        try (TestEngine engine = MightyTest.headless(KnightAnimations.config()
                .setResourcesFolder(Paths.get("target", "no-game-folder").toString())).start()) {
            AnimationSetData effects = new AnimationSetData("shellEffects", null)
                    .setContent(EngineResources.WHITE_TEXTURE, List.of(
                            AnimationClip.builder("burst").repeat(1).frame(0, 0, 4, 4, 0.5f).build(),
                            AnimationClip.builder("puff").repeat(1).frame(0, 0, 4, 4, 0.5f).build()));
            effects.setPreloaded();
            engine.run(() -> engine.resources().addPreLoadedResource(effects));
            engine.loadUntilDone();
            engine.run(() -> {
                EntityWorld world = new EntityWorld();
                Entity tank = new Entity("tank").setBox(10, 10, 2, 2);
                world.add(tank);

                ParticleFrame2D ground = new ParticleFrame2D();
                OneShotEffects.shellLands(world, effects, tank, ground, 11, 10);
                assertEquals(6, world.size());
                assertEquals(3, world.entities().get(2).layer());
                Entity rising = world.entities().get(3);
                Entity following = world.entities().get(4);
                Entity onGround = world.entities().get(5);
                tank.setPosition(20, 10);
                ground.setPosition(0, 3);
                world.update(0.25f);
                assertEquals(9.5f, rising.y(), 1e-4f);
                assertEquals(21, following.x(), 1e-4f);
                assertEquals(13, onGround.y(), 1e-4f);

                world.update(0.3f);
                assertEquals(1, world.size(), "only the tank is left");
                world.clear();
            });
        }
    }
}
