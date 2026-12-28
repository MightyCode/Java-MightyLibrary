package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.graphics.renderer._2D.light.Occluder2D;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.main.utils.ManualClock;
import io.github.mightycode.mightylib.main.utils.internal.MainUtilsAccess;
import org.joml.Vector2f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static io.github.mightycode.mightylib.entities.EntityAttachTest.Walker;
import static org.junit.jupiter.api.Assertions.*;

// An occluder carried by an entity: its box where the entity is drawn between two updates (its carrier included), of
// the size of the entity unless set; it waits without a lighting; without GL (with a lighting:
// Lighting2DOcclusionGLTest of the kit)
@ExtendWith(BareEngineExtension.class)
class Occluder2DComponentTest {
    private float fixed;
    private GameTime time;
    private final ManualClock clock = new ManualClock();
    private EntityWorld world;
    private final Vector2f placed = new Vector2f();
    private final Vector2f drawn = new Vector2f();

    @BeforeEach
    void setUp() {
        time = Engine.current().time();
        fixed = time.fixedDeltaTime();
        world = new EntityWorld().setClock(clock);
    }

    @AfterEach
    void tearDown() {
        MainUtilsAccess.time().endFrame(time);
        world.clear();
    }

    private void tick() {
        clock.tick(fixed);
        world.update();
    }

    private void frame(float since) {
        clock.setSinceAdvance(since);
        MainUtilsAccess.time().beginFrame(time, true);
    }

    private static Vector2f anchorOf(Occluder2DComponent component, Vector2f out) {
        Occluder2D occluder = component.occluder();
        occluder.getAnchor().position(occluder, out);
        return out;
    }

    @Test
    void theBoxOfTheEntityDrawnBetweenTwoUpdates() {
        Walker door = new Walker("door", 4, 0);
        door.setSize(1, 3);
        Occluder2DComponent component = door.add(new Occluder2DComponent());
        world.add(door);
        tick();

        frame(fixed / 4);
        door.drawPosition(drawn);
        anchorOf(component, placed);
        assertEquals(1f, component.occluder().getWidth(), "the size of the entity");
        assertEquals(3f, component.occluder().getHeight());
        assertEquals(drawn.x + 0.5f, placed.x, 1e-4f, "centered on the entity drawn, not on its update");
        assertEquals(drawn.y + 1.5f, placed.y, 1e-4f);
        assertFalse(component.hasOwnSize());

        door.setSize(2, 2);
        anchorOf(component, placed);
        assertEquals(2f, component.occluder().getWidth(), "read at each drawing");

        component.setOffset(0.5f, -1f).setSize(4f, 1f);
        anchorOf(component, placed);
        assertTrue(component.hasOwnSize());
        assertEquals(4f, component.occluder().getWidth());
        assertEquals(drawn.x + 0.5f + 2f, placed.x, 1e-4f, "its top left corner at the offset");
        assertEquals(drawn.y - 1f + 0.5f, placed.y, 1e-4f);

        // Turned around the center of its box, which stays in place
        assertEquals(0f, component.rotation());
        assertEquals(0.5f, component.setRotation(0.5f).rotation());
        assertEquals(0.5f, component.occluder().getRotation());
        anchorOf(component, placed);
        assertEquals(drawn.x + 0.5f + 2f, placed.x, 1e-4f);
        assertEquals(drawn.y - 1f + 0.5f, placed.y, 1e-4f);
        assertThrows(IllegalArgumentException.class, () -> component.setRotation(Float.NaN));

        component.sizeOfEntity();
        anchorOf(component, placed);
        assertEquals(2f, component.occluder().getWidth());
    }

    @Test
    void anOccluderOnACarriedEntityFollowsItsCarrier() {
        Walker platform = new Walker("platform", 3, 0);
        Entity crate = new Entity("crate").setSize(1, 1);
        Occluder2DComponent component = crate.add(new Occluder2DComponent());
        world.add(platform);
        world.add(crate);
        crate.attachTo(platform, 2, -1);
        tick();

        frame(fixed / 2);
        Vector2f carrier = platform.drawPosition(new Vector2f());
        anchorOf(component, placed);
        assertEquals(carrier.x + 2f + 0.5f, placed.x, 1e-4f);
        assertEquals(carrier.y - 1f + 0.5f, placed.y, 1e-4f);
    }

    @Test
    void withoutLightingTheOccluderWaits() {
        Entity door = new Entity("door");
        Occluder2DComponent component = door.add(new Occluder2DComponent());
        world.add(door);
        assertNull(component.occluder().getLighting());
        assertTrue(component.isEnabled());
        assertFalse(component.setEnabled(false).isEnabled());
        assertFalse(component.occluder().isEnabled());
        assertTrue(world.remove(door));
        assertThrows(IllegalArgumentException.class, () -> new Occluder2DComponent(null));
    }
}
