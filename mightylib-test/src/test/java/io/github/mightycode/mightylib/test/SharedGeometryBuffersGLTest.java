package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.renderer._2D.batch.BatchFormat;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.EBatchAttributeType;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.SharedGeometry2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.SharedGeometryBuffers;
import io.github.mightycode.mightylib.main.Views;
import org.junit.jupiter.api.Test;
import org.lwjgl.BufferUtils;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.opengl.GL15C.glBindBuffer;
import static org.lwjgl.opengl.GL15C.glGetBufferSubData;
import static org.lwjgl.opengl.GL31C.GL_COPY_READ_BUFFER;

// The shared geometry of the 2D batch on OpenGL: a range sent, then read back after the buffers grew; ranges refused
@MightySceneTest(config = SceneRunnerTest.Config.class)
class SharedGeometryBuffersGLTest {
    // Vertices of 8 bytes: two floats
    private static final BatchFormat FORMAT = BatchFormat.builder("sharedGeometryTest")
            .vertex("aPosition", 2, EBatchAttributeType.FLOAT).build();

    private static ByteBuffer vertices(int count, float seed) {
        ByteBuffer bytes = BufferUtils.createByteBuffer(count * 8);
        for (int i = 0; i < count; ++i)
            bytes.putFloat(seed + i).putFloat(-seed - i);
        bytes.flip();
        return bytes;
    }

    private static IntBuffer indices(int count, int vertices) {
        IntBuffer indices = BufferUtils.createIntBuffer(count);
        for (int i = 0; i < count; ++i)
            indices.put(i % vertices);
        indices.flip();
        return indices;
    }

    @Test
    void rangeKeptWhenTheBuffersGrow(SceneRunner runner) {
        runner.frames(1);
        try (Views.Scope ignored = Views.enter(runner.scene())) {
            SharedGeometryBuffers shared = SharedGeometryBuffers.of(Views.engine().glResources());
            SharedGeometryBuffers.Geometry geometry = shared.geometry(FORMAT);
            long usedBefore = shared.usedBytes();

            int small = geometry.allocate(vertices(30, 1000f), indices(90, 30));
            int generation = geometry.generation();
            int oldVertexBuffer = geometry.vertexBuffer();
            // More vertices and indices than the first capacities: both buffers made again, their content copied
            int large = geometry.allocate(vertices(10_000, 5f), indices(20_000, 10_000));
            assertTrue(geometry.generation() > generation);
            assertNotEquals(oldVertexBuffer, geometry.vertexBuffer());
            assertTrue(geometry.capacityBytes() >= 10_030 * 8L + 20_090 * 4L);
            assertEquals(usedBefore + 10_030 * 8L + 20_090 * 4L, shared.usedBytes());

            ByteBuffer read = BufferUtils.createByteBuffer(30 * 8);
            glBindBuffer(GL_COPY_READ_BUFFER, geometry.vertexBuffer());
            glGetBufferSubData(GL_COPY_READ_BUFFER, (long) geometry.firstVertex(small) * 8, read);
            assertEquals(vertices(30, 1000f), read);
            IntBuffer readIndices = BufferUtils.createIntBuffer(90);
            glBindBuffer(GL_COPY_READ_BUFFER, geometry.indexBuffer());
            glGetBufferSubData(GL_COPY_READ_BUFFER, (long) geometry.firstIndex(small) * 4, readIndices);
            assertEquals(indices(90, 30), readIndices);
            // The large range too, after the small one
            ByteBuffer readLarge = BufferUtils.createByteBuffer(10_000 * 8);
            glBindBuffer(GL_COPY_READ_BUFFER, geometry.vertexBuffer());
            glGetBufferSubData(GL_COPY_READ_BUFFER, (long) geometry.firstVertex(large) * 8, readLarge);
            glBindBuffer(GL_COPY_READ_BUFFER, 0);
            assertEquals(vertices(10_000, 5f), readLarge);

            geometry.release(small);
            geometry.release(large);
            assertFalse(geometry.isHeld(small));
            assertTrue(shared.describe().has("sharedGeometryTest"));
            shared.delete(FORMAT);
            assertFalse(shared.describe().has("sharedGeometryTest"));
        }
    }

    // SharedGeometry2D.add checks what it sends: an index outside of the vertices or a partial triangle is refused
    // before any buffer of the format is made
    @Test
    void indicesOutsideOfTheVerticesRefused(SceneRunner runner) {
        BatchFormat format = BatchFormat.builder("sharedGeometryRefusedTest")
                .vertex("aPosition", 2, EBatchAttributeType.FLOAT)
                .instance("aValue", 1, EBatchAttributeType.FLOAT)
                .sharedGeometry().build();
        runner.frames(1);
        try (Views.Scope ignored = Views.enter(runner.scene())) {
            SharedGeometry2D shared = SharedGeometry2D.of(Views.engine());
            IntBuffer outside = BufferUtils.createIntBuffer(3).put(0).put(1).put(3);
            outside.flip();
            assertThrows(IllegalArgumentException.class, () -> shared.add(format, vertices(3, 0f), outside));
            IntBuffer negative = BufferUtils.createIntBuffer(3).put(0).put(-1).put(2);
            negative.flip();
            assertThrows(IllegalArgumentException.class, () -> shared.add(format, vertices(3, 0f), negative));
            assertThrows(IllegalArgumentException.class, () -> shared.add(format, vertices(3, 0f), indices(4, 3)));
            assertThrows(IllegalArgumentException.class, () -> shared.add(FORMAT, vertices(3, 0f), indices(3, 3)));
            assertFalse(SharedGeometryBuffers.of(Views.engine().glResources()).describe()
                    .has("sharedGeometryRefusedTest"));
            assertTrue(shared.maxTableTexels() >= 65_536);
        }
    }
}
