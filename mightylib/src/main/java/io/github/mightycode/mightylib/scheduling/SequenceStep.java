package io.github.mightycode.mightylib.scheduling;

import io.github.mightycode.mightylib.physics.tweenings.Tweening;
import io.github.mightycode.mightylib.utils.internal.Durations;

import java.util.function.Consumer;

// A step of a sequence: moved by its time until it ends, what is left of the time goes to the next one
abstract class SequenceStep {
    static final double GOES_ON = -1;

    // Moves by this time; returns the seconds left once it ended (0 or more), GOES_ON before
    abstract double advance(double seconds);

    static final class Delay extends SequenceStep {
        private double left;

        Delay(double seconds) {
            left = seconds;
        }

        @Override
        double advance(double seconds) {
            left -= seconds;
            return Durations.IsOver(left) ? Math.max(0, -left) : GOES_ON;
        }
    }

    static final class Call extends SequenceStep {
        private final Runnable action;

        Call(Runnable action) {
            this.action = action;
        }

        @Override
        double advance(double seconds) {
            action.run();
            return seconds;
        }
    }

    static final class Play<T> extends SequenceStep {
        private final Tweening<T> tweening;
        private final Consumer<? super T> value;

        Play(Tweening<T> tweening, Consumer<? super T> value) {
            this.tweening = tweening;
            this.value = value;
        }

        @Override
        double advance(double seconds) {
            tweening.update((float) seconds);
            // Read before the value is given: its receiver may start the tweening again
            double left = tweening.finished() ? tweening.overshoot() : GOES_ON;
            value.accept(tweening.value());
            return left;
        }
    }
}
