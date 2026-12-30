package io.github.mightycode.mightylib.scheduling;

import io.github.mightycode.mightylib.main.utils.IClock;
import io.github.mightycode.mightylib.physics.tweenings.Tweening;
import io.github.mightycode.mightylib.scheduling.internal.SavedWaits;
import io.github.mightycode.mightylib.scheduling.internal.SchedulingAccess;
import io.github.mightycode.mightylib.utils.internal.Durations;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.PriorityQueue;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Calls actions later, after a time ({@link #after}) or at a steady rhythm ({@link #every}), and plays tweenings
 * ({@link #play}) and sequences ({@link #sequence()}). It moves with its owner, by its clock ({@link #update()}) or by
 * hand ({@link #update(float)}): what it holds waits while its owner is paused, and {@link #cancelAll()} drops it when
 * its owner goes.
 *
 * <p>An action may ask others, cancel some or cancel all: what is asked during an update waits for the next one at the
 * soonest, what is cancelled before its turn is not called. An action that throws is forgotten, its exception goes up
 * to the caller of the update, and the others are called at the next update.
 */
public final class Scheduler {
    private static final Comparator<ScheduledAction> BY_DEADLINE =
            Comparator.comparingDouble(ScheduledAction::deadline).thenComparingLong(ScheduledAction::order);
    private static final int FIRST_CAPACITY = 4;

    // Below, a period added to the time of a long game would be rounded to nothing: its calls would never end
    private static final double MIN_PERIOD = SavedWaits.MIN_PERIOD;

    static {
        SchedulingAccess.setScheduled(new SchedulingAccess.IScheduled() {
            @Override
            public String kindOf(ScheduledAction action) {
                return action.kind().name().toLowerCase(Locale.ROOT);
            }

            @Override
            public Class<?> typeOf(Phases<?> phases) {
                return phases.type();
            }
        });
        SchedulingAccess.setOwned(new SchedulingAccess.IOwned() {
            @Override
            public void keepIn(Scheduler scheduler, Supplier<SavedActions> store) {
                scheduler.store = store;
            }

            @Override
            public void leave(Scheduler scheduler) {
                scheduler.leave();
            }
        });
    }

    // Null: moved by update(seconds) only
    private final IClock clock;

    // Called after each action and each step of a sequence, null for none: the phases change there
    private final Runnable afterCall;

    // Asked at each declaration of an action to save, null for none
    private Supplier<SavedActions> store;

    // The time of the clock at the last update(): a second call in the same tick does nothing
    private double updatedAt = Double.NaN;

    // The sum of the updates in seconds, and their count
    private double time;
    private long updates;

    private long asked;
    private boolean updating;

    private final PriorityQueue<ScheduledAction> timed = new PriorityQueue<>(FIRST_CAPACITY, BY_DEADLINE);

    // The tweenings and the sequences, in the order of their start; those done or cancelled leave after the pass
    private final List<ScheduledAction> played = new ArrayList<>(0);
    private boolean playing;

    /** A scheduler moved by hand only ({@link #update(float)}). */
    public Scheduler() {
        clock = null;
        afterCall = null;
    }

    Scheduler(Runnable afterCall) {
        clock = null;
        this.afterCall = afterCall;
    }

    /** A scheduler that follows this clock ({@link #update()}): the real time for a menu, a child of the game time. */
    public Scheduler(IClock clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
        afterCall = null;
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
     * than the period calls it once per period passed (several calls in a row after a long stop, with a clock in real
     * time).
     *
     * @param seconds the period in the time of this scheduler, a microsecond or more; the first call comes after one
     *                period
     * @throws IllegalArgumentException for a period under a microsecond or not finite
     */
    public ScheduledAction every(double seconds, Runnable action) {
        Objects.requireNonNull(action, "action");
        if (!(seconds >= MIN_PERIOD) || Double.isInfinite(seconds))
            throw new IllegalArgumentException("The period of an action is a microsecond or more, got " + seconds
                    + " seconds");
        return ask(ScheduledAction.EKind.EVERY, action, seconds, seconds);
    }

    /**
     * Declares an action whose wait is saved, under a name of its own among those kept in the same place: asked by
     * {@link SavedAction#after} or {@link SavedAction#every}, it waits in the save too, and goes on by itself, with the
     * time it had left, when it is declared again after a load. To declare each time its owner starts, before asking
     * for anything: in {@link io.github.mightycode.mightylib.entities.Entity#onAwake} for the scheduler of an entity of
     * a map, whose state keeps it; in the {@code launch} of a scene, after {@link #keepIn}. Tweenings and sequences are
     * never saved.
     *
     * @throws IllegalStateException when nothing keeps its actions: {@link #keepIn} was not called, or its entity was
     *                               made by the code or is in no world
     */
    public SavedAction saved(String name, Runnable action) {
        if (store == null)
            throw new IllegalStateException("Nothing keeps the actions to save of this scheduler: keepIn(...)");
        return new SavedAction(this, store.get(), name, action);
    }

    /**
     * Keeps the actions to save there ({@link #saved}), those declared from now on: an object of the save of the game. The
     * scheduler of an entity of a map does without it.
     *
     * @return this scheduler
     */
    public Scheduler keepIn(SavedActions actions) {
        Objects.requireNonNull(actions, "actions");
        store = () -> actions;
        return this;
    }

    // An action of a save, already checked
    ScheduledAction goOn(double left, double period, Runnable action) {
        return ask(period > 0 ? ScheduledAction.EKind.EVERY : ScheduledAction.EKind.AFTER, action, left, period);
    }

    private ScheduledAction ask(ScheduledAction.EKind kind, Runnable action, double seconds, double period) {
        ScheduledAction asking = new ScheduledAction(this, kind, action, time + seconds, period, asked++, updates);
        timed.add(asking);
        return asking;
    }

    /**
     * Plays this tweening, initialized before, and gives its value at each update, from the next one: the last value is
     * the final one. A tweening in a loop is played until it is cancelled.
     */
    public <T> ScheduledAction play(Tweening<T> tweening, Consumer<? super T> value) {
        return start(ScheduledAction.EKind.TWEEN, List.of(step(tweening, value)));
    }

    /** As {@link #play(Tweening, Consumer)}, then calls this action once the tweening reached its end. */
    public <T> ScheduledAction play(Tweening<T> tweening, Consumer<? super T> value, Runnable end) {
        Objects.requireNonNull(end, "end");
        return start(ScheduledAction.EKind.TWEEN, List.of(step(tweening, value), new SequenceStep.Call(end)));
    }

    private static <T> SequenceStep step(Tweening<T> tweening, Consumer<? super T> value) {
        return new SequenceStep.Play<>(Objects.requireNonNull(tweening, "tweening"),
                Objects.requireNonNull(value, "value"));
    }

    /** A new sequence of steps: nothing is played before its {@link Sequence#start()}. */
    public Sequence sequence() {
        return new Sequence(this);
    }

    ScheduledAction start(ScheduledAction.EKind kind, List<SequenceStep> steps) {
        ScheduledAction action = new ScheduledAction(this, kind, steps, asked++, updates);
        played.add(action);
        return action;
    }

    // Its owner stops: everything is cancelled, but what is saved keeps its time left
    void leave() {
        for (ScheduledAction action : timed)
            action.leave();
        cancelAll();
    }

    /**
     * Cancels everything: the actions due in the update going on, the tweenings and the sequences included. The actions
     * to save leave the save too.
     */
    public void cancelAll() {
        for (ScheduledAction action : timed)
            action.drop();
        timed.clear();
        for (int i = 0; i < played.size(); ++i)
            played.get(i).drop();
        dropPlayed();
    }

    /** Number of actions, tweenings and sequences still to come or going on. */
    public int size() {
        int size = timed.size();
        for (int i = 0; i < played.size(); ++i) {
            if (played.get(i).isPending())
                ++size;
        }
        return size;
    }

    /**
     * What is still to come or going on: the actions in the order they will be called, then the tweenings and the
     * sequences in the order of their start. A copy, for the debug tools and the tests.
     */
    public List<ScheduledAction> actions() {
        List<ScheduledAction> actions = new ArrayList<>(timed);
        actions.sort(BY_DEADLINE);
        for (ScheduledAction action : played) {
            if (action.isPending())
                actions.add(action);
        }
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
     * Moves by this time, whatever its clock: calls the actions due, by their time then in the order they were asked,
     * then moves the tweenings and the sequences in the order of their start.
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
        // Given before any call: when one throws, what was not moved yet catches up at the next update
        for (int i = 0; i < played.size(); ++i)
            played.get(i).owe(seconds);
        updating = true;
        try {
            callDue();
            playAll();
        } finally {
            updating = false;
        }
    }

    private void checkNotUpdating() {
        if (updating)
            throw new IllegalStateException("A scheduler cannot be updated by one of its actions");
    }

    private void callDue() {
        ScheduledAction next = nextDue();
        while (next != null) {
            timed.remove(next);
            if (next.kind() == ScheduledAction.EKind.EVERY)
                callRepeated(next);
            else {
                next.drop();
                next.call();
            }
            called();
            next = nextDue();
        }
    }

    // The next action to call in this update, null when none is left
    private ScheduledAction nextDue() {
        ScheduledAction first = timed.peek();
        if (first == null || !isDue(first))
            return null;
        if (first.askedAt() < updates)
            return first;
        // Asked during this update, for now: it waits for the next one, but those due by the rounding of the ticks
        // (their time is just after the current one) are behind it
        ScheduledAction next = null;
        for (ScheduledAction action : timed) {
            if (action.askedAt() < updates && isDue(action)
                    && (next == null || BY_DEADLINE.compare(action, next) < 0))
                next = action;
        }
        return next;
    }

    private boolean isDue(ScheduledAction action) {
        return Durations.IsOver(action.deadline() - time);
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

    // A callback of an action or of a step returned
    void called() {
        if (afterCall != null)
            afterCall.run();
    }

    private void playAll() {
        playing = true;
        try {
            // Those started during this update wait for the next one: they are the last ones
            for (int i = 0; i < played.size() && played.get(i).askedAt() < updates; ++i)
                playOne(played.get(i));
        } finally {
            playing = false;
            dropPlayed();
        }
    }

    // Forgotten when it throws
    private static void playOne(ScheduledAction action) {
        boolean done = false;
        try {
            action.play();
            done = true;
        } finally {
            if (!done)
                action.drop();
        }
    }

    // Takes those done or cancelled out of the list, once nothing goes through it
    private void dropPlayed() {
        if (playing)
            return;
        int kept = 0;
        for (int i = 0; i < played.size(); ++i) {
            ScheduledAction action = played.get(i);
            if (action.isPending())
                played.set(kept++, action);
        }
        for (int i = played.size() - 1; i >= kept; --i)
            played.remove(i);
    }

    // The action was cancelled by its owner
    void forget(ScheduledAction action) {
        if (action.isPlayed())
            dropPlayed();
        else
            timed.remove(action);
    }

    double time() {
        return time;
    }
}
