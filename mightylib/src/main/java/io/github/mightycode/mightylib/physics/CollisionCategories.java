package io.github.mightycode.mightylib.physics;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * The named categories of collision of a game, each one bit of a mask (32 at most), frozen: {@code solid} and
 * {@code actor} first, reserved by the engine, then those the plugins declared ({@code EngineRegistry.physics()}), in
 * their order. The same names serve Java, the scripts and their documentation. Immutable, read from any thread.
 */
public final class CollisionCategories {
    /** The most categories: one bit each of an int. */
    public static final int MAX = 32;
    /** What blocks the actors by default: the kinematic bodies (walls, platforms, doors). */
    public static final String SOLID = "solid";
    /** What the actors are by default: they don't block one another. */
    public static final String ACTOR = "actor";
    /** The bit of {@link #SOLID}, the same in every set. */
    public static final int SOLID_BIT = 1;
    /** The bit of {@link #ACTOR}, the same in every set. */
    public static final int ACTOR_BIT = 1 << 1;
    /** Every bit: a mask that sees all the categories (a query of every body that has one). */
    public static final int ALL_BITS = -1;
    private static final Pattern NAME = Pattern.compile("[a-z][a-zA-Z0-9_]*");

    /** The categories reserved by the engine only: a world without registry (tests, tools). */
    public static final CollisionCategories DEFAULT = builder().build();

    private final List<String> names;
    private final Map<String, Integer> bits;

    private CollisionCategories(List<String> names) {
        this.names = Collections.unmodifiableList(new ArrayList<>(names));
        bits = new HashMap<>();
        for (int i = 0; i < names.size(); ++i)
            bits.put(names.get(i), 1 << i);
    }

    /** A set with the reserved categories, to which the categories of the game are added in their order. */
    public static Builder builder() {
        return new Builder();
    }

    /** Builds a set of categories: the names are checked at each add. */
    public static final class Builder {
        private final List<String> names = new ArrayList<>(List.of(SOLID, ACTOR));

        private Builder() {}

        /**
         * @param name a lower case letter, then letters, digits and '_'
         * @throws IllegalArgumentException for a name refused or reserved by the engine
         * @throws IllegalStateException    if the name is already added, or beyond {@link #MAX}
         */
        public Builder add(String name) {
            CheckName(name);
            if (names.contains(name))
                throw new IllegalStateException("The collision category " + name + " is declared twice");
            if (names.size() >= MAX)
                throw new IllegalStateException("The collision category " + name + " is one too many: " + MAX
                        + " at most");
            names.add(name);
            return this;
        }

        public CollisionCategories build() {
            return new CollisionCategories(names);
        }
    }

    /**
     * Checks a name of category a plugin declares.
     *
     * @throws IllegalArgumentException for a name refused or reserved by the engine
     */
    public static void CheckName(String name) {
        Objects.requireNonNull(name, "name");
        if (!NAME.matcher(name).matches())
            throw new IllegalArgumentException("The name of the collision category ->" + name + "<- is refused: a "
                    + "lower case letter, then letters, digits and '_'");
        if (SOLID.equals(name) || ACTOR.equals(name))
            throw new IllegalArgumentException("The collision category " + name + " is reserved by the engine");
    }

    /**
     * The bit of a category.
     *
     * @throws IllegalArgumentException for a name that is not a category: the message lists them
     */
    public int bit(String name) {
        Integer bit = bits.get(name);
        if (bit == null)
            throw new IllegalArgumentException("Unknown collision category ->" + name + "<- (categories: "
                    + String.join(", ", names) + ")");
        return bit;
    }

    /** Whether the name is a category. */
    public boolean has(String name) {
        return bits.containsKey(name);
    }

    /**
     * The mask of the categories named.
     *
     * @throws IllegalArgumentException for a name that is not a category
     */
    public int mask(String... names) {
        int mask = 0;
        for (String name : names)
            mask |= bit(name);
        return mask;
    }

    /**
     * The name of one bit of a category.
     *
     * @throws IllegalArgumentException for a value that is not one bit of a category of this set
     */
    public String name(int bit) {
        int index = Integer.numberOfTrailingZeros(bit);
        if (Integer.bitCount(bit) != 1 || index >= names.size())
            throw new IllegalArgumentException("No collision category has the bit " + Integer.toBinaryString(bit));
        return names.get(index);
    }

    /** The names of the bits of a mask, in their order; bits beyond the categories are ignored. */
    public List<String> names(int mask) {
        List<String> result = new ArrayList<>();
        for (int i = 0; i < names.size(); ++i) {
            if ((mask & (1 << i)) != 0)
                result.add(names.get(i));
        }
        return result;
    }

    /** Every category, in the order of their bits: {@code solid}, {@code actor}, then those of the game. */
    public List<String> names() {
        return names;
    }
}
