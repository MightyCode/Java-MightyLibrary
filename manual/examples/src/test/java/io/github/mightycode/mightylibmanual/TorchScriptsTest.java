package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.entities.AnimationComponent;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

// The torch written in Lua (its animation needs a window): lit by a signal, it flashes at the event of its frame,
// burns, then spits an ember that rises and leaves; a torch left lit is shown burning at once
@MightySceneTest(config = TorchScriptsTest.Config.class)
class TorchScriptsTest {
    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return TorchScripts.config().setResourcesFolder(Paths.get("target", "no-game-folder").toString());
        }
    }

    private static final float TICK = 1 / 16f;

    private static String clip(Entity entity) {
        return entity.component(AnimationComponent.class).animator().getCurrentName();
    }

    @Test
    void theTorchLightsFlashesAndSpitsEmbers(SceneRunner runner) {
        runner.frames(1);
        try (Views.Scope ignored = Views.enter(runner.scene())) {
            // The script of the torch only: the ember, the set and its sheet come with it
            Views.engine().resources().loadBatch("torch");
        }
        runner.engine().loadUntilDone();

        try (Views.Scope ignored = Views.enter(runner.scene())) {
            EntityWorld world = new EntityWorld("torches");
            try {
                Entity torch = TorchScripts.torch(world, 2, 5, false);
                ScriptComponent script = torch.component(ScriptComponent.class);
                assertFalse(script.isDisabled(), script.failure());
                assertEquals("out", clip(torch), "the animation its script declares");

                TorchScripts.light(world, torch);
                world.update(TICK);
                assertEquals("catch", clip(torch));
                world.update(TICK);
                world.update(TICK);
                assertEquals(2, world.size(), "the flash of the event");
                Entity flash = world.entities().get(1);
                assertNull(flash.component(ScriptComponent.class), "an effect has no script");
                assertEquals(2.5f, flash.x(), 1e-4f, "at the point flame of the frame");

                for (int tick = 0; tick < 4; ++tick)
                    world.update(TICK);
                assertEquals("burning", clip(torch));
                assertEquals(1, world.size(), "the flash left at the end of its clip");

                // An ember a second later, which rises for half a second
                for (int tick = 0; tick < 17; ++tick)
                    world.update(TICK);
                assertEquals(2, world.size());
                Entity ember = world.entities().get(1);
                assertFalse(ember.component(ScriptComponent.class).isDisabled(),
                        ember.component(ScriptComponent.class).failure());
                assertTrue(ember.y() < 4.5f, "rising: " + ember.y());
                for (int tick = 0; tick < 9; ++tick)
                    world.update(TICK);
                assertFalse(ember.isInWorld());

                Entity lit = TorchScripts.torch(world, 6, 5, true);
                assertEquals("burning", clip(lit), "shown as it was left");
            } finally {
                world.clear();
                world.unregister();
            }
        }
    }
}
