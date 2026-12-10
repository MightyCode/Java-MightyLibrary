package io.github.mightycode.mightylib.resources;

import org.apiguardian.api.API;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

import static org.apiguardian.api.API.Status.EXPERIMENTAL;

/**
 * The readers of the files of each type of data, by extension (IResourceReader): immutable, read by any thread. The
 * engine builds it from the readers of the plugins; a Resources built by the code without it has the readers of the
 * library (LibraryLoaders.readers()).
 */
@API(status = EXPERIMENTAL)
public final class ResourceReaders {
    // Type of data -> extension in lower case -> reader, in registration order
    private final Map<Class<? extends DataType>, Map<String, IResourceReader<?>>> byType;

    private ResourceReaders(Map<Class<? extends DataType>, Map<String, IResourceReader<?>>> byType) {
        this.byType = byType;
    }

    /**
     * Every extension of every reader.
     * @throws IllegalArgumentException if two readers read the same extension for the same type
     */
    public static ResourceReaders of(Collection<? extends IResourceReader<?>> readers) {
        return builder().addAll(readers).build();
    }

    public static Builder builder() {
        return new Builder();
    }

    /**
     * Builds the table, reader by reader or extension by extension.
     */
    public static final class Builder {
        private final Map<Class<? extends DataType>, Map<String, IResourceReader<?>>> byType = new LinkedHashMap<>();

        private Builder() {}

        // Every extension of the reader
        public Builder add(IResourceReader<?> reader) {
            for (String extension : reader.extensions())
                add(reader, extension);

            return this;
        }

        public Builder addAll(Collection<? extends IResourceReader<?>> readers) {
            for (IResourceReader<?> reader : readers)
                add(reader);

            return this;
        }

        /**
         * The reader for one of its extensions only.
         * @throws IllegalArgumentException if another reader reads this extension for this type
         */
        public Builder add(IResourceReader<?> reader, String extension) {
            Objects.requireNonNull(reader, "reader");
            String key = Key(extension);
            Map<String, IResourceReader<?>> ofType = byType.computeIfAbsent(
                    Objects.requireNonNull(reader.type(), "type"), type -> new LinkedHashMap<>());
            IResourceReader<?> existing = ofType.putIfAbsent(key, reader);
            if (existing != null && existing != reader)
                throw new IllegalArgumentException("Two readers of " + reader.type().getSimpleName() + " files "
                        + key + ": " + existing.getClass().getName() + " and " + reader.getClass().getName());

            return this;
        }

        public ResourceReaders build() {
            Map<Class<? extends DataType>, Map<String, IResourceReader<?>>> copy = new HashMap<>();
            for (Map.Entry<Class<? extends DataType>, Map<String, IResourceReader<?>>> entry : byType.entrySet())
                copy.put(entry.getKey(), Collections.unmodifiableMap(new LinkedHashMap<>(entry.getValue())));

            return new ResourceReaders(copy);
        }
    }

    // The form of an extension in the table: lower case, with its dot
    static String Key(String extension) {
        Objects.requireNonNull(extension, "extension");
        if (!extension.startsWith(".") || extension.length() < 2)
            throw new IllegalArgumentException("An extension starts with its dot: ->" + extension + "<-");

        return extension.toLowerCase(Locale.ROOT);
    }

    /**
     * The reader of this type for the extension of this file (the part from its last dot, without case), null if
     * none.
     */
    @SuppressWarnings("unchecked")
    public <T extends DataType> IResourceReader<T> find(Class<T> type, String path) {
        Map<String, IResourceReader<?>> ofType = byType.get(type);
        if (ofType == null)
            return null;

        int slash = path.lastIndexOf('/');
        int dot = path.lastIndexOf('.');
        if (dot <= slash + 1)
            return null;

        return (IResourceReader<T>) ofType.get(path.substring(dot).toLowerCase(Locale.ROOT));
    }

    // The extensions read for this type, in registration order
    public List<String> extensions(Class<? extends DataType> type) {
        Map<String, IResourceReader<?>> ofType = byType.get(type);
        return ofType == null ? Collections.emptyList() : Collections.unmodifiableList(new ArrayList<>(ofType.keySet()));
    }
}
