package io.github.mightycode.mightylib.scheduling;

import java.util.List;

/**
 * An action, a tweening or a sequence asked to a {@link Scheduler}: to cancel it, to know whether it is still to come
 * and in how long.
 */
public final class ScheduledAction {
    // How the action was asked
    enum EKind {
        AFTER,
        EVERY,
        TWEEN,
        SEQUENCE
    }

    private final Scheduler scheduler;
    private final EKind kind;

    // AFTER and EVERY
    private final Runnable action;
    // TWEEN and SEQUENCE: what is played, and the step going on
    private final List<SequenceStep> steps;
    private int step;
    // Seconds of the updates its steps did not move by yet
    private double owed;

    // Seconds between two calls (EVERY)
    private final double period;

    // The time of the scheduler it is due at (AFTER, EVERY)
    private double deadline;

    // The rank of its request, and the update of the scheduler it was asked in: it waits for the next one
    private final long order;
    private final long askedAt;

    private boolean pending = true;
    private String name;
    // Where its time left is saved, null for one that is not
    private SavedActions.Entry kept;

    ScheduledAction(Scheduler scheduler, EKind kind, Runnable action, double deadline, double period, long order,
                    long askedAt) {
        this.scheduler = scheduler;
        this.kind = kind;
        this.action = action;
        this.steps = List.of();
        this.deadline = deadline;
        this.period = period;
        this.order = order;
        this.askedAt = askedAt;
    }

    ScheduledAction(Scheduler scheduler, EKind kind, List<SequenceStep> steps, long order, long askedAt) {
        this.scheduler = scheduler;
        this.kind = kind;
        this.action = null;
        this.steps = steps;
        this.deadline = Double.NaN;
        this.period = 0;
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

    /**
     * Seconds before its next call, in the time of its scheduler: 0 when it is due, done or cancelled, {@code NaN} for
     * a tweening or a sequence going on.
     */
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

    // A tweening or a sequence, moved at each update
    boolean isPlayed() {
        return kind == EKind.TWEEN || kind == EKind.SEQUENCE;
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

    void keptBy(SavedActions.Entry entry) {
        kept = entry;
    }

    // Its scheduler stops: what is saved keeps its time left
    void leave() {
        if (kept != null && pending)
            kept.leave();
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

    void owe(double seconds) {
        owed += seconds;
    }

    // Plays its steps by the time it is owed, several ones when they end; done before the call that ends it
    void play() {
        double left = owed;
        owed = 0;
        while (pending) {
            if (step == steps.size()) {
                pending = false;
                return;
            }
            SequenceStep current = steps.get(step);
            if (step == steps.size() - 1 && current instanceof SequenceStep.Call)
                pending = false;
            left = current.advance(left);
            scheduler.called();
            if (left < 0)
                return;
            ++step;
        }
    }
}
