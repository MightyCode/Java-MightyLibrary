package io.github.mightycode.mightylib.graphics.utils;

import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.main.MainThread;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.valueDebug.TableDebug;
import org.apiguardian.api.API;
import org.lwjgl.opengl.GL30;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

import static org.apiguardian.api.API.Status.INTERNAL;
import static org.lwjgl.opengl.GL30.*;

public final class GenDeleteResources {
    private static boolean Initialized = false;
    private static Set<Integer> VBOs;
    private static Set<Integer> EBOs;
    private static Set<Integer> PBOs;

    private static Set<Integer> Textures;
    // Programs are shared between the contexts, like buffers and textures
    private static Set<Integer> Programs;

    private GenDeleteResources(){}

    public enum EGraphicResources {
        VertexArrayBuffer,
        VertexBufferObject,
        ElementBufferObject,
        PixelBufferObject,
        Texture,
        FramebufferObject,
        RenderBufferObject,
        Program
    }

    public static void Init() {
        if (Initialized)
            return;

        VBOs = new LinkedHashSet<>();
        EBOs = new LinkedHashSet<>();
        PBOs = new LinkedHashSet<>();

        Textures = new LinkedHashSet<>();
        Programs = new LinkedHashSet<>();

        Initialized = true;
    }

    // GL objects only exist in the context of the main thread: a call from a worker fails or corrupts the driver state
    private static void CheckMainThread(String operation) {
        if (Logger.isGLErrorCheck() && !MainThread.isMainThread())
            throw new IllegalStateException(operation + " called from thread " + Thread.currentThread().getName()
                    + ", GL calls must run on the main thread (MainThread.execute)");
    }

    // Vertex arrays, framebuffers and renderbuffers belong to the context that created them (the current one)
    public static int GenVertexArrays() {
        CheckMainThread("GenVertexArrays");
        int vao = GL30.glGenVertexArrays();

        GLContext.current().addVertexArray(vao);

        return vao;
    }

    // Deleted at once when the owner is the current context, at its next makeCurrent otherwise
    @API(status = INTERNAL)
    public static void DeleteVertexArrays(GLContext owner, Integer vao) {
        CheckMainThread("DeleteVertexArrays");
        DeleteInOwner(owner, () -> {
            owner.removeVertexArray(vao);
            GL30.glDeleteVertexArrays(vao);
        });
    }

    private static void DeleteInOwner(GLContext owner, Runnable deletion) {
        // Destroyed with its window: the driver freed its objects
        if (owner.isDestroyed())
            return;

        if (owner == GLContext.currentOrNull())
            deletion.run();
        else
            owner.deleteLater(deletion);
    }

    public static int GenBuffers() {
        CheckMainThread("GenBuffers");
        int vbo = glGenBuffers();
        VBOs.add(vbo);
        return vbo;
    }

    public static void DeleteBuffers(int vbo) {
        CheckMainThread("DeleteBuffers");
        VBOs.remove(vbo);
        glDeleteBuffers(vbo);
    }

    public static int GenBuffersEBO() {
        CheckMainThread("GenBuffersEBO");
        int ebo = glGenBuffers();
        EBOs.add(ebo);
        return ebo;
    }

    public static void DeleteBuffersEBO(int ebo) {
        CheckMainThread("DeleteBuffersEBO");
        EBOs.remove(ebo);
        glDeleteBuffers(ebo);
    }

    // Buffer used to send pixels to a texture (GL_PIXEL_UNPACK_BUFFER)
    public static int GenPixelBuffer() {
        CheckMainThread("GenPixelBuffer");
        int pbo = glGenBuffers();
        PBOs.add(pbo);
        return pbo;
    }

    public static void DeletePixelBuffer(int pbo) {
        CheckMainThread("DeletePixelBuffer");
        PBOs.remove(pbo);
        glDeleteBuffers(pbo);
    }

    public static int GenTexture() {
        CheckMainThread("GenTexture");
        int texture = glGenTextures();
        Textures.add(texture);
        return texture;
    }

    public static void DeleteTexture(int texture) {
        CheckMainThread("DeleteTexture");
        Textures.remove(texture);
        // The id can be reused by a new texture, it must not be considered bound anymore
        GLContext.forgetTexture(texture);
        glDeleteTextures(texture);
    }

    // A linked program (its stages are transient: deleted once linked, not counted)
    public static int GenProgram() {
        CheckMainThread("GenProgram");
        int program = glCreateProgram();
        Programs.add(program);
        return program;
    }

    public static void DeleteProgram(int program) {
        CheckMainThread("DeleteProgram");
        Programs.remove(program);
        glDeleteProgram(program);
    }

    public static int GenFramebuffers() {
        CheckMainThread("GenFramebuffers");
        int fbo = glGenFramebuffers();
        GLContext.current().addFramebuffer(fbo);
        return fbo;
    }

    @API(status = INTERNAL)
    public static void DeleteFramebuffers(GLContext owner, Integer fbo) {
        CheckMainThread("DeleteFramebuffers");
        DeleteInOwner(owner, () -> {
            owner.removeFramebuffer(fbo);
            glDeleteFramebuffers(fbo);
        });
    }

    public static int GenRenderBuffers() {
        CheckMainThread("GenRenderBuffers");
        int rbo = glGenRenderbuffers();
        GLContext.current().addRenderbuffer(rbo);
        return rbo;
    }

    @API(status = INTERNAL)
    public static void DeleteRenderBuffers(GLContext owner, Integer rbo) {
        CheckMainThread("DeleteRenderBuffers");
        DeleteInOwner(owner, () -> {
            owner.removeRenderbuffer(rbo);
            glDeleteRenderbuffers(rbo);
        });
    }

    // What the contexts alive own, of one kind (ids of different contexts can be equal)
    private static List<Integer> PerContext(Function<GLContext, Collection<Integer>> owned) {
        List<Integer> all = new ArrayList<>();
        for (GLContext context : GLContext.live())
            all.addAll(owned.apply(context));

        return all;
    }

    // The ids alive of one kind, on one line
    public static String Describe(EGraphicResources graphicResources) {
        switch (graphicResources) {
            case VertexArrayBuffer:
                return "VertexArrayObjects (VAOs): " + TableDebug.Of(PerContext(GLContext::vertexArrays));
            case VertexBufferObject:
                return "VertexBufferObjects (VBOs): " + TableDebug.Of(VBOs);
            case ElementBufferObject:
                return "ElementBufferObjects (EBOs): " + TableDebug.Of(EBOs);
            case PixelBufferObject:
                return "PixelBufferObjects (PBOs): " + TableDebug.Of(PBOs);
            case Texture:
                return "Textures: " + TableDebug.Of(Textures);
            case FramebufferObject:
                return "FramebufferObjects (FBOs): " + TableDebug.Of(PerContext(GLContext::framebuffers));
            case RenderBufferObject:
                return "RenderBufferObjects (RBOs): " + TableDebug.Of(PerContext(GLContext::renderbuffers));
            case Program:
                return "Programs: " + TableDebug.Of(Programs);
            default:
                return "Unknown resource type.";
        }
    }

    // Number of objects of this type currently alive
    public static int Count(EGraphicResources graphicResources) {
        // Without GL (engine started without window), no object exists
        if (!Initialized)
            return 0;

        switch (graphicResources) {
            case VertexArrayBuffer:
                return PerContext(GLContext::vertexArrays).size();
            case VertexBufferObject:
                return VBOs.size();
            case ElementBufferObject:
                return EBOs.size();
            case PixelBufferObject:
                return PBOs.size();
            case Texture:
                return Textures.size();
            case FramebufferObject:
                return PerContext(GLContext::framebuffers).size();
            case RenderBufferObject:
                return PerContext(GLContext::renderbuffers).size();
            case Program:
                return Programs.size();
            default:
                return 0;
        }
    }

    // One line per kind
    public static String DescribeAll() {
        StringBuilder text = new StringBuilder();
        for (EGraphicResources g : EGraphicResources.values())
            text.append(text.length() == 0 ? "" : "\n").append(Describe(g));
        return text.toString();
    }
}
