package io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal;

import io.github.mightycode.mightylib.graphics.GLResources;
import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.internal.GraphicsAccess;
import io.github.mightycode.mightylib.graphics.internal.IGLSharedState;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.BatchFormat;
import io.github.mightycode.mightylib.graphics.utils.GenDeleteResources;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.utils.Logger;
import org.json.JSONObject;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import static org.lwjgl.opengl.GL11C.GL_NO_ERROR;
import static org.lwjgl.opengl.GL11C.GL_OUT_OF_MEMORY;
import static org.lwjgl.opengl.GL11C.glGetError;
import static org.lwjgl.opengl.GL15C.GL_STATIC_DRAW;
import static org.lwjgl.opengl.GL15C.glBindBuffer;
import static org.lwjgl.opengl.GL15C.glBufferData;
import static org.lwjgl.opengl.GL15C.glBufferSubData;
import static org.lwjgl.opengl.GL31C.GL_COPY_READ_BUFFER;
import static org.lwjgl.opengl.GL31C.GL_COPY_WRITE_BUFFER;
import static org.lwjgl.opengl.GL31C.glCopyBufferSubData;

/*
 * The shared geometry of the 2D batch of an engine (GLResources.shared: one per engine and share group): for each
 * format of shared geometry, a vertex buffer and an index buffer holding the ranges of SharedGeometryRanges, drawn by
 * glDrawElementsInstancedBaseVertex (indices relative to the first vertex of their range). A range is sent once
 * (glBufferSubData). When the ranges outgrow a buffer, it is made again at the new capacity, its content copied
 * (glCopyBufferSubData), the old one deleted: generation() changes, and the vertex arrays of each context that read it
 * (FormatArrays) are pointed at the new buffers at their next draw. Uploads and copies go through GL_COPY_READ_BUFFER
 * and GL_COPY_WRITE_BUFFER: no vertex array nor GL_ARRAY_BUFFER binding is touched. Never compacted nor made smaller.
 * Deleted with GLResources. Main thread, a context of the share group current.
 */
public final class SharedGeometryBuffers implements IGLSharedState {
    // Stamps of the buffers made, unique in the process: a vertex array knows the buffers it reads
    private static final AtomicLong STAMPS = new AtomicLong();

    private final GLResources glResources;
    private final Map<BatchFormat, Geometry> geometries = new IdentityHashMap<>();
    // The same geometries, read by index: the totals of each frame create no iterator
    private final List<Geometry> geometryList = new ArrayList<>();
    // Kept once read: a range is released after the GL resources are unloaded when the engine stops
    private Batches2D batches;

    private SharedGeometryBuffers(GLResources glResources) {
        this.glResources = glResources;
    }

    // The shared geometry of these GL resources, made at the first call (its buffers at the first range)
    public static SharedGeometryBuffers of(GLResources glResources) {
        return GraphicsAccess.glResources().shared(glResources, SharedGeometryBuffers.class,
                () -> new SharedGeometryBuffers(glResources));
    }

    // The geometry of this format, made at the first call
    public Geometry geometry(BatchFormat format) {
        Geometry geometry = geometries.get(format);
        if (geometry == null) {
            if (format.vertexBytes() == 0)
                throw new IllegalArgumentException("Batch format " + format.name() + " has no vertex attribute");
            geometry = new Geometry(format);
            geometries.put(format, geometry);
            geometryList.add(geometry);
        }
        return geometry;
    }

    /*
     * The buffers of these formats made now, at their first capacity (those of the formats registered, at the start of
     * the engine): a range sent later creates no GL object until they grow
     */
    public void prepare(Iterable<BatchFormat> formats) {
        for (BatchFormat format : formats)
            geometry(format).fitBuffers();
    }

    // The buffers of this format deleted, its ranges lost, the vertex arrays of the format in every context with them
    // (a format of a test, of a project unloaded)
    public void delete(BatchFormat format) {
        Geometry geometry = geometries.remove(format);
        if (geometry != null) {
            geometryList.remove(geometry);
            Batches2D.of(glResources).forget(format);
            geometry.deleteBuffers();
        }
    }

    // The geometry of this format, null when none was made
    Geometry geometryOrNull(BatchFormat format) {
        return geometries.get(format);
    }

    // The frame of the engine (the frames in flight of a range given back)
    long frame() {
        if (batches == null)
            batches = Batches2D.of(glResources);
        return batches.frame();
    }

    // Ranges held, bytes of the vertices and indices used (held, or waiting to be reused), bytes of the buffers
    public int rangeCount() {
        int count = 0;
        for (int i = 0; i < geometryList.size(); ++i)
            count += geometryList.get(i).ranges.rangeCount();
        return count;
    }

    public long usedBytes() {
        long bytes = 0;
        for (int i = 0; i < geometryList.size(); ++i)
            bytes += geometryList.get(i).usedBytes();
        return bytes;
    }

    public long capacityBytes() {
        long bytes = 0;
        for (int i = 0; i < geometryList.size(); ++i)
            bytes += geometryList.get(i).capacityBytes();
        return bytes;
    }

    // For the command batch: each format, its ranges, its used bytes and its capacity
    public JSONObject describe() {
        JSONObject formats = new JSONObject();
        for (Geometry geometry : geometries.values())
            formats.put(geometry.format.name(), new JSONObject().put("ranges", geometry.ranges.rangeCount())
                    .put("usedBytes", geometry.usedBytes()).put("capacityBytes", geometry.capacityBytes())
                    .put("generation", geometry.generation));
        return formats;
    }

    @Override
    public void delete() {
        for (Geometry geometry : geometries.values())
            geometry.deleteBuffers();
        geometries.clear();
        geometryList.clear();
    }

    /*
     * The buffers of one format of shared geometry and its ranges. A range is a handle of SharedGeometryRanges: its
     * vertices from firstVertex, its indices from firstIndex.
     */
    public final class Geometry {
        private final BatchFormat format;
        private final int vertexBytes;
        private final SharedGeometryRanges ranges = new SharedGeometryRanges();
        private int vertexBuffer = -1;
        private int indexBuffer = -1;
        // The capacities of the buffers made (vertices, indices), and the version of the ranges they hold
        private int vertexCapacity;
        private int indexCapacity;
        private int generation;
        private long stamp = -1;
        private boolean deleted;

        private Geometry(BatchFormat format) {
            this.format = format;
            vertexBytes = format.vertexBytes();
        }

        public BatchFormat format() {
            return format;
        }

        /*
         * A new range holding these vertices (from position to limit, whole vertices of the format) and these indices
         * (from position to limit, each a vertex of the range, 0 for its first): its handle. Sent now (a context of the
         * share group current).
         */
        public int allocate(ByteBuffer vertices, IntBuffer indices) {
            int bytes = vertices.remaining();
            if (bytes == 0 || bytes % vertexBytes != 0)
                throw new IllegalArgumentException(bytes + " bytes of vertices of the format " + format.name()
                        + " (" + vertexBytes + " bytes each)");
            int vertexCount = bytes / vertexBytes;
            int indexCount = indices.remaining();
            int handle = ranges.allocate(vertexCount, indexCount, frame());
            try {
                fitBuffers();
            } catch (IllegalStateException e) {
                // No buffer of the new capacity: the range given back, never sent nor drawn
                ranges.release(handle, frame());
                throw e;
            }

            glBindBuffer(GL_COPY_WRITE_BUFFER, vertexBuffer);
            glBufferSubData(GL_COPY_WRITE_BUFFER, (long) ranges.firstVertex(handle) * vertexBytes, vertices);
            glBindBuffer(GL_COPY_WRITE_BUFFER, indexBuffer);
            glBufferSubData(GL_COPY_WRITE_BUFFER, (long) ranges.firstIndex(handle) * Integer.BYTES, indices);
            glBindBuffer(GL_COPY_WRITE_BUFFER, 0);
            Engine.current().stats().countBufferUpload(bytes + (long) indexCount * Integer.BYTES);
            // Shared with the other windows: their contexts only see it once the commands are issued, by one flush
            // before another context is made current (an animated SVG trim rewrites a range at each frame)
            GLContext.current().sharedObjectsWritten();
            if (Logger.isGLErrorCheck())
                Logger.CheckOpenGLError("Send a range of the shared geometry " + format.name());
            return handle;
        }

        // The range is no longer drawn after this frame: its space is reused once the GPU is done with it
        public void release(int handle) {
            ranges.release(handle, frame());
        }

        public int firstVertex(int handle) {
            return ranges.firstVertex(handle);
        }

        public int firstIndex(int handle) {
            return ranges.firstIndex(handle);
        }

        public int indexCount(int handle) {
            return ranges.indexCount(handle);
        }

        public int vertexCount(int handle) {
            return ranges.vertexCount(handle);
        }

        public boolean isHeld(int handle) {
            return ranges.isHeld(handle);
        }

        // -1 before the first range
        public int vertexBuffer() {
            return vertexBuffer;
        }

        public int indexBuffer() {
            return indexBuffer;
        }

        // Changes each time the buffers are made again
        public int generation() {
            return generation;
        }

        // Unique to the buffers made now, in every format and engine: a vertex array reading other ones is pointed again
        public long stamp() {
            return stamp;
        }

        public long usedBytes() {
            return (long) ranges.usedVertices() * vertexBytes + (long) ranges.usedIndices() * Integer.BYTES;
        }

        public long capacityBytes() {
            return (long) vertexCapacity * vertexBytes + (long) indexCapacity * Integer.BYTES;
        }

        /*
         * The buffers made, or made again at the capacity of the ranges with their content.
         * IllegalStateException when the GL has no memory for a new buffer: the old one is kept with its ranges (the
         * capacity of the ranges stays above it: the next allocation tries again)
         */
        private void fitBuffers() {
            boolean verticesFit = vertexBuffer != -1 && vertexCapacity == ranges.vertexCapacity();
            boolean indicesFit = indexBuffer != -1 && indexCapacity == ranges.indexCapacity();
            if (verticesFit && indicesFit)
                return;

            try {
                if (!verticesFit) {
                    vertexBuffer = remake(vertexBuffer, (long) vertexCapacity * vertexBytes,
                            (long) ranges.vertexCapacity() * vertexBytes, false);
                    vertexCapacity = ranges.vertexCapacity();
                }
                if (!indicesFit) {
                    indexBuffer = remake(indexBuffer, (long) indexCapacity * Integer.BYTES,
                            (long) ranges.indexCapacity() * Integer.BYTES, true);
                    indexCapacity = ranges.indexCapacity();
                }
            } finally {
                // Even when the indices failed after the vertices: the vertex arrays read the buffers made
                ++generation;
                stamp = STAMPS.incrementAndGet();
            }
            if (Logger.isGLErrorCheck())
                Logger.CheckOpenGLError("Grow the shared geometry " + format.name());
        }

        /*
         * A buffer of newBytes holding the oldBytes of buffer (deleted); the same buffer when its size is kept.
         * IllegalStateException when the GL has no memory for it: buffer kept, nothing made
         */
        private int remake(int buffer, long oldBytes, long newBytes, boolean elements) {
            if (buffer != -1 && oldBytes == newBytes)
                return buffer;
            int made = elements ? GenDeleteResources.GenBuffersEBO() : GenDeleteResources.GenBuffers();
            glBindBuffer(GL_COPY_WRITE_BUFFER, made);
            glBufferData(GL_COPY_WRITE_BUFFER, newBytes, GL_STATIC_DRAW);
            // Read whatever the error check (rare): copied into a buffer without storage, every range would be lost
            int error = glGetError();
            if (error == GL_OUT_OF_MEMORY) {
                glBindBuffer(GL_COPY_WRITE_BUFFER, 0);
                if (elements)
                    GenDeleteResources.DeleteBuffersEBO(made);
                else
                    GenDeleteResources.DeleteBuffers(made);
                throw new IllegalStateException("The shared geometry " + format.name() + " cannot grow to "
                        + newBytes + " bytes of " + (elements ? "indices" : "vertices") + ": GL out of memory");
            }
            if (error != GL_NO_ERROR)
                Logger.Error(Logger.CATEGORY_GL, "GL error 0x" + Integer.toHexString(error)
                        + " when the shared geometry " + format.name() + " grows");
            if (buffer != -1) {
                glBindBuffer(GL_COPY_READ_BUFFER, buffer);
                glCopyBufferSubData(GL_COPY_READ_BUFFER, GL_COPY_WRITE_BUFFER, 0, 0, oldBytes);
                glBindBuffer(GL_COPY_READ_BUFFER, 0);
                if (elements)
                    GenDeleteResources.DeleteBuffersEBO(buffer);
                else
                    GenDeleteResources.DeleteBuffers(buffer);
            }
            glBindBuffer(GL_COPY_WRITE_BUFFER, 0);
            return made;
        }

        private void deleteBuffers() {
            if (vertexBuffer != -1) {
                GenDeleteResources.DeleteBuffers(vertexBuffer);
                GenDeleteResources.DeleteBuffersEBO(indexBuffer);
                vertexBuffer = indexBuffer = -1;
            }
            stamp = -1;
            vertexCapacity = indexCapacity = 0;
            deleted = true;
        }

        // Its buffers deleted with its format: its ranges are no longer drawn
        public boolean isDeleted() {
            return deleted;
        }
    }
}
