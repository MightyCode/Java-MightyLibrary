package io.github.mightycode.mightylib.graphics.utils;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningBehaviour;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningOption;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningType;
import io.github.mightycode.mightylib.physics.tweenings.type.Vector2fTweening;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

// A shake without engine: replayed from a seed, bounded by its tweening, finished with it, read without allocation
class Shaking2DTest {
    private static final float STEP = 1f / 60f;
    private static final float DURATION = 0.5f;

    // From an amplitude of (4, 2) to zero in half a second
    private static Vector2fTweening decay() {
        return decay(DURATION);
    }

    private static Vector2fTweening decay(float duration) {
        Vector2fTweening tweening = new Vector2fTweening();
        tweening.setTweeningOption(ETweeningOption.Direct)
                .setTweeningValues(ETweeningType.Linear, ETweeningBehaviour.In)
                .initTwoValue(duration, new Vector2f(4f, 2f), new Vector2f());
        return tweening;
    }

    @Test
    void theSameSeedGivesTheSameOffsets() {
        Shaking2D first = new Shaking2D(decay(), new Random(42));
        Shaking2D second = new Shaking2D(decay(), new Random(42));
        Shaking2D other = new Shaking2D(decay(), new Random(7));
        Vector2f a = new Vector2f(), b = new Vector2f(), c = new Vector2f();

        boolean differs = false;
        for (int i = 0; i < 20; ++i) {
            first.update(STEP);
            second.update(STEP);
            other.update(STEP);
            assertEquals(first.value(a), second.value(b), "offset " + i);
            differs |= !a.equals(other.value(c));
        }
        assertTrue(differs, "another seed gives other offsets");
    }

    // Each axis between minus and plus the value of the tweening at that time
    @Test
    void theOffsetIsBoundedByTheTweening() {
        Shaking2D shaking = new Shaking2D(decay(), new Random(1));
        Vector2fTweening amplitude = decay();
        Vector2f offset = new Vector2f();

        boolean moved = false;
        for (int i = 0; i < 40; ++i) {
            shaking.update(STEP);
            amplitude.update(STEP);
            shaking.value(offset);
            assertTrue(Math.abs(offset.x) <= amplitude.value().x + 1e-6f, "x " + offset.x + " at " + i);
            assertTrue(Math.abs(offset.y) <= amplitude.value().y + 1e-6f, "y " + offset.y + " at " + i);
            moved |= offset.x != 0f;
        }
        assertTrue(moved);
    }

    @Test
    void theShakeEndsWithItsTweeningAtRest() {
        Shaking2D shaking = new Shaking2D(decay(), new Random(3));
        Vector2f offset = new Vector2f(5f, 5f);
        assertEquals(new Vector2f(), shaking.value(offset), "no offset before the first update");
        assertSame(offset, shaking.value(offset));

        shaking.update(STEP);
        assertFalse(shaking.isFinished());
        assertNotEquals(new Vector2f(), shaking.value(offset));

        shaking.update(DURATION);
        assertTrue(shaking.isFinished());
        shaking.value(offset);
        assertEquals(0f, offset.x, 0f);
        assertEquals(0f, offset.y, 0f);
    }

    @Test
    void anUpdateAndAReadAllocateNothing() {
        Shaking2D shaking = new Shaking2D(decay(1e9f), new Random(5));
        Vector2f offset = new Vector2f();
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i) {
                shaking.update(STEP);
                shaking.value(offset);
            }
        }, 1000);
    }
}
