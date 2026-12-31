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

    @Override
    IInputSource source() {
        return sources[inputs.registry().index(InputScheme.KEYBOARD_MOUSE)];
    }

    private final class Source extends OneGamepadSource {
        private final int scheme;

        private Source(int scheme) {
            super(OwnerReader.this.inputs);
            this.scheme = scheme;
        }

        @Override
        public KeyboardManager keyboard() { return hasScheme(scheme) ? inputs.getKeyboardManager() : null; }

        @Override
        public MouseManager mouse() { return hasScheme(scheme) ? inputs.getMouseManager() : null; }

        @Override
        Gamepad gamepad() { return OwnerReader.this.gamepad(); }

        @Override
        public IInputSource in(InputScheme scheme) { return sources[inputs.registry().index(scheme)]; }

        @Override
        public IInputs actions() { return OwnerReader.this; }
    }
}
