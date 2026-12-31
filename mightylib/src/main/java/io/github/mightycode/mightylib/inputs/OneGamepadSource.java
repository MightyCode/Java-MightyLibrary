package io.github.mightycode.mightylib.inputs;

import java.util.List;

// The gamepad part of a source that reads one gamepad at most, without what is hidden (HeldGamepads)
abstract class OneGamepadSource implements IInputSource {
    private final InputManager inputs;
    // Made once: asked at each reading
    private List<IInputSource> alone;

    OneGamepadSource(InputManager inputs) {
        this.inputs = inputs;
    }

    // Null: none
    abstract Gamepad gamepad();

    @Override
    public boolean gamepadButton(int button) {
        Gamepad gamepad = gamepad();
        return gamepad != null && inputs.heldGamepads().button(gamepad, button);
    }

    @Override
    public boolean gamepadButtonPressed(int button) {
        Gamepad gamepad = gamepad();
        return gamepad != null && inputs.heldGamepads().pressed(gamepad, button);
    }

    @Override
    public boolean gamepadButtonReleased(int button) {
        Gamepad gamepad = gamepad();
        return gamepad != null && inputs.heldGamepads().released(gamepad, button);
    }

    @Override
    public float gamepadAxis(int axis) {
        Gamepad gamepad = gamepad();
        return gamepad == null ? 0 : inputs.heldGamepads().axis(gamepad, axis);
    }

    @Override
    public float gamepadOldAxis(int axis) {
        Gamepad gamepad = gamepad();
        return gamepad == null ? 0 : inputs.heldGamepads().oldAxis(gamepad, axis);
    }

    @Override
    public float gamepadGyroDelta(EGyroAxis axis) {
        Gamepad gamepad = gamepad();
        return gamepad == null ? 0 : gamepad.getGyroDelta(axis);
    }

    @Override
    public List<IInputSource> gamepads() {
        if (alone == null)
            alone = List.of(this);
        return alone;
    }

    @Override
    public int gamepadPlayer() {
        Gamepad gamepad = gamepad();
        return gamepad == null ? InputPlayers.NO_PLAYER : gamepad.getPlayer();
    }
}
