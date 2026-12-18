package io.github.mightycode.mightylib.physics.arcade;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.physics.arcade.internal.ArcadeWorlds;
import io.github.mightycode.mightylib.tweaks.Tweak;
import io.github.mightycode.mightylib.tweaks.Tweaks;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.lang.ref.WeakReference;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The worlds registered weakly in the engine of their main thread, under unique names
@ExtendWith(BareEngineExtension.class)
class ArcadeWorldsTest {
    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
    }

    private static ArcadeWorlds worlds() {
        return ArcadeWorlds.of(Engine.current());
    }

    @Test
    void registeredInTheOrderOfCreationUnderUniqueNames() {
        ArcadeWorld2D first = new ArcadeWorld2D();
        ArcadeWorld2D second = new ArcadeWorld2D();
        ArcadeWorld2D level = new ArcadeWorld2D("level");
        ArcadeWorld2D third = new ArcadeWorld2D(ArcadeWorld2D.DEFAULT_NAME);

        assertEquals("world", first.name());
        assertEquals("world#2", second.name());
        assertEquals("level", level.name());
        assertEquals("world#3", third.name());
        assertEquals(List.of(first, second, level, third), worlds().worlds());
        assertSame(level, worlds().find("level"));
        assertNull(worlds().find("other"));
        assertSame(worlds(), ArcadeWorlds.of(Engine.current()), "one registry per engine");
    }

    @Test
    void aNewWorldTakesThePixelsPerUnitOfTheProject() throws InterruptedException {
        float before = Engine.current().config().getPixelsPerUnit();
        try {
            assertEquals(1f, new ArcadeWorld2D().pixelsPerUnit());
            Engine.current().config().setPixelsPerUnit(16);
            ArcadeWorld2D world = new ArcadeWorld2D();
            assertEquals(16f, world.pixelsPerUnit());
            // Still its own setting
            assertEquals(8f, world.setPixelsPerUnit(8).pixelsPerUnit());
        } finally {
            Engine.current().config().setPixelsPerUnit(before);
        }

        // Without engine: 1
        float[] withoutEngine = new float[1];
        Thread thread = new Thread(() -> withoutEngine[0] = new ArcadeWorld2D().pixelsPerUnit());
        thread.start();
        thread.join();
        assertEquals(1f, withoutEngine[0]);
    }

    @Test
    void forgottenWorldLeavesTheListAndItsName() throws InterruptedException {
        ArcadeWorld2D kept = new ArcadeWorld2D();
        WeakReference<ArcadeWorld2D> forgotten = new WeakReference<>(new ArcadeWorld2D("level"));

        for (int i = 0; i < 50 && forgotten.get() != null; ++i) {
            System.gc();
            Thread.sleep(10);
        }
        assertNull(forgotten.get(), "the world was collected");
        assertEquals(List.of(kept), worlds().worlds());
        assertEquals("level", new ArcadeWorld2D("level").name(), "its name is free again");
    }

    @Test
    void gravityTweakedTakenAtTheNextStep() {
        ArcadeWorld2D world = new ArcadeWorld2D("Level 1").setGravity(0, 60);
        ArcadeBody body = world.createActor(0, 0, 1, 1);
        Tweak<?> gravity = Tweaks.find("level-1.gravity");
        assertNotNull(gravity, "the settings of the world are tweakable under its name");
        assertEquals("0 60", gravity.defaultText(), "the default is the gravity given by the game");
        assertFalse(gravity.isChanged());

        gravity.setText("0 120");
        world.step(0.5f);
        assertEquals(60f, body.velocityY(), 1e-4f, "120 units/s² during half a second");
        assertEquals(120f, world.gravityY());

        world.setGravity(0, 30);
        assertEquals(120f, world.gravityY(), "the value tweaked wins over the game until reset");
        gravity.reset();
        assertEquals(30f, world.gravityY());

        world.unregister();
        assertNull(Tweaks.find("level-1.gravity"), "unregistered with the world");
    }

    @Test
    void unregisteredWorldLeavesTheListAndItsName() {
        ArcadeWorld2D kept = new ArcadeWorld2D();
        ArcadeWorld2D left = new ArcadeWorld2D("level");

        left.unregister();
        left.unregister();
        assertEquals(List.of(kept), worlds().worlds());
        assertNull(worlds().find("level"));
        // Held until the end: the list keeps its worlds weakly, a collection would leave one world only
        ArcadeWorld2D again = new ArcadeWorld2D("level");
        assertEquals("level", again.name(), "its name is free again");
        assertEquals("level", left.name(), "it keeps its own name");

        ArcadeWorld2D notListed = unlisted();
        notListed.unregister();
        assertEquals(List.of(kept, again), worlds().worlds(), "a world not listed changes nothing");
    }

    // A world created on another thread of the engine (a worker)
    private static ArcadeWorld2D unlisted() {
        ArcadeWorld2D[] created = new ArcadeWorld2D[1];
        try {
            Throwable error = MainThreadTestAccess.onOtherThreadOfTheEngine(() -> created[0] = new ArcadeWorld2D());
            assertNull(error);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            fail(e);
        }
        return created[0];
    }

    @Test
    void notRegisteredOutsideTheMainThread() {
        ArcadeWorld2D world = unlisted();

        assertEquals("world", world.name());
        assertTrue(worlds().worlds().isEmpty(), "the command physics reads the worlds on the main thread only");
    }

    @Test
    void withoutEngineNotRegistered() throws InterruptedException {
        ArcadeWorld2D[] created = new ArcadeWorld2D[1];
        Thread thread = new Thread(() -> created[0] = new ArcadeWorld2D());
        thread.start();
        thread.join();

        assertEquals("world", created[0].name());
        assertTrue(worlds().worlds().isEmpty());
    }
}
