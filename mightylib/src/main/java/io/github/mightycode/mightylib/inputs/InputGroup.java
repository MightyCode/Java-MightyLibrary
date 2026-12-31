package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.inputType.ActionBindings;
import io.github.mightycode.mightylib.inputs.inputType.Bindings;
import io.github.mightycode.mightylib.inputs.inputType.IAction;
import io.github.mightycode.mightylib.inputs.internal.ControlInputs;
import io.github.mightycode.mightylib.registry.Identifier;

import java.util.Locale;
import java.util.Objects;

/**
 * Where the inputs of an action are listed apart: a scheme of the keyboard and the mouse, all the gamepads together, or
 * the gamepad of one player in a game that gives each their own ({@code registry.inputs().gamepad}). It names the gamepads
 * even when none is connected. Two groups of the same scheme or of the same player are equal, whatever their label.
 */
public final class InputGroup {
    /**
     * The gamepads: they share their inputs, whoever has them. In a game that gives each player their own, those of a
     * player ({@link #gamepad}) replace it.
     */
    public static final InputGroup GAMEPADS = new InputGroup(null, InputPlayers.NO_PLAYER, "Gamepads");

    // Before the player in the text of their group; no scheme has this name, which has no namespace
    private static final String OF_PLAYER = "gamepads/";

    // Null for the gamepads
    private final InputScheme scheme;
    // NO_PLAYER for a scheme and for all the gamepads
    private final int player;
    private final String label;

    private InputGroup(InputScheme scheme, int player, String label) {
        this.scheme = scheme;
        this.player = player;
        this.label = label;
    }

    /** The group of a scheme, labelled with the words of its identifier. */
    public static InputGroup of(InputScheme scheme) {
        Objects.requireNonNull(scheme, "scheme");
        return new InputGroup(scheme, InputPlayers.NO_PLAYER, scheme.equals(InputScheme.KEYBOARD_MOUSE)
                ? "Keyboard and mouse" : Words(scheme.identifier()));
    }

    /**
     * The group of the gamepad of a player, whichever they have, labelled "Gamepad 1" for the player 0.
     * @throws IllegalArgumentException for a negative player
     */
    public static InputGroup gamepad(int player) { return Labelled(player, "Gamepad " + (player + 1)); }

    // With the label a plugin gave to the gamepad of the player
    static InputGroup Labelled(int player, String label) {
        if (player < 0)
            throw new IllegalArgumentException("A player is numbered from 0, not " + player);
        return new InputGroup(null, player, label);
    }

    // The one written by toString for the gamepads, null for another text
    static InputGroup ParseGamepads(String text) {
        if (text.equals(GAMEPADS.toString()))
            return GAMEPADS;
        if (!text.startsWith(OF_PLAYER))
            return null;
        try {
            return gamepad(Integer.parseInt(text.substring(OF_PLAYER.length())));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    // With the label a plugin gave to the scheme
    static InputGroup Labelled(InputScheme scheme, String label) {
        return new InputGroup(scheme, InputPlayers.NO_PLAYER, label);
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

    /** The player whose gamepad it is, {@link InputPlayers#NO_PLAYER} for a scheme and for {@link #GAMEPADS}. */
    public int player() { return player; }

    // Whether an input of one may be the same press as an input of the other: the schemes share one keyboard
    boolean sharesDevices(InputGroup other) {
        if (scheme != null || other.scheme != null)
            return scheme != null && other.scheme != null;
        return player == other.player || player == InputPlayers.NO_PLAYER || other.player == InputPlayers.NO_PLAYER;
    }

    /**
     * What to show the player: the label a plugin declared the scheme or the gamepad with when the engine gives the
     * group, else the words of its identifier ("Left side" for {@code game:left_side}).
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
        // The player is that of the group, not of the entry
        InputGroup listing = scheme == null ? GAMEPADS : this;
        if (!bindings.others().isEmpty() || bindings.groups().size() != 1 || !bindings.groups().get(0).equals(listing)
                || bindings.entries(listing).size() != 1)
            return null;

        IAction listed = bindings.entries(listing).get(0);
        return ControlInputs.Key(listed) == null ? null : listed;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof InputGroup && Objects.equals(scheme, ((InputGroup) other).scheme)
                && player == ((InputGroup) other).player;
    }

    @Override
    public int hashCode() { return Objects.hash(scheme, player); }

    /** The identifier of the scheme, {@code gamepads}, or {@code gamepads/0} for the gamepad of the player 0. */
    @Override
    public String toString() {
        if (scheme != null)
            return scheme.toString();
        return player == InputPlayers.NO_PLAYER ? "gamepads" : OF_PLAYER + player;
    }
}
