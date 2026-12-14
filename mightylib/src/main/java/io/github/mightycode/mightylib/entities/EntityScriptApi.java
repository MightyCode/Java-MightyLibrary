package io.github.mightycode.mightylib.entities;

import java.util.List;

/**
 * What the scripts of the entities see beyond the modules, as the plugins declared it in the registry (the engine
 * first): the methods of the entities by class, the callbacks. Immutable.
 */
public final class EntityScriptApi {
    /** Nothing declared. */
    public static final EntityScriptApi NONE = new EntityScriptApi(List.of(), List.of());

    private final List<EntityMethod> methods;
    private final List<EntityCallback> callbacks;

    public EntityScriptApi(List<EntityMethod> methods, List<EntityCallback> callbacks) {
        this.methods = List.copyOf(methods);
        this.callbacks = List.copyOf(callbacks);
    }

    /** The methods and fields of the tables of the entities, in their order of registration; unmodifiable. */
    public List<EntityMethod> methods() {
        return methods;
    }

    /** The callbacks a script may define, in their order of declaration; unmodifiable. */
    public List<EntityCallback> callbacks() {
        return callbacks;
    }
}
