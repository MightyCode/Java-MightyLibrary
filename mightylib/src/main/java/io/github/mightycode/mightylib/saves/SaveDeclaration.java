package io.github.mightycode.mightylib.saves;

import java.util.List;
import java.util.Objects;

/** What a plugin declares of its section of the saves (EngineRegistry.saves): its version and its objects. Immutable. */
public final class SaveDeclaration {
    private final String namespace;
    private final int version;
    private final List<SavedObject<?>> objects;

    /** Created by the registry. */
    public SaveDeclaration(String namespace, int version, List<SavedObject<?>> objects) {
        this.namespace = Objects.requireNonNull(namespace, "namespace");
        this.version = version;
        this.objects = List.copyOf(objects);
    }

    /** The one of the plugin, and of its section. */
    public String namespace() { return namespace; }

    /** The version of the sections this plugin writes; 1 when it says none. */
    public int version() { return version; }

    /** In the order of their declaration. */
    public List<SavedObject<?>> objects() { return objects; }

    @Override
    public String toString() { return namespace + " version " + version + ", objects " + objects; }
}
