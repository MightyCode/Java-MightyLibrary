package io.github.mightycode.mightylib.utils;

/**
 * Receives the messages sent through {@link Logger} that pass the threshold of their category (registered by
 * {@link Logger#AddListener}). Called on the thread that sent the message (main thread, workers, OpenGL driver
 * thread): it must be thread safe and short. An exception it throws removes it from the channel.
 */
public interface ILogListener {
    void onLog(LogEntry entry);

    /**
     * True: also receives the problems (WARNING) under the threshold of their category, which are neither printed nor
     * given to the other listeners. For the listeners of problems (command problems, test kit, crash report): a
     * threshold quiets a category, it does not hide its problems. False by default.
     */
    default boolean receivesAllProblems() {
        return false;
    }
}
