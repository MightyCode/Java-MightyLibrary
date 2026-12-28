package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.inputType.ActionBindings;
import io.github.mightycode.mightylib.inputs.inputType.Bindings;
import io.github.mightycode.mightylib.inputs.inputType.IAction;
import io.github.mightycode.mightylib.inputs.internal.ControlInputs;
import io.github.mightycode.mightylib.registry.Identifier;

import java.util.Locale;
import java.util.Objects;

/**
 * Where the inputs of an action are listed apart: a scheme of the keyboard and the mouse, or all the gamepads together.
 * It names the gamepads even when none is connected. Two groups of the same scheme are equal, whatever their label.
 */
public final class InputGroup {
    /** The gamepads: they share their inputs, whoever has them. */
    public static final InputGroup GAMEPADS = new InputGroup(null, "Gamepads");

    // Null for the gamepads
    private final InputScheme scheme;
    private final String label;

    private InputGroup(InputScheme scheme, String label) {
        this.scheme = scheme;
        this.label = label;
    }

    /** The group of a scheme, labelled with the words of its identifier. */
    public static InputGroup of(InputScheme scheme) {
        Objects.requireNonNull(scheme, "scheme");
        return new InputGroup(scheme, scheme.equals(InputScheme.KEYBOARD_MOUSE) ? "Keyboard and mouse"
                : Words(scheme.identifier()));
    }

    // With the label a plugin gave to the scheme
    static InputGroup Labelled(InputScheme scheme, String label) {
        return new InputGroup(scheme, label);
    }

    // "game:menu/open_map": Open map
    static String Words(Identifier identifier) {
        String path = identifier.path();
        String words = path.substring(path.lastIndexOf('/') + 1).replaceAll("[_.-]+", " ").trim();
        return words.isEmpty() ? identifier.toString()
                : words.substring(0, 1).toUpperCase(Locale.ROOT) + words.substring(1);
    }

    /** Null for the gamepads. */
    public InputScheme scheme() { return scheme; }

    /**
     * What to show the player: the label a plugin declared the scheme with when the engine gives the group, else the
     * words of its identifier ("Left side" for {@code game:left_side}).
     */
    public String label() { return label; }

    /**
     * Whether an entry of an action can be in this group: a key, a mouse button or several held together for a scheme,
     * buttons and axes for the gamepads. Not a choice ({@code any}), which is several entries, an input the engine cannot
     * describe, nor an input of another scheme.
     */
    public boolean accepts(IAction entry) {
        return entry(entry) != null;
    }

    // The entry as the group lists it, without its scheme; null when it is not one of this group
    IAction entry(IAction entry) {
        Objects.requireNonNull(entry, "entry");
        ActionBindings bindings = ActionBindings.Of(scheme == null ? entry : Bindings.on(scheme, entry));
        if (!bindings.others().isEmpty() || bindings.groups().size() != 1 || !bindings.groups().get(0).equals(this)
                || bindings.entries(this).size() != 1)
            return null;

        IAction listed = bindings.entries(this).get(0);
        return ControlInputs.Key(listed) == null ? null : listed;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof InputGroup && Objects.equals(scheme, ((InputGroup) other).scheme);
    }

    @Override
    public int hashCode() { return Objects.hashCode(scheme); }

    /** The identifier of the scheme, or {@code gamepads}. */
    @Override
    public String toString() { return scheme == null ? "gamepads" : scheme.toString(); }
}
