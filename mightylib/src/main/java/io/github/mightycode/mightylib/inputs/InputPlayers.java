package io.github.mightycode.mightylib.inputs;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Who plays with what: the player of each scheme of the keyboard and of each gamepad, shared by all the windows of the
 * engine (IInputManager.players). A device has one player at most; a player can have several schemes and a gamepad.
 * Players are numbered from 0. A change applies at once: the new player sees what is pressed during this tick, the
 * former one sees no release.
 * Main thread of the engine.
 */
public final class InputPlayers {
    /** The player of a device that nobody has. */
    public static final int NO_PLAYER = Gamepad.NO_PLAYER;

    private final InputRegistry registry;
    private final GamepadManager gamepads;
    // By InputRegistry.index of the scheme
    private final int[] schemePlayers;

    /**
     * The schemes of the registry with their first player.
     * @param gamepads null in an engine without window
     * @throws IllegalStateException if the registry is not frozen
     */
    public InputPlayers(InputRegistry registry, GamepadManager gamepads) {
        if (!registry.isFrozen())
            throw new IllegalStateException("The inputs are not frozen: a scheme could still be declared");

        this.registry = registry;
        this.gamepads = gamepads;
        schemePlayers = new int[registry.getSchemes().size()];
        reset();
    }

    InputRegistry registry() { return registry; }

    /** The gamepads and their players, null in an engine without window. */
    public GamepadManager gamepads() { return gamepads; }

    /**
     * Gives a device to a player, who keeps their other ones. The former player of a scheme loses it; a gamepad already
     * on this player takes the former player of the given one, or none ({@link GamepadManager#assignPlayer}).
     * @throws IllegalArgumentException for a negative player, a device that is neither a scheme nor a gamepad of this
     *                                  engine, or a gamepad that is not connected
     * @throws IllegalStateException    if the scheme is not declared
     */
    public void assign(IInputDevice device, int player) {
        if (player < 0)
            throw new IllegalArgumentException("A player is numbered from 0, not " + player + " (unassign: no player)");

        if (device instanceof InputScheme)
            schemePlayers[registry.index((InputScheme) device)] = player;
        else
            gamepads.assignPlayer(gamepad(device), player);
    }

    /**
     * Takes a device from its player, if any: nobody reads it as a player until it is assigned again.
     * @throws IllegalArgumentException for a device that is neither a scheme nor a gamepad of this engine
     * @throws IllegalStateException    if the scheme is not declared
     */
    public void unassign(IInputDevice device) {
        if (device instanceof InputScheme)
            schemePlayers[registry.index((InputScheme) device)] = NO_PLAYER;
        else
            gamepads.unassignPlayer(gamepad(device));
    }

    /**
     * The player of a device, {@link #NO_PLAYER} if nobody has it (a disconnected gamepad has no player).
     * @throws IllegalArgumentException for a device that is neither a scheme nor a gamepad of this engine
     * @throws IllegalStateException    if the scheme is not declared
     */
    public int playerOf(IInputDevice device) {
        if (device instanceof InputScheme)
            return playerOfScheme(registry.index((InputScheme) device));

        Gamepad gamepad = gamepad(device);
        return gamepad.isConnected() ? gamepad.getPlayer() : NO_PLAYER;
    }

    int playerOfScheme(int scheme) { return schemePlayers[scheme]; }

    /** The schemes of a player in the order of their declaration ({@link #NO_PLAYER}: those that nobody has). */
    public List<InputScheme> schemes(int player) {
        List<InputScheme> result = new ArrayList<>();
        for (InputScheme scheme : registry.getSchemes()) {
            if (schemePlayers[registry.index(scheme)] == player)
                result.add(scheme);
        }
        return result;
    }

    /** Every scheme back to the player it was declared with. The gamepads keep theirs. */
    public void reset() {
        for (InputScheme scheme : registry.getSchemes())
            schemePlayers[registry.index(scheme)] = registry.firstPlayer(scheme);
    }

    private Gamepad gamepad(IInputDevice device) {
        Objects.requireNonNull(device, "device");
        if (!(device instanceof Gamepad))
            throw new IllegalArgumentException("A device is an InputScheme or a Gamepad, not a "
                    + device.getClass().getName());

        Gamepad gamepad = (Gamepad) device;
        if (gamepads == null || gamepads.getGamepad(gamepad.getId()) != gamepad)
            throw new IllegalArgumentException(gamepad + " is not a gamepad of this engine");
        return gamepad;
    }
}
