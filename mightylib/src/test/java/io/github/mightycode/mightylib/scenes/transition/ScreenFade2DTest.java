package io.github.mightycode.mightylib.scenes.transition;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.main.utils.GameTimeTestAccess;
import io.github.mightycode.mightylib.main.utils.internal.MainUtilsAccess;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningBehaviour;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningType;
import io.github.mightycode.mightylib.physics.tweenings.Tweening;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

// The opacity of a fade along its steps, its action, its wait, its clock (no GL: draw is not called)
@ExtendWith(BareEngineExtension.class)
class ScreenFade2DTest {
    private static final float EPSILON = 1e-5f;

    @Test
    void outCoveredThenInLinearly() {
        AtomicInteger covered = new AtomicInteger();
        ScreenFade2D fade = new ScreenFade2D().play(1f, 0.5f, covered::incrementAndGet);
        assertEquals(ScreenFade2D.EState.OUT, fade.state());
        assertEquals(0, fade.alpha(), EPSILON);

        fade.update(0.25f);
        assertEquals(0.25f, fade.alpha(), EPSILON);
        fade.update(0.5f);
        assertEquals(0.75f, fade.alpha(), EPSILON);
        assertEquals(0, covered.get());

        fade.update(0.25f);
        assertEquals(ScreenFade2D.EState.COVERED, fade.state());
        assertEquals(1, fade.alpha(), EPSILON);
        assertEquals(1, covered.get(), "called at the tick the screen is covered");

        // The tick after: the way back starts with this tick
        fade.update(0.25f);
        assertEquals(ScreenFade2D.EState.IN, fade.state());
        assertEquals(0.5f, fade.alpha(), EPSILON);
        fade.update(0.25f);
        assertEquals(ScreenFade2D.EState.IDLE, fade.state());
        assertEquals(0, fade.alpha(), EPSILON);
        assertFalse(fade.isPlaying());
        assertEquals(1, covered.get(), "called once");
    }

    @ParameterizedTest
    @EnumSource(ETweeningType.class)
    void everyCurveGoesFromNothingToCoveredAndBack(ETweeningType type) {
        ScreenFade2D fade = new ScreenFade2D().setCurve(type, ETweeningBehaviour.InOut).play(1f, 1f, null);

        fade.update(0.5f);
        float expected = Tweening.Evaluate(type, ETweeningBehaviour.InOut, 0.5f, 0, 1, 1);
        assertEquals(Math.max(0, Math.min(1, expected)), fade.alpha(), EPSILON, "halfway out");
        assertTrue(fade.alpha() >= 0 && fade.alpha() <= 1);

        fade.update(0.5f);
        assertEquals(1, fade.alpha(), EPSILON);
        fade.update(0.5f);
        assertEquals(Math.max(0, Math.min(1, 1 - expected)), fade.alpha(), EPSILON, "halfway back");
        fade.update(0.5f);
        assertEquals(0, fade.alpha(), EPSILON);
        assertEquals(ScreenFade2D.EState.IDLE, fade.state());
    }

    @Test
    void theWayBackWaitsWhileHeld() {
        AtomicBoolean loading = new AtomicBoolean(true);
        ScreenFade2D fade = new ScreenFade2D().holdWhile(loading::get).play(0.1f, 0.1f, null);

        fade.update(0.1f);
        for (int i = 0; i < 10; ++i)
            fade.update(1f);
        assertEquals(ScreenFade2D.EState.COVERED, fade.state());
        assertEquals(1, fade.alpha(), EPSILON);

        loading.set(false);
        fade.update(0.05f);
        assertEquals(ScreenFade2D.EState.IN, fade.state());
        assertEquals(0.5f, fade.alpha(), EPSILON);
    }

    @Test
    void playedDuringAFadeGoesOnFromTheCurrentOpacity() {
        AtomicInteger first = new AtomicInteger();
        AtomicInteger second = new AtomicInteger();
        ScreenFade2D fade = new ScreenFade2D().play(1f, 1f, first::incrementAndGet);
        fade.update(1f);
        fade.update(0.5f);
        assertEquals(0.5f, fade.alpha(), EPSILON, "halfway back");

        // From 0.5: half of the new 1 s remains
        fade.play(1f, 1f, second::incrementAndGet);
        assertEquals(ScreenFade2D.EState.OUT, fade.state());
        assertEquals(0.5f, fade.alpha(), EPSILON);
        fade.update(0.25f);
        assertEquals(0.75f, fade.alpha(), EPSILON);
        fade.update(0.25f);
        assertEquals(ScreenFade2D.EState.COVERED, fade.state());
        assertEquals(1, first.get());
        assertEquals(1, second.get());

        // Played again once covered: its action at the next tick
        AtomicInteger third = new AtomicInteger();
        fade.play(1f, 1f, third::incrementAndGet);
        fade.update(0.01f);
        assertEquals(1, third.get());
    }

    @Test
    void cancelStopsAtOnceWithoutTheAction() {
        AtomicInteger covered = new AtomicInteger();
        ScreenFade2D fade = new ScreenFade2D().play(1f, 1f, covered::incrementAndGet);
        fade.update(0.5f);

        fade.cancel();
        assertEquals(ScreenFade2D.EState.IDLE, fade.state());
        assertEquals(0, fade.alpha(), EPSILON);
        fade.update(1f);
        assertEquals(0, covered.get());
    }

    @Test
    void zeroDurationsCoverAndUncoverAtTheNextTicks() {
        AtomicInteger covered = new AtomicInteger();
        ScreenFade2D fade = new ScreenFade2D().play(0, 0, covered::incrementAndGet);
        fade.update(0);
        assertEquals(1, covered.get());
        assertEquals(1, fade.alpha(), EPSILON);
        fade.update(0);
        assertEquals(ScreenFade2D.EState.IDLE, fade.state());
        assertThrows(IllegalArgumentException.class, () -> fade.play(-1, 0, null));
    }

    @Test
    void theRealClockGoesOnWhileTheGameIsPaused() {
        GameTime time = Engine.current().time();
        AtomicLong now = new AtomicLong();
        GameTimeTestAccess.setClock(time, now::get);
        try {
            MainUtilsAccess.time().tick(time);
            time.game().pause();
            ScreenFade2D real = new ScreenFade2D().play(1f, 1f, null);
            ScreenFade2D game = new ScreenFade2D().setClock(time.game()).play(1f, 1f, null);

            now.addAndGet(Math.round(time.fixedDeltaTime() * 1e9));
            MainUtilsAccess.time().tick(time);
            real.update();
            game.update();

            assertEquals(time.fixedDeltaTime(), real.alpha(), 1e-4f, "the real clock moved");
            assertEquals(0, game.alpha(), EPSILON, "the paused clock did not");
        } finally {
            time.game().resume();
            MainUtilsAccess.time().endFrame(time);
            GameTimeTestAccess.setClock(time, System::nanoTime);
        }
    }

    // 50 ticks of 0.02f are 0.99999998 seconds
    @Test
    void aRoundDurationIsCoveredAtItsLastTick() {
        AtomicInteger covered = new AtomicInteger();
        ScreenFade2D fade = new ScreenFade2D().play(1f, 1f, covered::incrementAndGet);
        for (int i = 0; i < 49; ++i)
            fade.update(0.02f);
        assertEquals(0, covered.get());
        fade.update(0.02f);
        assertEquals(1, covered.get());
        for (int i = 0; i < 50; ++i)
            fade.update(0.02f);
        assertFalse(fade.isPlaying());
    }
}
