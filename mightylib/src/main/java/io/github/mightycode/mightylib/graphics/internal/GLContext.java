package io.github.mightycode.mightylib.graphics.internal;

import io.github.mightycode.mightylib.main.MainThread;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.internal.ThreadValue;
import org.lwjgl.opengl.ARBDebugOutput;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL43;
import org.lwjgl.opengl.GLCapabilities;
import org.lwjgl.opengl.GLDebugMessageARBCallback;
import org.lwjgl.opengl.GLDebugMessageCallback;
import org.lwjgl.opengl.KHRDebug;
import org.lwjgl.system.Callback;

import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL13.GL_MULTISAMPLE;
import static org.lwjgl.opengl.GL32C.GL_PROGRAM_POINT_SIZE;
import static org.lwjgl.system.MemoryUtil.NULL;

/**
 * One OpenGL context: the state that belongs to it and not to the objects shared between the contexts.
 * <p>
 * All the contexts of the engine share their objects with a hidden root context, in its share group (textures,
 * buffers and programs are created once, usable in every window and followed by the GLShareGroup), except the
 * vertex arrays, the framebuffers, the renderbuffers and the queries, which each context owns: they are tracked here,
 * and deleted in the context that owns them (immediately when it is current, at its next makeCurrent otherwise). The
 * OpenGL state (capabilities, blend, depth mask, scissor, bound program and textures) is a state of the context too,
 * kept by its GLStateCache.
 * <p>
 * Main thread only. A context is current on the thread that called makeCurrent until another one is there.
 */
public final class GLContext {
    // The context current on each thread (glfwMakeContextCurrent is per thread): read at each draw
    private static final ThreadValue<GLContext> CURRENT = new ThreadValue<>();

    private final String name;
    private final long windowHandle;
    private final boolean root;
    // The contexts this one shares its objects with, and those objects
    private final GLShareGroup group;
    // Null for a context without OpenGL (tests of the group)
    private final GLCapabilities capabilities;
    // Only set when OpenGL error checks are enabled
    private Callback debugMessageCallback;
    private boolean destroyed;
    // Objects shared with the other contexts written since the last flush: flushed once before another context is
    // made current (the others see them only once the commands are issued)
    private boolean sharedWritesPending;

    // State last set in this context: a change equal to it is not sent again
    private final GLStateCache state;
    // Viewport of this context in pixels (glViewport through setViewport), 0 before the first one
    private int viewportX;
    private int viewportY;
    private int viewportWidth;
    private int viewportHeight;
    // Pixels of this viewport per virtual pixel: above 1 on a surface as fine as its window only
    private int viewportScale = 1;
    // The framebuffers bound in this context, the last one on top (bindFramebuffer)
    private int[] boundFramebuffers = new int[8];
    private int boundCount;
    // The framebuffers whose draws can glow (GlowImage), few
    private final List<IGlowSurface> glowSurfaces = new ArrayList<>();

    // GL ids are unique: a set, removed in constant time
    private final Set<Integer> vaos = new LinkedHashSet<>();
    private final Set<Integer> fbos = new LinkedHashSet<>();
    private final Set<Integer> rbos = new LinkedHashSet<>();
    private final Set<Integer> queries = new LinkedHashSet<>();
    // What measures GL_TIME_ELAPSED in this context now (one query of a target active at a time), null for nothing
    private Object timeElapsedOwner;
    // Deletions asked while another context was current
    private final List<Runnable> deferred = new ArrayList<>();
    // Draws asked in this context and not sent yet (the 2D batches), null when nothing batches here
    private IPendingDraws pendingDraws;

    private GLContext(String name, long windowHandle, boolean root, GLShareGroup group, GLCapabilities capabilities) {
        this.name = name;
        this.windowHandle = windowHandle;
        this.root = root;
        this.group = group;
        this.capabilities = capabilities;
        state = new GLStateCache(new GLStateApplier());
        group.join(this);
    }

    // The context of the window, made current on this thread: it must be for the capabilities to be created
    private static GLContext Create(String name, long windowHandle, boolean root, GLShareGroup group) {
        GLContext previous = CURRENT.getOrNull();
        if (previous != null)
            previous.flushSharedWrites();
        glfwMakeContextCurrent(windowHandle);
        GLContext context = new GLContext(name, windowHandle, root, group, GL.createCapabilities());
        CURRENT.set(context);

        if (Logger.isGLErrorCheck())
            context.setupDebugMessages();
        return context;
    }

    // A context without window nor OpenGL, in the group: never made current, its state never applied (tests of the
    // group without GL)
    static GLContext WithoutGL(String name, boolean root, GLShareGroup group) {
        return new GLContext(name, 0, root, group, null);
    }

    /** Hints of the windows of the engine (core profile 3.3, hidden): each window adds its own. */
    public static void applyWindowHints() {
        glfwDefaultWindowHints();

        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 3);
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);

        // A debug context lets the driver report OpenGL errors itself, with a readable message
        glfwWindowHint(GLFW_OPENGL_DEBUG_CONTEXT, Logger.isGLErrorCheck() ? GLFW_TRUE : GLFW_FALSE);
    }

    /**
     * The hidden context every window shares its objects with, made current on this thread: it creates the share
     * group and lives as long as the engine, so closing any window leaves the shared objects alive.
     */
    public static GLContext createRoot() {
        applyWindowHints();
        long handle = glfwCreateWindow(1, 1, "MightyLibrary GL root", NULL, NULL);
        if (handle == NULL)
            throw new IllegalStateException("The shared OpenGL context can't be created");

        return Create("root", handle, true, new GLShareGroup());
    }

    /**
     * The context of a window just created shared with the root (it joins its group): made current on this thread
     * and given the default GL state.
     */
    public static GLContext ofWindow(String name, long windowHandle, GLContext root) {
        GLContext context = Create(name, windowHandle, false, root.group);
        context.applyDefaultState();
        return context;
    }

    /**
     * Frames wait for the screen refresh (swap interval 1) or not (0). The swap interval belongs to the current
     * context: this one is made current for the call, then the previous one is again.
     */
    public void setVsync(boolean vsync) {
        GLContext previous = CURRENT.getOrNull();
        makeCurrent();
        glfwSwapInterval(vsync ? 1 : 0);

        if (previous != null && previous != this && !previous.destroyed)
            previous.makeCurrent();
    }

    private void applyDefaultState() {
        glfwSwapInterval(0);

        state.activeTexture(0);
        state.blend(true, GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
        state.capability(GLStateCache.DEPTH_TEST, true);

        // Enable antiAliasing
        glEnable(GL_MULTISAMPLE);

        glEnable(GL_PROGRAM_POINT_SIZE);
    }

    private void setupDebugMessages() {
        debugMessageCallback = InstallDebugCallback(capabilities);
        if (debugMessageCallback == null) {
            Logger.Warn(Logger.CATEGORY_GL, "OpenGL debug messages are not supported by this driver");
            return;
        }

        // Notifications are very frequent and not errors: only keep low, medium and high severity messages
        if (capabilities.OpenGL43)
            GL43.glDebugMessageControl(GL_DONT_CARE, GL_DONT_CARE, GL43.GL_DEBUG_SEVERITY_NOTIFICATION, (IntBuffer) null, false);
        else if (capabilities.GL_KHR_debug)
            KHRDebug.glDebugMessageControl(GL_DONT_CARE, GL_DONT_CARE, KHRDebug.GL_DEBUG_SEVERITY_NOTIFICATION, (IntBuffer) null, false);
    }

    // The driver's messages go to the problem channel (OpenGL 4.3, KHR_debug or ARB_debug_output); null if none
    private static Callback InstallDebugCallback(GLCapabilities capabilities) {
        if (capabilities.OpenGL43 || capabilities.GL_KHR_debug) {
            GLDebugMessageCallback callback = GLDebugMessageCallback.create((source, type, id, severity, length, message, userParam) ->
                    SendDebugMessage(source, type, id, severity, GLDebugMessageCallback.getMessage(length, message)));
            if (capabilities.OpenGL43)
                GL43.glDebugMessageCallback(callback, NULL);
            else
                KHRDebug.glDebugMessageCallback(callback, NULL);
            // A non-debug context may not produce any message without it
            if ((glGetInteger(GL30.GL_CONTEXT_FLAGS) & GL43.GL_CONTEXT_FLAG_DEBUG_BIT) == 0)
                glEnable(GL43.GL_DEBUG_OUTPUT);
            return callback;
        }
        if (capabilities.GL_ARB_debug_output) {
            GLDebugMessageARBCallback callback = GLDebugMessageARBCallback.create((source, type, id, severity, length, message, userParam) ->
                    SendDebugMessage(source, type, id, severity, GLDebugMessageARBCallback.getMessage(length, message)));
            ARBDebugOutput.glDebugMessageCallbackARB(callback, NULL);
            return callback;
        }
        return null;
    }

    private static void SendDebugMessage(int source, int type, int id, int severity, String message) {
        ELogLevel level = DebugMessageLevel(type, severity);
        if (level == null)
            return;

        Logger.Log(level, Logger.CATEGORY_GL, "OpenGL debug message"
                + "\n\tID: 0x" + Integer.toHexString(id).toUpperCase(Locale.ROOT)
                + "\n\tSource: " + DebugSourceName(source)
                + "\n\tType: " + DebugTypeName(type)
                + "\n\tSeverity: " + DebugSeverityName(severity)
                + "\n\tMessage: " + message, null);
    }

    /**
     * Level of a driver message: an error or a high severity is an error, a medium or low severity or a performance
     * warning is a warning, the rest (notifications) is ignored (null). The ARB constants have the same values.
     */
    static ELogLevel DebugMessageLevel(int type, int severity) {
        if (type == GL43.GL_DEBUG_TYPE_ERROR || severity == GL43.GL_DEBUG_SEVERITY_HIGH)
            return ELogLevel.ERROR;
        if (severity == GL43.GL_DEBUG_SEVERITY_MEDIUM || severity == GL43.GL_DEBUG_SEVERITY_LOW
                || type == GL43.GL_DEBUG_TYPE_PERFORMANCE)
            return ELogLevel.WARNING;
        return null;
    }

    static String DebugSourceName(int source) {
        switch (source) {
            case GL43.GL_DEBUG_SOURCE_API: return "API";
            case GL43.GL_DEBUG_SOURCE_WINDOW_SYSTEM: return "WINDOW SYSTEM";
            case GL43.GL_DEBUG_SOURCE_SHADER_COMPILER: return "SHADER COMPILER";
            case GL43.GL_DEBUG_SOURCE_THIRD_PARTY: return "THIRD PARTY";
            case GL43.GL_DEBUG_SOURCE_APPLICATION: return "APPLICATION";
            case GL43.GL_DEBUG_SOURCE_OTHER: return "OTHER";
            default: return "0x" + Integer.toHexString(source).toUpperCase(Locale.ROOT);
        }
    }

    static String DebugTypeName(int type) {
        switch (type) {
            case GL43.GL_DEBUG_TYPE_ERROR: return "ERROR";
            case GL43.GL_DEBUG_TYPE_DEPRECATED_BEHAVIOR: return "DEPRECATED BEHAVIOR";
            case GL43.GL_DEBUG_TYPE_UNDEFINED_BEHAVIOR: return "UNDEFINED BEHAVIOR";
            case GL43.GL_DEBUG_TYPE_PORTABILITY: return "PORTABILITY";
            case GL43.GL_DEBUG_TYPE_PERFORMANCE: return "PERFORMANCE";
            case GL43.GL_DEBUG_TYPE_OTHER: return "OTHER";
            case GL43.GL_DEBUG_TYPE_MARKER: return "MARKER";
            default: return "0x" + Integer.toHexString(type).toUpperCase(Locale.ROOT);
        }
    }

    static String DebugSeverityName(int severity) {
        switch (severity) {
            case GL43.GL_DEBUG_SEVERITY_HIGH: return "HIGH";
            case GL43.GL_DEBUG_SEVERITY_MEDIUM: return "MEDIUM";
            case GL43.GL_DEBUG_SEVERITY_LOW: return "LOW";
            case GL43.GL_DEBUG_SEVERITY_NOTIFICATION: return "NOTIFICATION";
            default: return "0x" + Integer.toHexString(severity).toUpperCase(Locale.ROOT);
        }
    }

    // ---- Waiting draws ----

    // Causes of the barriers of the engine that are not a renderer
    public static final String CAUSE_CONTEXT = "context";
    public static final String CAUSE_CLEAR = "clear";
    public static final String CAUSE_SCISSOR = "scissor";
    public static final String CAUSE_FRAMEBUFFER = "framebuffer";

    public IPendingDraws pendingDraws() {
        return pendingDraws;
    }

    public void setPendingDraws(IPendingDraws pendingDraws) {
        this.pendingDraws = pendingDraws;
    }

    /** Sends the draws waiting in this context (a barrier), nothing when none. */
    public void flushDraws(Object cause) {
        if (pendingDraws != null)
            pendingDraws.flush(cause);
    }

    /**
     * Objects shared with the other contexts of its group were written in this context: one glFlush before another
     * context is made current on the thread, instead of one by write.
     */
    public void sharedObjectsWritten() {
        sharedWritesPending = true;
    }

    private void flushSharedWrites() {
        if (!sharedWritesPending)
            return;
        sharedWritesPending = false;
        glFlush();
    }

    /** Sends the draws waiting in the current context, if there is one (before a draw alone, a clear...). */
    public static void FlushCurrentDraws(Object cause) {
        GLContext current = CURRENT.getOrNull();
        if (current != null && current.pendingDraws != null)
            current.pendingDraws.flush(cause);
    }

    // ---- Current context ----

    /** The context current on this thread. */
    public static GLContext current() {
        GLContext current = CURRENT.getOrNull();
        if (current == null)
            throw new IllegalStateException("No current OpenGL context on the thread " + Thread.currentThread().getName()
                    + " (every window destroyed, not created yet, or not the main thread of the engine)");

        return current;
    }

    /** The context current on this thread, or null. */
    public static GLContext currentOrNull() {
        return CURRENT.getOrNull();
    }

    /** Make this context the one the GL calls of the thread go to; the deletions waiting for it are done. */
    public void makeCurrent() {
        if (destroyed)
            throw new IllegalStateException("The OpenGL context " + name + " is destroyed");

        GLContext current = CURRENT.getOrNull();
        if (current != this) {
            // Sent in the context they were asked in, before it stops being current
            if (current != null) {
                current.flushDraws(CAUSE_CONTEXT);
                current.flushSharedWrites();
            }

            glfwMakeContextCurrent(windowHandle);
            GL.setCapabilities(capabilities);
            CURRENT.set(this);
        }

        if (!deferred.isEmpty())
            runDeferred();
    }

    private void runDeferred() {
        List<Runnable> toRun = new ArrayList<>(deferred);
        deferred.clear();
        for (Runnable deletion : toRun)
            deletion.run();
    }

    public String getName() { return name; }

    public long getWindowHandle() { return windowHandle; }

    public boolean isRoot() { return root; }

    public boolean isDestroyed() { return destroyed; }

    /** The contexts this one shares its objects with (one per engine), and the shared objects followed. */
    public GLShareGroup group() { return group; }

    // ---- State ----

    /** The OpenGL state of this context: every state change of the engine goes through it. */
    public GLStateCache state() { return state; }

    /** The state of the current context. */
    public static GLStateCache currentState() { return current().state; }

    /**
     * glClear of the color and the depth of the bound framebuffer (limited by the scissor when enabled): the depth
     * mask made writable and the sRGB encoding disabled first (the clear color is stored as written).
     */
    public static void ClearColorAndDepth() {
        FlushCurrentDraws(CAUSE_CLEAR);
        GLStateCache state = currentState();
        state.depthMask(true);
        state.capability(GLStateCache.FRAMEBUFFER_SRGB, false);
        glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
        IGlowSurface glow = current().boundGlowSurface();
        if (glow != null)
            glow.cleared();
    }

    // ---- Glow ----

    public void addGlowSurface(IGlowSurface surface) { glowSurfaces.add(surface); }

    public void removeGlowSurface(IGlowSurface surface) { glowSurfaces.remove(surface); }

    /** The one the draws go to now, null when none: read before each draw. */
    public IGlowSurface boundGlowSurface() {
        for (int i = 0; i < glowSurfaces.size(); ++i) {
            if (glowSurfaces.get(i).isBound())
                return glowSurfaces.get(i);
        }
        return null;
    }

    // ---- Viewport ----

    // glViewport, remembered by the current context (read by the shaders that size things in pixels), of a target whose
    // pixels are virtual pixels. Saved and given back by SavedViewport
    public static void setViewport(int x, int y, int width, int height) {
        setViewport(x, y, width, height, 1);
    }

    // The same on a target of scale pixels per virtual pixel: what is sized in virtual pixels is that much larger
    public static void setViewport(int x, int y, int width, int height, int scale) {
        glViewport(x, y, width, height);
        GLContext current = CURRENT.getOrNull();
        if (current != null) {
            current.viewportX = x;
            current.viewportY = y;
            current.viewportWidth = width;
            current.viewportHeight = height;
            current.viewportScale = scale;
        }
    }

    public int viewportX() { return viewportX; }

    public int viewportY() { return viewportY; }

    public int viewportWidth() { return viewportWidth; }

    public int viewportHeight() { return viewportHeight; }

    // Pixels of the viewport per virtual pixel
    public int viewportScale() { return viewportScale; }

    // ---- Bound framebuffers ----

    /*
     * The framebuffers bound in this context, the last one on top: unbinding one binds again the one bound before it
     * (the window, 0, under all of them). Binding the one on top again pushes nothing (a view binding its surface
     * twice in a frame). The batched draws asked before go to the target they were asked for.
     */
    public void bindFramebuffer(int fbo) {
        FlushCurrentDraws(CAUSE_FRAMEBUFFER);
        if (boundCount == 0 || boundFramebuffers[boundCount - 1] != fbo) {
            if (boundCount == boundFramebuffers.length)
                boundFramebuffers = Arrays.copyOf(boundFramebuffers, boundCount * 2);
            boundFramebuffers[boundCount++] = fbo;
        }
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);
    }

    /*
     * Binds again the framebuffer bound before fbo. When fbo is not on top (a framebuffer bound over it and never
     * unbound), the ones over it are dropped with it; when it is not bound, the one on top is bound again.
     */
    public void unbindFramebuffer(int fbo) {
        FlushCurrentDraws(CAUSE_FRAMEBUFFER);
        int index = boundIndex(fbo);
        if (index >= 0) {
            if (index != boundCount - 1)
                Logger.Error(Logger.CATEGORY_GL, "The framebuffer " + fbo + " is unbound while "
                        + (boundCount - 1 - index) + " framebuffer(s) bound over it were never unbound");
            boundCount = index;
        }
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, boundFramebuffer());
    }

    /** The framebuffer the draws go to now: 0 for the window. */
    public int boundFramebuffer() {
        return boundCount == 0 ? 0 : boundFramebuffers[boundCount - 1];
    }

    /*
     * Draws on the window again, whatever was bound (the final pass, a view drawn straight on the window). A
     * framebuffer still bound here was never unbound: an error line names it.
     */
    public void bindWindowFramebuffer() {
        FlushCurrentDraws(CAUSE_FRAMEBUFFER);
        if (boundCount > 0)
            Logger.Error(Logger.CATEGORY_GL, "The framebuffer " + boundFramebuffer()
                    + " was never unbound before drawing on the window");
        boundCount = 0;
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
    }

    private int boundIndex(int fbo) {
        for (int i = boundCount - 1; i >= 0; --i)
            if (boundFramebuffers[i] == fbo)
                return i;
        return -1;
    }

    // A deleted framebuffer is no longer a target to go back to
    private void forgetBound(int fbo) {
        int kept = 0;
        for (int i = 0; i < boundCount; ++i)
            if (boundFramebuffers[i] != fbo)
                boundFramebuffers[kept++] = boundFramebuffers[i];
        boundCount = kept;
    }

    // ---- Objects owned by the context ----

    public void addVertexArray(int vao) { vaos.add(vao); }

    private void removeVertexArray(int vao) { vaos.remove(vao); }

    public void addFramebuffer(int fbo) { fbos.add(fbo); }

    private void removeFramebuffer(int fbo) { fbos.remove(fbo); }

    public void addRenderbuffer(int rbo) { rbos.add(rbo); }

    private void removeRenderbuffer(int rbo) { rbos.remove(rbo); }

    public void addQuery(int query) { queries.add(query); }

    private void removeQuery(int query) { queries.remove(query); }

    public Set<Integer> vertexArrays() { return vaos; }

    public Set<Integer> framebuffers() { return fbos; }

    public Set<Integer> renderbuffers() { return rbos; }

    public Set<Integer> queries() { return queries; }

    /** What measures GL_TIME_ELAPSED in this context now, null for nothing (GpuTimer). */
    public Object timeElapsedOwner() { return timeElapsedOwner; }

    public void setTimeElapsedOwner(Object owner) { timeElapsedOwner = owner; }

    /*
     * Deletion of an object of this context: at once when it is the current one, at its next makeCurrent otherwise;
     * nothing once it is destroyed (the driver freed its objects). Main thread.
     */
    public void deleteVertexArray(int vao) {
        deleteOwned("deleteVertexArray", () -> {
            removeVertexArray(vao);
            GL30.glDeleteVertexArrays(vao);
        });
    }

    public void deleteFramebuffer(int fbo) {
        deleteOwned("deleteFramebuffer", () -> {
            removeFramebuffer(fbo);
            forgetBound(fbo);
            GL30.glDeleteFramebuffers(fbo);
        });
    }

    public void deleteRenderbuffer(int rbo) {
        deleteOwned("deleteRenderbuffer", () -> {
            removeRenderbuffer(rbo);
            GL30.glDeleteRenderbuffers(rbo);
        });
    }

    public void deleteQuery(int query) {
        deleteOwned("deleteQuery", () -> {
            removeQuery(query);
            GL30.glDeleteQueries(query);
        });
    }

    private void deleteOwned(String operation, Runnable deletion) {
        if (Logger.isGLErrorCheck() && !MainThread.IsMainThread())
            throw new IllegalStateException(operation + " called from thread " + Thread.currentThread().getName()
                    + ", GL calls must run on the main thread (MainThread.Execute)");
        if (destroyed)
            return;

        if (this == currentOrNull())
            deletion.run();
        else
            deleteLater(deletion);
    }

    // The deletion is done at the next makeCurrent of this context
    private void deleteLater(Runnable deletion) {
        deferred.add(deletion);
    }

    public int pendingDeletions() { return deferred.size(); }

    // ---- End ----

    /** Forget the context: its objects are freed with it. The window is destroyed by the caller afterward. */
    public void destroy() {
        if (destroyed)
            return;

        destroyed = true;
        group.leave(this);
        if (pendingDraws != null) {
            IPendingDraws dropped = pendingDraws;
            pendingDraws = null;
            dropped.contextDestroyed();
        }
        if (CURRENT.getOrNull() == this) {
            flushSharedWrites();
            CURRENT.set(null);
            glfwMakeContextCurrent(NULL);
            GL.setCapabilities(null);
        }

        if (debugMessageCallback != null) {
            debugMessageCallback.free();
            debugMessageCallback = null;
        }

        vaos.clear();
        fbos.clear();
        boundCount = 0;
        rbos.clear();
        queries.clear();
        timeElapsedOwner = null;
        deferred.clear();
    }

    /**
     * The root has no Window: it destroys its hidden window itself, after the contexts of the windows. The share
     * group ends with it, the root current (its states delete their objects, then a WARNING counts the shared objects
     * never deleted).
     */
    public void destroyRoot() {
        if (!destroyed) {
            makeCurrent();
            group.end();
        }
        destroy();
        glfwDestroyWindow(windowHandle);
    }
}
