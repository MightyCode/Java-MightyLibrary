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

    // Capabilities of a connected gamepad, a sum of these bits (0 for GLFW)
    int CAP_RUMBLE = 1;
    int CAP_TRIGGER_RUMBLE = 1 << 1;
    int CAP_RGB_LED = 1 << 2;
    int CAP_PLAYER_LED = 1 << 3;
    int CAP_GYRO = 1 << 4;
    int CAP_ACCEL = 1 << 5;

    default int capabilities(int slot) { return 0; }

    // Intensities from 0 to 1 on the motors (low and high frequency) or the triggers, each call replacing the previous
    // one; the pad stops by itself after the milliseconds, so a frozen loop does not rumble forever
    default void rumble(int slot, float low, float high, int milliseconds) {}
    default void rumbleTriggers(int slot, float left, float right, int milliseconds) {}

    // Turns the gyroscope and the accelerometer of the pad on or off (off when it connects)
    default void setSensorsEnabled(int slot, boolean enabled) {}

    // The samples since the last call: last speed of the gyroscope (rad/s), angle turned (rad), last acceleration
    // (m/s²), 3 values each; false when the pad sends none
    default boolean readSensors(int slot, float[] gyro, float[] gyroAngle, float[] accel) { return false; }

    // The color of the light bar (DualShock 4, DualSense), 0 to 1
    default void setLight(int slot, float red, float green, float blue) {}

    // Touchpads of the pad, and the finger places of one
    default int touchpads(int slot) { return 0; }
    default int touchpadFingers(int slot, int touchpad) { return 0; }

    // One finger: {1 down or 0, x 0 to 1 from the left, y 0 to 1 from the top, pressure 0 to 1}; false when unknown
    default boolean readFinger(int slot, int touchpad, int finger, float[] result) { return false; }

    // The player of the gamepad, Gamepad.NO_PLAYER for none: the player LED of the pad shows it when it has one
    default void setPlayerIndex(int slot, int player) {}

    // Read the mapped state, false if it can't be read (disconnected, no mapping)
    boolean read(int slot, boolean[] buttons, float[] axes);

    // Add SDL_GameControllerDB mappings, false if they are invalid
    boolean addMappings(String mappings);

    void free();
}
