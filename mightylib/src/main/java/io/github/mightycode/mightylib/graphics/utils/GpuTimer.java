package io.github.mightycode.mightylib.graphics.utils;

import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.utils.Logger;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import java.util.Objects;

import static org.lwjgl.opengl.GL15.GL_QUERY_RESULT;
import static org.lwjgl.opengl.GL15.GL_QUERY_RESULT_AVAILABLE;
import static org.lwjgl.opengl.GL15.glBeginQuery;
import static org.lwjgl.opengl.GL15.glEndQuery;
import static org.lwjgl.opengl.GL15.nglGetQueryObjectiv;
import static org.lwjgl.opengl.GL33.GL_TIME_ELAPSED;
import static org.lwjgl.opengl.GL33.nglGetQueryObjectui64v;

/**
 * The GPU time of a part of a frame (GL_TIME_ELAPSED): the commands sent between begin and end are measured by the
 * GPU, and their time is known a few frames later, without ever waiting for it (lastMillis). Each timer measures in
 * the OpenGL context it first began in, on the main thread; one measure of GL_TIME_ELAPSED runs at a time in a
 * context (an OpenGL rule): a begin inside another measure is an ERROR and is not measured. Its queries are deleted
 * by release.
 */
public final class GpuTimer {
    // Measures waiting for their result: the GPU can be a few frames behind
    static final int RING = 4;

    // The GL calls, apart for a test without OpenGL
    interface IQueries {
        int create();

        void delete(int query);

        // False when the measure cannot begin here (another context): logged by the source
        boolean begin(int query);

        void end();

        boolean available(int query);

        long resultNanos(int query);

        // What measures GL_TIME_ELAPSED now where this timer measures, null for nothing
        Object active();

        void setActive(Object timer);
    }

    private final String name;
    private final IQueries queries;
    private final int[] ids = new int[RING];
    private final boolean[] pending = new boolean[RING];
    // The slot of the next measure; the oldest pending one is the first after it in the ring
    private int next;
    private boolean created;
    private boolean measuring;
    private boolean released;
    private long lastNanos = -1;
    private int skipped;

    /** A timer named in its error lines; its queries are created at its first begin. */
    public GpuTimer(String name) {
        this(name, null);
    }

    GpuTimer(String name, IQueries queries) {
        this.name = Objects.requireNonNull(name, "name");
        this.queries = queries == null ? new GLQueries() : queries;
    }

    /**
     * Starts measuring the commands sent from now on; the results the GPU finished are read first.
     * @throws IllegalStateException when the timer was released
     */
    public void begin() {
        if (released)
            throw new IllegalStateException("The GPU timer " + name + " was released");
        if (measuring) {
            Logger.Error(Logger.CATEGORY_GL, "The GPU timer " + name + " began again before its end");
            return;
        }
        if (queries.active() != null) {
            Logger.Error(Logger.CATEGORY_GL, "The GPU timer " + name + " began inside another GL_TIME_ELAPSED "
                    + "measure: one runs at a time, not measured");
            return;
        }

        if (!created) {
            for (int i = 0; i < RING; ++i)
                ids[i] = queries.create();
            created = true;
        }
        poll();
        // The GPU is a whole ring behind: this measure is skipped rather than waited for
        if (pending[next]) {
            ++skipped;
            return;
        }
        if (!queries.begin(ids[next]))
            return;

        measuring = true;
        queries.setActive(this);
    }

    /** Ends the measure begun; nothing when begin did not measure. */
    public void end() {
        if (!measuring)
            return;

        queries.end();
        queries.setActive(null);
        measuring = false;
        pending[next] = true;
        next = (next + 1) % RING;
    }

    /**
     * Reads the results the GPU finished, oldest first, without waiting: begin calls it too. Nothing is read in
     * another OpenGL context than the one of the timer.
     */
    public void poll() {
        if (!created || released)
            return;

        for (int k = 0; k < RING; ++k) {
            int slot = (next + k) % RING;
            if (!pending[slot])
                continue;
            // The later ones are not finished either
            if (!queries.available(ids[slot]))
                return;

            lastNanos = queries.resultNanos(ids[slot]);
            pending[slot] = false;
        }
    }

    /** The last GPU time known, in milliseconds, a few frames late: -1 before the first result. */
    public double lastMillis() {
        return lastNanos < 0 ? -1 : lastNanos / 1_000_000.0;
    }

    /** The last GPU time known in nanoseconds, -1 before the first result. */
    public long lastNanos() {
        return lastNanos;
    }

    /** Measures skipped because the GPU was a whole ring of measures behind. */
    public int skipped() {
        return skipped;
    }

    public boolean isMeasuring() {
        return measuring;
    }

    /** Deletes the queries (a measure running is ended first); begin is refused afterward. Main thread. */
    public void release() {
        if (released)
            return;

        end();
        released = true;
        if (!created)
            return;

        for (int i = 0; i < RING; ++i)
            queries.delete(ids[i]);
        created = false;
    }

    // The queries of the context the timer first began in
    private final class GLQueries implements IQueries {
        private GLContext owner;

        @Override
        public int create() {
            owner = GLContext.current();
            return GenDeleteResources.GenQueries();
        }

        @Override
        public void delete(int query) {
            owner.deleteQuery(query);
        }

        @Override
        public boolean begin(int query) {
            if (GLContext.currentOrNull() != owner) {
                Logger.Error(Logger.CATEGORY_GL, "The GPU timer " + name + " began in another OpenGL context than "
                        + owner.getName() + ": not measured");
                return false;
            }
            glBeginQuery(GL_TIME_ELAPSED, query);
            if (Logger.isGLErrorCheck())
                Logger.CheckOpenGLError("Begin the GPU timer " + name);
            return true;
        }

        @Override
        public void end() {
            glEndQuery(GL_TIME_ELAPSED);
            if (Logger.isGLErrorCheck())
                Logger.CheckOpenGLError("End the GPU timer " + name);
        }

        // The queries exist in the context of the timer only: nothing is read from another one
        @Override
        public boolean available(int query) {
            if (GLContext.currentOrNull() != owner)
                return false;
            // By address, on the stack of the thread: read at each frame, no buffer object made
            try (MemoryStack stack = MemoryStack.stackPush()) {
                long result = stack.ncalloc(Integer.BYTES, 1, Integer.BYTES);
                nglGetQueryObjectiv(query, GL_QUERY_RESULT_AVAILABLE, result);
                return MemoryUtil.memGetInt(result) != 0;
            }
        }

        @Override
        public long resultNanos(int query) {
            try (MemoryStack stack = MemoryStack.stackPush()) {
                long result = stack.ncalloc(Long.BYTES, 1, Long.BYTES);
                nglGetQueryObjectui64v(query, GL_QUERY_RESULT, result);
                return MemoryUtil.memGetLong(result);
            }
        }

        @Override
        public Object active() {
            GLContext context = owner != null ? owner : GLContext.currentOrNull();
            return context == null ? null : context.timeElapsedOwner();
        }

        @Override
        public void setActive(Object timer) {
            owner.setTimeElapsedOwner(timer);
        }
    }
}
