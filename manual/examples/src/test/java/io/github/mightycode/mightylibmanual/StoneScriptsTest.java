package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.*;

// The example of what a game gives to its scripts, without window: the callback onInteract of the pedestal reads the
// component health of the player and calls its method takeStone
class StoneScriptsTest {
    @Test
    void thePlayerTakesTheStoneOnce() {
        try (TestEngine engine = MightyTest.headless(StoneScripts.config()
                .setResourcesFolder(Paths.get("target", "no-game-folder").toString())).start()) {
            engine.run(() -> engine.resources().loadBatch("stone"));
            engine.loadUntilDone();
            engine.run(() -> {
                EntityWorld world = new EntityWorld("stone-room");
                StoneScripts.Player player = new StoneScripts.Player();
                world.add(player);
                Entity pedestal = StoneScripts.pedestal(world);
                world.update(0);

                assertTrue(StoneScripts.interact(pedestal, player));
                assertTrue(player.stone);
                assertFalse(StoneScripts.interact(pedestal, player), "already held");
                world.clear();
                world.unregister();
            });
            assertTrue(engine.problems().isEmpty(), engine.problems().toString());
        }
    }
}
