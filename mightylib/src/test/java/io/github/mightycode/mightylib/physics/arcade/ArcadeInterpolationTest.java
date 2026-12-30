package io.github.mightycode.mightylib.physics.arcade;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.main.utils.GameTimeTestAccess;
import io.github.mightycode.mightylib.main.utils.ManualClock;
import io.github.mightycode.mightylib.main.utils.internal.MainUtilsAccess;
import io.github.mightycode.mightylib.utils.math.geometry.ITarget2D;
import org.joml.Vector2f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

/*
 * The bodies drawn between the state before the steps of a tick and the current one, by the fraction of their world
 * (the time of the clock since that tick): halfway, in slow motion, paused, teleported, a passenger with its platform,
 * the setting off, a step taken early, even with time not stepped, two steps of a tick, a scale without a steady
 * count of steps, without allocation; the position a camera follows tick after tick, even in a slow motion.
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

    // The world on the time of the game, whose source is moved by hand: the engine weighs the ticks of its clock
    private void followTheGame(AtomicLong now) {
        GameTimeTestAccess.setClock(time, now::get);
        world.setClock(time.game());
    }

    // The place of the body at each quarter of the next ticks, at this scale from the first of them (set by its rules:
    // its frames and the next tick follow it)
    private float[] quarters(AtomicLong now, ArcadeBody body, float scale, int ticks) {
        long quarter = Math.round(fixed * 1e9 / 4);
        float[] places = new float[ticks * 4];
        for (int i = 0; i < places.length; ++i) {
            if (i % 4 == 0) {
                MainUtilsAccess.time().tick(time);
                world.step();
                time.game().setScale(scale);
            }
            MainUtilsAccess.time().beginFrame(time, true);
            places[i] = drawnX(body);
            now.addAndGet(quarter);
        }
        return places;
    }

    // A speed that gives 1, 1, 1, 1 then 0 steps per tick, or 1 then 2: the frames move evenly all the same, at the
    // speed of the clock; changing it never draws the body backward nor jumping
    @ParameterizedTest
    @ValueSource(floats = {0.8f, 0.3f, 0.75f, 0.97f, 1.5f})
    void aScaleWithoutASteadyCountOfStepsIsDrawnEvenly(float scale) {
        AtomicLong now = new AtomicLong();
        try {
            followTheGame(now);
            ArcadeBody body = mover();
            float[] before = quarters(now, body, 1f, 5);
            float[] slowed = quarters(now, body, scale, 40);
            float[] after = quarters(now, body, 1f, 12);

            float even = 2.5f * scale;
            // Once the bodies, shown further at the normal speed, are at the constant delay (a few ticks)
            for (int i = 28; i < slowed.length; ++i)
                assertEquals(even, slowed[i] - slowed[i - 1], 0.01f, "frame " + i);
            for (int i = after.length - 16; i < after.length; ++i)
                assertEquals(2.5f, after[i] - after[i - 1], 0.01f, "back to the normal speed, frame " + i);

            float last = before[before.length - 1];
            float fastest = 2.5f * Math.max(scale, 1f) * 2.1f;
            for (float[] places : new float[][] {slowed, after}) {
                for (float place : places) {
                    assertTrue(place >= last - 1e-3f, "never back: " + last + " then " + place);
                    assertTrue(place - last <= fastest, "no jump: " + last + " then " + place);
                    last = place;
                }
            }
            assertTrue(last <= body.x(), "never past the state of the last step");
        } finally {
            time.game().setScale(1f);
            GameTimeTestAccess.setClock(time, System::nanoTime);
        }
    }

    // At such a speed: held in a pause, a teleport drawn at once, the state of the step out of a frame
    @Test
    void anUnevenScaleKeepsThePauseAndTheTeleport() {
        AtomicLong now = new AtomicLong();
        try {
            followTheGame(now);
            ArcadeBody body = mover();
            quarters(now, body, 0.8f, 10);
            time.game().pause();
            float[] paused = quarters(now, body, 0.8f, 3);
            for (float place : paused)
                assertEquals(paused[0], place);
            time.game().resume();

            body.setPosition(500, 0);
            MainUtilsAccess.time().beginFrame(time, true);
            assertEquals(500f, drawnX(body));
            quarters(now, body, 0.8f, 3);
            MainUtilsAccess.time().endFrame(time);
            assertEquals(body.x(), drawnX(body));
        } finally {
            time.game().setScale(1f);
            GameTimeTestAccess.setClock(time, System::nanoTime);
        }
    }

    // The clock cut its time until now, evenly or not; then the game steps the world itself, once per tick
    @ParameterizedTest
    @ValueSource(floats = {1f, 0.8f})
    void aWorldTheGameStepsFromNowOnIsDrawnFromItsLastStep(float scale) {
        AtomicLong now = new AtomicLong();
        try {
            followTheGame(now);
            ArcadeBody body = mover();
            quarters(now, body, scale, 10);
            time.game().setScale(1f);
            for (int i = 0; i < 3; ++i) {
                MainUtilsAccess.time().tick(time);
                float before = body.x();
                world.step(fixed);
                MainUtilsAccess.time().beginFrame(time, true);
                assertEquals(before, drawnX(body), 1e-3f, "tick " + i);
                now.addAndGet(Math.round(fixed * 1e9 / 2));
                MainUtilsAccess.time().beginFrame(time, true);
                assertEquals(before + 5f, drawnX(body), 0.01f, "halfway through the tick " + i);
                now.addAndGet(Math.round(fixed * 1e9 / 2));
            }
        } finally {
            time.game().setScale(1f);
            GameTimeTestAccess.setClock(time, System::nanoTime);
        }
    }

    // What a camera follows at each tick: the position at the normal speed, an even move in a slow motion where the
    // steps come every two ticks or without rhythm, held in a pause
    @ParameterizedTest
    @ValueSource(floats = {1f, 0.5f, 0.25f, 0.8f, 0.3f})
    void theSteadyPositionMovesOnEvenlyAtEachTick(float scale) {
        AtomicLong now = new AtomicLong();
        followTheGame(now);
        time.game().setScale(scale);
        long tickNanos = Math.round(fixed * 1e9);
        ArcadeBody body = mover();
        Vector2f steady = new Vector2f();
        float last = Float.NaN;
        for (int t = 1; t <= 60; ++t) {
            now.addAndGet(tickNanos);
            MainUtilsAccess.time().tick(time);
            world.step();
            float x = body.steadyPosition(steady).x;
            if (scale == 1f)
                assertEquals(body.x(), x, 0f, "the position at the normal speed");
            if (t > 20)
                assertEquals(10f * scale, x - last, 0.02f, "move at tick " + t);
            last = x;
        }
        // Where the last frame of the tick shows it
        now.addAndGet(tickNanos - 1000);
        MainUtilsAccess.time().beginFrame(time, true);
        assertEquals(last, drawnX(body), 0.02f);
        MainUtilsAccess.time().endFrame(time);

        time.game().pause();
        now.addAndGet(1000);
        MainUtilsAccess.time().tick(time);
        world.step();
        assertEquals(last, body.steadyPosition(steady).x, 0f, "held in a pause");
        world.setClock(time.game());
        assertEquals(body.x(), body.steadyPosition(steady).x, 0f, "another clock: nothing left of the time before");
        body.setPosition(500, 0);
        assertEquals(500f, body.steadyPosition(steady).x, 1e-3f, "a teleport at once");
    }

    // Its center, read three ways
    @Test
    void theCenterTargetIsTheMiddleOfTheBody() {
        ArcadeBody body = mover();
        ITarget2D target = body.centerTarget();
        Vector2f out = new Vector2f();
        tick(1);
        target.position(out);
        assertEquals(12f, out.x, 1e-4f);
        assertEquals(2f, out.y, 1e-4f);
        target.steadyPosition(out);
        assertEquals(12f, out.x, 1e-4f);
        frame(fixed / 2);
        target.drawPosition(out);
        assertEquals(7f, out.x, 1e-3f);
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
