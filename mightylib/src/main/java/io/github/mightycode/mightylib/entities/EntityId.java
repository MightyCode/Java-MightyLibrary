package io.github.mightycode.mightylib.entities;

import java.util.Objects;

/**
 * The stable identifier of an entity created from a map: the name of the map and the id of its object in the map
 * (the id given by Tiled, unique in its map). Equal by value; written {@code map#id} (command {@code entities}, JSON of
 * the saved states). The key of the persistent state of the entity.
 */
public final class EntityId {
    private final String map;
    private final int objectId;

    /**
     * @param map      name of the map, not empty, without {@code #}
     * @param objectId id of the object in the map
     */
    public EntityId(String map, int objectId) {
        this.map = CheckMap(map);
        this.objectId = objectId;
    }

    // The name of a map for the identifiers of its entities: not empty, without '#'
    static String CheckMap(String map) {
        Objects.requireNonNull(map, "map");
        if (map.isEmpty() || map.indexOf('#') >= 0)
            throw new IllegalArgumentException("The name of a map is not empty and has no '#': \"" + map + "\"");
        return map;
    }

    /**
     * The identifier written {@code map#id} ({@link #toString}).
     *
     * @throws IllegalArgumentException when the text is not of that form
     */
    public static EntityId parse(String text) {
        Objects.requireNonNull(text, "text");
        int separator = text.lastIndexOf('#');
        if (separator <= 0 || separator == text.length() - 1)
            throw new IllegalArgumentException("Not an entity id (map#id): \"" + text + "\"");
        try {
            return new EntityId(text.substring(0, separator), Integer.parseInt(text.substring(separator + 1)));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Not an entity id (map#id): \"" + text + "\"", e);
        }
    }

    /** The name of the map. */
    public String map() {
        return map;
    }

    /** The id of the object in its map. */
    public int objectId() {
        return objectId;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other)
            return true;
        if (!(other instanceof EntityId))
            return false;
        EntityId id = (EntityId) other;
        return objectId == id.objectId && map.equals(id.map);
    }

    @Override
    public int hashCode() {
        return 31 * map.hashCode() + objectId;
    }

    /** {@code map#id}. */
    @Override
    public String toString() {
        return map + "#" + objectId;
    }
}
