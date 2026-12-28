package io.github.mightycode.mightylib.inputs;

import java.util.List;

// The readings without player: every device, whoever has it, and what is simulated for any player
final class EveryoneReader extends InputReader {
    private final IInputSource source;
    // The players asked so far (InputManager.player)
    private final List<PlayerInputs> players;

    EveryoneReader(InputManager inputs, List<PlayerInputs> players) {
        super(inputs);
        this.players = players;
        source = new InputSource(inputs);
    }

    @Override
    IInputSource source() { return source; }

    @Override
    boolean hasScheme(int scheme) { return true; }

    // The one used last, else the first connected
    @Override
    Gamepad gamepad() {
        if (inputs.getGamepadManager() == null)
            return null;
        List<Gamepad> connected = inputs.getGamepadManager().getConnectedGamepads();
        Gamepad last = null;
        for (int i = 0; i < connected.size(); ++i) {
            Gamepad gamepad = connected.get(i);
            // A joystick without mapping reads nothing
            if (gamepad.isMapped()
                    && (last == null || inputs.uses().ofGamepad(gamepad) > inputs.uses().ofGamepad(last)))
                last = gamepad;
        }
        return last;
    }

    @Override
    long lastUse(int scheme) { return inputs.uses().ofSchemeForEveryone(scheme); }

    // By index: no iterator per reading
    @Override
    boolean isSimulatedHeld(int action) {
        for (int i = 0; i < players.size(); ++i) {
            if (players.get(i).isSimulatedHeld(action))
                return true;
        }
        return false;
    }

    // Held for a player now, for none at the previous tick
    @Override
    boolean isSimulatedPressed(int action) {
        boolean pressed = false;
        for (int i = 0; i < players.size(); ++i) {
            PlayerInputs player = players.get(i);
            if (player.isSimulatedPressed(action))
                pressed = true;
            else if (player.isSimulatedHeld(action) || player.isSimulatedReleased(action))
                return false;
        }
        return pressed;
    }

    // Held for a player at the previous tick, for none now
    @Override
    boolean isSimulatedReleased(int action) {
        boolean released = false;
        for (int i = 0; i < players.size(); ++i) {
            PlayerInputs player = players.get(i);
            if (player.isSimulatedHeld(action))
                return false;
            if (player.isSimulatedReleased(action))
                released = true;
        }
        return released;
    }

    @Override
    boolean isAxisSimulated(int axis) {
        for (int i = 0; i < players.size(); ++i) {
            if (players.get(i).isAxisSimulated(axis))
                return true;
        }
        return false;
    }

    // The value farthest from 0 among the players
    @Override
    float simulatedAxis(int axis) {
        float result = 0;
        for (int i = 0; i < players.size(); ++i) {
            PlayerInputs player = players.get(i);
            float value = player.isAxisSimulated(axis) ? player.simulatedAxis(axis) : 0;
            if (Math.abs(value) > Math.abs(result))
                result = value;
        }
        return result;
    }
}
