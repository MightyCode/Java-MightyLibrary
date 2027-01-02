package io.github.mightycode.mightylib.achievements;

import io.github.mightycode.mightylib.registry.Identifier;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * An achievement of the player: a constant that says what unlocks it, without state
 * ({@code Achievement.of("game:secret_room")}). A plugin registers it (EngineRegistry.achievements); whether the player
 * has it is in {@link EngineAchievements}. Immutable: the methods that describe it (label, icon...) give another
 * achievement of the same identifier. Equal to any other achievement with the same identifier.
 */
public final class Achievement {
    // What the methods of description change, written once on a copy (with) and only read after
    private static final class Details {
        String label;
        String description = "";
        String icon = "";
        boolean hidden;
        List<Identifier> formerIdentifiers = List.of();

        Details(String label) {
            this.label = label;
        }

        Details(Details other) {
            label = other.label;
            description = other.description;
            icon = other.icon;
            hidden = other.hidden;
            formerIdentifiers = other.formerIdentifiers;
        }
    }

    private final Identifier identifier;
    // Null unless it counts; then the value of the counter that unlocks it
    private final PlayerCounter counter;
    private final long goal;
    // Null unless a fact unlocks it
    private final FactCondition<?> awaited;
    private final Details details;

    private Achievement(Identifier identifier, PlayerCounter counter, long goal, FactCondition<?> awaited,
                        Details details) {
        this.identifier = identifier;
        this.counter = counter;
        this.goal = goal;
        this.awaited = awaited;
        this.details = details;
    }

    private static Achievement Create(String identifier, PlayerCounter counter, long goal, FactCondition<?> awaited) {
        Identifier parsed = Identifier.parse(identifier);
        return new Achievement(parsed, counter, goal, awaited, new Details(parsed.path()));
    }

    private Achievement with(Consumer<Details> change) {
        Details copy = new Details(details);
        change.accept(copy);
        return new Achievement(identifier, counter, goal, awaited, copy);
    }

    // ---- What unlocks it ----

    /** An achievement the game unlocks itself ({@link EngineAchievements#unlock}). */
    public static Achievement of(String identifier) {
        return Create(identifier, null, 0, null);
    }

    /**
     * An achievement unlocked once this counter of the player reaches the goal, by what was counted in the previous
     * runs too. The counter may be one of another plugin, which declares it.
     * @throws IllegalArgumentException for a goal below 1
     */
    public static Achievement counted(String identifier, PlayerCounter counter, long goal) {
        Objects.requireNonNull(counter, "counter");
        if (goal < 1)
            throw new IllegalArgumentException("The goal of the achievement " + identifier + " is at least 1: " + goal);
        return Create(identifier, counter, goal, null);
    }

    /** An achievement unlocked the first time this fact is told ({@link EngineAchievements#tell}). */
    public static <T> Achievement when(String identifier, GameFact<T> fact) {
        return when(identifier, fact, context -> true);
    }

    /**
     * An achievement unlocked the first time this fact is told and the condition holds for the object told with it. The
     * condition only reads: it is not called once the achievement is unlocked, nor while the achievements are suspended.
     */
    public static <T> Achievement when(String identifier, GameFact<T> fact, Predicate<? super T> condition) {
        return Create(identifier, null, 0, new FactCondition<>(fact, condition));
    }

    // ---- Description ----

    /** This achievement with the name the player reads (the path of its identifier otherwise). */
    public Achievement label(String label) {
        if (label == null || label.isEmpty())
            throw new IllegalArgumentException("The label of an achievement can't be empty");
        return with(copy -> copy.label = label);
    }

    /** This achievement with the sentence that says how to get it (empty otherwise). */
    public Achievement description(String description) {
        return with(copy -> copy.description = Objects.requireNonNull(description, "description"));
    }

    /** This achievement with the name of the texture that shows it; empty for none, the default. */
    public Achievement icon(String texture) {
        return with(copy -> copy.icon = Objects.requireNonNull(texture, "texture"));
    }

    /** This achievement secret until it is unlocked: a list says it exists, not what it is. */
    public Achievement hidden() {
        return with(copy -> copy.hidden = true);
    }

    /**
     * This achievement with the identifiers it had in the previous versions of the game, the latest one first: a player
     * who unlocked one of them has it. Another call replaces them.
     * @throws IllegalArgumentException for an identifier given twice, or that is the one of this achievement
     */
    public Achievement formerly(String... identifiers) {
        List<Identifier> formers = FactCondition.Formers("achievement", identifier, identifiers);
        return with(copy -> copy.formerIdentifiers = formers);
    }

    public Identifier identifier() { return identifier; }

    public String label() { return details.label; }

    public String description() { return details.description; }

    /** The name of a texture, empty for none ({@link #icon(String)}). */
    public String icon() { return details.icon; }

    /** Secret until it is unlocked ({@link #hidden}). */
    public boolean isHidden() { return details.hidden; }

    /** The counter that unlocks it ({@link #counted}). */
    public Optional<PlayerCounter> counter() { return Optional.ofNullable(counter); }

    /** The value of its counter that unlocks it; 0 without counter. */
    public long goal() { return goal; }

    /** The fact that unlocks it ({@link #when(String, GameFact)}). */
    public Optional<GameFact<?>> fact() { return awaited == null ? Optional.empty() : Optional.of(awaited.fact); }

    // Null without fact
    FactCondition<?> awaited() { return awaited; }

    /** Those of the previous versions of the game, the latest one first; empty for none ({@link #formerly}). */
    public List<Identifier> formerIdentifiers() { return details.formerIdentifiers; }

    @Override
    public boolean equals(Object other) {
        return other instanceof Achievement && identifier.equals(((Achievement) other).identifier);
    }

    @Override
    public int hashCode() { return identifier.hashCode(); }

    @Override
    public String toString() { return identifier.toString(); }
}
