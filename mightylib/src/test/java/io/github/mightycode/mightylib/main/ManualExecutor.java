package io.github.mightycode.mightylib.main;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.Executor;

// An executor whose tasks run when the test says: a worker "blocked" until then
public final class ManualExecutor implements Executor {
    private final Deque<Runnable> tasks = new ArrayDeque<>();

    @Override
    public synchronized void execute(Runnable task) {
        tasks.addLast(task);
    }

    public synchronized int size() {
        return tasks.size();
    }

    // The tasks given so far and the ones they give, on the calling thread
    public void runAll() {
        while (true) {
            Runnable task;
            synchronized (this) {
                task = tasks.pollFirst();
            }
            if (task == null)
                return;
            task.run();
        }
    }
}
