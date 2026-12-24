package io.github.mightycode.mightylib.resources;

import io.github.mightycode.mightylib.resources.source.ResourceSources;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The registered data of each type by logical path (Resources.getResourceByPath). The index of a type is made again
 * only by a lookup that misses after a change of its registry: the misses in between cost one lookup. Any thread.
 */
final class PathIndex {
    // The index of one type, with what tells if a path it does not have is really absent
    private static final class OfType {
        final Map<String, DataType> byPath = new HashMap<>();
        // False with a data whose files may change without the registry (the includes of a shader)
        boolean fixedPaths = true;
        volatile boolean outdated;

        OfType(Map<String, DataType> registry) {
            for (DataType data : registry.values()) {
                fixedPaths &= data instanceof SingleSourceDataType || data instanceof MultiSourceDataType;
                for (String path : data.sourcePaths()) {
                    try {
                        byPath.putIfAbsent(ResourceSources.normalize(path), data);
                    } catch (IllegalArgumentException e) {
                        // A path written by the code outside of the sources: never found by path
                    }
                }
            }
        }

        boolean knowsAbsent() {
            return fixedPaths && !outdated;
        }
    }

    private final Map<Class<? extends DataType>, OfType> types = new ConcurrentHashMap<>();

    /**
     * The data of the registry of this type read from this normalized path, null if none.
     * @param registry the data of the type by name, readable while it changes
     */
    DataType find(Class<? extends DataType> type, Map<String, DataType> registry, String logical) {
        OfType index = types.get(type);
        if (index != null) {
            DataType found = index.byPath.get(logical);
            if (isRegistered(found, registry))
                return found;
            if (found == null && index.knowsAbsent())
                return null;
        }

        // One build at a time: a thread that waited for the one of another uses it
        OfType built = types.compute(type, (key, current) ->
                current != null && current != index && current.knowsAbsent() ? current : new OfType(registry));
        return built.byPath.get(logical);
    }

    /**
     * To call after each change of the registry of a type. Waits for a build in progress, which may have missed the
     * change: its index is then outdated too.
     */
    void registryChanged(Class<? extends DataType> type) {
        types.computeIfPresent(type, (key, index) -> {
            index.outdated = true;
            return index;
        });
    }

    private static boolean isRegistered(DataType data, Map<String, DataType> registry) {
        return data != null && registry.get(data.getDataName()) == data;
    }
}
