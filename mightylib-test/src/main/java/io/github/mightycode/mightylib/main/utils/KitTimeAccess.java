package io.github.mightycode.mightylib.main.utils;

import io.github.mightycode.mightylib.main.Engine;
import org.apiguardian.api.API;

import java.util.function.LongSupplier;

import static org.apiguardian.api.API.Status.INTERNAL;

/** Bridge of the test kit to the package-private clock of the time of an engine. Not for the games. */
@API(status = INTERNAL)
public final class KitTimeAccess {
    private KitTimeAccess() {}

    // The source of the time of this engine, in nanoseconds, before its start: its time restarts from it
    public static void setClock(Engine engine, LongSupplier clock) {
        engine.time().setClock(clock);
    }
}
