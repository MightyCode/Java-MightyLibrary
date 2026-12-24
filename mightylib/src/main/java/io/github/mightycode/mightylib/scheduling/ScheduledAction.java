package io.github.mightycode.mightylib.scheduling;

/**
 * An action asked to a {@link Scheduler}: to cancel it, to know whether it is still to come and in how long.
 */
public final class ScheduledAction {
    // How the action was asked
    enum EKind {
        AFTER,
        EVERY
    }

    private final Scheduler scheduler;
    private final EKind kind;
    private final Runnable action;

    // Seconds between two calls (EVERY)
    private final double period;

    // The time of the scheduler it is due at
    private double deadline;

    // The rank of its request, and the update of the scheduler it was asked in: it waits for the next one
    private final long order;
    private final long askedAt;

    private boolean pending = true;
    private String name;

    ScheduledAction(Scheduler scheduler, EKind kind, Runnable action, double deadline, double period, long order,
                    long askedAt) {
        this.scheduler = scheduler;
        this.kind = kind;
        this.action = action;
        this.deadline = deadline;
        this.period = period;
        this.order = order;
        this.askedAt = askedAt;
    }

    /**
     * Cancels it: it is not called any more, even when it was due in the update going on.
     *
     * @return false when it was already done or cancelled
     */
    public boolean cancel() {
        if (!pending)
            return false;
        pending = false;
        scheduler.forget(this);
        return true;
    }

    /** Whether it still has something to do: false once done (during its last call included) or cancelled. */
    public boolean isPending() {
        return pending;
    }

    /** Seconds before its next call, in the time of its scheduler: 0 when it is due, done or cancelled. */
    public double remaining() {
        return pending ? Math.max(0, deadline - scheduler.time()) : 0;
    }

    /** Gives it a name, read by the debug tools ({@code null}: none). */
    public ScheduledAction named(String name) {
        this.name = name;
        return this;
    }

    /** Its name, {@code null} when it has none. */
    public String name() {
        return name;
    }

    EKind kind() {
        return kind;
    }

    double deadline() {
        return deadline;
    }

    long order() {
        return order;
    }

    long askedAt() {
        return askedAt;
    }

    // Cancelled by its scheduler, which forgets it itself
    void drop() {
        pending = false;
    }

    // The next call of a repeated action
    void postpone() {
        deadline += period;
    }

    void call() {
        action.run();
    }
}
