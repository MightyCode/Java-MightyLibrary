package io.github.mightycode.mightylib.graphics;

import io.github.mightycode.mightylib.graphics.internal.GLShareGroup;
import io.github.mightycode.mightylib.graphics.utils.GenDeleteResources.EGraphicResources;

import java.util.Collections;
import java.util.function.Supplier;

/**
 * The OpenGL objects alive of an engine, by kind, as GenDeleteResources created them in its windows: read to find
 * leaks (a scene left must have deleted what it created). A view, read at each call: 0 and empty lists while the
 * engine has no window (started without window, before its first one, after its last one). Main thread.
 */
public final class GLObjectCounts {
    // The share group of the engine, null without window
    private final Supplier<GLShareGroup> group;

    GLObjectCounts(Supplier<GLShareGroup> group) {
        this.group = group;
    }

    /**
     * Number of objects alive of this kind; for the vertex arrays, framebuffers and renderbuffers, summed over the
     * windows.
     */
    public int count(EGraphicResources type) {
        GLShareGroup current = group.get();
        return current == null ? 0 : current.count(type);
    }

    /** The ids alive of this kind, on one line (ids of different windows can be equal for the kinds they own). */
    public String describe(EGraphicResources type) {
        GLShareGroup current = group.get();
        return current == null ? GLShareGroup.Describe(type, Collections.emptyList()) : current.describe(type);
    }

    /** describe of every kind, one line each. */
    public String describeAll() {
        StringBuilder text = new StringBuilder();
        for (EGraphicResources type : EGraphicResources.values())
            text.append(text.length() == 0 ? "" : "\n").append(describe(type));
        return text.toString();
    }
}
