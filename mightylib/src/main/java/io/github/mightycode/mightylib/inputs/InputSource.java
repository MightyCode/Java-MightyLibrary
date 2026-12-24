package io.github.mightycode.mightylib.inputs;

// What the bindings of a window read without player: its keyboard, its mouse and any gamepad (none of them without
// window)
final class InputSource implements IInputSource {
    private final IInputManager inputs;

    InputSource(IInputManager inputs) {
        this.inputs = inputs;
    }

    @Override
    public KeyboardManager keyboard() { return inputs.getKeyboardManager(); }

    @Override
    public MouseManager mouse() { return inputs.getMouseManager(); }

    @Override
    public boolean gamepadButton(int button) {
        GamepadManager gamepads = inputs.getGamepadManager();
        return gamepads != null && gamepads.getButton(button, GamepadManager.ANY_PLAYER);
    }

    @Override
    public boolean gamepadButtonPressed(int button) {
        GamepadManager gamepads = inputs.getGamepadManager();
        return gamepads != null && gamepads.buttonPressed(button, GamepadManager.ANY_PLAYER);
    }

    @Override
    public boolean gamepadButtonReleased(int button) {
        GamepadManager gamepads = inputs.getGamepadManager();
        return gamepads != null && gamepads.buttonReleased(button, GamepadManager.ANY_PLAYER);
    }

    @Override
    public float gamepadAxis(int axis) {
        GamepadManager gamepads = inputs.getGamepadManager();
        return gamepads == null ? 0 : gamepads.getAxis(axis, GamepadManager.ANY_PLAYER);
    }

    @Override
    public float gamepadOldAxis(int axis) {
        GamepadManager gamepads = inputs.getGamepadManager();
        return gamepads == null ? 0 : gamepads.getOldAxis(axis, GamepadManager.ANY_PLAYER);
    }

    @Override
    public float gamepadGyroDelta(EGyroAxis axis) {
        GamepadManager gamepads = inputs.getGamepadManager();
        return gamepads == null ? 0 : gamepads.getGyroDelta(axis, GamepadManager.ANY_PLAYER);
    }

    // Without player the keyboard and the mouse are read whoever has them
    @Override
    public IInputSource in(InputScheme scheme) {
        inputs.registry().index(scheme);
        return this;
    }

    @Override
    public IInputs actions() { return inputs; }
}
