package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.graphics.particles.ParticleFrame2D;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.main.utils.ManualClock;
import io.github.mightycode.mightylib.main.utils.internal.MainUtilsAccess;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.EArcadeRole;
import org.joml.Vector2f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static io.github.mightycode.mightylib.entities.EntityAttachTest.Walker;
import static org.junit.jupiter.api.Assertions.*;

/*
 * The entities drawn between two updates: by their own state without body, by their body, by their carrier, without
 * trail once added or reset, at their position when not interpolated or outside of a frame, updated by hand in slow
 * motion, paused.
 */
@ExtendWith(BareEngineExtension.class)
class EntityInterpolationTest {
    private float fixed;
    private GameTime time;
    private final ManualClock clock = new ManualClock();
    private EntityWorld world;
    private ArcadeWorld2D physics;
    private final Vector2f drawn = new Vector2f();
    private final Vector2f other = new Vector2f();

    @BeforeEach
    void setUp() {
        time = Engine.current().time();
        fixed = time.fixedDeltaTime();
        world = new EntityWorld().setClock(clock);
        physics = new ArcadeWorld2D().setClock(clock);
    }

    @AfterEach
    void tearDown() {
        MainUtilsAccess.time().endFrame(time);
        world.clear();
    }

    private void tick() {
        clock.tick(fixed);
        physics.step();
        world.update();
    }

    // A frame drawn so long after the tick, in time of the clock
    private void frame(float since) {
        clock.setSinceAdvance(since);
        MainUtilsAccess.time().beginFrame(time, true);
    }

    @Test
    void anEntityWithoutBodyIsDrawnBetweenItsTwoUpdates() {
        Walker walker = new Walker("walker", 4, 0);
        world.add(walker);
        tick();
        assertEquals(4f, walker.x());

        frame(fixed / 4);
        assertEquals(0.25f, world.drawFraction(), 1e-5f);
        assertEquals(1f, walker.drawPosition(drawn).x, 1e-4f);
        assertEquals(4f, walker.x(), "the rules read the position of the update");
    }

    @Test
    void anEntityWithABodyIsDrawnByItsBody() {
        Entity box = new Entity("box").setBox(0, 0, 4, 4);
        ArcadeBodyComponent component = box.add(new ArcadeBodyComponent(physics, EArcadeRole.ACTOR));
        Entity shifted = new Entity("shifted").setBox(0, 20, 8, 8);
        ArcadeBodyComponent offset = shifted.add(new ArcadeBodyComponent(physics, EArcadeRole.ACTOR)
                .setOffset(2, 3));
        world.add(box);
        world.add(shifted);
        component.body().setGravityScale(0).setVelocity(600, 0);
        offset.body().setGravityScale(0).setVelocity(600, 0);
        tick();

        frame(fixed / 2);
        component.body().drawPosition(other);
        box.drawPosition(drawn);
        assertEquals(other.x, drawn.x, 1e-4f);
        assertEquals(5f, drawn.x, 1e-3f, "halfway through the step of its body");
        offset.body().drawPosition(other);
        shifted.drawPosition(drawn);
        assertEquals(other.x - 2, drawn.x, 1e-4f, "the body minus its offset");
        assertEquals(other.y - 3, drawn.y, 1e-4f);
    }

    @Test
    void aCarriedEntityFollowsItsCarrierDrawn() {
        Walker player = new Walker("player", 4, 0);
        Entity crate = new Entity("crate").setSize(1, 1);
        world.add(player);
        world.add(crate);
        crate.attachTo(player, 1, -2);
        tick();

        frame(fixed / 2);
        player.drawPosition(other);
        crate.drawPosition(drawn);
        assertEquals(other.x + 1, drawn.x, 1e-4f);
        assertEquals(other.y - 2, drawn.y, 1e-4f);
        assertNotEquals(crate.x(), drawn.x, "between two updates");
    }

    // An effect on a ground: slides with it, jumps with it
    @Test
    void anEffectInAFrameIsDrawnAtOnceWhereItsFrameJumps() {
        ParticleFrame2D ground = new ParticleFrame2D();
        Entity mark = new Entity("mark");
        mark.add(new EffectDrift(0, 0, ground));
        world.add(mark);
        tick();
        ground.setPosition(0, 4);
        tick();
        frame(fixed / 2);
        assertEquals(2f, mark.drawPosition(drawn).y, 1e-4f, "between two updates");

        ground.teleport(0, -100);
        tick();
        frame(fixed / 2);
        assertEquals(-100f, mark.drawPosition(drawn).y, 1e-4f, "no slide across the screen");
    }

    @Test
    void anEntityAddedOrResetIsDrawnWithoutTrail() {
        Walker walker = new Walker("walker", 4, 0);
        world.add(walker);
        tick();
        walker.setPosition(100, 0);
        walker.resetInterpolation();
        frame(fixed / 2);
        assertEquals(100f, walker.drawPosition(drawn).x, "reset: drawn where it is");

        Entity late = new Entity("late").setBox(50, 0, 1, 1);
        tick();
        world.add(late);
        frame(fixed / 2);
        assertEquals(50f, late.drawPosition(drawn).x, "added: drawn where it is, not from the origin");
    }

    @Test
    void notInterpolatedOrOutsideOfAFrameTheEntityIsAtItsPosition() {
        Walker walker = new Walker("walker", 4, 0);
        world.add(walker);
        tick();
        frame(fixed / 2);
        walker.setInterpolated(false);
        assertEquals(4f, walker.drawPosition(drawn).x);
        walker.setInterpolated(true);
        assertEquals(2f, walker.drawPosition(drawn).x, 1e-4f);

        MainUtilsAccess.time().beginFrame(time, false);
        assertEquals(4f, walker.drawPosition(drawn).x, "the setting off");
        MainUtilsAccess.time().endFrame(time);
        assertEquals(4f, walker.drawPosition(drawn).x, "outside of a frame");
        assertEquals(1f, world.drawFraction());
    }

    // A fixed step of the game in a quarter slow motion: updated by hand every four ticks, drawn on between them
    @Test
    void aWorldUpdatedByHandInSlowMotionIsDrawnOnBetweenItsUpdates() {
        Walker walker = new Walker("walker", 4, 0);
        world.add(walker);
        clock.tick(fixed / 4);
        world.update(fixed);
        frame(0);
        float last = walker.drawPosition(drawn).x;
        for (int t = 1; t < 4; ++t) {
            frame(fixed / 4);
            float end = walker.drawPosition(drawn).x;
            assertTrue(end > last, "moving during tick " + t);
            clock.tick(fixed / 4);
            frame(0);
            assertEquals(end, walker.drawPosition(drawn).x, 1e-4f, "never back at tick " + t);
            last = end;
        }
        assertEquals(0.75f, world.drawFraction(), 1e-5f);
    }

    // Paused: the entities without body stay where they were drawn, as the bodies do
    @Test
    void aPauseFixesTheDrawingOfAnEntityWithoutBody() {
        Walker walker = new Walker("walker", 4, 0);
        world.add(walker);
        clock.tick(fixed / 2);
        world.update(fixed);
        clock.tick(fixed / 2);
        clock.setPaused(true);
        clock.tick(fixed);
        world.update();
        frame(fixed);
        assertEquals(0.5f, world.drawFraction(), 1e-5f, "not the state of the update");
        assertEquals(2f, walker.drawPosition(drawn).x, 1e-4f);
    }

    // Without body, with a body, carried: reading the place drawn allocates nothing
    @Test
    void drawPositionAllocatesNothing() {
        Walker walker = new Walker("walker", 4, 0);
        Entity box = new Entity("box").setBox(0, 0, 4, 4);
        box.add(new ArcadeBodyComponent(physics, EArcadeRole.ACTOR));
        Entity carried = new Entity("carried").setBox(0, 0, 2, 2);
        world.add(walker);
        world.add(box);
        world.add(carried);
        carried.attachTo(walker, 1, 1);
        tick();
        frame(fixed / 2);
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i) {
                walker.drawPosition(drawn);
                box.drawPosition(drawn);
                carried.drawPosition(drawn);
            }
        }, 2000);
    }
}
