package io.github.mightycode.mightylib.achievements;

import io.github.mightycode.mightylib.registry.Identifier;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;

// A fact and the case of it an achievement or a counter waits for
final class FactCondition<T> {
    final GameFact<T> fact;
    private final Predicate<? super T> condition;

    FactCondition(GameFact<T> fact, Predicate<? super T> condition) {
        this.fact = Objects.requireNonNull(fact, "fact");
        this.condition = Objects.requireNonNull(condition, "condition");
    }

    // The context was checked by the one that tells the fact: of the class of the fact
    boolean test(Object context) { return condition.test(fact.type().cast(context)); }

    // The identifiers an achievement or a counter had in the previous versions of the game
    static List<Identifier> Formers(String kind, Identifier identifier, String... identifiers) {
        Set<Identifier> formers = new LinkedHashSet<>();
        for (String text : identifiers) {
            Identifier parsed = Identifier.parse(text);
            if (parsed.equals(identifier) || !formers.add(parsed))
                throw new IllegalArgumentException("The " + kind + " " + identifier + " can't have been formerly "
                        + parsed + (parsed.equals(identifier) ? ": it is its identifier" : " twice"));
        }
        return List.copyOf(formers);
    }
}
