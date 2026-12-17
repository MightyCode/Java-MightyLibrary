package io.github.mightycode.mightylib.physics.arcade;

import io.github.mightycode.mightylib.Allocations;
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

import static org.junit.jupiter.api.Assertions.*;

/*
 * The bodies drawn between the state before the last step and the current one, by the fraction of their world (the
 * time not stepped yet and the time of the clock since its tick): halfway, in slow motion, paused, teleported,
 * a passenger with its platform, the setting off, a step taken early, without allocation.
 */
@ExtendWith(BareEngineExtension.class)
class ArcadeInterpolationTest {
    // 10 pixels per step at 60 ticks per second
    private static final float SPEED = 600f;

    private float fixed;
    private GameTime time;
    private final ManualClock clock = new ManualClock();
    private ArcadeWorld2D world;
    private final Vector2f drawn = new Vector2f();

    @BeforeEach
    void setUp() {
        time = Engine.current().time();
        fixed = time.fixedDeltaTime();
        world = new ArcadeWorld2D().setClock(clock);
    }

    @AfterEach
    void endFrame() {
        MainUtilsAccess.time().endFrame(time);
    }

    private ArcadeBody mover() {
        return world.createActor(0, 0, 4, 4).setGravityScale(0).setVelocity(SPEED, 0);
    }

    // One tick of the clock at this scale, then its steps
    private void tick(float scale) {
        clock.tick(fixed * scale);
        world.step();
    }

    // A frame drawn so long after the tick, in time of the clock
    private void frame(float since) {
        clock.setSinceAdvance(since);
        MainUtilsAccess.time().beginFrame(time, true);
    }

    private float drawnX(ArcadeBody body) {
        return body.drawPosition(drawn).x;
    }

    @Test
    void halfwayThroughAStepTheBodyIsDrawnHalfway() {
        ArcadeBody body = mover();
        tick(1);
        assertEquals(10f, body.x(), 1e-4f);

        frame(0);
        assertEquals(0f, drawnX(body), 1e-4f, "the state before the step, just after the tick");
        frame(fixed / 2);
        assertEquals(0.5f, world.drawFraction(), 1e-5f);
        assertEquals(5f, drawnX(body), 1e-4f);
        assertEquals(10f, body.x(), 1e-4f, "the rules read the position of the tick");
    }

    // Half speed: a step every two ticks, the fraction goes on between them
    @Test
    void inSlowMotionTheFractionGoesOnBetweenTheSteps() {
        ArcadeBody body = mover();
        tick(0.5f);
        tick(0.5f);
        assertEquals(10f, body.x(), 1e-4f, "one step in two ticks");

        frame(0);
        assertEquals(0f, world.drawFraction(), 1e-5f);
        frame(fixed / 4);
        assertEquals(0.25f, world.drawFraction(), 1e-5f);

        tick(0.5f);
        assertEquals(10f, body.x(), 1e-4f, "no step at this tick");
        frame(0);
        assertEquals(0.5f, world.drawFraction(), 1e-5f, "on from where the last frame was");
        assertEquals(5f, drawnX(body), 1e-4f);
        frame(fixed / 4);
        assertEquals(7.5f, drawnX(body), 1e-4f);
    }

    @Test
    void aPauseFixesTheDrawing() {
        ArcadeBody body = mover();
        tick(0.5f);
        tick(0.5f);
        tick(0.5f);
        clock.setPaused(true);
        tick(1);
        frame(fixed);
        float paused = drawnX(body);
        frame(fixed / 2);
        assertEquals(paused, drawnX(body), "the same at every frame of the pause");
        assertEquals(5f, paused, 1e-4f);
    }

    @Test
    void aTeleportIsDrawnAtOnce() {
        ArcadeBody body = mover();
        tick(1);
        body.setPosition(100, 0);
        frame(0);
        assertEquals(100f, drawnX(body), "no trail from where it was");

        ArcadeBody other = mover();
        tick(1);
        world.remove(other);
        other.setVelocity(0, 0);
        world.add(other);
        frame(0);
        assertEquals(other.x(), drawnX(other), "put back: drawn where it is");
    }

    // The passenger and its platform: the same fraction, they are drawn together
    @Test
    void aPassengerIsDrawnWithItsPlatform() {
        world.setGravity(0, 1000);
        ArcadeBody platform = world.createKinematic(0, 20, 32, 4);
        ArcadeBody passenger = world.createActor(8, 14, 4, 6);
        for (int i = 0; i < 5; ++i)
            tick(1);
        assertSame(platform, passenger.ground());

        platform.setVelocity(SPEED, 0);
        tick(1);
        tick(1);
        frame(fixed / 3);
        float platformX = drawnX(platform);
        assertEquals(passenger.x() - platform.x(), drawnX(passenger) - platformX, 1e-4f);
        assertNotEquals(platform.x(), platformX, "between two steps");
    }

    @Test
    void offOrOutsideOfAFrameTheStateOfTheTickIsDrawn() {
        ArcadeBody body = mover();
        tick(1);
        clock.setSinceAdvance(fixed / 2);
        MainUtilsAccess.time().beginFrame(time, false);
        assertEquals(1f, world.drawFraction());
        assertEquals(body.x(), drawnX(body));

        MainUtilsAccess.time().endFrame(time);
        assertEquals(body.x(), drawnX(body), "outside of a frame");
    }

    // A short tick takes its step a bit early: the fraction waits at 0 for the part taken early, never below
    @Test
    void afterAStepTakenEarlyTheFractionIsNeverNegative() {
        ArcadeBody body = mover();
        tick(0.8f);
        assertEquals(10f, body.x(), 1e-4f, "the step taken early");

        frame(0);
        assertEquals(0f, world.drawFraction());
        assertEquals(0f, drawnX(body), 1e-4f, "never drawn before the state before the step");
        frame(fixed / 2);
        assertEquals(0.3f, world.drawFraction(), 1e-5f);
    }

    @Test
    void drawingAllocatesNothing() {
        ArcadeBody body = mover();
        tick(1);
        frame(fixed / 2);
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i) {
                body.drawPosition(drawn);
                world.drawFraction();
            }
        }, 2000);
    }
}
