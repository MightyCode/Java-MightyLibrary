package io.github.mightycode.mightylib.utils.internal;

/**
 * A value per thread, read on the hot paths without the ThreadLocal in the common case: the value last set and its
 * thread are kept in one immutable entry; a thread that reads the entry of another one sees that thread and asks the
 * ThreadLocal. One entry per value: two threads that set it in turn go through the ThreadLocal, still right.
 * Used by the current view, the engine of the thread, the current GL context and the current OpenAL sound service.
 */
public final class ThreadValue<T> {
    // One ThreadLocal per value on purpose: the values themselves are few and static (view, engine, GL context,
    // OpenAL sound service)
    @SuppressWarnings("ThreadLocalUsage")
    private final ThreadLocal<T> local = new ThreadLocal<>();
    // Not volatile: final fields publish the entry safely, and a thread always sees its own last write (or the
    // entry of another thread, which sends it to the ThreadLocal)
    private Entry<T> last;

    private static final class Entry<T> {
        final Thread thread;
        final T value;

        Entry(Thread thread, T value) {
            this.thread = thread;
            this.value = value;
        }
    }

    /** The value of the current thread, or null when it has none. Allocates nothing. */
    public T getOrNull() {
        Entry<T> entry = last;
        if (entry != null && entry.thread == Thread.currentThread())
            return entry.value;
        return local.get();
    }

    /** Sets the value of the current thread (null removes it). */
    public void set(T value) {
        if (value == null)
            local.remove();
        else
            local.set(value);
        last = new Entry<>(Thread.currentThread(), value);
    }

    /** Sets the value of the current thread and returns the one it replaces (null when there was none). */
    public T swap(T value) {
        T previous = local.get();
        set(value);
        return previous;
    }
}
