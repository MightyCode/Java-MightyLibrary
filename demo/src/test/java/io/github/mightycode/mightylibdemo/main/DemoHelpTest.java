package io.github.mightycode.mightylibdemo.main;

import org.junit.jupiter.api.Test;
import org.lwjgl.glfw.GLFW;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The text of the help panel of a scene of the demo: sections in order, common lines, nothing for an empty section
class DemoHelpTest {
    private static final String CAMERA = DemoHelpText.CameraLine("W", "A", "S", "D", "right");

    @Test
    void keysThenCommonLinesThenCommandsThenTheClosingLine() {
        String text = DemoHelpText.Build(List.of("E pulls a lever", "R makes the room new"), CAMERA,
                DemoHelpText.ZONES, List.of("entities list", "entities info"));

        assertEquals(String.join("\n",
                DemoHelpText.KEYS_TITLE,
                "  E pulls a lever",
                "  R makes the room new",
                "  " + CAMERA,
                "  " + DemoHelpText.ZONES,
                "",
                DemoHelpText.COMMANDS_TITLE,
                "  entities list",
                "  entities info",
                "",
                DemoHelpText.CLOSE), text);
    }

    @Test
    void theCameraLineNamesTheButtonThatDrags() {
        assertTrue(CAMERA.contains("the right button drags"), CAMERA);
        assertTrue(DemoHelpText.CameraLine("W", "A", "S", "D", "middle").contains("the middle button drags"));
    }

    @Test
    void theCameraLineNamesTheKeysByTheirLabelsInTheLayout() {
        assertTrue(DemoHelpText.CameraLine("Z", "Q", "S", "D", "right").startsWith("Z Q S D or the arrows"));
        assertTrue(CAMERA.startsWith("W A S D or the arrows"), CAMERA);
    }

    @Test
    void theCamera3DLineNamesItsKeysByTheirLabelsInTheLayout() {
        assertEquals("Z Q S D and the mouse move the camera, Space and Left Control up and down, Left Shift faster",
                DemoHelpText.Camera3DLine("Z", "Q", "S", "D", "Space", "Left Control", "Left Shift"));
    }

    @Test
    void aKeyOfTheRowOfTheDigitsIsNamedByItsDigitAnyOtherByItsLabel() {
        assertEquals("1", DemoHelpText.KeyName(GLFW.GLFW_KEY_1, "&"));
        assertEquals("0", DemoHelpText.KeyName(GLFW.GLFW_KEY_0, "à"));
        assertEquals("9", DemoHelpText.KeyName(GLFW.GLFW_KEY_9, "9"));
        assertEquals("Z", DemoHelpText.KeyName(GLFW.GLFW_KEY_W, "Z"));
        assertEquals(")", DemoHelpText.KeyName(GLFW.GLFW_KEY_MINUS, ")"));
    }

    @Test
    void aSceneWithoutFreeCameraNorZonesHasNeitherLine() {
        String text = DemoHelpText.Build(List.of("Space jumps"), null, null, List.of());

        assertEquals(DemoHelpText.KEYS_TITLE + "\n  Space jumps\n\n" + DemoHelpText.CLOSE, text);
    }

    @Test
    void theFreeCameraAloneMakesTheSectionOfTheKeys() {
        String text = DemoHelpText.Build(List.of(), CAMERA, null, List.of());

        assertEquals(DemoHelpText.KEYS_TITLE + "\n  " + CAMERA + "\n\n" + DemoHelpText.CLOSE, text);
    }

    @Test
    void anEmptySectionIsLeftOutWithItsTitle() {
        String commandsOnly = DemoHelpText.Build(List.of(), null, null, List.of("physics"));
        assertFalse(commandsOnly.contains(DemoHelpText.KEYS_TITLE), commandsOnly);
        assertEquals(DemoHelpText.COMMANDS_TITLE + "\n  physics\n\n" + DemoHelpText.CLOSE, commandsOnly);

        String keysOnly = DemoHelpText.Build(List.of("Space jumps"), null, null, List.of());
        assertFalse(keysOnly.contains(DemoHelpText.COMMANDS_TITLE), keysOnly);

        // Nothing at all: only how to close the panel
        assertEquals(DemoHelpText.CLOSE, DemoHelpText.Build(List.of(), null, null, List.of()));
    }

    @Test
    void theTitleIsTheSceneThenItsGroup() {
        assertEquals("Tweaks2D - Development tools", DemoHelpText.Title("Tweaks2D", "Development tools"));
        // A scene the demo does not declare has no group
        assertEquals("Other", DemoHelpText.Title("Other", null));
    }
}
