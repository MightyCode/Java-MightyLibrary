package io.github.mightycode.mightylib.entities;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * The entity factories by class name of the map objects, frozen: those every plugin registered
 * ({@code EngineRegistry.entities()}, read by each world made on a thread of the engine), or a set made by
 * {@link #builder()} (a world without engine, a test).
 */
public final class EntityFactories {
    /** No factory: every object stays data of its map. */
    public static final EntityFactories NONE = new EntityFactories(new LinkedHashMap<>());

    private final Map<String, IEntityFactory> factories;

    private EntityFactories(Map<String, IEntityFactory> factories) {
        this.factories = Collections.unmodifiableMap(factories);
    }

    /** A new set of factories, filled in order. */
    public static Builder builder() {
        return new Builder();
    }

    /** Fills a set of factories. */
    public static final class Builder {
        private final Map<String, IEntityFactory> factories = new LinkedHashMap<>();

        private Builder() {}

        /**
         * The factory of a class of objects, its name as written in Tiled (case sensitive).
         *
         * @throws IllegalArgumentException for an empty class name
         * @throws IllegalStateException    when the class already has a factory
         */
        public Builder add(String className, IEntityFactory factory) {
            CheckClassName(className);
            Objects.requireNonNull(factory, "factory");
            if (factories.putIfAbsent(className, factory) != null)
                throw new IllegalStateException("The class " + className + " already has an entity factory");
            return this;
        }

        public EntityFactories build() {
            return new EntityFactories(new LinkedHashMap<>(factories));
        }
    }

    private static void CheckClassName(String className) {
        Objects.requireNonNull(className, "className");
        if (className.isEmpty())
            throw new IllegalArgumentException("An entity factory has a class name");
    }

    /** The factory of a class, {@code null} for none. */
    public IEntityFactory get(String className) {
        return factories.get(className);
    }

    /** The class names that have a factory, in their order of registration. */
    public Set<String> classNames() {
        return factories.keySet();
    }
}
