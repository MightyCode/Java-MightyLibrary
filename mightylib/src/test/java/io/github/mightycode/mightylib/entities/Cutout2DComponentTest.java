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

    // A stone of one unit with a body and a zone centered on it, in the world
    private Entity stone(ArcadeBodyComponent bodyComponent, Cutout2DComponent cutout, float x, float y) {
        Entity stone = new Entity("stone").setSize(1, 1);
        stone.setPosition(x, y);
        stone.add(bodyComponent);
        stone.add(cutout);
        world.add(stone);
        return stone;
    }

    @Test
    void pickedUpItFollowsItsCarrierWithoutDelay() {
        // The carrier added before the stone, then after it: the zone is at the same place at the same tick
        for (boolean carrierFirst : new boolean[] {true, false}) {
            CutoutSet2D set = CutoutSet2D.of(physics);
            world.setCutouts(set);
            Walker player = new Walker("player", 1 / 16f, -2 / 16f);
            player.setBox(4, 6, 1, 2);
            if (carrierFirst)
                world.add(player);
            ArcadeBodyComponent bodyComponent = new ArcadeBodyComponent(physics, EArcadeRole.ACTOR);
            Cutout2DComponent cutout = new Cutout2DComponent(3);
            Entity stone = stone(bodyComponent, cutout, 2, 3);
            bodyComponent.body().setGravityScale(0);
            if (!carrierFirst)
                world.add(player);
            tick();
            assertEquals(2 * 16 + 8, cutout.zone().x(), "on the ground, at its body");

            physics.remove(bodyComponent.body());
            stone.attachTo(player, 0, -1);
            int fromX = Math.round(player.x() * 16);
            int fromY = Math.round(player.y() * 16);
            for (int i = 1; i <= 20; ++i) {
                tick();
                assertEquals(fromX + i + 8, cutout.zone().x(), "tick " + i + ", carrier first " + carrierFirst);
                assertEquals(fromY - 2 * i - 16 + 8, cutout.zone().y(), "tick " + i);
            }
            world.clear();
        }
    }

    @Test
    void putDownWithoutJump() {
        world.setCutouts(CutoutSet2D.of(physics));
        Walker player = new Walker("player", 1 / 16f, 0);
        player.setBox(4, 6, 1, 2);
        ArcadeBodyComponent bodyComponent = new ArcadeBodyComponent(physics, EArcadeRole.ACTOR);
        Cutout2DComponent cutout = new Cutout2DComponent(3);
        Entity stone = stone(bodyComponent, cutout, 2, 3);
        world.add(player);
        bodyComponent.body().setGravityScale(0).setVelocity(37f / 3, 5f);
        for (int i = 0; i < 5; ++i)
            tick();

        // Taken out where it is, a remainder of a pixel kept by its body
        int x = cutout.zone().x();
        int y = cutout.zone().y();
        bodyComponent.setSolid(false);
        tick();
        assertEquals(x, cutout.zone().x(), "out of the physics, not carried: it stays");
        assertEquals(y, cutout.zone().y());

        stone.attachTo(player, 0.3f, -1.2f);
        for (int i = 0; i < 5; ++i)
            tick();
        x = cutout.zone().x();
        y = cutout.zone().y();
        stone.detach();
        bodyComponent.body().setVelocity(0, 0);
        bodyComponent.setSolid(true);
        cutout.place();
        assertEquals(x, cutout.zone().x(), "put back where it was carried");
        assertEquals(y, cutout.zone().y());
        tick();
        assertEquals(x, cutout.zone().x());
        assertEquals(y, cutout.zone().y());
    }

    @Test
    void bodyWithAnOffsetPickedUpWithoutJump() {
        world.setCutouts(CutoutSet2D.of(physics));
        ArcadeBody body = physics.createActor(2.25f, 3.5f, 0.5f, 0.5f);
        body.setGravityScale(0);
        ArcadeBodyComponent bodyComponent = new ArcadeBodyComponent(body).setOffset(0.25f, 0.5f);
        Cutout2DComponent cutout = new Cutout2DComponent(3);
        Entity stone = stone(bodyComponent, cutout, 2, 3);
        tick();
        assertEquals(36 + 4, cutout.zone().x(), "the middle of the body, not of the entity");
        assertEquals(56 + 4, cutout.zone().y());

        bodyComponent.setSolid(false);
        tick();
        assertEquals(40, cutout.zone().x());
        assertEquals(60, cutout.zone().y());
        stone.setPosition(5, 1);
        cutout.place();
        assertEquals(5 * 16 + 8, cutout.zone().x(), "the entity, the offset of its body and the middle of it");
        assertEquals(16 + 12, cutout.zone().y());
    }

    @Test
    void inactiveStoneCarriedByAnActiveEntity() {
        world.setCutouts(CutoutSet2D.of(physics));
        ArcadeBodyComponent bodyComponent = new ArcadeBodyComponent(physics, EArcadeRole.ACTOR);
        Cutout2DComponent cutout = new Cutout2DComponent(3);
        Entity stone = stone(bodyComponent, cutout, 2, 3);
        Walker player = new Walker("player", 1 / 16f, 0);
        player.setBox(4, 6, 1, 2);
        player.setAlwaysActive(true);
        world.add(player);
        bodyComponent.setSolid(false);
        stone.attachTo(player, 0, -1);
        world.setActiveArea(100, 100, 1, 1);
        tick();
        assertFalse(stone.isActive());
        assertEquals(4 * 16 + 1 + 8, cutout.zone().x());

        // The body of an inactive entity moved by the physics is followed too
        stone.detach();
        bodyComponent.setSolid(true);
        bodyComponent.body().setGravityScale(0).setVelocity(12, 0);
        for (int i = 0; i < 5; ++i)
            tick();
        assertEquals(bodyComponent.body().pixelX() + 8, cutout.zone().x());
    }

    // The carrier places what it carries at its own update: moved after it, by its body or by hand, its stone still at
    // its last place, the zone is with it
    @Test
    void followsACarrierMovedAfterItsUpdate() {
        world.setCutouts(CutoutSet2D.of(physics));
        ArcadeBodyComponent bodyComponent = new ArcadeBodyComponent(physics, EArcadeRole.ACTOR);
        Cutout2DComponent cutout = new Cutout2DComponent(3);
        Entity stone = stone(bodyComponent, cutout, 2, 3);
        Entity player = new Entity("player") {
            @Override
            protected void onSignal(String signal, Object value, Entity sender) {
                setPosition(20, 6);
            }
        };
        player.setBox(4, 6, 1, 2);
        world.add(player);
        Entity lift = new Entity("lift") {
            @Override
            protected void update(float seconds) {
                player.moveBy(1, 0);
            }
        };
        world.add(lift);
        bodyComponent.setSolid(false);
        stone.attachTo(player, 0, -1);
        tick();
        assertEquals(5 * 16 + 8, cutout.zone().x(), "moved by an entity updated after it");

        world.signals().subscribe("home", player);
        world.signals().publish("home", null);
        tick();
        assertEquals(20 * 16 + 8, cutout.zone().x(), "moved by a signal");
        assertEquals(5 * 16 + 8, cutout.zone().y());
    }

    @Test
    void keepsItsDistanceFromTheBodyOfItsCarrier() {
        world.setCutouts(CutoutSet2D.of(physics));
        ArcadeBodyComponent bodyComponent = new ArcadeBodyComponent(physics, EArcadeRole.ACTOR);
        Cutout2DComponent cutout = new Cutout2DComponent(3);
        Entity stone = stone(bodyComponent, cutout, 2, 3);
        Entity player = new Entity("player");
        player.setBox(4, 6, 1, 2);
        ArcadeBodyComponent walking = player.add(new ArcadeBodyComponent(physics, EArcadeRole.ACTOR));
        world.add(player);
        walking.body().setGravityScale(0).setVelocity(37f / 3, 5f);
        bodyComponent.setSolid(false);
        // 2.5 pixels, and the remainder of a pixel of the body as it walks
        stone.attachTo(player, 2.5f / 16, -1);
        cutout.place();
        int distance = cutout.zone().x() - walking.body().pixelX();
        for (int i = 0; i < 30; ++i) {
            tick();
            assertEquals(distance, cutout.zone().x() - walking.body().pixelX(), "tick " + i);
        }

        // Placed in another room before any update
        walking.body().setPosition(40, 6);
        cutout.place();
        assertEquals(40 * 16 + distance, cutout.zone().x());
        assertEquals(5 * 16 + 8, cutout.zone().y());
    }

    @Test
    void placedForTheScriptsOfItsEntityAndAfterTheSignals() {
        world.setCutouts(CutoutSet2D.of(physics));
        ArcadeBodyComponent bodyComponent = new ArcadeBodyComponent(physics, EArcadeRole.ACTOR);
        Cutout2DComponent cutout = new Cutout2DComponent(3);
        int[] seen = new int[1];
        Entity stone = new Entity("stone") {
            @Override
            protected void update(float seconds) {
                seen[0] = cutout.zone().x();
            }

            @Override
            protected void onSignal(String signal, Object value, Entity sender) {
                setPosition(9, 3);
            }
        };
        stone.setBox(2, 3, 1, 1);
        stone.add(bodyComponent);
        stone.add(cutout);
        world.add(stone);
        bodyComponent.body().setGravityScale(0).setVelocity(12, 0);
        for (int i = 0; i < 5; ++i) {
            tick();
            assertEquals(bodyComponent.body().pixelX() + 8, seen[0], "read in the update of its entity");
        }

        bodyComponent.setSolid(false);
        world.signals().subscribe("home", stone);
        world.signals().publish("home", null);
        tick();
        assertEquals(9 * 16 + 8, cutout.zone().x(), "moved by a signal in the same tick");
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
