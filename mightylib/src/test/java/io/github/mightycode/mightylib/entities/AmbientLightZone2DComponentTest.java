package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.graphics.renderer._2D.light.AmbientLightZone2D;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.main.utils.ManualClock;
import io.github.mightycode.mightylib.main.utils.internal.MainUtilsAccess;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static io.github.mightycode.mightylib.entities.EntityAttachTest.Walker;
import static org.junit.jupiter.api.Assertions.*;

// A zone of ambient light carried by an entity: its box where the entity is drawn between two updates (its carrier
// included), of the size of the entity unless set; it waits without a lighting; without GL (with a lighting:
// Lighting2DAmbientZoneGLTest of the kit)
@ExtendWith(BareEngineExtension.class)
class AmbientLightZone2DComponentTest {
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

    private void place(AmbientLightZone2DComponent component) {
        component.zone().getAnchor().position(component.zone(), placed);
    }

    @Test
    void theBoxOfTheEntityDrawnBetweenTwoUpdates() {
        Walker cloud = new Walker("cloud", 4, 0);
        cloud.setSize(1, 3);
        AmbientLightZone2DComponent component = cloud.add(new AmbientLightZone2DComponent());
        world.add(cloud);
        tick();

        frame(fixed / 4);
        cloud.drawPosition(drawn);
        place(component);
        assertEquals(1f, component.zone().getWidth(), "the size of the entity");
        assertEquals(3f, component.zone().getHeight());
        assertEquals(drawn.x + 0.5f, placed.x, 1e-4f, "centered on the entity drawn, not on its update");
        assertEquals(drawn.y + 1.5f, placed.y, 1e-4f);
        assertFalse(component.hasOwnSize());

        cloud.setSize(2, 2);
        place(component);
        assertEquals(2f, component.zone().getWidth(), "read at each drawing");

        component.setOffset(0.5f, -1f).setSize(4f, 1f).setRotation(0.5f);
        place(component);
        assertTrue(component.hasOwnSize());
        assertEquals(4f, component.zone().getWidth());
        assertEquals(drawn.x + 0.5f + 2f, placed.x, 1e-4f, "its top left corner at the offset, turned in place");
        assertEquals(drawn.y - 1f + 0.5f, placed.y, 1e-4f);
        assertEquals(0.5f, component.rotation());

        component.sizeOfEntity();
        place(component);
        assertEquals(2f, component.zone().getWidth());
    }

    @Test
    void aZoneOnACarriedEntityFollowsItsCarrier() {
        Walker platform = new Walker("platform", 3, 0);
        Entity cabin = new Entity("cabin").setSize(1, 1);
        AmbientLightZone2DComponent component = cabin.add(new AmbientLightZone2DComponent());
        world.add(platform);
        world.add(cabin);
        cabin.attachTo(platform, 2, -1);
        tick();

        frame(fixed / 2);
        Vector2f carrier = platform.drawPosition(new Vector2f());
        place(component);
        assertEquals(carrier.x + 2f + 0.5f, placed.x, 1e-4f);
        assertEquals(carrier.y - 1f + 0.5f, placed.y, 1e-4f);
    }

    @Test
    void itsSettingsAreThoseOfItsZone() {
        AmbientLightZone2D zone = new AmbientLightZone2D(1f, 1f);
        AmbientLightZone2DComponent component = new AmbientLightZone2DComponent(zone)
                .setColor(new Color4f(0f, 0.5f, 1f, 1f)).setOrder(3).setEdgeFade(1f, 2f, 3f, 4f);
        assertSame(zone, component.zone());
        assertEquals(0.5f, zone.getColor().y);
        assertEquals(3, zone.getOrder());
        assertEquals(1f, zone.getEdgeFadeLeft());
        assertEquals(4f, zone.getEdgeFadeBottom());
        component.setEdgeFade(5f);
        assertEquals(5f, zone.getEdgeFadeTop());
        assertThrows(IllegalArgumentException.class, () -> new AmbientLightZone2DComponent(null));
        assertThrows(IllegalArgumentException.class, () -> component.setRotation(Float.NaN));
    }

    @Test
    void withoutLightingTheZoneWaits() {
        Entity room = new Entity("room");
        AmbientLightZone2DComponent component = room.add(new AmbientLightZone2DComponent());
        world.add(room);
        assertNull(component.zone().getLighting());
        assertTrue(component.isEnabled());
        assertFalse(component.setEnabled(false).isEnabled());
        assertFalse(component.zone().isEnabled());
        assertTrue(world.remove(room));
    }
}
