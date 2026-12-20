package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.main.utils.ManualClock;
import io.github.mightycode.mightylib.main.utils.internal.MainUtilsAccess;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.EArcadeRole;
import io.github.mightycode.mightylib.physics.cutout.CutoutSet2D;
import io.github.mightycode.mightylib.physics.cutout.CutoutShapes;
import org.joml.Vector2f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static io.github.mightycode.mightylib.entities.EntityAttachTest.Walker;
import static org.junit.jupiter.api.Assertions.*;

// A cutout zone carried by an entity: at the pixels of its body (the step, not the drawing), in the set of its world
@ExtendWith(BareEngineExtension.class)
class Cutout2DComponentTest {
    private float fixed;
    private GameTime time;
    private final ManualClock clock = new ManualClock();
    private EntityWorld world;
    private ArcadeWorld2D physics;

    @BeforeEach
    void setUp() {
        time = Engine.current().time();
        fixed = time.fixedDeltaTime();
        world = new EntityWorld().setClock(clock);
        physics = new ArcadeWorld2D();
        physics.setPixelsPerUnit(16);
    }

    @AfterEach
    void tearDown() {
        MainUtilsAccess.time().endFrame(time);
        world.clear();
    }

    private void tick() {
        clock.tick(fixed);
        physics.step(fixed);
        world.update();
    }

    @Test
    void followsTheBodyAtThePixel() {
        CutoutSet2D set = CutoutSet2D.of(physics);
        world.setCutouts(set);
        Walker stone = new Walker("stone", 0, 0);
        stone.setSize(1, 1);
        stone.setPosition(2, 3);
        ArcadeBodyComponent bodyComponent = stone.add(new ArcadeBodyComponent(physics, EArcadeRole.ACTOR));
        Cutout2DComponent cutout = stone.add(new Cutout2DComponent(3));
        world.add(stone);
        assertSame(set, cutout.zone().set(), "in the set of its world");

        ArcadeBody body = bodyComponent.body();
        body.setGravityScale(0).setVelocity(37f / 3, 5f);
        for (int i = 0; i < 7; ++i) {
            tick();
            assertEquals(body.pixelX() + 8, cutout.zone().x(), "the pixel of the step, the middle of the body");
            assertEquals(body.pixelY() + 8, cutout.zone().y());
        }
        assertEquals("circle 48", cutout.zone().shape().toString(), "3 units at 16 pixels");

        // Drawn between two steps the entity is elsewhere: the zone stays at the step
        clock.setSinceAdvance(fixed / 2);
        MainUtilsAccess.time().beginFrame(time, true);
        Vector2f drawn = stone.drawPosition(new Vector2f());
        assertNotEquals(drawn.x * 16 + 8, (float) cutout.zone().x(), 0.01f);
        cutout.place();
        assertEquals(body.pixelX() + 8, cutout.zone().x());

        cutout.setOffset(0, 0);
        cutout.place();
        assertEquals(body.pixelX(), cutout.zone().x(), "its offset from the corner of the body");
        assertTrue(cutout.contains((body.pixelX() + 0.5f) / 16, (body.pixelY() + 0.5f) / 16));
        assertTrue(cutout.overlaps(body.pixelX() / 16f + 2.9f, body.pixelY() / 16f, 1, 1));
        assertFalse(cutout.overlaps(body.pixelX() / 16f + 3.1f, body.pixelY() / 16f, 1, 1));
    }

    @Test
    void entityWithoutBodyAtItsPositionRounded() {
        CutoutSet2D set = new CutoutSet2D(16);
        world.setCutouts(set);
        Walker stone = new Walker("stone", 0, 0);
        stone.setSize(2, 1);
        stone.setPosition(1.02f, 2.97f);
        Cutout2DComponent cutout = stone.add(new Cutout2DComponent(1).setSize(2, 0.5f));
        world.add(stone);
        tick();
        assertEquals(16 + 16, cutout.zone().x(), "pixel 16 plus the middle of the entity");
        assertEquals(48 + 8, cutout.zone().y());
        assertTrue(cutout.isRectangle());
        assertEquals(0, cutout.radius());
        assertEquals("rectangle 32 x 8", cutout.zone().shape().toString());
    }

    @Test
    void attachedDetachedAndMovedToAnotherSet() {
        Walker stone = new Walker("stone", 0, 0);
        Cutout2DComponent cutout = stone.add(new Cutout2DComponent(1));
        world.add(stone);
        assertNull(cutout.zone().set(), "no set: it waits");

        CutoutSet2D first = new CutoutSet2D(16);
        world.setCutouts(first);
        assertSame(first, cutout.zone().set());
        CutoutSet2D second = new CutoutSet2D(8);
        world.setCutouts(second);
        assertSame(second, cutout.zone().set(), "the zones already there move");
        assertTrue(first.zones().isEmpty());
        assertEquals("circle 8", cutout.zone().shape().toString(), "made again at the pixels of the new set");

        world.remove(stone);
        world.update();
        assertTrue(second.zones().isEmpty(), "out with its entity");
        assertNull(cutout.zone().set());

        cutout.setEnabled(false);
        assertFalse(cutout.isEnabled());
        assertThrows(IllegalArgumentException.class, () -> cutout.setRadius(0));
        assertThrows(IllegalArgumentException.class, () -> cutout.setSize(1, Float.NaN));
    }

    @Test
    void roundedLikeItsSet() {
        // The same pixels and the same refusals as the set: a box below one pixel, a position not finite
        CutoutSet2D set = new CutoutSet2D(16);
        world.setCutouts(set);
        Walker stone = new Walker("stone", 0, 0);
        stone.setPosition(4, 4);
        Cutout2DComponent cutout = stone.add(new Cutout2DComponent(1));
        world.add(stone);
        tick();
        for (float x = 3.4f; x < 5.6f; x += 0.07f) {
            assertEquals(set.overlaps(x, 4.2f, 0.4f, 0.3f), cutout.overlaps(x, 4.2f, 0.4f, 0.3f), "x " + x);
            assertEquals(set.contains(x, 4.9f), cutout.contains(x, 4.9f), "x " + x);
        }
        assertThrows(IllegalArgumentException.class, () -> cutout.overlaps(4, 4, 0.01f, 1));
        assertThrows(IllegalArgumentException.class, () -> cutout.overlaps(Float.NaN, 4, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> cutout.contains(Float.NaN, 4));

        cutout.setRadius(1e12f);
        assertEquals("circle " + CutoutShapes.MAX_RADIUS, cutout.zone().shape().toString(), "the largest circle");
        assertTrue(cutout.contains(-1e6f, 1e6f));
    }
}
