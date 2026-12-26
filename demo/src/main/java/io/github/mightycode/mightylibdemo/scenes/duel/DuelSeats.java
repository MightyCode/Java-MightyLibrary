package io.github.mightycode.mightylibdemo.scenes.duel;

import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.inputs.GamepadManager;
import io.github.mightycode.mightylib.inputs.IInputDevice;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.inputs.InputPlayers;
import io.github.mightycode.mightylib.inputs.InputScheme;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.SchemeId;

import java.util.List;

/**
 * Who plays the duel of Duel2D and with what: a half of the keyboard or a gamepad per player. Every device is free
 * between {@link #open} and {@link #close}; the ones whose fire is pressed take the seats left, that of a
 * lost gamepad first. In a window: without one, there is no device. Main thread.
 */
public final class DuelSeats {
    public static final int PLAYERS = 2;
    private static final List<InputScheme> SIDES = List.of(SchemeId.DUEL_LEFT, SchemeId.DUEL_RIGHT);

    private final IInputManager inputs;
    private final InputPlayers players;
    private final GamepadManager gamepads;
    private boolean autoAssign;

    public DuelSeats(IInputManager inputs) {
        this.inputs = inputs;
        players = inputs.players();
        gamepads = inputs.getGamepadManager();
    }

    /** Every device given back: the seats are free, and a gamepad plugged from now on has no player. */
    public void open() {
        autoAssign = gamepads.isAutoAssign();
        gamepads.setAutoAssign(false);
        for (InputScheme side : SIDES)
            players.unassign(side);
        for (Gamepad gamepad : gamepads.getConnectedGamepads())
            players.unassign(gamepad);
        forgetLostGamepads();
    }

    /** The free devices whose fire starts at this tick take the free seats, once per tick. */
    public void join() {
        for (int player = missing(); player != InputPlayers.NO_PLAYER; player = missing()) {
            IInputDevice device = inputs.joining(ActionId.DUEL_FIRE);
            if (device == null)
                return;
            players.assign(device, player);
            // On the keyboard, the gamepad they lost is not waited for any more
            gamepads.forgetLostGamepad(player);
        }
    }

    /** Whether a player lost the gamepad they were playing with, and plays with nothing since. */
    public boolean isGamepadLost() {
        return lostPlayer() != InputPlayers.NO_PLAYER;
    }

    /** The first player who lost their gamepad, {@link InputPlayers#NO_PLAYER} when none did. */
    public int lostPlayer() {
        for (int player = 0; player < PLAYERS; ++player) {
            if (gamepads.isGamepadLost(player))
                return player;
        }
        return InputPlayers.NO_PLAYER;
    }

    /** The duel goes on without them: their seats stay free. */
    public void forgetLostGamepads() {
        for (int player = 0; player < PLAYERS; ++player)
            gamepads.forgetLostGamepad(player);
    }

    /**
     * What the player plays with, null for a free seat. Read from the players at each call: a gamepad unplugged, or a
     * device given to somebody else by the console, leaves its seat. Not {@code players.schemes(player)}: player 0
     * always has the keys that are in no scheme.
     */
    public IInputDevice device(int player) {
        for (InputScheme side : SIDES) {
            if (players.playerOf(side) == player)
                return side;
        }
        return gamepads.getPlayerGamepad(player);
    }

    /**
     * The player without device whose seat is taken next, {@link InputPlayers#NO_PLAYER} when every seat is taken: who
     * just lost their gamepad, before a seat the duel goes on without.
     */
    public int missing() {
        int lost = lostPlayer();
        if (lost != InputPlayers.NO_PLAYER && device(lost) == null)
            return lost;

        for (int player = 0; player < PLAYERS; ++player) {
            if (device(player) == null)
                return player;
        }
        return InputPlayers.NO_PLAYER;
    }

    /**
     * The inputs as the other scenes expect them: the halves to their first player, a player for each gamepad, from 0
     * without a hole.
     */
    public void close() {
        players.reset();
        gamepads.setAutoAssign(true);
        gamepads.setAutoAssign(autoAssign);
        gamepads.compactPlayers();
    }
}
