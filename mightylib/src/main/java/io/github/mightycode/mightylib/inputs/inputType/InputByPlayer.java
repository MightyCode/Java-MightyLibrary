package io.github.mightycode.mightylib.inputs.inputType;

import io.github.mightycode.mightylib.inputs.IInputNames;
import io.github.mightycode.mightylib.inputs.IInputSource;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * Buttons and axes that depend on who has the gamepad: each player given here reads theirs, the gamepads of the other
 * players and those of nobody read the common ones. The binding of an action whose players made their own choices
 * ({@code registry.inputs().gamepad}). Without player, each gamepad is read with the inputs of the player who has it.
 */
public final class InputByPlayer implements IAction {
    // Null for none
    private final IAction others;
    // The values are null for a player without input
    private final Map<Integer, IAction> players;

    /**
     * @param others  for the gamepads of the other players and of nobody, null for nothing
     * @param players by player, from 0; null as a value for a player without input
     * @throws IllegalArgumentException for a negative player, or an input that is not one of the gamepads
     */
    public InputByPlayer(IAction others, Map<Integer, IAction> players) {
        this.others = others;
        this.players = Collections.unmodifiableMap(new TreeMap<>(players));
        check(others);
        this.players.forEach((player, input) -> {
            if (player < 0)
                throw new IllegalArgumentException("A player is numbered from 0, not " + player);
            check(input);
        });
    }

    private static void check(IAction input) {
        if (input != null && !ActionBindings.AreOfGamepads(input))
            throw new IllegalArgumentException("Only buttons and axes of a gamepad depend on its player: the keyboard is "
                    + "shared by schemes (InputOnScheme)");
    }

    /** Null for none. */
    public IAction others() { return others; }

    /** The inputs of each player who has their own, null as a value for a player without any; unmodifiable. */
    public Map<Integer, IAction> players() { return players; }

    /** What the gamepad of a player reads: theirs, else the common ones; null for nothing. */
    public IAction of(int player) { return players.containsKey(player) ? players.get(player) : others; }

    // By index in all of them: no iterator per reading
    private IAction of(IInputSource gamepad) { return of(gamepad.gamepadPlayer()); }

    @Override
    public boolean getState(IInputSource inputs) {
        List<IInputSource> gamepads = inputs.gamepads();
        for (int i = 0; i < gamepads.size(); ++i) {
            IAction input = of(gamepads.get(i));
            if (input != null && input.getState(gamepads.get(i)))
                return true;
        }
        return false;
    }

    @Override
    public boolean getOldState(IInputSource inputs) { return isHeldBefore(inputs.gamepads(), -1); }

    private boolean isHeldBefore(List<IInputSource> gamepads, int except) {
        for (int i = 0; i < gamepads.size(); ++i) {
            IAction input = of(gamepads.get(i));
            if (i != except && input != null && input.getOldState(gamepads.get(i)))
                return true;
        }
        return false;
    }

    @Override
    public float getValue(IInputSource inputs) {
        List<IInputSource> gamepads = inputs.gamepads();
        float strongest = 0;
        for (int i = 0; i < gamepads.size(); ++i) {
            IAction input = of(gamepads.get(i));
            if (input != null)
                strongest = Math.max(strongest, input.getValue(gamepads.get(i)));
        }
        return strongest;
    }

    // As InputOr: pressed by one while no other held it yet, released by the last one
    @Override
    public boolean actionPressed(IInputSource inputs) {
        List<IInputSource> gamepads = inputs.gamepads();
        for (int i = 0; i < gamepads.size(); ++i) {
            IAction input = of(gamepads.get(i));
            if (input != null && input.actionPressed(gamepads.get(i)))
                return !isHeldBefore(gamepads, i);
        }
        return false;
    }

    @Override
    public boolean actionReleased(IInputSource inputs) {
        List<IInputSource> gamepads = inputs.gamepads();
        for (int i = 0; i < gamepads.size(); ++i) {
            IAction input = of(gamepads.get(i));
            if (input != null && input.actionReleased(gamepads.get(i)))
                return !getState(inputs);
        }
        return false;
    }

    // Who reads it is not known here: ActionBindings gives the entries of a player
    @Override
    public String text(IInputNames names) {
        String text = others == null ? "" : others.text(names);
        if (!text.isEmpty())
            return text;
        return players.values().stream().filter(Objects::nonNull).map(input -> input.text(names))
                .filter(name -> !name.isEmpty()).findFirst().orElse("");
    }
}
