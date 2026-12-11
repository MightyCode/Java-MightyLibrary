package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.main.WindowInfo;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;

import static io.github.mightycode.mightylib.entities.EntityWorldTest.TICK;
import static org.junit.jupiter.api.Assertions.*;

// The active area: only the entities that overlap it are updated, and the ones always active
class EntityActiveAreaTest {
    static final class Counter extends Entity {
        int updates;

        Counter(float x, float y) {
            setBox(x, y, 1, 1);
        }

        @Override
        protected void update(float seconds) { ++updates; }
    }

    // A camera of a window that was never created, 480 x 270 virtual pixels, at the origin, 16 pixels per unit
    private static Camera2D camera() throws ReflectiveOperationException {
        Constructor<WindowInfo> constructor = WindowInfo.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        WindowInfo info = constructor.newInstance();
        info.getVirtualSizeRef().set(480, 270);
        Camera2D camera = new Camera2D(info, new Vector2f());
        camera.setPixelsPerUnit(16);
        return camera;
    }

    @Test
    void withoutAreaEverythingIsActive() {
        EntityWorld world = new EntityWorld();
        Counter far = new Counter(1e6f, 1e6f);
        world.add(far);
        world.update(TICK);
        assertEquals(1, far.updates);
        assertTrue(far.isActive());
        assertFalse(world.hasActiveArea());
    }

    @Test
    void outOfTheAreaNotUpdatedUnlessAlwaysActive() {
        EntityWorld world = new EntityWorld();
        world.setActiveArea(0, 0, 10, 10);
        Counter inside = new Counter(5, 5);
        Counter outside = new Counter(20, 5);
        Counter always = new Counter(20, 5);
        always.setAlwaysActive(true);
        world.add(inside);
        world.add(outside);
        world.add(always);

        world.update(TICK);
        assertEquals(1, inside.updates);
        assertEquals(0, outside.updates);
        assertEquals(1, always.updates);
        assertFalse(outside.isActive());

        // Back in the area
        outside.setPosition(9.5f, 0);
        world.update(TICK);
        assertEquals(1, outside.updates);
        assertTrue(outside.isActive());

        world.clearActiveArea();
        outside.setPosition(100, 100);
        world.update(TICK);
        assertEquals(2, outside.updates);
    }

    @Test
    void followsTheViewOfACameraWithAMargin() throws ReflectiveOperationException {
        Camera2D camera = camera();
        EntityWorld world = new EntityWorld();
        world.followCamera(camera, 2);
        // View: 30 x 16.875 units from the origin, area from -2 to 32 by -2 to 18.875
        assertEquals(-2, world.activeAreaX(), 1e-4);
        assertEquals(34, world.activeAreaWidth(), 1e-4);
        assertEquals(16.875f + 4, world.activeAreaHeight(), 1e-4);

        Counter inMargin = new Counter(31, 10);
        Counter beyond = new Counter(33, 10);
        world.add(inMargin);
        world.add(beyond);
        world.update(TICK);
        assertEquals(1, inMargin.updates);
        assertEquals(0, beyond.updates);

        // The camera moves: the area follows at the next update
        camera.setPos(10, 0);
        world.update(TICK);
        assertEquals(1, beyond.updates);
        assertEquals(8, world.activeAreaX(), 1e-4);

        // A fixed area stops following
        world.setActiveArea(0, 0, 1, 1);
        assertNull(world.followedCamera());
    }
}
