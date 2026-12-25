package io.github.mightycode.mightylib.graphics.particles;

import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.animation.AnimationClip;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.particles.ParticleEffectData;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The clip chosen by the options of an effect, in a whole engine without window: one effect for many images, its
// frames and its size, kept by the follow-up that draws the same image; an unknown clip refused
class ParticleClipsTest {
    // "small": 2 frames of 4 x 4, a turn of half a second; "wide" and "tall": one frame each
    private static AnimationSetData set() {
        AnimationSetData data = new AnimationSetData("scraps", null).setContent(EngineResources.WHITE_TEXTURE, List.of(
                AnimationClip.builder("small").frame(0, 0, 4, 4, 0.25f).frame(4, 0, 4, 4, 0.25f).build(),
                AnimationClip.builder("wide").frame(0, 4, 8, 2, 1f).build(),
                AnimationClip.builder("tall").frame(0, 6, 2, 6, 0.25f).frame(2, 6, 2, 6, 0.25f).build()));
        data.setPreloaded();
        return data;
    }

    private static ParticleBuffer buffer(Particles2D particles, String emitter) {
        List<ParticlePool> pools = particles.pools();
        for (ParticlePool pool : pools) {
            if (pool.state.name.equals(emitter))
                return pool.buffer;
        }
        throw new AssertionError("no particles of " + emitter);
    }

    private static int[] images(ParticleBuffer buffer) {
        int[] images = new int[buffer.count()];
        for (int i = 0; i < images.length; ++i)
            images[i] = buffer.meta[(buffer.first + i) * ParticleBuffer.INTS + ParticleBuffer.IMAGE];
        return images;
    }

    @Test
    void theClipOfTheOptionsIsPlayedInsteadOfTheOneOfTheEmitter() {
        EngineConfig config = new EngineConfig().setResourcesFolder(Paths.get("target", "no-game-folder").toString());
        try (TestEngine engine = MightyTest.headless(config).start()) {
            ParticleEffectData debris = new ParticleEffectData("debris", ParticleEffect.builder()
                    .emitter("piece", ParticleEmitter.builder().burst(1).lifetime(0.6f).animation("scraps", "small")
                            .then("mark"))
                    .emitter("mark", ParticleEmitter.builder().burst(1).lifetime(100))
                    .build());
            engine.run(() -> {
                engine.resources().addPreLoadedResource(set());
                engine.resources().addResourceAndSetUp(ParticleEffectData.class, debris);
            });
            engine.loadUntilDone();
            engine.run(() -> {
                Particles2D particles = new Particles2D().setRandom(new Random(3));
                try {
                    particles.burst(debris, 0, 0);
                    particles.burst(debris, 0, 0, new ParticleOptions().clip("wide"));
                    particles.burst(debris, 0, 0, new ParticleOptions().clip("tall"));
                    particles.burst(debris, 0, 0, new ParticleOptions().clip("small"));
                    ParticleBuffer pieces = buffer(particles, "piece");
                    assertEquals(4, pieces.count(), "one group: one draw for the mix");
                    // The frames of the clips one after the other: small 0 and 1, wide 2, tall 3 and 4
                    assertArrayEquals(new int[]{0, 2, 3, 0}, images(pieces));
                    assertEquals(4, pieces.width(0));
                    assertEquals(8, pieces.width(1));
                    assertEquals(2, pieces.height(1));
                    assertEquals(6, pieces.height(2));

                    particles.update(0.3f);
                    assertArrayEquals(new int[]{1, 2, 4, 1}, images(pieces), "each its clip");

                    // The follow-up without image starts the clip of the particle it follows
                    particles.update(0.3f);
                    ParticleBuffer marks = buffer(particles, "mark");
                    assertEquals(4, marks.count());
                    int[] started = images(marks);
                    assertEquals(4, Arrays.stream(started).distinct().count() + 1, "small twice");
                    for (int i = 0; i < 4; ++i)
                        assertEquals(new float[]{4, 8, 2, 4}[i], marks.width(i));

                    IllegalArgumentException unknown = assertThrows(IllegalArgumentException.class,
                            () -> particles.burst(debris, 0, 0, new ParticleOptions().clip("nope")));
                    assertTrue(unknown.getMessage().contains("'nope'"), unknown.getMessage());
                    assertThrows(IllegalArgumentException.class,
                            () -> particles.burst(debris, 0, 0, new ParticleOptions().region(0)), "no region");
                    assertEquals(4, particles.aliveCount(), "nothing born");
                } finally {
                    particles.unload();
                }
            });
        }
    }
}
