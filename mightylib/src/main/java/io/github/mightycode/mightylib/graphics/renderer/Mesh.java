package io.github.mightycode.mightylib.graphics.renderer;

import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.internal.LiveObjects;
import io.github.mightycode.mightylib.graphics.internal.RefCount;
import io.github.mightycode.mightylib.graphics.internal.SharedObjects;
import io.github.mightycode.mightylib.graphics.renderer.utils.EDrawMode;
import io.github.mightycode.mightylib.graphics.utils.GenDeleteResources;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.utils.EngineStats;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.math.MightyMath;
import org.lwjgl.BufferUtils;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Arrays;

import static org.lwjgl.opengl.ARBVertexArrayObject.glBindVertexArray;
import static org.lwjgl.opengl.GL32.*;
import static org.lwjgl.opengl.GL40.GL_PATCHES;

/**
 * Geometry only: vertex buffers (one per attribute, each on a channel = attribute location in the shader),
 * an optional element buffer, the draw mode, and one vertex array per OpenGL context. The program and the
 * OpenGL state of the draw belong to the renderers (MeshRenderer) which draw the mesh.
 * <p>
 * Shareable: each renderer that draws it retains it (retain) and releases it when unloaded (release); the last
 * release unloads it. A mesh created by a renderer is retained by it only; one created by the game starts without
 * reference, and the game retains it itself to keep it after its renderers. The attributes a draw reads are decided
 * by the shader: a channel the shader does not read is ignored.
 * <p>
 * Hooks: draw() (instanced draw for example), called with the vertex array bound; unload() (release what the
 * subclass created, then call super). The other methods are final.
 */
public class Mesh {
    public static final int STATIC_STORE = GL_STATIC_DRAW;
    public static final int DYNAMIC_STORE = GL_DYNAMIC_DRAW;
    public static final int STREAM_STORE = GL_STREAM_DRAW;

    public static final int COMMON_VERTEX_POSITION_CHANNEL = 0;
    public static final int COMMON_TEXTURE_POSITION_CHANNEL = 1;
    public static final int COMMON_NORMAL_POSITION_CHANNEL = 2;
    // 2D: the region of the texture a vertex reads (left, right, top, bottom; 2D/essential/texture2DV.glsl)
    public static final int COMMON_TEXTURE_REGION_CHANNEL = 2;

    private int eboStorage;

    private int ebo;

    // A vertex array of one OpenGL context, set up for the layout of the given version
    private static final class VaoEntry {
        final GLContext context;
        final int id;
        int version = -1;

        VaoEntry(GLContext context, int id) {
            this.context = context;
            this.id = id;
        }
    }

    // One vertex array per context that draws this mesh, created when it first does
    private final ArrayList<VaoEntry> vaoEntries = new ArrayList<>(1);
    private VaoEntry lastEntry;
    // Changes with each change of the buffers and attributes: a vertex array of another version is rebuilt
    private int layoutVersion;
    // Size and kind of each attribute, to set a new vertex array up
    private final ArrayList<Integer> vbosVertexSize;
    private final ArrayList<Boolean> vbosInteger;

    private final ArrayList<Integer> vbos;
    // Channel (attribute location in the shader) of each vbo
    private final ArrayList<Integer> vbosChannel;
    private final ArrayList<Integer> vbosStorage;
    // Number of elements currently allocated for each vbo, to update without reallocating when it doesn't change
    private final ArrayList<Integer> vbosSize;
    private final ArrayList<Boolean> vbosEnable;
    private int indicesSize;

    private boolean useEbo;
    private int verticesToDraw;

    private EDrawMode drawMode;

    // The copy of the float vbos and of the ebo on the CPU, null until keepCpuData
    private MeshCpuData cpuData;
    // Reused by the uploads of a part of a vbo, created at the first one
    private FloatBuffer partUploadBuffer;
    private int glDrawMode;

    // The live meshes of the engine of the view that creates the mesh
    private final LiveObjects<Mesh> liveMeshes = SharedObjects.of(Views.engine().glResources()).meshes();

    // The renderers (and the game) that use this mesh: the last release unloads it
    private final RefCount references = new RefCount("Mesh", () -> {
        liveMeshes.unregister(this);
        unload();
    });

    public Mesh(boolean useEbo) {
        liveMeshes.register(this);
        setDrawMode(EDrawMode.Triangles);

        verticesToDraw = 0;
        indicesSize = 0;

        vbos = new ArrayList<>();
        vbosChannel = new ArrayList<>();
        vbosStorage = new ArrayList<>();
        vbosSize = new ArrayList<>();
        vbosEnable = new ArrayList<>();
        vbosVertexSize = new ArrayList<>();
        vbosInteger = new ArrayList<>();
        ebo = 0;
        eboStorage = STATIC_STORE;
        bind();
        setUseEbo(useEbo);
    }

    // Add a float attribute on the next free channel, returns the index of its vbo (for updateVbo)
    public final int addVboFloat(float[] vertices, int vertexSize, int storage) {
        return addVboFloat(nextFreeChannel(), vertices, vertexSize, storage);
    }

    // Add a float attribute on the given channel (location in the shader), returns the index of its vbo (for updateVbo)
    public final int addVboFloat(int channel, float[] vertices, int vertexSize, int storage) {
        checkChannelFree(channel);

        bind();
        int vbo = GenDeleteResources.GenBuffers();
        Logger.CheckOpenGLError("Gen vbo buffer : " + vbo);

        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        Logger.CheckOpenGLError("bind vbo buffer : " + vbo);

        FloatBuffer buffer = BufferUtils.createFloatBuffer(vertices.length);
        buffer.put(vertices).flip();

        glBufferData(GL_ARRAY_BUFFER, buffer, storage);
        Logger.CheckOpenGLError("Buffer vbo buffer : " + storage + " of size : " + vertices.length);

        glVertexAttribPointer(channel, vertexSize, GL_FLOAT, false, 0, 0);
        Logger.CheckOpenGLError("Vbo attrib pointer : " + vbo);

        if (cpuData != null)
            cpuData.addVbo(vbos.size(), vertices);
        return endAddVbo(vbo, channel, vertices.length, vertexSize, storage, false);
    }

    // Add an integer attribute on the next free channel, returns the index of its vbo (for updateVbo)
    public final int addVboInt(int[] vertices, int vertexSize, int storage){
        return addVboInt(nextFreeChannel(), vertices, vertexSize, storage);
    }

    // Add an integer attribute on the given channel (location in the shader), returns the index of its vbo
    public final int addVboInt(int channel, int[] vertices, int vertexSize, int storage){
        checkChannelFree(channel);

        bind();
        int vbo = GenDeleteResources.GenBuffers();

        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        glBufferData(GL_ARRAY_BUFFER, vertices, storage);
        glVertexAttribIPointer(channel, vertexSize, GL_INT,0, 0);

        if (cpuData != null)
            cpuData.addVbo(vbos.size(), null);
        return endAddVbo(vbo, channel, vertices.length, vertexSize, storage, true);
    }

    // The lowest channel without attribute: the rank of the vbo when no channel is given explicitly
    private int nextFreeChannel() {
        int channel = 0;
        while (vbosChannel.contains(channel))
            ++channel;

        return channel;
    }

    private void checkChannelFree(int channel) {
        if (channel < 0)
            throw new IllegalArgumentException("Negative attribute channel : " + channel);

        if (vbosChannel.contains(channel))
            throw new IllegalArgumentException("Attribute channel " + channel + " already used by this mesh");
    }

    private int endAddVbo(int vbo, int channel, int arrayLength, int vertexSize, int storage, boolean integer){
        verticesToDraw = arrayLength / vertexSize;
        vbos.add(vbo);
        vbosChannel.add(channel);
        vbosStorage.add(storage);
        vbosSize.add(arrayLength);
        vbosVertexSize.add(vertexSize);
        vbosInteger.add(integer);
        vbosEnable.add(false);
        enableVbo(channel);
        layoutChanged();

        return vbos.size() - 1;
    }


    /**
     * Replaces the whole vbo. With a copy on the CPU (keepCpuData) only the copy is written: the vbo is sent before
     * the next draw that reads it (bind), once for all the updates in between, never when the mesh is only drawn
     * by the 2D batch. Without copy: sent now.
     */
    public final void updateVbo(float[] vertices, int vboPosition){
        if (cpuData != null) {
            cpuData.setVbo(vboPosition, vertices);
            return;
        }

        Engine.current().stats().countBufferUpload((long) vertices.length * Float.BYTES);
        bind();
        glBindBuffer(GL_ARRAY_BUFFER, vbos.get(vboPosition));

        // Same size: overwrite the existing storage instead of reallocating it
        if (vbosSize.get(vboPosition) == vertices.length) {
            glBufferSubData(GL_ARRAY_BUFFER, 0, vertices);
        } else {
            glBufferData(GL_ARRAY_BUFFER, vertices, vbosStorage.get(vboPosition));
            vbosSize.set(vboPosition, vertices.length);
        }
    }

    public final void updateVbo(int[] vertices, int vboPosition){
        Engine.current().stats().countBufferUpload((long) vertices.length * Integer.BYTES);
        bind();
        glBindBuffer(GL_ARRAY_BUFFER, vbos.get(vboPosition));

        // Same size: overwrite the existing storage instead of reallocating it
        if (vbosSize.get(vboPosition) == vertices.length) {
            glBufferSubData(GL_ARRAY_BUFFER, 0, vertices);
        } else {
            glBufferData(GL_ARRAY_BUFFER, vertices, vbosStorage.get(vboPosition));
            vbosSize.set(vboPosition, vertices.length);
        }
    }


    /**
     * Replaces the part of the vbo from startIndex, an offset in bytes. Like updateVbo, only written in the copy on
     * the CPU when the mesh keeps one and knows this vbo (sent before the next draw), sent now otherwise.
     */
    public final void updateSubVbo(float[] vertices, int vboPosition, int startIndex){
        if (cpuData != null) {
            cpuData.setSubVbo(vboPosition, vertices, startIndex);
            if (cpuData.vbo(vboPosition) != null)
                return;
        }

        Engine.current().stats().countBufferUpload((long) vertices.length * Float.BYTES);
        bind();
        glBindBuffer(GL_ARRAY_BUFFER, vbos.get(vboPosition));
        glBufferSubData(GL_ARRAY_BUFFER, startIndex, vertices);
    }

    /**
     * Sends a part of the vbo again: count values from start (a number of values, not of bytes), read at the same place
     * of an array that holds the whole vbo. Like updateVbo with a copy on the CPU.
     */
    public final void updateVboPart(float[] vertices, int vboPosition, int start, int count) {
        if (cpuData != null) {
            updateSubVbo(Arrays.copyOfRange(vertices, start, start + count), vboPosition, start * Float.BYTES);
            return;
        }

        Engine.current().stats().countBufferUpload((long) count * Float.BYTES);
        bind();
        glBindBuffer(GL_ARRAY_BUFFER, vbos.get(vboPosition));
        glBufferSubData(GL_ARRAY_BUFFER, (long) start * Float.BYTES, uploadBuffer(vertices, start, count));
    }

    public final void updateSubVbo(int[] vertices, int vboPosition, int startIndex){
        Engine.current().stats().countBufferUpload((long) vertices.length * Integer.BYTES);
        bind();
        glBindBuffer(GL_ARRAY_BUFFER, vbos.get(vboPosition));
        glBufferSubData(GL_ARRAY_BUFFER, startIndex, vertices);
    }


    // Stop feeding the attribute of this channel (no effect when the mesh has none on it)
    public final void disableVbo(int channel){
        int index = vbosChannel.indexOf(channel);
        if (index == -1)
            return;

        if (vbosEnable.get(index)) {
            bind();
            glDisableVertexAttribArray(channel);
            vbosEnable.set(index, false);
            layoutChanged();
        }
    }

    // Feed again the attribute of this channel (no effect when the mesh has none on it)
    public final void enableVbo(int channel){
        int index = vbosChannel.indexOf(channel);
        if (index == -1)
            return;

        if (!vbosEnable.get(index)) {
            bind();
            glEnableVertexAttribArray(channel);
            Logger.CheckOpenGLError("Vbo enable attrib : " + channel);
            vbosEnable.set(index, true);
            layoutChanged();
        }
    }

    // A vbo of the mesh is on this channel
    public final boolean hasChannel(int channel) {
        return vbosChannel.contains(channel);
    }

    public final boolean isEnableVbo(int channel) {
        int index = vbosChannel.indexOf(channel);
        return index != -1 && vbosEnable.get(index);
    }

    public final void addAllVbo(float[] vertices, int[] vertexSizes, int ... storage){
        int oneLineSize = MightyMath.Sum(vertexSizes);
        int currentSum = 0;

        for (int i = 0; i < vertexSizes.length; ++i){
            float[] coordinatesInfo = new float[vertices.length / oneLineSize * vertexSizes[i]];
            for (int line = 0; line < vertices.length / oneLineSize; ++line){
                for (int inLine = 0; inLine < vertexSizes[i]; ++inLine){
                    coordinatesInfo[line * vertexSizes[i] + inLine]
                            = vertices[line * oneLineSize + currentSum + inLine];
                }
            }

            addVboFloat(coordinatesInfo, vertexSizes[i], storage[i]);
            currentSum += vertexSizes[i];
        }
    }


    public final void setUseEbo(boolean state){
        if (this.useEbo && ebo != 0)
            GenDeleteResources.DeleteBuffersEBO(this.ebo);

        this.useEbo = state;

        if (this.useEbo)
            ebo = GenDeleteResources.GenBuffersEBO();

        layoutChanged();
    }


    public final void setEboStorage(int eboStorage){
        this.eboStorage = eboStorage;
    }

    public final void setEbo(int[] indices){
        setEbo(indices, indices.length);
    }

    public final void setEbo(int[] indices, int indicesSize){
        bind();
        this.indicesSize = indicesSize;
        if (cpuData != null)
            cpuData.setIndices(indices, indicesSize);

        if (!useEbo)
            Logger.Error(Logger.CATEGORY_GL, "Mesh: indices given to a mesh without EBO, ignored");

        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, ebo);
        Logger.CheckOpenGLError("Bind ebo : " + ebo);
        glBufferData(GL_ELEMENT_ARRAY_BUFFER, indices, eboStorage);
        Logger.CheckOpenGLError("Buffer ebo data");
    }

    public final void setEboNumberIndex(int newIndexSize) {
        this.indicesSize = newIndexSize;
        if (cpuData != null)
            cpuData.setIndexCount(newIndexSize);
    }

    public final void updateEbo(int[] newArray, int startIndex) {
        bind();
        if (!useEbo) {
            Logger.Error(Logger.CATEGORY_GL, "Mesh: indices updated on a mesh without EBO, ignored");
            return;
        }

        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, ebo);
        glBufferSubData(GL_ELEMENT_ARRAY_BUFFER, startIndex, newArray);
        if (cpuData != null)
            cpuData.updateIndices(newArray, startIndex);
    }

    /**
     * Bind the vertex array of the current OpenGL context. Vertex arrays are not shared between contexts: each
     * context has its own, created at the first bind and rebuilt from the layout (buffers, attributes, element
     * buffer) when it changed. The buffers themselves are shared. The vbos updated in the copy on the CPU since their
     * last upload are sent first (keepCpuData, updateVbo).
     */
    public final void bind(){
        GLContext context = GLContext.current();
        VaoEntry entry = lastEntry;
        if (entry == null || entry.context != context)
            entry = entryFor(context);

        lastEntry = entry;
        if (entry.version != layoutVersion)
            rebuild(entry);
        else
            glBindVertexArray(entry.id);

        if (cpuData != null && cpuData.hasDirty())
            uploadDirtyVbos();

        // Called for each draw: avoid building the message when checks are disabled
        if (Logger.isGLErrorCheck())
            Logger.CheckOpenGLError("Bind vao buffer : " + entry.id);
    }

    // Sends the floats of each vbo changed in the copy on the CPU since its last upload (main thread only)
    private void uploadDirtyVbos() {
        EngineStats stats = Engine.current().stats();
        for (int i = 0; i < vbos.size(); ++i) {
            int start = cpuData.dirtyStart(i);
            if (start < 0)
                continue;

            float[] data = cpuData.vbo(i);
            glBindBuffer(GL_ARRAY_BUFFER, vbos.get(i));
            if (vbosSize.get(i) != data.length) {
                // Size changed: reallocate the storage
                stats.countBufferUpload((long) data.length * Float.BYTES);
                glBufferData(GL_ARRAY_BUFFER, data, vbosStorage.get(i));
                vbosSize.set(i, data.length);
            } else if (start == 0 && cpuData.dirtyEnd(i) == data.length) {
                stats.countBufferUpload((long) data.length * Float.BYTES);
                glBufferSubData(GL_ARRAY_BUFFER, 0, data);
            } else {
                int count = cpuData.dirtyEnd(i) - start;
                stats.countBufferUpload((long) count * Float.BYTES);
                glBufferSubData(GL_ARRAY_BUFFER, (long) start * Float.BYTES, uploadBuffer(data, start, count));
            }
        }
        cpuData.clearDirty();

        if (Logger.isGLErrorCheck())
            Logger.CheckOpenGLError("Upload of the vbos changed on the CPU");
    }

    // A part of an array in the direct buffer kept for the uploads of a part of a vbo (grown when too small)
    private FloatBuffer uploadBuffer(float[] data, int start, int count) {
        if (partUploadBuffer == null || partUploadBuffer.capacity() < count)
            partUploadBuffer = BufferUtils.createFloatBuffer(Math.max(count, partUploadBuffer == null ? 64 : partUploadBuffer.capacity() * 2));

        partUploadBuffer.clear();
        partUploadBuffer.put(data, start, count).flip();
        return partUploadBuffer;
    }

    private VaoEntry entryFor(GLContext context) {
        // A destroyed context took its vertex arrays with it
        vaoEntries.removeIf(entry -> entry.context.isDestroyed());

        for (VaoEntry entry : vaoEntries) {
            if (entry.context == context)
                return entry;
        }

        // Generated in the current context, which is the one asked for
        VaoEntry entry = new VaoEntry(context, GenDeleteResources.GenVertexArrays());
        vaoEntries.add(entry);
        return entry;
    }

    // Bind the vertex array and set it up like the first one
    private void rebuild(VaoEntry entry) {
        glBindVertexArray(entry.id);

        for (int i = 0; i < vbos.size(); ++i) {
            int channel = vbosChannel.get(i);
            glBindBuffer(GL_ARRAY_BUFFER, vbos.get(i));

            if (vbosInteger.get(i))
                glVertexAttribIPointer(channel, vbosVertexSize.get(i), GL_INT, 0, 0);
            else
                glVertexAttribPointer(channel, vbosVertexSize.get(i), GL_FLOAT, false, 0, 0);

            if (vbosEnable.get(i))
                glEnableVertexAttribArray(channel);
            else
                glDisableVertexAttribArray(channel);
        }

        if (useEbo && ebo != 0)
            glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, ebo);

        entry.version = layoutVersion;
        Logger.CheckOpenGLError("Rebuild vao : " + entry.id);
    }

    // Called after the layout changed through the vertex array of the current context: the others are rebuilt at their next bind
    private void layoutChanged() {
        ++layoutVersion;

        GLContext context = GLContext.current();
        if (lastEntry != null && lastEntry.context == context)
            lastEntry.version = layoutVersion;
    }


    public final void unbind(){
        glBindVertexArray(0);
    }


    // Hook: one draw call of the whole geometry, with the vertex array bound (bind) and the program in use
    public void draw(){
        Engine.current().stats().countDrawCall();

        if (useEbo)
            glDrawElements(glDrawMode, indicesSize, GL_UNSIGNED_INT, 0);
        else
            glDrawArrays(glDrawMode, 0, verticesToDraw);
    }


    public final String status(){
        return "ebo " + ebo + ", vaos " + vaoEntries.size() + ", size " + indicesSize;
    }


    public final void setDrawMode(EDrawMode drawMode) {
        this.drawMode = drawMode;

        switch (drawMode){
            case Triangles:
                glDrawMode = GL_TRIANGLES;
                break;
            case Lines:
                glDrawMode = GL_LINES;
                break;
            case LineStrip:
                glDrawMode = GL_LINE_STRIP;
                break;
            case LineLoop:
                glDrawMode = GL_LINE_LOOP;
                break;
            case LineAdjacency:
                glDrawMode = GL_LINES_ADJACENCY;
                break;
            case LineStripAdjacency:
                glDrawMode = GL_LINE_STRIP_ADJACENCY;
                break;
            case TriangleStrip:
                glDrawMode = GL_TRIANGLE_STRIP;
                break;
            case TriangleFan:
                glDrawMode = GL_TRIANGLE_FAN;
                break;
            case TrianglesAdjacency:
                glDrawMode = GL_TRIANGLES_ADJACENCY;
                break;
            case TriangleStripAdjacency:
                glDrawMode = GL_TRIANGLE_STRIP_ADJACENCY;
                break;
            case Patches:
                glDrawMode = GL_PATCHES;
                break;
            default:
                // Nothing to do for the other values
                break;
        }
    }

    /**
     * Keeps on the CPU a copy of what is sent to the float vbos and to the ebo from now on (a vbo or an ebo sent before
     * is unknown until updated again): the batched draws of a 2D MeshRenderer read it (MeshRenderer.submitToBatch).
     * Costs a copy of each update. Ask it right after the creation of the mesh.
     */
    public final Mesh keepCpuData() {
        if (cpuData != null)
            return this;

        cpuData = new MeshCpuData();
        for (int i = 0; i < vbos.size(); ++i)
            cpuData.addVbo(i, null);
        if (indicesSize > 0)
            cpuData.forgetIndices();
        return this;
    }

    public final boolean isKeepingCpuData() {
        return cpuData != null;
    }

    // The copy on the CPU, null without keepCpuData
    MeshCpuData cpuData() {
        return cpuData;
    }

    int vboChannel(int vbo) {
        return vbosChannel.get(vbo);
    }

    int vboVertexSize(int vbo) {
        return vbosVertexSize.get(vbo);
    }

    boolean isVboEnabled(int vbo) {
        return vbosEnable.get(vbo);
    }

    public final EDrawMode getDrawMode(){
        return drawMode;
    }

    // Number of vertex buffers (attributes)
    public final int getVboCount() {
        return vbos.size();
    }

    // Vertices drawn without element buffer (from the last vbo added)
    public final int getVertexCount() {
        return verticesToDraw;
    }

    // Indices drawn with the element buffer
    public final int getIndexCount() {
        return indicesSize;
    }

    public final boolean isUsingEbo() {
        return useEbo;
    }

    public final void unloadVBO() {
        for (int vbo : vbos){
            GenDeleteResources.DeleteBuffers(vbo);
        }

        vbos.clear();
        vbosEnable.clear();
        vbosStorage.clear();
        vbosSize.clear();
        vbosVertexSize.clear();
        vbosInteger.clear();
        vbosChannel.clear();
        if (cpuData != null)
            cpuData.clearVbos();
        layoutChanged();
    }

    /** One more user of this mesh (a renderer that draws it, or the game to keep it). */
    public final void retain() {
        references.retain();
    }

    /**
     * A user is done with this mesh: the last one unloads it.
     * @return true when this release unloaded the mesh
     * @throws IllegalStateException when released more times than retained
     */
    public final boolean release() {
        return references.release();
    }

    /** Number of users that retained this mesh and did not release it. */
    public final int references() {
        return references.references();
    }

    public void unload(){
        unloadVBO();

        // Each vertex array is deleted in its own context
        for (VaoEntry entry : vaoEntries)
            entry.context.deleteVertexArray(entry.id);
        vaoEntries.clear();
        lastEntry = null;

        if (useEbo)
            GenDeleteResources.DeleteBuffersEBO(ebo);
    }
}
