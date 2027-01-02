package io.github.mightycode.mightylib.achievements;

import io.github.mightycode.mightylib.registry.Identifier;

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * A number of the player that only grows, whatever the save played ({@code PlayerCounter.of("game:wins")}): the
 * achievements that count ({@link Achievement#counted}) wait for it to reach their goal. A constant, without value:
 * the one of the player is in {@link EngineAchievements#value}. Immutable; equal to any other counter with the same
 * identifier.
 */
public final class PlayerCounter {
    private final Identifier identifier;
    // Null without fact
    private final FactCondition<?> counted;
    private final List<Identifier> formerIdentifiers;

    private PlayerCounter(Identifier identifier, FactCondition<?> counted, List<Identifier> formerIdentifiers) {
        this.identifier = identifier;
        this.counted = counted;
        this.formerIdentifiers = formerIdentifiers;
    }

    /** A counter the game increases ({@link EngineAchievements#add}, {@link EngineAchievements#raise}). */
    public static PlayerCounter of(String identifier) {
        return new PlayerCounter(Identifier.parse(identifier), null, List.of());
    }

    /** This counter increased by 1 each time this fact is told. Another call replaces the fact. */
    public <T> PlayerCounter counts(GameFact<T> fact) {
        return counts(fact, context -> true);
    }

    /**
     * This counter increased by 1 each time this fact is told and the condition holds for the object told with it.
     * Another call replaces the fact and its condition.
     */
    public <T> PlayerCounter counts(GameFact<T> fact, Predicate<? super T> condition) {
        return new PlayerCounter(identifier, new FactCondition<>(fact, condition), formerIdentifiers);
    }

    /**
     * This counter with the identifiers it had in the previous versions of the game, the latest one first: without a
     * value kept for its own, it takes the one of the first of them that has any. Another call replaces them.
     * @throws IllegalArgumentException for an identifier given twice, or that is the one of this counter
     */
    public PlayerCounter formerly(String... identifiers) {
        return new PlayerCounter(identifier, counted, FactCondition.Formers("counter", identifier, identifiers));
    }

    public Identifier identifier() { return identifier; }

    /** The fact that increases it ({@link #counts(GameFact)}). */
    public Optional<GameFact<?>> fact() { return counted == null ? Optional.empty() : Optional.of(counted.fact); }

    // Null without fact
    FactCondition<?> counted() { return counted; }

    /** Those of the previous versions of the game, the latest one first; empty for none ({@link #formerly}). */
    public List<Identifier> formerIdentifiers() { return formerIdentifiers; }

    @Override
    public boolean equals(Object other) {
        return other instanceof PlayerCounter && identifier.equals(((PlayerCounter) other).identifier);
    }

    @Override
    public int hashCode() { return identifier.hashCode(); }

    @Override
    public String toString() { return identifier.toString(); }
}
