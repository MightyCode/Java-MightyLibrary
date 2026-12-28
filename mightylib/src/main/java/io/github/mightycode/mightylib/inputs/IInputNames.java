package io.github.mightycode.mightylib.inputs;

/**
 * How the keys and the buttons are named for the player, given to {@code IAction.text}: a binding says what it is made
 * of, this says it with the layout of the keyboard and the model of the gamepad. English names, never empty.
 * Main thread of the engine.
 */
public interface IInputNames {
    /** @param key a GLFW_KEY_ constant, a position: "Z" for GLFW_KEY_W on an AZERTY keyboard */
    String key(int key);

    /** @param button a GLFW_MOUSE_BUTTON_ constant: "Left click", "Mouse 4" */
    String mouseButton(int button);

    /** @param button a Gamepad.BUTTON_ constant: "Cross", "A" */
    String button(int button);

    /**
     * @param axis      a Gamepad.AXIS_ constant: "Left stick up", "RT"
     * @param direction InputGamepadAxis.POSITIVE (right, down, a trigger) or NEGATIVE
     */
    String axis(int axis, int direction);
}
