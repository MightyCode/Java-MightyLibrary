package io.github.mightycode.mightylib.main.utils;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.utils.internal.MainUtilsAccess;
import io.github.mightycode.mightylib.physics.tweenings.type.FloatTweening;
import org.joml.Vector2f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

/*
 * A value and a point moved by the game, drawn between their two last ticks: halfway, the last set of a tick, a tick
 * without set, a jump, a pause and the real clock, a tweening, a clock of the game that does not measure its frames.
 */
@ExtendWith(BareEngineExtension.class)
class DrawnValueTest {
    private static final float EPSILON = 1e-4f;

    private final AtomicLong now = new AtomicLong();
    private GameTime time;
    private long tickNanos;

    @BeforeEach
    void setUp() {
        time = Engine.current().time();
        GameTimeTestAccess.setClock(time, now::get);
        tickNanos = Math.round(time.fixedDeltaTime() * 1e9);
    }

    @AfterEach
    void tearDown() {
        time.game().resumeAll();
        time.game().setScale(1f);
        MainUtilsAccess.time().endFrame(time);
        GameTimeTestAccess.setClock(time, System::nanoTime);
    }

    private void tick() {
        now.addAndGet(tickNanos);
        MainUtilsAccess.time().tick(time);
    }

    // A frame drawn a part of a tick later than now
    private void frame(double part) {
        now.addAndGet(Math.round(tickNanos * part));
        MainUtilsAccess.time().beginFrame(time, true);
    }

    @Test
    void drawnBetweenTheValuesOfTheLastTwoTicks() {
        DrawnValue value = new DrawnValue(10);
        assertEquals(10f, value.drawn());
        tick();
        value.set(15);
        value.set(20);
        assertEquals(20f, value.drawn(), "out of a frame: the value of the tick");
        frame(0.25);
        assertEquals(12.5f, value.drawn(), EPSILON, "from the tick before, whatever was set in between");
        assertEquals(20.0, value.value());
        frame(0.5);
        assertEquals(17.5f, value.drawn(), EPSILON);
    }

    @Test
    void stillOnceATickPassedWithoutSet() {
        DrawnValue value = new DrawnValue(0);
        tick();
        value.set(10);
        tick();
        frame(0.1);
        assertEquals(10f, value.drawn());
    }

    @Test
    void aJumpIsDrawnAtOnce() {
        DrawnValue value = new DrawnValue(0);
        tick();
        value.set(10);
        value.jumpTo(50);
        frame(0.1);
        assertEquals(50f, value.drawn());
    }

    @Test
    void heldInAPauseUnlessItsClockGoesOn() {
        DrawnValue world = new DrawnValue(0);
        DrawnValue menu = new DrawnValue(0).setClock(time.real());
        tick();
        world.set(10);
        time.game().pause();
        frame(0.5);
        assertEquals(0f, world.drawn(), "where the last frame before the pause was");
        tick();
        world.set(30);
        menu.set(8);
        // Half of this tick, which lasted one and a half since the frame above
        frame(0.75);
        assertEquals(30f, world.drawn(), "set in the pause: at once");
        assertEquals(4f, menu.drawn(), EPSILON);
        assertThrows(NullPointerException.class, () -> menu.setClock(null));
    }

    @Test
    void aTweeningIsDrawnBetweenItsTicks() {
        FloatTweening tweening = new FloatTweening();
        tweening.initTwoValue(10 * time.fixedDeltaTime(), 0f, 100f);
        DrawnValue value = new DrawnValue(tweening.value());
        for (int i = 0; i < 3; ++i) {
            tick();
            tweening.update();
            value.set(tweening.value());
        }
        frame(0.5);
        assertEquals(25f, value.drawn(), 1e-2f);
    }

    @Test
    void aPointIsAValuePerAxis() {
        DrawnPoint2D point = new DrawnPoint2D(1, 2);
        Vector2f out = new Vector2f();
        tick();
        point.set(new Vector2f(3, 6));
        frame(0.5);
        point.drawPosition(out);
        assertEquals(2f, out.x, EPSILON);
        assertEquals(4f, out.y, EPSILON);
        point.position(out);
        assertEquals(new Vector2f(3, 6), out);
        point.jumpTo(9, 9);
        point.drawPosition(out);
        assertEquals(new Vector2f(9, 9), out);
    }

    // A replay moved by the game at half speed, which says nothing of its frames
    @Test
    void aClockOfTheGameIsMeasuredAtThePaceOfItsLastTick() {
        class Replay implements IClock {
            private double now;
            private boolean paused;

            @Override public float delta() { return paused ? 0 : time.fixedDeltaTime() / 2; }
            @Override public double now() { return now; }
            @Override public float scale() { return 1; }
            @Override public boolean isPaused() { return paused; }
            @Override public boolean isFrozen() { return false; }
        }

        Replay replay = new Replay();
        DrawnValue value = new DrawnValue(0).setClock(replay);
        tick();
        replay.now += replay.delta();
        value.set(10);
        assertEquals(0f, replay.sinceAdvance(), "out of a frame");
        frame(0.5);
        assertEquals(time.fixedDeltaTime() / 4, replay.sinceAdvance(), 1e-6f);
        assertEquals(5f, value.drawn(), 1e-3f);
        replay.paused = true;
        assertEquals(0f, replay.sinceAdvance());
    }

    @Test
    void allocatesNothing() {
        DrawnPoint2D point = new DrawnPoint2D(0, 0);
        Vector2f out = new Vector2f();
        tick();
        frame(0.5);
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i) {
                point.set(i, i);
                point.drawPosition(out);
            }
        }, 2000);
    }
}
