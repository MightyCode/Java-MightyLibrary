package io.github.mightycode.mightylib.inputs;

// What the bindings of the menus read while the inputs to hide are looked for (InputManager.hideHeld): the keyboard,
// the mouse and one gamepad, which note what is read held. A binding replaced by a game is followed as the others,
// except through the actions it reads itself (actions()): those are read as usual, their gamepad is not noted
final class HeldScan implements IInputSource {
    private final InputManager inputs;
    private final HeldGamepads held;
    // Null: the keyboard and the mouse only
    private Gamepad gamepad;

    HeldScan(InputManager inputs, HeldGamepads held) {
        this.inputs = inputs;
        this.held = held;
    }

    HeldScan of(Gamepad gamepad) {
        this.gamepad = gamepad;
        return this;
    }

    @Override
    public KeyboardManager keyboard() { return inputs.getKeyboardManager(); }

    @Override
    public MouseManager mouse() { return inputs.getMouseManager(); }

    @Override
    public boolean gamepadButton(int button) { return gamepad != null && held.noteButton(gamepad, button); }

    @Override
    public float gamepadAxis(int axis) { return gamepad == null ? 0 : held.noteAxis(gamepad, axis); }

    @Override
    public boolean isGamepadAxisBeyond(int axis, int direction, float threshold) {
        return gamepad != null && held.noteAxis(gamepad, axis, direction, threshold);
    }

    // Only what is held is looked for
    @Override
    public boolean gamepadButtonPressed(int button) { return false; }

    @Override
    public boolean gamepadButtonReleased(int button) { return false; }

    @Override
    public float gamepadOldAxis(int axis) { return 0; }

    @Override
    public float gamepadGyroDelta(EGyroAxis axis) { return 0; }

    @Override
    public int gamepadPlayer() { return gamepad == null ? InputPlayers.NO_PLAYER : gamepad.getPlayer(); }

    // Whoever has the scheme
    @Override
    public IInputSource in(InputScheme scheme) { return this; }

    @Override
    public IInputs actions() { return inputs; }
}
