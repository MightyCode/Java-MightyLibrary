package io.github.mightycode.mightylib.scheduling;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * An action known by its name ({@link Scheduler#saved}): asked again and again, its wait is written in the save of the
 * game and goes on once loaded. One wait at a time: a new one replaces the old one.
 */
public final class SavedAction {
    private final Scheduler scheduler;
    // Asked at each wait: the game may have forgotten the state of its entity meanwhile
    private final Supplier<SavedActions> store;
    private final String name;
    private final Runnable action;
    // The last wait, null for none
    private SavedActions.Entry entry;

    SavedAction(Scheduler scheduler, Supplier<SavedActions> store, String name, Runnable action) {
        this.scheduler = scheduler;
        this.store = store;
        this.name = Objects.requireNonNull(name, "name");
        this.action = Objects.requireNonNull(action, "action");

        SavedActions kept = store.get();
        SavedActions.Entry saved = kept.waiting(name);
        if (saved != null)
            keep(kept, scheduler.goOn(saved.left(), saved.period, action), saved.period);
    }

    private void keep(SavedActions kept, ScheduledAction next, double period) {
        // Elsewhere than there when the game forgot it
        cancel();
        entry = kept.keep(name, next.named(name), period);
    }

    /**
     * Calls it once this time has passed, as {@link Scheduler#after}.
     *
     * @throws IllegalArgumentException for seconds that are negative or not finite
     * @throws IllegalStateException for the scheduler of an entity that has left its world
     */
    public void after(double seconds) {
        SavedActions kept = store.get();
        keep(kept, scheduler.after(seconds, action), 0);
    }

    /**
     * Calls it each time this period has passed, until {@link #cancel()}, as {@link Scheduler#every}.
     *
     * @throws IllegalArgumentException for a period under a microsecond or not finite
     * @throws IllegalStateException as {@link #after}
     */
    public void every(double seconds) {
        SavedActions kept = store.get();
        keep(kept, scheduler.every(seconds, action), seconds);
    }

    /**
     * It is not called any more, nor saved, until it is asked again. While its owner leaves too: it does not go on at
     * the next visit.
     *
     * @return false when it did not wait
     */
    public boolean cancel() {
        return entry != null && entry.cancel();
    }

    /** Whether it waits: right after its declaration, whether the save has it. */
    public boolean isPending() {
        return entry != null && entry.isWaiting();
    }

    /** Seconds before its next call, in the time of its scheduler; 0 when it does not wait. */
    public double remaining() {
        return isPending() ? entry.left() : 0;
    }

    public String name() {
        return name;
    }
}
