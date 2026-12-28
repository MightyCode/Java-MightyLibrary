package io.github.mightycode.mightylib.inputs;

import org.junit.jupiter.api.Test;
import org.lwjgl.glfw.GLFW;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The fixed names of the keys, without GL: every GLFW key of the keyboard has one, a key out of bounds is refused
class KeyNamesTest {
    // Every GLFW_KEY_... constant of a key (UNKNOWN left out): all of them are read by the keyboard manager
    private static Map<String, Integer> glfwKeys() throws IllegalAccessException {
        Map<String, Integer> keys = new HashMap<>();
        for (Field field : GLFW.class.getFields()) {
            if (!field.getName().startsWith("GLFW_KEY_") || field.getType() != int.class
                    || !Modifier.isStatic(field.getModifiers()) || "GLFW_KEY_UNKNOWN".equals(field.getName()))
                continue;
            keys.put(field.getName(), field.getInt(null));
        }
        return keys;
    }

    @Test
    void everyKeyOfGlfwIsInTheBounds() throws IllegalAccessException {
        List<String> outside = new ArrayList<>();
        for (Map.Entry<String, Integer> key : glfwKeys().entrySet()) {
            if (key.getValue() < KeyboardManager.BEGIN_KEYS || key.getValue() >= KeyboardManager.KEYS)
                outside.add(key.getKey());
        }
        assertTrue(outside.isEmpty(), "Keys out of the bounds of the keyboard manager: " + outside);
    }

    @Test
    void everyKeyOfGlfwHasAName() throws IllegalAccessException {
        Map<String, Integer> keys = glfwKeys();
        assertTrue(keys.size() > 100, keys.toString());

        List<String> unnamed = new ArrayList<>();
        for (Map.Entry<String, Integer> key : keys.entrySet()) {
            String name = KeyNames.Of(key.getValue());
            if (name.isEmpty() || name.startsWith("Key "))
                unnamed.add(key.getKey());
        }
        assertTrue(unnamed.isEmpty(), "Keys without a name: " + unnamed);
    }

    @Test
    void namesOfTheKeysTheLayoutDoesNotName() {
        assertEquals("Escape", KeyNames.Of(GLFW.GLFW_KEY_ESCAPE));
        assertEquals("Enter", KeyNames.Of(GLFW.GLFW_KEY_ENTER));
        assertEquals("F1", KeyNames.Of(GLFW.GLFW_KEY_F1));
        assertEquals("F25", KeyNames.Of(GLFW.GLFW_KEY_F25));
        assertEquals("Left", KeyNames.Of(GLFW.GLFW_KEY_LEFT));
        assertEquals("Left Shift", KeyNames.Of(GLFW.GLFW_KEY_LEFT_SHIFT));
        assertEquals("Right Super", KeyNames.Of(GLFW.GLFW_KEY_RIGHT_SUPER));
        assertEquals("Keypad 1", KeyNames.Of(GLFW.GLFW_KEY_KP_1));
        assertEquals("Keypad Enter", KeyNames.Of(GLFW.GLFW_KEY_KP_ENTER));
        assertEquals("Space", KeyNames.Of(GLFW.GLFW_KEY_SPACE));
        assertEquals("Menu", KeyNames.Of(GLFW.GLFW_KEY_MENU));
        assertEquals("W", KeyNames.Of(GLFW.GLFW_KEY_W));
    }

    @Test
    void theKeypadKeepsItsFixedNames() {
        assertTrue(KeyNames.IsKeypad(GLFW.GLFW_KEY_KP_0));
        assertTrue(KeyNames.IsKeypad(GLFW.GLFW_KEY_KP_EQUAL));
        assertFalse(KeyNames.IsKeypad(GLFW.GLFW_KEY_1));
        assertFalse(KeyNames.IsKeypad(GLFW.GLFW_KEY_LEFT_SHIFT));
    }

    @Test
    void aCodeNoKeyHasIsNamedByItsCode() {
        assertEquals("Key 33", KeyNames.Of(33));
        assertEquals("33", KeyboardManager.keyName(33));
        assertEquals(33, KeyboardManager.parseKey("33"));
    }

    @Test
    void theNameOfEachKeyInATextIsReadBack() throws IllegalAccessException {
        Map<String, Integer> keys = glfwKeys();
        keys.remove("GLFW_KEY_LAST");
        for (Map.Entry<String, Integer> key : keys.entrySet()) {
            String name = key.getKey().substring("GLFW_KEY_".length());
            assertEquals(name, KeyboardManager.keyName(key.getValue()));
            assertEquals(key.getValue(), KeyboardManager.parseKey(name));
            assertEquals(key.getValue(), KeyboardManager.parseKey(name.toLowerCase(Locale.ROOT)));
        }
        assertEquals(keys.size(), KeyboardManager.keyNames().size());
        assertEquals("SPACE", KeyboardManager.keyNames().get(0));
        assertThrows(UnsupportedOperationException.class, () -> KeyboardManager.keyNames().add("OTHER"));
    }

    @Test
    void aKeyIsReadByItsCodeTooButADigitIsTheKeyOfTheDigit() {
        assertEquals(GLFW.GLFW_KEY_ENTER, KeyboardManager.parseKey("257"));
        assertEquals(GLFW.GLFW_KEY_1, KeyboardManager.parseKey("1"));
    }

    @Test
    void aTextThatIsNoKeyIsRefused() {
        for (String text : List.of("LAST", "UNKNOWN", "SHIFT", "", "-1", "31", String.valueOf(KeyboardManager.KEYS)))
            assertThrows(IllegalArgumentException.class, () -> KeyboardManager.parseKey(text), text);
    }

    // The names an AZERTY layout gives: "&" on the first digit
    @Test
    void theLayoutNamesTheKeysButTheDigitsAndTheKeypad() {
        assertEquals("Z", KeyNames.Label(GLFW.GLFW_KEY_W, "z"));
        assertEquals("1", KeyNames.Label(GLFW.GLFW_KEY_1, "&"));
        assertEquals("0", KeyNames.Label(GLFW.GLFW_KEY_0, "à"));
        assertEquals("Keypad 1", KeyNames.Label(GLFW.GLFW_KEY_KP_1, "1"));
        assertEquals("Escape", KeyNames.Label(GLFW.GLFW_KEY_ESCAPE, null));
        assertEquals("W", KeyNames.Label(GLFW.GLFW_KEY_W, ""));

        KeyboardManager withoutWindow = new KeyboardManager();
        assertEquals("1", withoutWindow.keyLabel(GLFW.GLFW_KEY_1));
        assertEquals("W", withoutWindow.keyLabel(GLFW.GLFW_KEY_W));
    }

    @Test
    void aKeyOutOfBoundsIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> KeyNames.Of(KeyboardManager.BEGIN_KEYS - 1));
        assertThrows(IllegalArgumentException.class, () -> KeyNames.Of(KeyboardManager.KEYS));
        assertThrows(IllegalArgumentException.class, () -> KeyNames.Of(GLFW.GLFW_KEY_UNKNOWN));
    }
}
