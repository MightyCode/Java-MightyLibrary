package io.github.mightycode.mightylib.graphics.renderer._2D;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.graphics.renderer.IFlashable;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningBehaviour;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningType;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// The flash of a sprite over time, without GL: a flash of a duration, blinks, the fade, what is drawn
class SpriteFlashTest {
    private static final float TICK = 1f / 60f;
    private static final Color4f WHITE = new Color4f(1f, 1f, 1f, 1f);
    private static final Color4f RED = new Color4f(1f, 0f, 0f, 1f);

    private final SpriteFlash flash = new SpriteFlash();

    // What a renderer was given last
    private static final class Target implements IFlashable {
        final Color4f color = new Color4f(0f, 0f, 0f, 1f);
        float amount = -1f;
        int cleared;

        @Override
        public void setFlash(Color4f color, float amount) {
            this.color.set(color);
            this.amount = amount;
        }

        @Override
        public void clearFlash() {
            amount = 0f;
            ++cleared;
        }
    }

    private void ticks(int count) {
        for (int i = 0; i < count; ++i)
            flash.update(TICK);
    }

    @Test
    void nothingFlashesAtFirst() {
        ticks(3);
        assertFalse(flash.isActive());
        assertEquals(0f, flash.amount());
    }

    // 0.1 s: 6 ticks of 1/60 s, 5 of 1/50 s (whose sum in floats is under 0.1)
    @Test
    void aFlashEndsAtTheTickOfItsDuration() {
        flash.play(WHITE, 0.1f);
        assertEquals(1f, flash.amount(), "from its start, before any update");
        ticks(5);
        assertTrue(flash.isActive());
        assertEquals(1f, flash.amount());
        ticks(1);
        assertFalse(flash.isActive());
        assertEquals(0f, flash.amount());

        flash.play(WHITE, 0.1f);
        for (int i = 0; i < 4; ++i)
            flash.update(0.02f);
        assertTrue(flash.isActive());
        flash.update(0.02f);
        assertFalse(flash.isActive());
    }

    @Test
    void fourBlinksInOneSecond() {
        flash.blink(RED, 0.25f);
        assertEquals(1f, flash.amount(), "colored for the first half of the first blink");
        int blinks = 1;
        boolean was = true;
        for (int tick = 1; tick < 60; ++tick) {
            ticks(1);
            boolean colored = flash.amount() > 0f;
            if (colored && !was)
                ++blinks;
            was = colored;
        }
        assertEquals(4, blinks);
        assertTrue(flash.isActive(), "until stop");
        flash.stop();
        assertFalse(flash.isActive());
        assertEquals(0f, flash.amount());
    }

    // The second half of a blink is normal, the flash still going on; its half is a tick of the first one or not,
    // never both (0.2 s: 6 ticks colored, 6 normal)
    @Test
    void theSecondHalfOfABlinkIsNormal() {
        flash.blink(RED, 0.2f);
        StringBuilder seen = new StringBuilder();
        for (int tick = 0; tick < 24; ++tick) {
            seen.append(flash.amount() > 0f ? 'X' : '.');
            assertTrue(flash.isActive());
            ticks(1);
        }
        assertEquals("XXXXXX......XXXXXX......", seen.toString());
    }

    @Test
    void theBlinksOfADurationEndWithIt() {
        flash.blink(RED, 0.2f, 0.5f);
        ticks(29);
        assertTrue(flash.isActive());
        assertEquals(1f, flash.amount(), "the third blink");
        ticks(1);
        assertFalse(flash.isActive());
        assertEquals(0f, flash.amount());
    }

    @Test
    void aNewBlinkBeginsAtItsColoredHalf() {
        flash.blink(RED, 0.2f);
        ticks(8);
        assertEquals(0f, flash.amount());
        flash.blink(RED, 0.2f);
        assertEquals(1f, flash.amount());
    }

    @Test
    void aFlashReplacesTheOneGoingOn() {
        flash.blink(RED, 0.2f);
        ticks(8);
        flash.play(WHITE, 0.1f);
        assertEquals(1f, flash.amount());
        assertEquals(WHITE, flash.color());
        ticks(6);
        assertFalse(flash.isActive(), "the blinks do not come back");

        flash.play(WHITE, 5f);
        flash.blink(RED, 0.2f, 0.1f);
        assertEquals(RED, flash.color());
        ticks(6);
        assertFalse(flash.isActive());
    }

    // From 1 to 0 over the duration, never out of them (Back goes past both); the blinks do not fade
    @Test
    void theCurveFadesTheFlash() {
        assertSame(flash, flash.setCurve(ETweeningType.Linear, ETweeningBehaviour.In));
        flash.play(WHITE, 0.5f);
        assertEquals(1f, flash.amount(), 1e-6f);
        flash.update(0.125f);
        assertEquals(0.75f, flash.amount(), 1e-6f);
        flash.update(0.25f);
        assertEquals(0.25f, flash.amount(), 1e-6f);
        flash.update(0.125f);
        assertEquals(0f, flash.amount());
        assertFalse(flash.isActive());

        flash.setCurve(ETweeningType.Quadratic, ETweeningBehaviour.In);
        flash.play(WHITE, 1f);
        flash.update(0.5f);
        assertEquals(0.75f, flash.amount(), 1e-6f);

        for (ETweeningType type : ETweeningType.values()) {
            for (ETweeningBehaviour behaviour : ETweeningBehaviour.values()) {
                flash.setCurve(type, behaviour);
                flash.play(WHITE, 1f);
                for (int tick = 0; tick < 60; ++tick) {
                    assertTrue(flash.amount() >= 0f && flash.amount() <= 1f, type + " " + behaviour);
                    ticks(1);
                }
            }
        }

        flash.blink(RED, 0.2f);
        ticks(3);
        assertEquals(1f, flash.amount());
        flash.setCurve(null, null);
        flash.play(WHITE, 1f);
        ticks(30);
        assertEquals(1f, flash.amount(), "no fade again");
        assertThrows(NullPointerException.class, () -> flash.setCurve(ETweeningType.Linear, null));
    }

    // Refused, the flash going on kept
    @Test
    void theTimesAreMoreThanZero() {
        flash.play(WHITE, 1f);
        for (float refused : new float[]{0f, -1f, Float.NaN, Float.POSITIVE_INFINITY}) {
            assertThrows(IllegalArgumentException.class, () -> flash.play(RED, refused));
            assertThrows(IllegalArgumentException.class, () -> flash.blink(RED, refused));
            assertThrows(IllegalArgumentException.class, () -> flash.blink(RED, refused, 1f));
            assertThrows(IllegalArgumentException.class, () -> flash.blink(RED, 1f, refused));
        }
        assertThrows(NullPointerException.class, () -> flash.play(null, 1f));
        assertTrue(flash.isActive());
        assertEquals(WHITE, flash.color());
    }

    @Test
    void theTargetIsGivenTheColorOfNow() {
        Target target = new Target();
        Color4f color = new Color4f(0f, 0.5f, 1f, 0.2f);
        flash.play(color, 0.1f);
        color.setR(1f);
        flash.applyTo(target);
        assertEquals(1f, target.amount);
        assertEquals(new Color4f(0f, 0.5f, 1f, 1f), target.color, "copied, its alpha ignored");
        assertEquals(0, target.cleared);
        ticks(6);
        flash.applyTo(target);
        assertEquals(1, target.cleared);
        assertEquals(0f, target.amount);
    }

    @Test
    void aTickAllocatesNothing() {
        Target target = new Target();
        flash.setCurve(ETweeningType.Quadratic, ETweeningBehaviour.Out);
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i) {
                if (i % 8 == 0)
                    flash.play(WHITE, 0.1f);
                else if (i % 8 == 4)
                    flash.blink(RED, 0.05f);
                flash.update(TICK);
                flash.applyTo(target);
            }
        }, 1000);
    }
}
