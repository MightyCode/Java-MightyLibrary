package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.utils.internal.ThreadValue;

/**
 * The view being run by the current thread. The engine sets it around all the code of a view (init, launch, update,
 * display, unload, commands) and MainThread gives it back to the tasks it runs. There is no default: asking for
 * the current view where there is none (a worker, before the engine starts) throws, instead of silently using
 * another window.
 */
public final class Views {
    // Read at each draw: without the ThreadLocal in the common case
    private static final ThreadValue<IView> CURRENT = new ThreadValue<>();

    private Views() {}

    /**
     * Restores the previous view when closed. Use with try-with-resources:
     * {@code try (Views.Scope ignored = Views.enter(view)) { ... }}
     */
    public static final class Scope implements AutoCloseable {
        private final IView previous;

        private Scope(IView previous) {
            this.previous = previous;
        }

        @Override
        public void close() {
            CURRENT.set(previous);
        }
    }

    public static Scope enter(IView view) {
        return new Scope(CURRENT.swap(view));
    }

    public static IView current() {
        IView view = currentOrNull();
        if (view == null)
            throw new IllegalStateException("No current view: this code must run in the engine (main thread, "
                    + "inside a scene or a MainThread task), or be given the view explicitly");

        return view;
    }

    // Null when there is none: for the code that only passes the view along (MainThread, Commands)
    public static IView currentOrNull() {
        return CURRENT.getOrNull();
    }

    public static Engine engine() {
        return current().engine();
    }
}
