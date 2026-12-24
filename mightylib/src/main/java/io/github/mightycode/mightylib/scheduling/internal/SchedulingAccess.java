package io.github.mightycode.mightylib.scheduling.internal;

import io.github.mightycode.mightylib.scheduling.Phases;
import io.github.mightycode.mightylib.scheduling.ScheduledAction;
import io.github.mightycode.mightylib.scheduling.Scheduler;
import io.github.mightycode.mightylib.utils.internal.AccessSlot;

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

    private static final AccessSlot<IScheduled> SCHEDULED = new AccessSlot<>(Scheduler.class);

    public static IScheduled scheduled() { return SCHEDULED.get(); }

    public static void setScheduled(IScheduled access) { SCHEDULED.set(access); }
}
