package io.github.mightycode.mightylib.entities;

import java.util.List;

/**
 * What the scripts of the entities see beyond the modules, as the plugins declared it in the registry (the engine
 * first): the methods of the entities by class, the callbacks, the components seen as sub-objects. Immutable.
 */
public final class EntityScriptApi {
    /** Nothing declared. */
    public static final EntityScriptApi NONE = new EntityScriptApi(List.of(), List.of(), List.of());

    private final List<EntityMethod> methods;
    private final List<EntityCallback> callbacks;
    private final List<ScriptedComponent> components;

    public EntityScriptApi(List<EntityMethod> methods, List<EntityCallback> callbacks,
                           List<ScriptedComponent> components) {
        this.methods = List.copyOf(methods);
        this.callbacks = List.copyOf(callbacks);
        this.components = List.copyOf(components);
    }

    /** The methods and fields of the tables of the entities, in their order of registration; unmodifiable. */
    public List<EntityMethod> methods() {
        return methods;
    }

    /** The callbacks a script may define, in their order of declaration; unmodifiable. */
    public List<EntityCallback> callbacks() {
        return callbacks;
    }

    /** The classes of components seen as sub-objects of {@code self}, in their order of declaration; unmodifiable. */
    public List<ScriptedComponent> components() {
        return components;
    }
}
