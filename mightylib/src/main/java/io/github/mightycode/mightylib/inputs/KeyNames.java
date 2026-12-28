package io.github.mightycode.mightylib.inputs;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.lwjgl.glfw.GLFW.*;

// Fixed English names of the keys (GLFW_KEY_...): the label of a key the layout of the system does not name
final class KeyNames {
    private static final String[] NAMES = new String[KeyboardManager.KEYS];

    // The end of the GLFW_KEY_ constant of each key (LEFT_SHIFT): its name in a text, never shown to the player. Written
    // here rather than read from the class GLFW, which would load its native library without any window
    private static final String[] IDS = new String[KeyboardManager.KEYS];
    private static final Map<String, Integer> KEYS_BY_ID = new HashMap<>();
    // In the order of the codes
    private static final List<String> ID_LIST;

    static {
        put(GLFW_KEY_SPACE, "Space");
        put(GLFW_KEY_APOSTROPHE, "APOSTROPHE", "'");
        put(GLFW_KEY_COMMA, "COMMA", ",");
        put(GLFW_KEY_MINUS, "MINUS", "-");
        put(GLFW_KEY_PERIOD, "PERIOD", ".");
        put(GLFW_KEY_SLASH, "SLASH", "/");
        for (int digit = 0; digit <= 9; ++digit)
            put(GLFW_KEY_0 + digit, String.valueOf(digit));
        put(GLFW_KEY_SEMICOLON, "SEMICOLON", ";");
        put(GLFW_KEY_EQUAL, "EQUAL", "=");
        for (char letter = 'A'; letter <= 'Z'; ++letter)
            put(GLFW_KEY_A + (letter - 'A'), String.valueOf(letter));
        put(GLFW_KEY_LEFT_BRACKET, "LEFT_BRACKET", "[");
        put(GLFW_KEY_BACKSLASH, "BACKSLASH", "\\");
        put(GLFW_KEY_RIGHT_BRACKET, "RIGHT_BRACKET", "]");
        put(GLFW_KEY_GRAVE_ACCENT, "GRAVE_ACCENT", "`");
        put(GLFW_KEY_WORLD_1, "World 1");
        put(GLFW_KEY_WORLD_2, "World 2");

        put(GLFW_KEY_ESCAPE, "Escape");
        put(GLFW_KEY_ENTER, "Enter");
        put(GLFW_KEY_TAB, "Tab");
        put(GLFW_KEY_BACKSPACE, "Backspace");
        put(GLFW_KEY_INSERT, "Insert");
        put(GLFW_KEY_DELETE, "Delete");
        put(GLFW_KEY_RIGHT, "Right");
        put(GLFW_KEY_LEFT, "Left");
        put(GLFW_KEY_DOWN, "Down");
        put(GLFW_KEY_UP, "Up");
        put(GLFW_KEY_PAGE_UP, "Page Up");
        put(GLFW_KEY_PAGE_DOWN, "Page Down");
        put(GLFW_KEY_HOME, "Home");
        put(GLFW_KEY_END, "End");
        put(GLFW_KEY_CAPS_LOCK, "Caps Lock");
        put(GLFW_KEY_SCROLL_LOCK, "Scroll Lock");
        put(GLFW_KEY_NUM_LOCK, "Num Lock");
        put(GLFW_KEY_PRINT_SCREEN, "Print Screen");
        put(GLFW_KEY_PAUSE, "Pause");
        for (int f = 1; f <= 25; ++f)
            put(GLFW_KEY_F1 + f - 1, "F" + f);

        for (int digit = 0; digit <= 9; ++digit)
            put(GLFW_KEY_KP_0 + digit, "KP_" + digit, "Keypad " + digit);
        put(GLFW_KEY_KP_DECIMAL, "KP_DECIMAL", "Keypad .");
        put(GLFW_KEY_KP_DIVIDE, "KP_DIVIDE", "Keypad /");
        put(GLFW_KEY_KP_MULTIPLY, "KP_MULTIPLY", "Keypad *");
        put(GLFW_KEY_KP_SUBTRACT, "KP_SUBTRACT", "Keypad -");
        put(GLFW_KEY_KP_ADD, "KP_ADD", "Keypad +");
        put(GLFW_KEY_KP_ENTER, "KP_ENTER", "Keypad Enter");
        put(GLFW_KEY_KP_EQUAL, "KP_EQUAL", "Keypad =");

        put(GLFW_KEY_LEFT_SHIFT, "Left Shift");
        put(GLFW_KEY_LEFT_CONTROL, "Left Control");
        put(GLFW_KEY_LEFT_ALT, "Left Alt");
        put(GLFW_KEY_LEFT_SUPER, "Left Super");
        put(GLFW_KEY_RIGHT_SHIFT, "Right Shift");
        put(GLFW_KEY_RIGHT_CONTROL, "Right Control");
        put(GLFW_KEY_RIGHT_ALT, "Right Alt");
        put(GLFW_KEY_RIGHT_SUPER, "Right Super");
        put(GLFW_KEY_MENU, "Menu");

        List<String> ids = new ArrayList<>();
        for (String id : IDS) {
            if (id != null)
                ids.add(id);
        }
        ID_LIST = Collections.unmodifiableList(ids);
    }

    private KeyNames() {}

    // Its constant is named like it: "Left Shift", GLFW_KEY_LEFT_SHIFT
    private static void put(int key, String name) {
        put(key, name.toUpperCase(Locale.ROOT).replace(' ', '_'), name);
    }

    private static void put(int key, String id, String name) {
        NAMES[key] = name;
        IDS[key] = id;
        KEYS_BY_ID.put(id, key);
    }

    // Whether a GLFW_KEY_ constant is this key
    static boolean IsNamed(int key) { return key >= 0 && key < NAMES.length && NAMES[key] != null; }

    // The fixed name of a key between BEGIN_KEYS and KEYS - 1; "Key <code>" for a code no GLFW key has
    static String Of(int key) {
        KeyboardManager.CheckKey(key);
        String name = NAMES[key];
        return name != null ? name : "Key " + key;
    }

    // The name the layout gives the key (null or empty: none), but for the digits and the keypad, and the fixed ones
    static String Label(int key, String layoutName) {
        if (layoutName == null || layoutName.isEmpty() || IsKeypad(key) || IsDigit(key))
            return Of(key);
        return layoutName.toUpperCase(Locale.ROOT);
    }

    // The end of its GLFW_KEY_ constant, or its code when it has none
    static String IdOf(int key) {
        KeyboardManager.CheckKey(key);
        return IDS[key] != null ? IDS[key] : String.valueOf(key);
    }

    static int Parse(String text) {
        Integer key = KEYS_BY_ID.get(text.toUpperCase(Locale.ROOT));
        if (key != null)
            return key;

        int code;
        try {
            code = Integer.parseInt(text);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Unknown key ->" + text + "<-, use the end of a GLFW_KEY_ name (ENTER, A,"
                    + " LEFT_SHIFT...) or a number");
        }
        KeyboardManager.CheckKey(code);
        return code;
    }

    static List<String> Ids() { return ID_LIST; }

    // An AZERTY layout names them "&", "É"...: what they type without Shift
    private static boolean IsDigit(int key) {
        return key >= GLFW_KEY_0 && key <= GLFW_KEY_9;
    }

    // The keypad keeps its fixed names: the layout names its keys like the digits of the main block
    static boolean IsKeypad(int key) {
        return key >= GLFW_KEY_KP_0 && key <= GLFW_KEY_KP_EQUAL;
    }
}
