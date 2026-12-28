package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.registry.Identifier;

import java.util.Objects;

/**
 * Actions and axes used at the same time (on foot, driving, in the menus...): its identifier alone, equal to any other
 * set with the same identifier, without declaration. A plugin puts them in (EngineRegistry.inputs, {@code set}), in
 * several sets if need be. Two actions may not have the same input when they share a set, or when one of them is in
 * none; so the horn of a car and the jump of its driver can. A set only tells that: it does not turn its actions on or
 * off.
 * Constants of a game: public static final ActionSet DRIVING = ActionSet.of("game:driving");
 */
public final class ActionSet {
    /**
     * The menus: every {@link MenuActions} but the pause. It meets only the actions put in it, so that the key that
     * validates can also jump, even for an action without set.
     */
    public static final ActionSet MENUS = of(Identifier.of(Identifier.ENGINE_NAMESPACE, "menus"));
    /** What works at any time ({@link MenuActions#PAUSE}, {@link EngineActions}): it meets every action, menus included. */
    public static final ActionSet EVERYWHERE = of(Identifier.of(Identifier.ENGINE_NAMESPACE, "everywhere"));

    private final Identifier identifier;

    private ActionSet(Identifier identifier) {
        this.identifier = Objects.requireNonNull(identifier, "identifier");
    }

    public static ActionSet of(Identifier identifier) {
        return new ActionSet(identifier);
    }

    // "namespace:path"
    public static ActionSet of(String identifier) {
        return new ActionSet(Identifier.parse(identifier));
    }

    public Identifier identifier() { return identifier; }

    @Override
    public boolean equals(Object other) {
        return other instanceof ActionSet && identifier.equals(((ActionSet) other).identifier);
    }

    @Override
    public int hashCode() { return identifier.hashCode(); }

    @Override
    public String toString() { return identifier.toString(); }
}
