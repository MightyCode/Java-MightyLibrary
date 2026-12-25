package io.github.mightycode.mightylib.physics.tweenings.type;

import io.github.mightycode.mightylib.physics.tweenings.ETweeningBehaviour;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningOption;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningType;
import io.github.mightycode.mightylib.physics.tweenings.Tweening;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

// A frame lasts half a second: a tweening of two seconds ends at the fourth update
class FloatTweeningTest {
    private static final float EPS = 1e-4f;
    private static final float FRAME = 0.5f;

    // The value after each of the next frames of half a second
    private static float[] run(FloatTweening tweening, int frames) {
        return run(tweening, frames, FRAME);
    }

    // The value after each of the next frames of this duration
    private static float[] run(FloatTweening tweening, int frames, float frame) {
        float[] values = new float[frames];
        for (int i = 0; i < frames; ++i) {
            tweening.update(frame);
            values[i] = tweening.value();
        }
        return values;
    }

    private static FloatTweening twoSeconds(ETweeningOption option) {
        FloatTweening tweening = new FloatTweening();
        tweening.setTweeningOption(option);
        tweening.initTwoValue(2f, 0f, 10f);
        return tweening;
    }

    @Test
    void theValueIsTheBeginningOneBeforeTheFirstUpdate() {
        assertEquals(0f, new FloatTweening().value());
        assertEquals(4f, new FloatTweening().initTwoValue(2f, 4f, 9f).value());
    }

    @Test
    void directTweeningGoesFromTheBeginningToTheEndAndStops() {
        FloatTweening tweening = twoSeconds(ETweeningOption.Direct);

        assertArrayEquals(new float[]{2.5f, 5f, 7.5f, 10f, 10f, 10f}, run(tweening, 6), EPS);
        assertTrue(tweening.finished());
    }

    @Test
    void notFinishedBeforeTheEnd() {
        FloatTweening tweening = twoSeconds(ETweeningOption.Direct);
        run(tweening, 3);
        assertFalse(tweening.finished());
        run(tweening, 1);
        assertTrue(tweening.finished());
    }

    @Test
    void initWithARangeIsInitWithTwoValues() {
        FloatTweening tweening = new FloatTweening();
        tweening.initRangeValue(2f, 5f, -10f);

        assertArrayEquals(new float[]{2.5f, 0f, -2.5f, -5f}, run(tweening, 4), EPS);
    }

    @Test
    void initReturnsTheTweeningToChainCalls() {
        FloatTweening tweening = new FloatTweening();
        assertSame(tweening, tweening.initTwoValue(1f, 0f, 1f));
        assertSame(tweening, tweening.initRangeValue(1f, 0f, 1f));
        assertSame(tweening, tweening.setTweeningOption(ETweeningOption.Loop));
        assertSame(tweening, tweening.setTweeningValues(ETweeningType.Cubic, ETweeningBehaviour.Out));
        assertSame(tweening, tweening.setAdditionalArguments(1f, 2f));
    }

    @Test
    void theCurveIsTheOneThatWasChosen() {
        FloatTweening tweening = new FloatTweening();
        tweening.setTweeningValues(ETweeningType.Quadratic, ETweeningBehaviour.In);
        tweening.initTwoValue(2f, 0f, 10f);

        assertArrayEquals(new float[]{0.625f, 2.5f, 5.625f, 10f}, run(tweening, 4), EPS);
    }

    @Test
    void mirroredTweeningComesBackAfterTheEnd() {
        FloatTweening tweening = twoSeconds(ETweeningOption.DirectMirrored);

        assertArrayEquals(new float[]{2.5f, 5f, 7.5f, 10f}, run(tweening, 4), EPS);
        assertFalse(tweening.finished(), "it still has to come back");
        assertArrayEquals(new float[]{7.5f, 5f, 2.5f, 0f}, run(tweening, 4), EPS);
        assertTrue(tweening.finished());
        assertArrayEquals(new float[]{0f, 0f}, run(tweening, 2), EPS);
    }

    @Test
    void reversedTweeningPlaysTheSameCurveBackward() {
        FloatTweening tweening = new FloatTweening();
        tweening.setTweeningValues(ETweeningType.Quadratic, ETweeningBehaviour.In);
        tweening.setTweeningOption(ETweeningOption.DirectReversed);
        tweening.initTwoValue(2f, 0f, 10f);

        assertArrayEquals(new float[]{0.625f, 2.5f, 5.625f, 10f}, run(tweening, 4), EPS);
        assertFalse(tweening.finished());
        assertArrayEquals(new float[]{5.625f, 2.5f, 0.625f, 0f}, run(tweening, 4), EPS);
        assertTrue(tweening.finished());
    }

    @Test
    void loopStartsAgainAndNeverFinishes() {
        FloatTweening tweening = twoSeconds(ETweeningOption.Loop);

        assertArrayEquals(new float[]{2.5f, 5f, 7.5f, 0f, 2.5f, 5f, 7.5f, 0f}, run(tweening, 8), EPS);
        assertFalse(tweening.finished());
    }

    @Test
    void mirroredLoopGoesBackAndForth() {
        FloatTweening tweening = twoSeconds(ETweeningOption.LoopMirrored);

        assertArrayEquals(new float[]{2.5f, 5f, 7.5f, 10f, 7.5f, 5f, 2.5f, 0f, 2.5f}, run(tweening, 9), EPS);
        assertFalse(tweening.finished());
    }

    @Test
    void reversedLoopGoesBackAndForthOnTheSameCurve() {
        FloatTweening tweening = twoSeconds(ETweeningOption.LoopReversed);

        assertArrayEquals(new float[]{2.5f, 5f, 7.5f, 10f, 7.5f, 5f, 2.5f, 0f, 2.5f}, run(tweening, 9), EPS);
        assertFalse(tweening.finished());
    }

    @Test
    void aTweeningWithoutDurationIsAtItsEndAtOnce() {
        FloatTweening tweening = new FloatTweening();
        tweening.initTwoValue(0f, 3f, 8f);

        tweening.update(FRAME);

        assertEquals(8f, tweening.value(), EPS);
        assertTrue(tweening.finished());
    }

    @Test
    void theLastFrameIsCappedWhenTheOptionWasNeverSet() {
        FloatTweening tweening = new FloatTweening();
        tweening.initTwoValue(2f, 0f, 10f);

        assertArrayEquals(new float[]{3.75f, 7.5f, 10f}, run(tweening, 3, 0.75f), EPS);
    }

    @Test
    void theLastFrameOfADirectTweeningIsCapped() {
        FloatTweening tweening = twoSeconds(ETweeningOption.Direct);

        assertArrayEquals(new float[]{3.75f, 7.5f, 10f}, run(tweening, 3, 0.75f), EPS);
    }

    // The value of a linear tweening of two seconds from 0 to 10 at this time, for an option in a loop
    private static float loopValueAt(ETweeningOption option, double time) {
        double inTurn = time % 2;
        boolean back = option != ETweeningOption.Loop && (long) (time / 2) % 2 == 1;
        return (float) (5 * (back ? 2 - inTurn : inTurn));
    }

    @ParameterizedTest
    @EnumSource(value = ETweeningOption.class, names = {"Loop", "LoopMirrored", "LoopReversed"})
    void aLoopLosesNoTimeAtItsTurns(ETweeningOption option) {
        FloatTweening tweening = twoSeconds(option);
        float step = 0.3f;

        double time = 0;
        while (time < 200) {
            tweening.update(step);
            time += step;
            assertEquals(loopValueAt(option, time), tweening.value(), 1e-3f, "at " + time);
        }
    }

    @ParameterizedTest
    @EnumSource(value = ETweeningOption.class, names = {"Loop", "LoopMirrored", "LoopReversed"})
    void oneUpdateOfALoopGoesThroughSeveralTurns(ETweeningOption option) {
        for (float seconds : new float[]{3f, 4.5f, 6.5f, 9f}) {
            FloatTweening tweening = twoSeconds(option);
            tweening.update(seconds);
            assertEquals(loopValueAt(option, seconds), tweening.value(), EPS, "after " + seconds);
            assertFalse(tweening.finished());
            assertEquals(0f, tweening.overshoot());
        }
    }

    @ParameterizedTest
    @EnumSource(value = ETweeningOption.class, names = {"DirectMirrored", "DirectReversed"})
    void theWayBackStartsWithTheTimePastTheHalf(ETweeningOption option) {
        FloatTweening tweening = twoSeconds(option);

        assertArrayEquals(new float[]{3.75f, 7.5f, 8.75f, 5f, 1.25f, 0f}, run(tweening, 6, 0.75f), EPS);
        assertTrue(tweening.finished());
        assertEquals(0.5f, tweening.overshoot(), EPS);
    }

    @ParameterizedTest
    @EnumSource(value = ETweeningOption.class, names = {"DirectMirrored", "DirectReversed"})
    void oneUpdateGoesThereAndBack(ETweeningOption option) {
        FloatTweening tweening = twoSeconds(option);

        tweening.update(5f);

        assertEquals(0f, tweening.value(), EPS);
        assertTrue(tweening.finished());
        assertEquals(1f, tweening.overshoot(), EPS);
    }

    @ParameterizedTest
    @EnumSource(ETweeningOption.class)
    void withoutDurationTheValueIsTheEndForEveryOption(ETweeningOption option) {
        FloatTweening tweening = new FloatTweening();
        tweening.setTweeningOption(option);
        tweening.initTwoValue(0f, 3f, 8f);

        assertArrayEquals(new float[]{8f, 8f, 8f}, run(tweening, 3), EPS);
        assertEquals(!tweening.isEndless(), tweening.finished());
    }

    @Test
    void theOvershootIsTheTimePastTheEnd() {
        FloatTweening tweening = twoSeconds(ETweeningOption.Direct);

        tweening.update(1.5f);
        assertEquals(0f, tweening.overshoot());
        tweening.update(0.75f);
        assertEquals(0.25f, tweening.overshoot(), EPS);
        tweening.update(0.75f);
        assertEquals(0.75f, tweening.overshoot(), EPS, "all of an update after the end");

        tweening.initTwoValue(2f, 0f, 10f);
        assertEquals(0f, tweening.overshoot());
        assertFalse(tweening.finished());
    }

    @Test
    void onlyTheLoopsAreEndless() {
        for (ETweeningOption option : ETweeningOption.values())
            assertEquals(option.name().startsWith("Loop"), twoSeconds(option).isEndless(), option.name());
    }

    @ParameterizedTest
    @EnumSource(value = ETweeningOption.class, names = {"Direct", "Loop"}, mode = EnumSource.Mode.EXCLUDE)
    void aTweeningThereAndBackInitializedAgainIsPlayedInFull(ETweeningOption option) {
        FloatTweening tweening = twoSeconds(option);
        run(tweening, 5);

        tweening.initTwoValue(2f, 0f, 10f);

        assertArrayEquals(new float[]{2.5f, 5f, 7.5f, 10f, 7.5f, 5f, 2.5f, 0f}, run(tweening, 8), EPS);
        assertEquals(!tweening.isEndless(), tweening.finished());
    }

    @ParameterizedTest
    @EnumSource(value = ETweeningOption.class, names = {"DirectMirrored", "DirectReversed"})
    void aFinishedTweeningGivenAWayBackPlaysItToItsEnd(ETweeningOption option) {
        FloatTweening tweening = twoSeconds(ETweeningOption.Direct);
        run(tweening, 4);
        tweening.setTweeningOption(option);

        assertArrayEquals(new float[]{7.5f, 5f, 2.5f}, run(tweening, 3), EPS);
        assertFalse(tweening.finished());
        assertArrayEquals(new float[]{0f, 0f}, run(tweening, 2), EPS);
        assertTrue(tweening.finished());
    }

    @Test
    void aFinishedTweeningMadeALoopThenDirectAgainEndsItsTurn() {
        FloatTweening tweening = twoSeconds(ETweeningOption.Direct);
        run(tweening, 4);
        tweening.setTweeningOption(ETweeningOption.Loop);
        run(tweening, 1);
        tweening.setTweeningOption(ETweeningOption.Direct);

        assertFalse(tweening.finished());
        assertArrayEquals(new float[]{5f, 7.5f, 10f}, run(tweening, 3), EPS);
        assertTrue(tweening.finished());
    }

    @Test
    void additionalArgumentsAreKept() {
        FloatTweening tweening = new FloatTweening();
        tweening.setAdditionalArguments(1.5f, 2.5f);

        assertEquals(1.5f, tweening.addArg1());
        assertEquals(2.5f, tweening.addArg2());
    }

    @Test
    void additionalArgumentsAreGivenToTheCurve() {
        FloatTweening withSwing = new FloatTweening();
        withSwing.setTweeningValues(ETweeningType.Back, ETweeningBehaviour.In);
        withSwing.setAdditionalArguments(5f, null);
        withSwing.initTwoValue(2f, 0f, 10f);

        FloatTweening byDefault = new FloatTweening();
        byDefault.setTweeningValues(ETweeningType.Back, ETweeningBehaviour.In);
        byDefault.initTwoValue(2f, 0f, 10f);

        withSwing.update(FRAME);
        byDefault.update(FRAME);

        assertTrue(withSwing.value() < byDefault.value(), "a bigger swing goes further back");
    }

    @Test
    void randomStartStaysInsideTheValues() {
        Random random = new Random(1);
        for (int attempt = 0; attempt < 20; ++attempt) {
            FloatTweening tweening = twoSeconds(ETweeningOption.LoopMirrored);
            tweening.initRandomTweening(random);
            for (float value : run(tweening, 10)) {
                assertTrue(value >= -EPS && value <= 10f + EPS, "value " + value);
            }
        }
    }

    @Test
    void randomStartIsAvailableForEveryOption() {
        for (ETweeningOption option : ETweeningOption.values()) {
            FloatTweening tweening = twoSeconds(option);
            assertSame(tweening, tweening.initRandomTweening(new Random(1)));
        }
    }

    @Test
    void isATweeningOfFloats() {
        Tweening<Float> tweening = new FloatTweening();
        assertEquals(0f, tweening.value());
    }

    @Test
    void goalValueIsTheEndValue() {
        assertEquals(10f, new FloatTweening().initTwoValue(2f, 0f, 10f).goalValue());
    }
}
