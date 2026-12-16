package io.github.mightycode.mightylib.utils.internal;

import io.github.mightycode.mightylib.utils.EngineLog;

import java.util.function.Supplier;

/** The access of the engine to the members of the package utils reserved to it (AccessSlot). */
public final class LogAccess {
    private LogAccess() {}

    private static final AccessSlot<Supplier<EngineLog>> ENGINE_LOG = new AccessSlot<>(EngineLog.class);

    // The log of a new engine: default thresholds, GL errors checked
    public static EngineLog createEngineLog() { return ENGINE_LOG.get().get(); }

    public static void setEngineLog(Supplier<EngineLog> access) { ENGINE_LOG.set(access); }
}
