package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.inputType.ActionBindings;
import io.github.mightycode.mightylib.inputs.inputType.IAction;

import java.util.List;

// The readings of a player: their schemes and their gamepad, and what is simulated for them
final class PlayerInputs extends OwnerReader implements IPlayerInputs {
    private final int player;
    private final InputGroup gamepadGroup;
    private final PlayerSimulation simulation = new PlayerSimulation();

    PlayerInputs(InputManager inputs, int player) {
        super(inputs);
        this.player = player;
        gamepadGroup = InputGroup.gamepad(player);
    }

    @Override
    public int player() { return player; }

    PlayerSimulation simulation() { return simulation; }

    @Override
    boolean hasScheme(int scheme) { return inputs.players().playerOfScheme(scheme) == player; }

    @Override
    Gamepad gamepad() {
        GamepadManager gamepads = inputs.getGamepadManager();
        return gamepads == null ? null : gamepads.getPlayerGamepad(player);
    }

    @Override
    List<IAction> gamepadEntries(ActionBindings bindings) { return bindings.entries(gamepadGroup); }

    @Override
    boolean isSimulatedHeld(int action) { return simulation.isHeld(action); }

    @Override
    boolean isSimulatedPressed(int action) { return simulation.isPressed(action); }

    @Override
    boolean isSimulatedReleased(int action) { return simulation.isReleased(action); }

    @Override
    boolean isAxisSimulated(int axis) { return simulation.axes.getState(axis); }

    @Override
    float simulatedAxis(int axis) { return simulation.axisValue(axis); }

    @Override
    public void simulatePress(InputAction action, int ticks) {
        simulation.actions.press(inputs.registry().index(action), ticks);
    }

    @Override
    public void simulateRelease(InputAction action) {
        simulation.actions.release(inputs.registry().index(action));
    }

    @Override
    public boolean isSimulated(InputAction action) {
        return simulation.actions.isHeld(inputs.registry().index(action));
    }

    @Override
    public void simulateAxis(InputAxis axis, float value, int ticks) {
        int index = inputs.registry().index(axis);
        if (!inputs.isBound(axis))
            throw new IllegalArgumentException("Axis " + axis + " is not bound");

        simulation.pressAxis(index, value, ticks);
    }

    @Override
    public void simulateAxisRelease(InputAxis axis) {
        simulation.axes.release(inputs.registry().index(axis));
    }

    @Override
    public String toString() { return "inputs of player " + player; }
}
