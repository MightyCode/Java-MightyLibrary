package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.graphics.renderer._2D.light.PointLight2D;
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

// A light carried by an entity: placed where the entity is drawn between two updates (its carrier included), plus its
// offset; it waits without a lighting; without GL (the lighting itself: Lighting2DGLTest of the kit)
@ExtendWith(BareEngineExtension.class)
class Light2DComponentTest {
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

    private static Vector2f anchorOf(Light2DComponent component, Vector2f out) {
        component.light().getAnchor().position(component.light(), out);
        return out;
    }

    @Test
    void theLightIsDrawnAtTheMiddleOfTheEntityBetweenTwoUpdates() {
        Walker walker = new Walker("walker", 4, 0);
        walker.setSize(2, 4);
        Light2DComponent component = walker.add(new Light2DComponent(new PointLight2D()));
        world.add(walker);
        tick();

        frame(fixed / 4);
        walker.drawPosition(drawn);
        assertEquals(1f, drawn.x, 1e-4f);
        anchorOf(component, placed);
        assertEquals(drawn.x + 1f, placed.x, 1e-4f, "the middle of the entity drawn, not of its update");
        assertEquals(drawn.y + 2f, placed.y, 1e-4f);

        component.setOffset(0.5f, -1f);
        anchorOf(component, placed);
        assertEquals(drawn.x + 0.5f, placed.x, 1e-4f, "its offset from the top left corner");
        assertEquals(drawn.y - 1f, placed.y, 1e-4f);
    }

    @Test
    void aLightOnACarriedEntityFollowsItsCarrier() {
        Walker platform = new Walker("platform", 3, 0);
        Entity lamp = new Entity("lamp").setSize(1, 1);
        Light2DComponent component = lamp.add(new Light2DComponent(new PointLight2D()));
        world.add(platform);
        world.add(lamp);
        lamp.attachTo(platform, 2, -1);
        tick();

        frame(fixed / 2);
        Vector2f carrier = platform.drawPosition(new Vector2f());
        anchorOf(component, placed);
        assertEquals(carrier.x + 2f + 0.5f, placed.x, 1e-4f);
        assertEquals(carrier.y - 1f + 0.5f, placed.y, 1e-4f);
        assertNotEquals(lamp.x() + 0.5f, placed.x, "between two updates");
    }

    @Test
    void withoutLightingTheLightWaits() {
        Entity lamp = new Entity("lamp");
        Light2DComponent component = lamp.add(new Light2DComponent(new PointLight2D()));
        world.add(lamp);
        assertNull(world.lighting2D());
        assertNull(component.light().getLighting());
        assertTrue(world.remove(lamp));
        assertThrows(IllegalArgumentException.class, () -> new Light2DComponent(null));
    }
}
