package io.github.mightycode.mightylib.scheduling;

import io.github.mightycode.mightylib.main.utils.IClock;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.PriorityQueue;

/**
 * Calls actions later: after a time ({@link #after}) or at a steady rhythm ({@link #every}). It moves with its owner,
 * by its clock ({@link #update()}) or by hand ({@link #update(float)}): what it holds waits while its owner is paused,
 * and {@link #cancelAll()} drops it when its owner goes.
 *
 * <p>An action may ask others, cancel some or cancel all: what is asked during an update waits for the next one at the
 * soonest, what is cancelled before its turn is not called. An action that throws is forgotten, its exception goes up to
 * the caller of the update, and the others are called at the next update.
 */
public final class Scheduler {
    private static final Comparator<ScheduledAction> BY_DEADLINE =
            Comparator.comparingDouble(ScheduledAction::deadline).thenComparingLong(ScheduledAction::order);
    private static final int FIRST_CAPACITY = 4;

    // Null: moved by update(seconds) only
    private final IClock clock;

    // The time of the clock at the last update(): a second call in the same tick does nothing
    private double updatedAt = Double.NaN;

    // The sum of the updates in seconds, and their count
    private double time;
    private long updates;

    private long asked;
    private boolean updating;

    private final PriorityQueue<ScheduledAction> timed = new PriorityQueue<>(FIRST_CAPACITY, BY_DEADLINE);

    /** A scheduler moved by hand only ({@link #update(float)}). */
    public Scheduler() {
        clock = null;
    }

    /** A scheduler that follows this clock ({@link #update()}): the real time for a menu, a child of the game time... */
    public Scheduler(IClock clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * Calls this action once this time has passed, at the next update at the soonest.
     *
     * @param seconds in the time of this scheduler, 0 or more
     * @throws IllegalArgumentException for seconds that are negative or not finite
     */
    public ScheduledAction after(double seconds, Runnable action) {
        Objects.requireNonNull(action, "action");
        if (!(seconds >= 0) || Double.isInfinite(seconds))
            throw new IllegalArgumentException("An action waits for 0 seconds or more, got " + seconds);
        return ask(ScheduledAction.EKind.AFTER, action, seconds, 0);
    }

    /**
     * Calls this action each time this period has passed, until it is cancelled. The rhythm is exact: an update longer
     * than the period calls it once per period passed (several calls in a row after a long stop of a clock in real time).
     *
     * @param seconds the period in the time of this scheduler, more than 0; the first call comes after one period
     * @throws IllegalArgumentException for a period that is not more than 0 or not finite
     */
    public ScheduledAction every(double seconds, Runnable action) {
        Objects.requireNonNull(action, "action");
        if (!(seconds > 0) || Double.isInfinite(seconds))
            throw new IllegalArgumentException("The period of an action is more than 0 seconds, got " + seconds);
        return ask(ScheduledAction.EKind.EVERY, action, seconds, seconds);
    }

    private ScheduledAction ask(ScheduledAction.EKind kind, Runnable action, double seconds, double period) {
        ScheduledAction asking = new ScheduledAction(this, kind, action, time + seconds, period, asked++, updates);
        timed.add(asking);
        return asking;
    }

    /** Cancels every action, those due in the update going on included. */
    public void cancelAll() {
        for (ScheduledAction action : timed)
            action.drop();
        timed.clear();
    }

    /** Number of actions still to come. */
    public int size() {
        return timed.size();
    }

    /** The actions still to come, in the order they will be called: a copy, for the debug tools and the tests. */
    public List<ScheduledAction> actions() {
        List<ScheduledAction> actions = new ArrayList<>(timed);
        actions.sort(BY_DEADLINE);
        return List.copyOf(actions);
    }

    /**
     * Moves by the delta of its clock when it moved at the last tick: nothing is called in a pause or a freeze. Called
     * once per tick; a second call in the same tick does nothing.
     *
     * @throws IllegalStateException without a clock, or when called by one of its actions
     */
    public void update() {
        if (clock == null)
            throw new IllegalStateException("This scheduler has no clock: update(seconds)");
        checkNotUpdating();
        if (!clock.advanced())
            return;
        double now = clock.now();
        if (now == updatedAt)
            return;
        updatedAt = now;
        update(clock.delta());
    }

    /**
     * Moves by this time, whatever its clock, and calls the actions due: by their time, then in the order they were
     * asked.
     *
     * @param seconds 0 or more
     * @throws IllegalArgumentException for seconds that are negative or not finite
     * @throws IllegalStateException when called by one of its actions
     */
    public void update(float seconds) {
        checkNotUpdating();
        if (!(seconds >= 0) || Float.isInfinite(seconds))
            throw new IllegalArgumentException("A scheduler moves by 0 seconds or more, got " + seconds);
        time += seconds;
        ++updates;
        updating = true;
        try {
            callDue();
        } finally {
            updating = false;
        }
    }

    private void checkNotUpdating() {
        if (updating)
            throw new IllegalStateException("A scheduler cannot be updated by one of its actions");
    }

    private void callDue() {
        ScheduledAction next = timed.peek();
        // An action asked during this update comes after all those due (its time is not before the current one, its rank
        // is higher): the first one met ends the calls
        while (next != null && next.deadline() <= time && next.askedAt() < updates) {
            timed.poll();
            if (next.kind() == ScheduledAction.EKind.EVERY)
                callRepeated(next);
            else {
                next.drop();
                next.call();
            }
            next = timed.peek();
        }
    }

    // In the queue again before its call, which may cancel it; forgotten when it throws
    private void callRepeated(ScheduledAction action) {
        action.postpone();
        timed.add(action);
        boolean done = false;
        try {
            action.call();
            done = true;
        } finally {
            if (!done)
                action.cancel();
        }
    }

    // The action was cancelled by its owner
    void forget(ScheduledAction action) {
        timed.remove(action);
    }

    double time() {
        return time;
    }
}
