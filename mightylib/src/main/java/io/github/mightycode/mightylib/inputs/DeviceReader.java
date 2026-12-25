package io.github.mightycode.mightylib.inputs;

// The readings of one device alone, nothing simulated for it (IInputManager.joining): the same object looks through
// one device after the other
final class DeviceReader extends OwnerReader {
    private static final int NO_SCHEME = -1;

    private int scheme = NO_SCHEME;
    private Gamepad gamepad;

    DeviceReader(InputManager inputs) {
        super(inputs);
    }

    // By InputRegistry.index
    DeviceReader ofScheme(int scheme) {
        this.scheme = scheme;
        gamepad = null;
        return this;
    }

    DeviceReader ofGamepad(Gamepad gamepad) {
        scheme = NO_SCHEME;
        this.gamepad = gamepad;
        return this;
    }

    @Override
    boolean hasScheme(int scheme) { return this.scheme == scheme; }

    @Override
    Gamepad gamepad() { return gamepad; }

    // The past of a device alone is not remembered: a binding that asks for it gets the press of this tick
    @Override
    public boolean pressedWithin(InputAction action, int ticks) {
        checkTicks(ticks);
        return inputPressed(action);
    }

    @Override
    public boolean consumePressed(InputAction action, int ticks) { return pressedWithin(action, ticks); }

    @Override
    public float heldTime(InputAction action) { return 0; }

    @Override
    boolean isSimulatedHeld(int action) { return false; }

    @Override
    boolean isSimulatedPressed(int action) { return false; }

    @Override
    boolean isSimulatedReleased(int action) { return false; }

    @Override
    boolean isAxisSimulated(int axis) { return false; }

    @Override
    float simulatedAxis(int axis) { return 0; }
}
