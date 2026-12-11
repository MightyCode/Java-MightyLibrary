package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.entities.internal.EntityWorlds;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.lang.ref.WeakReference;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The entity worlds registered weakly in the engine of their main thread, under unique names
@ExtendWith(BareEngineExtension.class)
class EntityWorldsTest {
    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
    }

    private static EntityWorlds worlds() {
        return EntityWorlds.of(Engine.current());
    }

    @Test
    void registeredInTheOrderOfCreationUnderUniqueNames() {
        EntityWorld first = new EntityWorld();
        EntityWorld second = new EntityWorld();
        EntityWorld level = new EntityWorld("level");
        assertEquals("entities", first.name());
        assertEquals("entities#2", second.name());
        assertEquals(List.of(first, second, level), worlds().worlds());
        assertSame(level, worlds().find("level"));
    }

    @Test
    void unregisteredWorldFreesItsName() {
        EntityWorld level = new EntityWorld("level");
        level.unregister();
        level.unregister();
        assertTrue(worlds().worlds().isEmpty());
        assertEquals("level", new EntityWorld("level").name());
        // Still works
        level.add(new Entity());
        assertEquals(1, level.size());
    }

    @Test
    void forgottenWorldLeavesTheList() throws InterruptedException {
        EntityWorld kept = new EntityWorld();
        WeakReference<EntityWorld> forgotten = new WeakReference<>(new EntityWorld("level"));
        for (int i = 0; i < 50 && forgotten.get() != null; ++i) {
            System.gc();
            Thread.sleep(10);
        }
        assertNull(forgotten.get(), "the world was collected");
        assertEquals(List.of(kept), worlds().worlds());
    }

    @Test
    void notListedOutsideTheMainThread() throws InterruptedException {
        EntityWorld[] made = new EntityWorld[1];
        Thread thread = new Thread(() -> made[0] = new EntityWorld("other"));
        thread.start();
        thread.join();
        assertEquals("other", made[0].name());
        assertTrue(worlds().worlds().isEmpty());
    }
}
