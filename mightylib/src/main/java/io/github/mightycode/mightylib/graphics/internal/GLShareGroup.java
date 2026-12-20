package io.github.mightycode.mightylib.graphics.internal;

import io.github.mightycode.mightylib.graphics.utils.GenDeleteResources.EGraphicResources;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.valueDebug.TableDebug;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * The OpenGL contexts that share their objects (a hidden root and the context of each window of an engine), and the
 * shared objects created in them: buffers, pixel buffers, textures and programs, followed to find leaks. The vertex
 * arrays, framebuffers and renderbuffers belong to each context and are counted through them. It also keeps the
 * states of the parts of the engine that work for the whole group (the upload of the textures: mode, pixel buffers,
 * measured speed).
 * <p>
 * One per engine, created with its root context and ended with it. The code reaches it through the context current
 * on its thread ({@code GLContext.current().group()}). Main thread; makes no GL call itself (tracking only).
 */
public final class GLShareGroup {
    // Contexts alive, the root included
    private final List<GLContext> contexts = new ArrayList<>();
    // The shared objects alive by kind; GL ids are unique in a group: a set, removed in constant time
    private final Map<EGraphicResources, Set<Integer>> shared = new EnumMap<>(EGraphicResources.class);
    // The states kept for the parts of the engine (upload of the textures), by their class
    private final Map<Class<? extends IGLGroupState>, IGLGroupState> states = new LinkedHashMap<>();
    private boolean ended;

    public GLShareGroup() {
        for (EGraphicResources type : EGraphicResources.values()) {
            if (isShared(type))
                shared.put(type, new LinkedHashSet<>());
        }
    }

    /**
     * Shared by the contexts of the group; the others (vertex arrays, framebuffers, renderbuffers, queries) belong to
     * one.
     */
    public static boolean isShared(EGraphicResources type) {
        switch (type) {
            case VertexBufferObject:
            case ElementBufferObject:
            case PixelBufferObject:
            case Texture:
            case Program:
                return true;
            case VertexArrayBuffer:
            case FramebufferObject:
            case RenderBufferObject:
            case QueryObject:
            default:
                return false;
        }
    }

    // ---- Contexts ----

    void join(GLContext context) {
        if (ended)
            throw new IllegalStateException("The OpenGL share group has ended: no context joins it anymore");
        contexts.add(context);
    }

    void leave(GLContext context) {
        contexts.remove(context);
    }

    /** The contexts alive of the group, the root included, in their order of creation (a copy). */
    public List<GLContext> contexts() {
        return new ArrayList<>(contexts);
    }

    /** More than one window draws: what a context creates for another one must be flushed to be visible there. */
    public boolean hasSeveralWindows() {
        int windows = 0;
        for (GLContext context : contexts) {
            if (!context.isRoot())
                ++windows;
        }

        return windows > 1;
    }

    /** A program is deleted (its id can be reused): no context of the group considers it bound anymore. */
    public void forgetProgram(int program) {
        for (GLContext context : contexts)
            context.state().forgetProgram(program);
    }

    /** A texture is deleted (its id can be reused): no context of the group considers it bound anymore. */
    public void forgetTexture(int texture) {
        for (GLContext context : contexts)
            context.state().forgetTexture(texture);
    }

    // ---- States ----

    /** The state of this class kept by the group, created by the factory at the first call. */
    public <T extends IGLGroupState> T state(Class<T> type, Supplier<T> factory) {
        IGLGroupState state = states.get(type);
        if (state == null) {
            if (ended)
                throw new IllegalStateException("The OpenGL share group has ended: no state is created anymore");
            state = factory.get();
            states.put(type, state);
        }

        return type.cast(state);
    }

    // ---- Shared objects ----

    private Set<Integer> sharedSet(EGraphicResources type) {
        Set<Integer> ids = shared.get(type);
        if (ids == null)
            throw new IllegalArgumentException(type + " belongs to one context, not to the share group");
        return ids;
    }

    /** Follows a shared object just created. */
    public void add(EGraphicResources type, int id) {
        sharedSet(type).add(id);
    }

    /**
     * Stops following a shared object about to be deleted. An id the group does not follow (deleted twice, or
     * created in another group) is an ERROR naming the operation, and false: the caller does not delete it.
     */
    public boolean remove(EGraphicResources type, int id, String operation) {
        if (sharedSet(type).remove(id))
            return true;

        Logger.Error(Logger.CATEGORY_GL, operation + ": " + type + " " + id + " unknown to the current OpenGL share "
                + "group (deleted twice, or created by another engine): not deleted");
        return false;
    }

    // What the contexts alive own, of one kind (ids of different contexts can be equal)
    private List<Integer> perContext(Function<GLContext, Collection<Integer>> owned) {
        List<Integer> all = new ArrayList<>();
        for (GLContext context : contexts)
            all.addAll(owned.apply(context));

        return all;
    }

    /** The ids alive of one kind; for a kind owned by each context, those of every context of the group. */
    public Collection<Integer> ids(EGraphicResources type) {
        switch (type) {
            case VertexArrayBuffer:
                return perContext(GLContext::vertexArrays);
            case FramebufferObject:
                return perContext(GLContext::framebuffers);
            case RenderBufferObject:
                return perContext(GLContext::renderbuffers);
            case QueryObject:
                return perContext(GLContext::queries);
            case VertexBufferObject:
            case ElementBufferObject:
            case PixelBufferObject:
            case Texture:
            case Program:
            default:
                return Collections.unmodifiableSet(sharedSet(type));
        }
    }

    /** Number of objects alive of one kind. */
    public int count(EGraphicResources type) {
        return isShared(type) ? sharedSet(type).size() : ids(type).size();
    }

    /** The ids alive of one kind, on one line. */
    public String describe(EGraphicResources type) {
        return Describe(type, ids(type));
    }

    /** The line of describe, for a kind and its ids. */
    public static String Describe(EGraphicResources type, Collection<Integer> ids) {
        return Label(type) + ": " + TableDebug.Of(ids);
    }

    private static String Label(EGraphicResources type) {
        switch (type) {
            case VertexArrayBuffer:
                return "VertexArrayObjects (VAOs)";
            case VertexBufferObject:
                return "VertexBufferObjects (VBOs)";
            case ElementBufferObject:
                return "ElementBufferObjects (EBOs)";
            case PixelBufferObject:
                return "PixelBufferObjects (PBOs)";
            case Texture:
                return "Textures";
            case FramebufferObject:
                return "FramebufferObjects (FBOs)";
            case RenderBufferObject:
                return "RenderBufferObjects (RBOs)";
            case QueryObject:
                return "QueryObjects";
            case Program:
                return "Programs";
            default:
                return type.name();
        }
    }

    // ---- End ----

    /** The shared objects still followed, counted by kind ("2 Texture, 1 Program"), or null when none is left. */
    public String remaining() {
        StringBuilder text = new StringBuilder();
        for (Map.Entry<EGraphicResources, Set<Integer>> entry : shared.entrySet()) {
            if (entry.getValue().isEmpty())
                continue;
            text.append(text.length() == 0 ? "" : ", ").append(entry.getValue().size()).append(' ')
                    .append(entry.getKey().name());
        }

        return text.length() == 0 ? null : text.toString();
    }

    /**
     * Ends the group with its root context, current on this thread: its states delete what they kept, then a
     * WARNING counts the shared objects still followed (freed with the contexts, never deleted by their owner); the
     * group follows nothing afterward.
     */
    public void end() {
        if (ended)
            return;
        ended = true;

        for (IGLGroupState state : states.values())
            state.groupEnding();
        states.clear();

        String remaining = remaining();
        if (remaining != null)
            Logger.Warn(Logger.CATEGORY_GL, "The OpenGL share group ends with objects never deleted: " + remaining
                    + " (freed with the contexts; delete them with GenDeleteResources)");

        for (Set<Integer> ids : shared.values())
            ids.clear();
        contexts.clear();
    }

    public boolean hasEnded() { return ended; }
}
