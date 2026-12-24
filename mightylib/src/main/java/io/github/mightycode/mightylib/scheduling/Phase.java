package io.github.mightycode.mightylib.scheduling;

import java.util.Objects;

/**
 * One phase of a {@link Phases}, given by {@link Phases#phase}: what to do when it is entered, at each update and when
 * it is left. Each one is optional, and set again replaces the one before.
 */
public final class Phase {
    private final Scheduler scheduler;

    // Null for none
    private Runnable enter;
    private IPhaseUpdate update;
    private Runnable exit;

    Phase(Scheduler scheduler) {
        this.scheduler = scheduler;
    }

    /** Called when the phase is entered: the place to ask its actions to {@link Phases#scheduler()}. */
    public Phase onEnter(Runnable enter) {
        this.enter = Objects.requireNonNull(enter, "enter");
        return this;
    }

    /** Called at each update, after the actions of the phase; first at the update after its entry. */
    public Phase onUpdate(IPhaseUpdate update) {
        this.update = Objects.requireNonNull(update, "update");
        return this;
    }

    /**
     * Called when another phase takes its place, or itself again; not when the phases are cancelled (a scene left in
     * the middle of a phase: release in {@code unload()} what the scene made).
     */
    public Phase onExit(Runnable exit) {
        this.exit = Objects.requireNonNull(exit, "exit");
        return this;
    }

    Scheduler scheduler() {
        return scheduler;
    }

    void enter() {
        if (enter != null)
            enter.run();
    }

    void update(float seconds) {
        if (update != null)
            update.update(seconds);
    }

    void exit() {
        if (exit != null)
            exit.run();
    }
}
