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

    // By index: no iterator per reading
    @Override
    boolean isSimulatedHeld(int action) {
        for (int i = 0; i < players.size(); ++i) {
            if (players.get(i).isSimulatedHeld(action))
                return true;
        }
        return false;
    }

    @Override
    boolean isSimulatedPressed(int action) {
        for (int i = 0; i < players.size(); ++i) {
            if (players.get(i).isSimulatedPressed(action))
                return true;
        }
        return false;
    }

    @Override
    boolean isSimulatedReleased(int action) {
        for (int i = 0; i < players.size(); ++i) {
            if (players.get(i).isSimulatedReleased(action))
                return true;
        }
        return false;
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
