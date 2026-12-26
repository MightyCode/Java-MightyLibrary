package io.github.mightycode.mightylib.inputs;

// The readings of an owner of devices (a player, or a device alone): the keyboard and the mouse for the schemes it has,
// and one gamepad at most
abstract class OwnerReader extends InputReader {
    // By InputRegistry.index of the current scheme: in(scheme) allocates nothing
    private final Source[] sources;

    OwnerReader(InputManager inputs) {
        super(inputs);
        sources = new Source[inputs.registry().getSchemes().size()];
        for (int scheme = 0; scheme < sources.length; ++scheme)
            sources[scheme] = new Source(scheme);
    }

    // Asked at each reading: an assignment applies at once
    abstract boolean hasScheme(int scheme);

    // Null: none
    abstract Gamepad gamepad();

    @Override
    IInputSource source() {
        return sources[inputs.registry().index(InputScheme.KEYBOARD_MOUSE)];
    }

    private final class Source implements IInputSource {
        private final int scheme;

        private Source(int scheme) {
            this.scheme = scheme;
        }

        @Override
        public KeyboardManager keyboard() { return hasScheme(scheme) ? inputs.getKeyboardManager() : null; }

        @Override
        public MouseManager mouse() { return hasScheme(scheme) ? inputs.getMouseManager() : null; }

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
        public IInputSource in(InputScheme scheme) { return sources[inputs.registry().index(scheme)]; }

        @Override
        public IInputs actions() { return OwnerReader.this; }
    }
}
