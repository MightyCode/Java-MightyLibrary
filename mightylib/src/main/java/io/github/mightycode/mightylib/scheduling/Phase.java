package io.github.mightycode.mightylib.scheduling;

import java.util.Objects;

/**
 * One phase of a {@link Phases}, given by {@link Phases#phase}: what to do when it is entered, at each update and when
 * it is left. Each one is optional, and set again replaces the one before.
 */
public final class Phase {
    private static final Runnable NOTHING = () -> { };
    private static final IPhaseUpdate NO_UPDATE = seconds -> { };

    private final Scheduler scheduler;
    private Runnable enter = NOTHING;
    private IPhaseUpdate update = NO_UPDATE;
    private Runnable exit = NOTHING;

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
     * Called when another phase takes its place, or itself again; not when the phases are cancelled (a scene left in the
     * middle of a phase: release in {@code unload()} what the scene made).
     */
    public Phase onExit(Runnable exit) {
        this.exit = Objects.requireNonNull(exit, "exit");
        return this;
    }

    Scheduler scheduler() {
        return scheduler;
    }

    void enter() {
        enter.run();
    }

    void update(float seconds) {
        update.update(seconds);
    }

    void exit() {
        exit.run();
    }
}
