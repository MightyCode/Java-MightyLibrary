package io.github.mightycode.mightylib.utils.internal;

import java.io.PrintStream;

/**
 * The streams the {@link io.github.mightycode.mightylib.utils.Logger} channel prints its lines to: System.out and
 * System.err, or the real streams while the console copies them (LogCapture): the console receives the messages of the
 * channel by its listener, with their level, and must not see them a second time as program output.
 */
public final class LoggerStreams {
    // Null: System.out and System.err as they are at the time of the line
    private static volatile PrintStream out;
    private static volatile PrintStream err;

    private LoggerStreams() {
    }

    public static PrintStream out() {
        PrintStream stream = out;
        return stream != null ? stream : System.out;
    }

    public static PrintStream err() {
        PrintStream stream = err;
        return stream != null ? stream : System.err;
    }

    /** The streams of the lines of the channel; null for both: System.out and System.err again. */
    public static void set(PrintStream out, PrintStream err) {
        LoggerStreams.out = out;
        LoggerStreams.err = err;
    }
}
