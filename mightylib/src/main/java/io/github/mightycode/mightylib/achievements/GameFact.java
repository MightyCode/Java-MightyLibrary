package io.github.mightycode.mightylib.achievements;

import io.github.mightycode.mightylib.registry.Identifier;

import java.util.Objects;

/**
 * Something that happens in the game, with an object that says in which circumstances
 * ({@code GameFact.of("game:player_died", Death.class)}). The game tells it where it happens
 * ({@link EngineAchievements#tell}); each achievement, one of a mod included, declares the case it waits for. A
 * constant, never registered. Equal to any other fact with the same identifier.
 */
public final class GameFact<T> {
    private final Identifier identifier;
    private final Class<T> type;

    private GameFact(Identifier identifier, Class<T> type) {
        this.identifier = identifier;
        this.type = type;
    }

    /**
     * @param type the class of the object told with the fact
     * @throws IllegalArgumentException for a primitive type
     */
    public static <T> GameFact<T> of(String identifier, Class<T> type) {
        Identifier parsed = Identifier.parse(identifier);
        Objects.requireNonNull(type, "type");
        if (type.isPrimitive())
            throw new IllegalArgumentException("The fact " + parsed + " is told with an object, not a " + type);
        return new GameFact<>(parsed, type);
    }

    public Identifier identifier() { return identifier; }

    /** The class of the object told with the fact. */
    public Class<T> type() { return type; }

    @Override
    public boolean equals(Object other) {
        return other instanceof GameFact && identifier.equals(((GameFact<?>) other).identifier);
    }

    @Override
    public int hashCode() { return identifier.hashCode(); }

    @Override
    public String toString() { return identifier.toString(); }
}
