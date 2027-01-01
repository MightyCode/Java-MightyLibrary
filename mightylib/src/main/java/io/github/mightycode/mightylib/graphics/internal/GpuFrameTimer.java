package io.github.mightycode.mightylib.graphics.internal;

import io.github.mightycode.mightylib.graphics.utils.GenDeleteResources;
import io.github.mightycode.mightylib.utils.Logger;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import static org.lwjgl.opengl.GL15.GL_QUERY_RESULT;
import static org.lwjgl.opengl.GL15.GL_QUERY_RESULT_AVAILABLE;
import static org.lwjgl.opengl.GL15.nglGetQueryObjectiv;
import static org.lwjgl.opengl.GL33.GL_TIMESTAMP;
import static org.lwjgl.opengl.GL33.glQueryCounter;
import static org.lwjgl.opengl.GL33.nglGetQueryObjectui64v;

/**
 * The GPU time of the drawing of a window: the GPU writes its clock before and after the commands of a frame
 * (GL_TIMESTAMP). Unlike GpuTimer, it can hold measures of GL_TIME_ELAPSED between its two ends (OpenGL runs one of
 * these at a time). The results come a few frames late and are never waited for. One timer by window, in the OpenGL
 * context of its first begin; main thread.
 */
public final class GpuFrameTimer {
    // Frames waiting for their result: the GPU can be a few frames behind
    static final int RING = 4;

    // The GL calls, apart for a test without OpenGL
    interface IQueries {
        int create();

        void delete(int query);

        // The clock of the GPU is written in the query once the commands sent before are done
        void stamp(int query);

        boolean available(int query);

        long resultNanos(int query);
    }

    private final IQueries queries;
    private final int[] starts = new int[RING];
    private final int[] ends = new int[RING];
    private final boolean[] pending = new boolean[RING];
    // The slot of the next frame; the oldest pending one is the first after it in the ring
    private int next;
    private boolean created;
    private boolean measuring;
    private boolean released;
    private long lastNanos = -1;

    /** Its queries are created at its first begin, in the context current then. */
    public GpuFrameTimer() {
        this(new GLQueries());
    }

    GpuFrameTimer(IQueries queries) {
        this.queries = queries;
    }

    /**
     * Before the first command of the frame: the results the GPU finished are read first. The frame is not measured
     * when the GPU is a whole ring behind. A frame that threw before its end is forgotten: its slot is used again.
     */
    public void begin() {
        if (released)
            return;

        if (!created) {
            for (int i = 0; i < RING; ++i) {
                starts[i] = queries.create();
                ends[i] = queries.create();
            }
            created = true;
        }
        poll();
        measuring = !pending[next];
        if (measuring)
            queries.stamp(starts[next]);
    }

    /** After the last command of the frame; nothing when begin did not measure. */
    public void end() {
        if (!measuring)
            return;

        queries.stamp(ends[next]);
        measuring = false;
        pending[next] = true;
        next = (next + 1) % RING;
    }

    /** Reads the results the GPU finished, oldest first, without waiting: begin calls it too. */
    public void poll() {
        if (!created)
            return;

        for (int k = 0; k < RING; ++k) {
            int slot = (next + k) % RING;
            if (!pending[slot])
                continue;
            // The start was written before the end; the later frames are not finished either
            if (!queries.available(ends[slot]))
                return;

            lastNanos = Math.max(0, queries.resultNanos(ends[slot]) - queries.resultNanos(starts[slot]));
            pending[slot] = false;
        }
    }

    /** The last GPU time known in nanoseconds, a few frames late: -1 before the first result. */
    public long lastNanos() {
        return lastNanos;
    }

    /** Deletes the queries: nothing is measured afterward. */
    public void release() {
        measuring = false;
        released = true;
        if (!created)
            return;

        for (int i = 0; i < RING; ++i) {
            queries.delete(starts[i]);
            queries.delete(ends[i]);
        }
        created = false;
    }

    // The queries of the context the timer first began in: the one of its window, current at each of its frames
    private static final class GLQueries implements IQueries {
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
        public void stamp(int query) {
            // The draws waiting in the 2D batches belong to what was drawn before the stamp
            owner.flushDraws(GLContext.CAUSE_CONTEXT);
            glQueryCounter(query, GL_TIMESTAMP);
            if (Logger.isGLErrorCheck())
                Logger.CheckOpenGLError("Time stamp of the GPU");
        }

        @Override
        public boolean available(int query) {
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
    }
}
