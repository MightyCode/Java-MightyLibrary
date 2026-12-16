package io.github.mightycode.mightylibdemo.main;

import java.util.List;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_0;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_9;

/**
 * The text of the help panel of a scene of the demo (DemoHelp), without GL: its keys, the keys every such scene
 * shares (free camera, zones), its commands, then how to close the panel.
 */
public final class DemoHelpText {
    static final String KEYS_TITLE = "Keys";
    static final String COMMANDS_TITLE = "Commands (in the console: key left of 1)";
    static final String CLOSE = "F1 closes this help";
    static final String HINT = "F1: help";
    static final String ZONES = "Page Down and Page Up go to the next and the previous zone (command zone <name>)";

    private static final String INDENT = "  ";

    private DemoHelpText() {}

    /**
     * The lines of the panel, one "\n" between them: the section of the keys (the lines of the scene, then the line
     * of the free camera, then the line of the zones), the section of the commands, the closing line. A section
     * without line is left out with its title.
     *
     * @param cameraLine null for a scene without free camera
     * @param zonesLine  null for a scene without zones
     */
    public static String Build(List<String> keys, String cameraLine, String zonesLine, List<String> commands) {
        StringBuilder text = new StringBuilder();
        boolean hasKeys = !keys.isEmpty() || cameraLine != null || zonesLine != null;
        if (hasKeys) {
            text.append(KEYS_TITLE).append('\n');
            for (String key : keys)
                text.append(INDENT).append(key).append('\n');
            if (cameraLine != null)
                text.append(INDENT).append(cameraLine).append('\n');
            if (zonesLine != null)
                text.append(INDENT).append(zonesLine).append('\n');
        }

        if (!commands.isEmpty()) {
            if (hasKeys)
                text.append('\n');
            text.append(COMMANDS_TITLE).append('\n');
            for (String command : commands)
                text.append(INDENT).append(command).append('\n');
        }

        if (text.length() > 0)
            text.append('\n');
        return text.append(CLOSE).toString();
    }

    /**
     * The line of the free camera of the demo: the labels of its four keys in the layout of the keyboard (up, left,
     * down, right: "Z Q S D" on an AZERTY keyboard), the world dragged with this button ("right", "middle").
     */
    public static String CameraLine(String up, String left, String down, String right, String dragButton) {
        return up + " " + left + " " + down + " " + right + " or the arrows move the camera (Shift: faster), the "
                + dragButton + " button drags it, the wheel zooms";
    }

    /**
     * The line of the free 3D camera of the demo (AxisId.freeCamera3DInputs): the labels of its keys in the layout of
     * the keyboard (forward, left, back, right: "Z Q S D" on an AZERTY keyboard; up, down; faster).
     */
    public static String Camera3DLine(String forward, String left, String back, String right, String up, String down,
                                      String faster) {
        return forward + " " + left + " " + back + " " + right + " and the mouse move the camera, " + up + " and "
                + down + " up and down, " + faster + " faster";
    }

    /**
     * The name a line of the keys gives a key (GLFW_KEY_..., a position) whose label in the layout of the keyboard is
     * this one: the label, but a key of the row of the digits is named by its digit, printed on it in every layout,
     * where an AZERTY label would be the sign typed without Shift ("&amp;" for GLFW_KEY_1).
     */
    public static String KeyName(int glfwKey, String label) {
        if (glfwKey >= GLFW_KEY_0 && glfwKey <= GLFW_KEY_9)
            return String.valueOf((char) ('0' + glfwKey - GLFW_KEY_0));
        return label;
    }

    /** The title of the panel: the name of the scene, then its group when it declares one (null: none). */
    public static String Title(String sceneName, String groupLabel) {
        return groupLabel == null ? sceneName : sceneName + " - " + groupLabel;
    }
}
