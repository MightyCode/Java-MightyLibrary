package io.github.mightycode.mightylib.graphics.utils;

import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.internal.GLShareGroup;
import org.lwjgl.opengl.GL30;

import static org.lwjgl.opengl.GL30.*;

/**
 * Creation and deletion of the OpenGL objects (buffers, textures, programs, vertex arrays...), followed by kind to find
 * leaks, in the share group of the context current on the calling thread (the engine of that context): an engine
 * counts its objects with {@code engine.glResources().objects()}.
 * <p>
 * Main thread of the engine, with one of its windows' contexts current: without a current OpenGL context on the
 * thread, every call throws IllegalStateException. Deleting an object the group does not follow (deleted twice, or
 * created by another engine) is an ERROR, and the object is not deleted.
 */
public final class GenDeleteResources {
    private GenDeleteResources(){}

    /**
     * The kinds of OpenGL objects that GenDeleteResources creates and follows.
     */
    public enum EGraphicResources {
        VertexArrayBuffer,
        VertexBufferObject,
        ElementBufferObject,
        PixelBufferObject,
        Texture,
        FramebufferObject,
        RenderBufferObject,
        Program,
        QueryObject
    }

    // GL objects only exist in the contexts of the thread that made them current: a call from a worker fails or
    // corrupts the driver state
    private static GLContext Current(String operation) {
        GLContext context = GLContext.currentOrNull();
        if (context == null)
            throw new IllegalStateException(operation + " called from thread " + Thread.currentThread().getName()
                    + " without a current OpenGL context: GL calls must run on the main thread of the engine "
                    + "(MainThread.Execute), once its first window exists");
        return context;
    }

    private static GLShareGroup Group(String operation) {
        return Current(operation).group();
    }

    // Vertex arrays, framebuffers and renderbuffers belong to the context that created them (the current one)
    public static int GenVertexArrays() {
        GLContext context = Current("GenVertexArrays");
        int vao = GL30.glGenVertexArrays();
        context.addVertexArray(vao);
        return vao;
    }

    public static int GenBuffers() {
        GLShareGroup group = Group("GenBuffers");
        int vbo = glGenBuffers();
        group.add(EGraphicResources.VertexBufferObject, vbo);
        return vbo;
    }

    public static void DeleteBuffers(int vbo) {
        if (Group("DeleteBuffers").remove(EGraphicResources.VertexBufferObject, vbo, "DeleteBuffers"))
            glDeleteBuffers(vbo);
    }

    public static int GenBuffersEBO() {
        GLShareGroup group = Group("GenBuffersEBO");
        int ebo = glGenBuffers();
        group.add(EGraphicResources.ElementBufferObject, ebo);
        return ebo;
    }

    public static void DeleteBuffersEBO(int ebo) {
        if (Group("DeleteBuffersEBO").remove(EGraphicResources.ElementBufferObject, ebo, "DeleteBuffersEBO"))
            glDeleteBuffers(ebo);
    }

    // Buffer used to send pixels to a texture (GL_PIXEL_UNPACK_BUFFER)
    public static int GenPixelBuffer() {
        GLShareGroup group = Group("GenPixelBuffer");
        int pbo = glGenBuffers();
        group.add(EGraphicResources.PixelBufferObject, pbo);
        return pbo;
    }

    public static void DeletePixelBuffer(int pbo) {
        if (Group("DeletePixelBuffer").remove(EGraphicResources.PixelBufferObject, pbo, "DeletePixelBuffer"))
            glDeleteBuffers(pbo);
    }

    public static int GenTexture() {
        GLShareGroup group = Group("GenTexture");
        int texture = glGenTextures();
        group.add(EGraphicResources.Texture, texture);
        return texture;
    }

    public static void DeleteTexture(int texture) {
        GLShareGroup group = Group("DeleteTexture");
        if (!group.remove(EGraphicResources.Texture, texture, "DeleteTexture"))
            return;

        // The id can be reused by a new texture, it must not be considered bound anymore
        group.forgetTexture(texture);
        glDeleteTextures(texture);
    }

    // A linked program (its stages are transient: deleted once linked, not counted)
    public static int GenProgram() {
        GLShareGroup group = Group("GenProgram");
        int program = glCreateProgram();
        group.add(EGraphicResources.Program, program);
        return program;
    }

    public static void DeleteProgram(int program) {
        GLShareGroup group = Group("DeleteProgram");
        if (!group.remove(EGraphicResources.Program, program, "DeleteProgram"))
            return;

        // The id can be reused by a new program, it must not be considered bound anymore
        group.forgetProgram(program);
        glDeleteProgram(program);
    }

    public static int GenFramebuffers() {
        GLContext context = Current("GenFramebuffers");
        int fbo = glGenFramebuffers();
        context.addFramebuffer(fbo);
        return fbo;
    }

    public static int GenRenderBuffers() {
        GLContext context = Current("GenRenderBuffers");
        int rbo = glGenRenderbuffers();
        context.addRenderbuffer(rbo);
        return rbo;
    }

    /** A query object (timer, occlusion), owned by the current context: deleted by its GLContext.deleteQuery. */
    public static int GenQueries() {
        GLContext context = Current("GenQueries");
        int query = glGenQueries();
        context.addQuery(query);
        return query;
    }
}
