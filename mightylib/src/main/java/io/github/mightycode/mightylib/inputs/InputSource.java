package io.github.mightycode.mightylib.inputs;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

// What the bindings of a window read without player: its keyboard, its mouse and any gamepad (none of them without
// window)
final class InputSource implements IInputSource {
    private final InputManager inputs;
    // By slot, connected or not; null before the first binding that depends on the player
    private List<IInputSource> gamepads;

    InputSource(InputManager inputs) {
        this.inputs = inputs;
    }

    @Override
    public KeyboardManager keyboard() { return inputs.getKeyboardManager(); }

    @Override
    public MouseManager mouse() { return inputs.getMouseManager(); }

    @Override
    public boolean gamepadButton(int button) {
        GamepadManager gamepads = inputs.getGamepadManager();
        return gamepads != null && gamepads.getButton(button, inputs.heldGamepads());
    }

    @Override
    public boolean gamepadButtonPressed(int button) {
        GamepadManager gamepads = inputs.getGamepadManager();
        return gamepads != null && gamepads.buttonPressed(button, inputs.heldGamepads());
    }

    @Override
    public boolean gamepadButtonReleased(int button) {
        GamepadManager gamepads = inputs.getGamepadManager();
        return gamepads != null && gamepads.buttonReleased(button, inputs.heldGamepads());
    }

    @Override
    public float gamepadAxis(int axis) {
        GamepadManager gamepads = inputs.getGamepadManager();
        return gamepads == null ? 0 : gamepads.getAxis(axis, inputs.heldGamepads());
    }

    @Override
    public float gamepadOldAxis(int axis) {
        GamepadManager gamepads = inputs.getGamepadManager();
        return gamepads == null ? 0 : gamepads.getOldAxis(axis, inputs.heldGamepads());
    }

    @Override
    public float gamepadGyroDelta(EGyroAxis axis) {
        GamepadManager gamepads = inputs.getGamepadManager();
        return gamepads == null ? 0 : gamepads.getGyroDelta(axis, GamepadManager.ANY_PLAYER);
    }

    @Override
    public List<IInputSource> gamepads() {
        if (gamepads == null) {
            List<IInputSource> all = new ArrayList<>();
            for (int slot = 0; inputs.getGamepadManager() != null && slot < GamepadManager.SLOTS; ++slot)
                all.add(new OfGamepad(inputs.getGamepadManager().getGamepad(slot)));
            gamepads = Collections.unmodifiableList(all);
        }
        return gamepads;
    }

    // The same reader with one of the gamepads
    private final class OfGamepad extends OneGamepadSource {
        private final Gamepad gamepad;

        private OfGamepad(Gamepad gamepad) {
            super(InputSource.this.inputs);
            this.gamepad = gamepad;
        }

        @Override
        Gamepad gamepad() { return gamepad; }

        @Override
        public KeyboardManager keyboard() { return InputSource.this.keyboard(); }

        @Override
        public MouseManager mouse() { return InputSource.this.mouse(); }

        @Override
        public IInputSource in(InputScheme scheme) {
            InputSource.this.in(scheme);
            return this;
        }

        @Override
        public IInputs actions() { return InputSource.this.actions(); }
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
