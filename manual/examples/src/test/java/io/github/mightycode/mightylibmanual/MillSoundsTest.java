package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.SoundComponent;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.sounds.ESoundState;
import io.github.mightycode.mightylib.sounds.ISound;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The example of the sounds of the entities, without window nor sound card: no batch, the sounds are loaded with the
// map and with its scripts; the waterfall has the extent of its object, the sluice switches the mill, the miller hears
class MillSoundsTest {
    private static boolean isTurning(EntityWorld world) {
        return world.find("mill").component(SoundComponent.class).isPlaying();
    }

    @Test
    void theRoomIsHeardFromTheMiller() {
        try (TestEngine engine = MightyTest.headless(MillSounds.config()
                .setResourcesFolder(Paths.get("target", "no-game-folder").toString())).start()) {
            engine.run(() -> engine.resources().preload(TileMap.class, "mill", "test"));
            engine.loadUntilDone();
            TileMap map = engine.supply(() -> engine.resources().getResource(TileMap.class, "mill"));
            assertNotNull(map);
            EntityWorld world = engine.supply(() -> MillSounds.enter(map));
            engine.step(2);

            engine.run(() -> {
                ISound waterfall = world.find("waterfall").component(SoundComponent.class).sound();
                assertEquals(4, waterfall.width());
                assertEquals(10, waterfall.height());
                assertEquals(ESoundState.PLAYING, waterfall.state());
                assertFalse(isTurning(world));

                Entity miller = world.find("miller");
                Vector2f heard = engine.engine().sound().getListener().position(new Vector2f());
                assertEquals(miller.centerX(), heard.x, 1e-3f);
                assertEquals(miller.centerY(), heard.y, 1e-3f);

                MillSounds.useSluice(world);
                world.update(0.1f);
                assertTrue(isTurning(world));
                MillSounds.useSluice(world);
                world.update(0.1f);
                assertFalse(isTurning(world), "it fades out");
                world.clear();
            });
            assertTrue(engine.problems().isEmpty(), engine.problems().toString());
        }
    }
}
