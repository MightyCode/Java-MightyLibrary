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
 * The bodies drawn between the state before the steps of a tick and the current one, by the fraction of their world
 * (the time of the clock since that tick): halfway, in slow motion, paused, teleported, a passenger with its platform,
 * the setting off, a step taken early, even with time not stepped, two steps of a tick, without allocation.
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

    // A short tick takes its step a bit early: drawn from that tick, never before the state before the step
    @Test
    void aStepTakenEarlyIsDrawnFromItsTick() {
        ArcadeBody body = mover();
        tick(0.8f);
        assertEquals(10f, body.x(), 1e-4f, "the step taken early");

        frame(0);
        assertEquals(0f, world.drawFraction());
        assertEquals(0f, drawnX(body), 1e-4f);
        frame(fixed / 2);
        assertEquals(0.5f, world.drawFraction(), 1e-5f);
    }

    // Time not stepped yet left by a freeze or a slow motion: at full speed, the frames still move evenly
    @Test
    void atFullSpeedTheDrawingIsEvenWhateverTheTimeNotStepped() {
        ArcadeBody body = mover();
        tick(0.4f);
        assertEquals(0f, body.x(), "no step yet: 0.4 of a step not stepped");
        float last = Float.NaN;
        for (int t = 0; t < 4; ++t) {
            tick(1);
            for (int quarter = 0; quarter < 4; ++quarter) {
                frame(fixed * quarter / 4);
                float x = drawnX(body);
                if (!Float.isNaN(last))
                    assertEquals(2.5f, x - last, 1e-3f, "tick " + t + ", quarter " + quarter);
                last = x;
            }
        }
    }

    // A quarter speed: a step every four ticks, drawn without a jump nor a stop between them
    @Test
    void inAQuarterSlowMotionTheDrawingNeverStops() {
        ArcadeBody body = mover();
        while (body.x() == 0f)
            tick(0.25f);
        frame(0);
        float last = drawnX(body);
        for (int t = 0; t < 8; ++t) {
            frame(fixed / 4);
            float end = drawnX(body);
            assertTrue(end > last, "moving during tick " + t);
            tick(0.25f);
            frame(0);
            assertEquals(end, drawnX(body), 1e-3f, "no jump at the tick after tick " + t);
            last = drawnX(body);
        }
    }

    // Two steps of one tick (a high scale): drawn as one move from the state before the first
    @Test
    void theStepsOfATickAreDrawnAsOneMove() {
        ArcadeBody body = mover();
        tick(2);
        assertEquals(20f, body.x(), 1e-4f, "two steps");
        frame(0);
        assertEquals(0f, drawnX(body), 1e-4f);
        frame(fixed);
        assertEquals(10f, drawnX(body), 1e-3f);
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
