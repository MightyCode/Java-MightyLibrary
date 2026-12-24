package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.registry.Identifier;

import java.util.Objects;

/**
 * A part of the keyboard and the mouse that one player uses (the left side, the arrows...): its identifier alone, equal
 * to any other scheme with the same identifier. Declared by a plugin with its first player (EngineRegistry.inputs), put
 * around the bindings of that part ({@code InputOnScheme}, {@code AxisOnScheme}) and given to a player by
 * {@link InputPlayers}: two players share a keyboard with two schemes of the same actions.
 * Constants of a game: public static final InputScheme LEFT = InputScheme.of("game:left");
 */
public final class InputScheme implements IInputDevice {
    /**
     * The scheme of the engine: every key, mouse button and mouse movement of a binding without scheme. Always
     * declared, of player 0 at the start.
     */
    public static final InputScheme KEYBOARD_MOUSE = of(Identifier.of(Identifier.ENGINE_NAMESPACE, "keyboard_mouse"));

    private final Identifier identifier;

    private InputScheme(Identifier identifier) {
        this.identifier = Objects.requireNonNull(identifier, "identifier");
    }

    public static InputScheme of(Identifier identifier) {
        return new InputScheme(identifier);
    }

    // "namespace:path"
    public static InputScheme of(String identifier) {
        return new InputScheme(Identifier.parse(identifier));
    }

    public Identifier identifier() { return identifier; }

    @Override
    public boolean equals(Object other) {
        return other instanceof InputScheme && identifier.equals(((InputScheme) other).identifier);
    }

    @Override
    public int hashCode() { return identifier.hashCode(); }

    @Override
    public String toString() { return identifier.toString(); }
}
