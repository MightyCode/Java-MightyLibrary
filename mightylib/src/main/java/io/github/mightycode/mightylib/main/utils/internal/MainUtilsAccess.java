package io.github.mightycode.mightylib.main.utils.internal;

import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.utils.internal.AccessSlot;

import java.util.function.LongSupplier;

/** The access of the engine to the members of the package main.utils reserved to it (AccessSlot). */
public final class MainUtilsAccess {
    private MainUtilsAccess() {}

    public interface ITimeAccess {
        // The time of a new engine, started now from the clock (nanoseconds)
        GameTime create(LongSupplier clock, float fixedDeltaTime);

        // One tick of the engine: the time since the last one becomes the delta time
        void tick(GameTime time);

        // 1 / TPS of the configuration, set by the setup
        void setFixedDeltaTime(GameTime time, float seconds);
    }

    private static final AccessSlot<ITimeAccess> TIME = new AccessSlot<>(GameTime.class);

    public static ITimeAccess time() { return TIME.get(); }

    public static void setTime(ITimeAccess access) { TIME.set(access); }
}
