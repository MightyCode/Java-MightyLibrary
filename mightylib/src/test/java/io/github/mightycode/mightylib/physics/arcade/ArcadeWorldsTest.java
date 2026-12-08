package io.github.mightycode.mightylib.physics.arcade;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.physics.arcade.internal.ArcadeWorlds;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.lang.ref.WeakReference;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The worlds registered weakly in the engine of their thread, under unique names
@ExtendWith(BareEngineExtension.class)
class ArcadeWorldsTest {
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
    void withoutEngineNotRegistered() throws InterruptedException {
        ArcadeWorld2D[] created = new ArcadeWorld2D[1];
        Thread thread = new Thread(() -> created[0] = new ArcadeWorld2D());
        thread.start();
        thread.join();

        assertEquals("world", created[0].name());
        assertTrue(worlds().worlds().isEmpty());
    }
}
