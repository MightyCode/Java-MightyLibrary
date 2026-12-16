package io.github.mightycode.mightylib.resources.map;

import io.github.mightycode.mightylib.resources.DataType;
import org.apiguardian.api.API;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static org.apiguardian.api.API.Status.EXPERIMENTAL;

/**
 * The properties of the map objects whose text names a resource, frozen: the reader of a map declares the resource of
 * each such value as a dependency of the map (loaded before it, without being listed by a batch). Those every plugin
 * registered ({@code EngineRegistry.mapResources()}), or a set made by {@link #builder()} (resources without engine,
 * a test). A name that no resource of the type has is left out: the game reports it when it reads the object.
 */
@API(status = EXPERIMENTAL)
public final class MapResourceProperties {
    /** No property names a resource. */
    public static final MapResourceProperties NONE = new MapResourceProperties(new LinkedHashMap<>());

    private final Map<String, Class<? extends DataType>> types;

    private MapResourceProperties(Map<String, Class<? extends DataType>> types) {
        this.types = Collections.unmodifiableMap(types);
    }

    /** A new set, filled in order. */
    public static Builder builder() {
        return new Builder();
    }

    /** Fills a set of properties. */
    public static final class Builder {
        private final Map<String, Class<? extends DataType>> types = new LinkedHashMap<>();

        private Builder() {}

        /**
         * The property of this name (as written in Tiled, case sensitive) names a resource of this type.
         *
         * @throws IllegalArgumentException for an empty name
         * @throws IllegalStateException    when the property already has a type
         */
        public Builder add(String property, Class<? extends DataType> type) {
            Check(property, type);
            if (types.putIfAbsent(property, type) != null)
                throw new IllegalStateException("The property " + property + " already names a resource");
            return this;
        }

        /** The frozen set of the properties added so far; the builder can go on. */
        public MapResourceProperties build() {
            return new MapResourceProperties(new LinkedHashMap<>(types));
        }
    }

    private static void Check(String property, Class<? extends DataType> type) {
        Objects.requireNonNull(property, "property");
        Objects.requireNonNull(type, "type");
        if (property.isEmpty())
            throw new IllegalArgumentException("A property that names a resource has a name");
    }

    /** The type of resource the property names, {@code null} for a property that names none. */
    public Class<? extends DataType> type(String property) {
        return types.get(property);
    }

    /** The properties that name a resource, in their order of registration. */
    public Set<String> properties() {
        return types.keySet();
    }

    /** True when no property names a resource (the reader of a map then reads none). */
    public boolean isEmpty() {
        return types.isEmpty();
    }
}
