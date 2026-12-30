package io.github.mightycode.mightylib.scheduling.internal;

import io.github.mightycode.mightylib.scheduling.Phases;
import io.github.mightycode.mightylib.scheduling.SavedActions;
import io.github.mightycode.mightylib.scheduling.ScheduledAction;
import io.github.mightycode.mightylib.scheduling.Scheduler;
import io.github.mightycode.mightylib.utils.internal.AccessSlot;

import java.util.List;
import java.util.function.Supplier;

/** The access of the engine to the package-private members of the schedulers (AccessSlot). */
public final class SchedulingAccess {
    private SchedulingAccess() {}

    /** What the commands read of the schedulers and of the phases. */
    public interface IScheduled {
        /** How the action was asked, in lower case: after, every, tween, sequence. */
        String kindOf(ScheduledAction action);

        /** The enum that names the phases. */
        Class<?> typeOf(Phases<?> phases);
    }

    /** What the owner of a scheduler does with it. */
    public interface IOwned {
        /** Where the actions to save are kept, asked at each declaration of one. */
        void keepIn(Scheduler scheduler, Supplier<SavedActions> store);

        /** The owner stops: everything is cancelled, the actions to save keep the time they had left. */
        void leave(Scheduler scheduler);
    }

    /** What a scene does with its phases. */
    public interface IPhasesOfScene {
        /** A tick of the scene begins, before anything of it is called. */
        void tickStarted(Phases<?> phases);

        /** Moves the phases, unless their phase changed since the start of the tick: the new one waits for the next. */
        void move(Phases<?> phases, float seconds);

        /** The scene is left: the current phase is cancelled without its exit, and no other one is entered. */
        void close(Phases<?> phases);

        /** The scene is set again. */
        void open(Phases<?> phases);

        /** Goes to the phase of this name, case ignored; false when they have none. */
        boolean go(Phases<?> phases, String name);

        /** The names of the phases, in the order of their enum. */
        List<String> names(Phases<?> phases);
    }

    private static final AccessSlot<IScheduled> SCHEDULED = new AccessSlot<>(Scheduler.class);
    private static final AccessSlot<IOwned> OWNED = new AccessSlot<>(Scheduler.class);
    private static final AccessSlot<IPhasesOfScene> PHASES = new AccessSlot<>(Phases.class);

    public static IScheduled scheduled() { return SCHEDULED.get(); }

    public static void setScheduled(IScheduled access) { SCHEDULED.set(access); }

    public static IOwned owned() { return OWNED.get(); }

    public static void setOwned(IOwned access) { OWNED.set(access); }

    public static IPhasesOfScene phases() { return PHASES.get(); }

    public static void setPhases(IPhasesOfScene access) { PHASES.set(access); }
}
