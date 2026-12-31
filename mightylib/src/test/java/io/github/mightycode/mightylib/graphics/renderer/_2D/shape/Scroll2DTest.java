package io.github.mightycode.mightylib.graphics.renderer._2D.shape;

import io.github.mightycode.mightylib.graphics.particles.ParticleFrame2D;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.utils.Clock;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.main.utils.GameTimeTestAccess;
import io.github.mightycode.mightylib.main.utils.internal.MainUtilsAccess;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

// A scroll moved by the ticks of its clock, drawn between two ticks, and the frames of particles it drives
@ExtendWith(BareEngineExtension.class)
class Scroll2DTest {
    private static final double EPSILON = 1e-6;

    private final AtomicLong now = new AtomicLong();
    private GameTime time;
    private long tickNanos;
    // The distance of a tick at a speed of 1
    private double step;

    @BeforeEach
    void setUp() {
        time = Engine.current().time();
        GameTimeTestAccess.setClock(time, now::get);
        tickNanos = Math.round(time.fixedDeltaTime() * 1e9);
        // As the clock counts it, rounded to the nanosecond
        step = tickNanos / 1e9f;
    }

    @AfterEach
    void tearDown() {
        MainUtilsAccess.time().endFrame(time);
        GameTimeTestAccess.setClock(time, System::nanoTime);
    }

    private void ticks(Scroll2D scroll, int count) {
        ticks(scroll, count, tickNanos);
    }

    private void ticks(Scroll2D scroll, int count, long nanos) {
        for (int i = 0; i < count; ++i) {
            now.addAndGet(nanos);
            MainUtilsAccess.time().tick(time);
            scroll.update();
        }
    }

    private static void assertOffset(double x, double y, Scroll2D scroll) {
        assertEquals(x, scroll.x(), EPSILON);
        assertEquals(y, scroll.y(), EPSILON);
    }

    @Test
    void movesAtItsSpeedFromTheNextTick() {
        Scroll2D scroll = new Scroll2D().setSpeed(60, -30);
        assertOffset(0, 0, scroll);
        ticks(scroll, 10);
        assertOffset(600 * step, -300 * step, scroll);
        scroll.setSpeed(0, 0);
        ticks(scroll, 5);
        assertOffset(600 * step, -300 * step, scroll);
    }

    @Test
    void stillInAPauseOrAFreezeSlowerInASlowMotion() {
        Scroll2D scroll = new Scroll2D().setSpeed(60, 0);
        ticks(scroll, 2);
        double before = scroll.x();

        time.game().pause();
        ticks(scroll, 5);
        assertEquals(before, scroll.x());
        time.game().resume();

        time.game().setScale(0.5f);
        ticks(scroll, 4);
        assertEquals(before + 4 * 60 * step / 2, scroll.x(), 1e-4);
        time.game().setScale(1f);

        before = scroll.x();
        time.game().freeze(10);
        ticks(scroll, 5);
        assertEquals(before, scroll.x());
    }

    // A slow machine: as far as what the worlds move by the delta of the same clock, the cap of a tick included
    @Test
    void movesByTheTimeOfTheTicksHoweverLong() {
        Scroll2D scroll = new Scroll2D().setSpeed(60, 0);
        double start = time.game().now();
        ticks(scroll, 5, tickNanos * 3);
        assertEquals(5 * 3 * 60 * step, scroll.x(), 1e-4);
        ticks(scroll, 5, tickNanos / 2);
        assertEquals((5 * 3 + 2.5) * 60 * step, scroll.x(), 1e-4);

        ticks(scroll, 1, 10_000_000_000L);
        assertEquals((time.game().now() - start) * 60, scroll.x(), 1e-4, "a hiccup, the game capped");

        // Drawn between the two ends of the long tick
        double before = scroll.x();
        ticks(scroll, 1, tickNanos * 3);
        now.addAndGet(tickNanos * 3 / 2);
        MainUtilsAccess.time().beginFrame(time, true);
        assertEquals(before + 1.5 * 60 * step, scroll.x(), 1e-4);
    }

    // Its own clock paused: the scroll alone stops; the real clock goes on in a pause of the game
    @Test
    void movesAtThePaceOfItsClock() {
        Clock world = time.game().child();
        Scroll2D scroll = new Scroll2D().setSpeed(60, 0).setClock(world);
        assertSame(world, scroll.clock());
        world.pause();
        ticks(scroll, 5);
        assertOffset(0, 0, scroll);
        world.resume();
        ticks(scroll, 5);
        assertOffset(300 * step, 0, scroll);

        Scroll2D menu = new Scroll2D().setSpeed(60, 0).setClock(time.real());
        time.game().pause();
        ticks(menu, 5);
        assertOffset(300 * step, 0, menu);
        assertThrows(NullPointerException.class, () -> menu.setClock(null));
    }

    @Test
    void drawnBetweenTheLastTwoTicksDuringAFrame() {
        Scroll2D scroll = new Scroll2D().setSpeed(60, 120);
        ticks(scroll, 3);
        now.addAndGet(tickNanos / 4);
        MainUtilsAccess.time().beginFrame(time, true);
        assertEquals(2.25 * 60 * step, scroll.x(), 1e-4);
        assertEquals(2.25 * 120 * step, scroll.y(), 1e-4);
        // Jumped: there at once
        scroll.setOffset(500, -20);
        assertOffset(500, -20, scroll);
        MainUtilsAccess.time().endFrame(time);

        // The state of the tick out of a frame, and in a frame that does not interpolate: this tick lasts the time of
        // the frame above too
        ticks(scroll, 1);
        assertOffset(500 + 1.25 * 60 * step, -20 + 1.25 * 120 * step, scroll);
        MainUtilsAccess.time().beginFrame(time, false);
        assertOffset(500 + 1.25 * 60 * step, -20 + 1.25 * 120 * step, scroll);
    }

    // In a pause, the frames stay where the last one before it was, as the bodies and the entities of a world
    @Test
    void aFrameInAPauseDoesNotMove() {
        Scroll2D scroll = new Scroll2D().setSpeed(60, 0);
        ticks(scroll, 3);
        time.game().pause();
        ticks(scroll, 1);
        for (int quarter = 0; quarter < 4; ++quarter) {
            now.addAndGet(tickNanos / 5);
            MainUtilsAccess.time().beginFrame(time, true);
            assertOffset(120 * step, 0, scroll);
            MainUtilsAccess.time().endFrame(time);
        }
    }

    // Ten hours at 60 ticks per second: the place in the image is still right to the thousandth of a pixel
    @Test
    void exactAfterTenHours() {
        int ticks = 10 * 3600 * 60;
        Scroll2D scroll = new Scroll2D().setSpeed(87, 0);
        ticks(scroll, ticks);
        double distance = 87 * step * ticks;
        assertTrue(distance > 3_000_000);
        assertEquals(RepeatedImageRenderer.DrawnOffset(distance, 48, false),
                RepeatedImageRenderer.DrawnOffset(scroll.x(), 48, false), 1e-3);
    }

    @Test
    void drivesFramesOfParticles() {
        Scroll2D scroll = new Scroll2D().setSpeed(60, 30).setOffset(8, 4);
        ParticleFrame2D marks = new ParticleFrame2D(), smoke = new ParticleFrame2D().setPosition(-3, -3);
        // The same frame twice: driven once, released once
        scroll.drive(marks).drive(marks).drive(smoke);
        assertEquals(8, marks.x());
        assertEquals(4, smoke.y());

        ticks(scroll, 3);
        assertEquals((float) scroll.x(), marks.x());
        assertEquals((float) scroll.y(), marks.y());
        assertEquals(marks.x(), smoke.x());

        scroll.release(marks);
        float left = marks.x();
        scroll.setOffset(-50, 0);
        assertEquals(left, marks.x(), "released");
        assertEquals(-50, smoke.x());

        scroll.unload();
        ticks(scroll, 1);
        assertEquals(-50, smoke.x(), "let go by the unload");
    }

    @Test
    void refusesWhatIsNotFinite() {
        Scroll2D scroll = new Scroll2D();
        assertThrows(IllegalArgumentException.class, () -> scroll.setSpeed(Float.NaN, 0));
        assertThrows(IllegalArgumentException.class, () -> scroll.setSpeed(0, Float.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class, () -> scroll.setOffset(Double.NaN, 0));
        assertThrows(NullPointerException.class, () -> scroll.drive(null));
        assertOffset(0, 0, scroll);
    }
}
