package io.github.mightycode.mightylib.inputs;

/**
 * What reads the real gamepads of an engine ({@code EngineConfig.setGamepadBackend}, launch option
 * {@code -Dmightylib.gamepads}). The virtual gamepads work with each of them.
 */
public enum EGamepadBackend {
    /** SDL3: every pad SDL knows, rumble, sensors, LEDs, model and labels. GLFW is used when SDL cannot start. */
    SDL,
    /** GLFW: buttons and axes only, no rumble, sensors nor LEDs. */
    GLFW,
    /** No real gamepad. */
    NONE
}
