package io.github.mightycode.mightylib.inputs;

/**
 * Where the real gamepads are read: SDL, GLFW or none in the engine, a fake one in the tests. Ids are the slots of the
 * real gamepads (0 to GamepadManager.REAL_SLOTS - 1). Values are given in the format of the engine: buttons in the
 * order of the Gamepad constants, sticks from -1 to 1 (y positive downward), triggers from 0 to 1.
 */
interface IGamepadSource {
    interface IConnectionCallback {
        void changed(int slot, boolean connected);
    }

    // What reads the gamepads
    EGamepadBackend backend();

    // Called from the main thread (while the events are read), null to remove it
    void setConnectionCallback(IConnectionCallback callback);

    // Reads the events of the source at the start of each tick (connections, samples): the callback may be called
    default void poll() {}

    boolean isPresent(int slot);
    boolean isGamepad(int slot);
    String getName(int slot);
    String getGuid(int slot);

    // Model of the connected gamepad
    default EGamepadType getType(int slot) { return EGamepadType.UNKNOWN; }

    // Label of a button of the connected gamepad, null when the source does not know it (the one of the model is used)
    default EGamepadButtonLabel getButtonLabel(int slot, int button) { return null; }

    // The player of the gamepad, Gamepad.NO_PLAYER for none: the player LED of the pad shows it when it has one
    default void setPlayerIndex(int slot, int player) {}

    // Read the mapped state, false if it can't be read (disconnected, no mapping)
    boolean read(int slot, boolean[] buttons, float[] axes);

    // Add SDL_GameControllerDB mappings, false if they are invalid
    boolean addMappings(String mappings);

    void free();
}
