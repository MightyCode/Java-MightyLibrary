package io.github.mightycode.mightylib.scheduling;

import io.github.mightycode.mightylib.physics.tweenings.Tweening;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Steps played one after the other by a {@link Scheduler} ({@link Scheduler#sequence()}): delays, calls and tweenings,
 * added in their order, then {@link #start()}. The time a step does not use goes to the next one, so that a sequence
 * lasts exactly the sum of its steps: several steps may end in one update.
 *
 * <pre>{@code
 * scheduler.sequence()
 *         .run(() -> title.setVisible(true))
 *         .delay(1.5)
 *         .play(fade, title::setAlpha)
 *         .run(this::startRound)
 *         .start();
 * }</pre>
 */
public final class Sequence {
    private final Scheduler scheduler;
    private final List<SequenceStep> steps = new ArrayList<>();
    private boolean started;

    Sequence(Scheduler scheduler) {
        this.scheduler = scheduler;
    }

    /**
     * Then waits for this time.
     *
     * @param seconds in the time of the scheduler, 0 or more
     * @throws IllegalArgumentException for seconds that are negative or not finite
     * @throws IllegalStateException once started
     */
    public Sequence delay(double seconds) {
        if (!(seconds >= 0) || Double.isInfinite(seconds))
            throw new IllegalArgumentException("A sequence waits for 0 seconds or more, got " + seconds);
        return add(new SequenceStep.Delay(seconds));
    }

    /**
     * Then calls this action.
     *
     * @throws IllegalStateException once started
     */
    public Sequence run(Runnable action) {
        return add(new SequenceStep.Call(Objects.requireNonNull(action, "action")));
    }

    /**
     * Then plays this tweening, initialized before its turn, and gives its value at each update, the last one being
     * its final value.
     *
     * @throws IllegalArgumentException for a tweening in a loop, which never ends ({@link Scheduler#play} plays it)
     * @throws IllegalStateException once started
     */
    public <T> Sequence play(Tweening<T> tweening, Consumer<? super T> value) {
        if (tweening.isEndless())
            throw new IllegalArgumentException("A tweening in a loop never ends: what follows it in a sequence would"
                    + " never be reached. Play it alone, by the scheduler");
        return add(new SequenceStep.Play<>(tweening, Objects.requireNonNull(value, "value")));
    }

    private Sequence add(SequenceStep step) {
        checkNotStarted();
        steps.add(step);
        return this;
    }

    /**
     * Starts it: its first step moves at the next update of the scheduler. Cancelled, it stops where it is (the
     * tweening going on does not reach its end).
     *
     * @throws IllegalStateException when already started: a sequence is played once
     */
    public ScheduledAction start() {
        checkNotStarted();
        started = true;
        return scheduler.start(ScheduledAction.EKind.SEQUENCE, steps);
    }

    private void checkNotStarted() {
        if (started)
            throw new IllegalStateException("The sequence is started: it takes no more step and is played once");
    }
}
