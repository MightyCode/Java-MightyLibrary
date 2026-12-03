package io.github.mightycode.mightylib.main.utils;

import java.util.function.LongSupplier;

// The package-private clock of the time of an engine, for the tests of the other packages of the library
public final class GameTimeTestAccess {
    private GameTimeTestAccess() {}

    // The source of the time, in nanoseconds: the time restarts from it
    public static void setClock(GameTime time, LongSupplier clock) {
        time.setClock(clock);
    }
}
