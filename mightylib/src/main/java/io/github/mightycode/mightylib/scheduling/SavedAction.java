package io.github.mightycode.mightylib.scheduling;

import java.util.Objects;

/**
 * An action known by its name ({@link Scheduler#saved}): asked again and again, its wait is written in the save of the
 * game and goes on once loaded. One wait at a time: a new one replaces the old one.
 */
public final class SavedAction {
    private final Scheduler scheduler;
    private final SavedActions store;
    private final String name;
    private final Runnable action;
    // The last one asked, null for none
    private ScheduledAction asked;

    SavedAction(Scheduler scheduler, SavedActions store, String name, Runnable action) {
        this.scheduler = scheduler;
        this.store = Objects.requireNonNull(store, "store");
        this.name = Objects.requireNonNull(name, "name");
        this.action = Objects.requireNonNull(action, "action");

        SavedActions.Entry entry = store.waiting(name);
        if (entry == null)
            return;
        double left = entry.left();
        // Declared again: the new action takes the place of the old one
        if (entry.live() != null)
            entry.live().cancel();
        keep(scheduler.goOn(left, entry.period, action), entry.period);
    }

    private void keep(ScheduledAction next, double period) {
        asked = next.named(name);
        store.keep(name, next, period);
    }

    /**
     * Calls it once this time has passed, as {@link Scheduler#after}.
     *
     * @throws IllegalArgumentException for seconds that are negative or not finite
     */
    public void after(double seconds) {
        ScheduledAction next = scheduler.after(seconds, action);
        cancel();
        keep(next, 0);
    }

    /**
     * Calls it each time this period has passed, until {@link #cancel()}, as {@link Scheduler#every}.
     *
     * @throws IllegalArgumentException for a period under a microsecond or not finite
     */
    public void every(double seconds) {
        ScheduledAction next = scheduler.every(seconds, action);
        cancel();
        keep(next, seconds);
    }

    /**
     * It is not called any more, nor saved, until it is asked again.
     *
     * @return false when it did not wait
     */
    public boolean cancel() {
        return asked != null && asked.cancel();
    }

    /** Whether it waits: right after its declaration, whether the save has it. */
    public boolean isPending() {
        return asked != null && asked.isPending();
    }

    /** Seconds before its next call, in the time of its scheduler; 0 when it does not wait. */
    public double remaining() {
        return asked == null ? 0 : asked.remaining();
    }

    public String name() {
        return name;
    }
}
