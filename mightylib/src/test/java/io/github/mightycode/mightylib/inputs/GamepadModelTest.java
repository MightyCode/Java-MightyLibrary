package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.inputType.InputGamepadAxis;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

// The model of a gamepad, the labels of its buttons and the player LED that follows its player, with a fake source
class GamepadModelTest {
    private FakeGamepadSource source;
    private GamepadManager manager;

    @BeforeEach
    void setUp() {
        source = new FakeGamepadSource();
        manager = new GamepadManager(source);
        manager.init();
    }

    @Test
    void theLabelsOfAVirtualGamepadAreTheOnesOfItsModel() {
        Gamepad xbox = manager.connectVirtual();
        Gamepad nintendo = manager.connectVirtual(EGamepadType.SWITCH_PRO);
        Gamepad playStation = manager.connectVirtual(EGamepadType.PS5);
        manager.updateInputs();

        assertEquals(EGamepadType.VIRTUAL, xbox.getType());
        assertEquals(EGamepadButtonLabel.A, xbox.buttonLabel(Gamepad.BUTTON_SOUTH));
        assertEquals(EGamepadButtonLabel.Y, xbox.buttonLabel(Gamepad.BUTTON_NORTH));

        assertEquals(EGamepadType.SWITCH_PRO, nintendo.getType());
        // Same place, another label: A is on the right on a Nintendo pad
        assertEquals(EGamepadButtonLabel.A, nintendo.buttonLabel(Gamepad.BUTTON_EAST));
        assertEquals(EGamepadButtonLabel.B, nintendo.buttonLabel(Gamepad.BUTTON_SOUTH));
        assertEquals(EGamepadButtonLabel.X, nintendo.buttonLabel(Gamepad.BUTTON_NORTH));

        assertEquals(EGamepadButtonLabel.CROSS, playStation.buttonLabel(Gamepad.BUTTON_SOUTH));
        assertEquals(EGamepadButtonLabel.TRIANGLE, playStation.buttonLabel(Gamepad.BUTTON_NORTH));
        // Not a face button
        assertEquals(EGamepadButtonLabel.UNKNOWN, playStation.buttonLabel(Gamepad.BUTTON_START));
        assertThrows(NullPointerException.class, () -> manager.connectVirtual(null));
    }

    @Test
    void aGamepadWithoutModelHasTheLabelsOfAnXboxPad() {
        // GLFW tells no model
        source.plug(0, true);
        manager.updateInputs();
        Gamepad gamepad = manager.getGamepad(0);

        assertEquals(EGamepadType.UNKNOWN, gamepad.getType());
        assertEquals(EGamepadButtonLabel.A, gamepad.buttonLabel(Gamepad.BUTTON_SOUTH));
        assertEquals(EGamepadButtonLabel.UNKNOWN, Gamepad.buttonLabel(EGamepadType.JOYCON_LEFT, Gamepad.BUTTON_SOUTH));
    }

    @Test
    void everyButtonAndAxisOfEveryModelHasAText() {
        for (EGamepadType type : EGamepadType.values()) {
            Set<String> texts = new HashSet<>();
            for (int button = 0; button < Gamepad.BUTTONS; ++button) {
                String text = Gamepad.buttonText(type, button);
                assertFalse(text.isBlank(), type + " " + Gamepad.buttonName(button));
                assertTrue(texts.add(text), type + ": two buttons named " + text);
            }
            for (int axis = 0; axis < Gamepad.AXES; ++axis)
                assertFalse(Gamepad.axisText(type, axis).isBlank(), type + " " + Gamepad.axisName(axis));
            assertTrue(texts.add(Gamepad.axisText(type, Gamepad.AXIS_LEFT_TRIGGER)));
            assertTrue(texts.add(Gamepad.axisText(type, Gamepad.AXIS_RIGHT_TRIGGER)));
        }
        assertThrows(IllegalArgumentException.class, () -> Gamepad.buttonText(EGamepadType.PS5, Gamepad.BUTTONS));
        assertThrows(IllegalArgumentException.class, () -> Gamepad.axisText(EGamepadType.PS5, -1));
    }

    @Test
    void theTextsFollowTheModel() {
        assertEquals("Cross", Gamepad.buttonText(EGamepadType.PS5, Gamepad.BUTTON_SOUTH));
        assertEquals("Options", Gamepad.buttonText(EGamepadType.PS5, Gamepad.BUTTON_START));
        assertEquals("Start", Gamepad.buttonText(EGamepadType.PS3, Gamepad.BUTTON_START));
        assertEquals("Menu", Gamepad.buttonText(EGamepadType.XBOX_ONE, Gamepad.BUTTON_START));
        assertEquals("Start", Gamepad.buttonText(EGamepadType.XBOX_360, Gamepad.BUTTON_START));
        assertEquals("+", Gamepad.buttonText(EGamepadType.SWITCH_PRO, Gamepad.BUTTON_START));
        assertEquals("Start", Gamepad.buttonText(EGamepadType.UNKNOWN, Gamepad.BUTTON_START));
        assertEquals("R2", Gamepad.axisText(EGamepadType.PS4, Gamepad.AXIS_RIGHT_TRIGGER));
        assertEquals("RT", Gamepad.axisText(EGamepadType.XBOX_ONE, Gamepad.AXIS_RIGHT_TRIGGER));
        assertEquals("ZL", Gamepad.axisText(EGamepadType.SWITCH_PRO, Gamepad.AXIS_LEFT_TRIGGER));
        assertEquals("Left trigger", Gamepad.axisText(EGamepadType.UNKNOWN, Gamepad.AXIS_LEFT_TRIGGER));
        assertEquals("Left stick", Gamepad.axisText(EGamepadType.PS5, Gamepad.AXIS_LEFT_Y));
        for (EGamepadButtonLabel label : EGamepadButtonLabel.values())
            assertEquals(label == EGamepadButtonLabel.UNKNOWN, label.text().isEmpty());

        // The label told by the pad itself comes before the one of its model
        source.types.put(0, EGamepadType.PS5);
        source.plug(0, true);
        manager.updateInputs();
        Gamepad gamepad = manager.getGamepad(0);
        assertEquals("Circle", gamepad.buttonText(Gamepad.BUTTON_EAST));
        assertEquals("L2", gamepad.axisText(Gamepad.AXIS_LEFT_TRIGGER));
        gamepad.setButtonLabel(Gamepad.BUTTON_EAST, EGamepadButtonLabel.A);
        assertEquals("A", gamepad.buttonText(Gamepad.BUTTON_EAST));
        assertEquals("Create", gamepad.buttonText(Gamepad.BUTTON_BACK));
    }

    // The y of a stick is positive downward
    @Test
    void aStickIsNamedWithItsDirectionATriggerAlone() {
        int more = InputGamepadAxis.POSITIVE;
        int less = InputGamepadAxis.NEGATIVE;
        for (EGamepadType type : EGamepadType.values()) {
            assertEquals("Left stick right", Gamepad.axisText(type, Gamepad.AXIS_LEFT_X, more));
            assertEquals("Left stick left", Gamepad.axisText(type, Gamepad.AXIS_LEFT_X, less));
            assertEquals("Left stick down", Gamepad.axisText(type, Gamepad.AXIS_LEFT_Y, more));
            assertEquals("Left stick up", Gamepad.axisText(type, Gamepad.AXIS_LEFT_Y, less));
            assertEquals("Right stick right", Gamepad.axisText(type, Gamepad.AXIS_RIGHT_X, more));
            assertEquals("Right stick left", Gamepad.axisText(type, Gamepad.AXIS_RIGHT_X, less));
            assertEquals("Right stick down", Gamepad.axisText(type, Gamepad.AXIS_RIGHT_Y, more));
            assertEquals("Right stick up", Gamepad.axisText(type, Gamepad.AXIS_RIGHT_Y, less));
        }

        assertEquals("RT", Gamepad.axisText(EGamepadType.XBOX_ONE, Gamepad.AXIS_RIGHT_TRIGGER, more));
        assertEquals("L2", Gamepad.axisText(EGamepadType.PS5, Gamepad.AXIS_LEFT_TRIGGER, more));
        assertEquals("ZR", Gamepad.axisText(EGamepadType.SWITCH_PRO, Gamepad.AXIS_RIGHT_TRIGGER, more));
        assertThrows(IllegalArgumentException.class,
                () -> Gamepad.axisText(EGamepadType.PS5, Gamepad.AXIS_LEFT_X, 0));
    }

    @Test
    void theModelOfARealGamepadComesFromTheSource() {
        source.types.put(0, EGamepadType.SWITCH_PRO);
        source.plug(0, true);
        manager.updateInputs();

        Gamepad gamepad = manager.getGamepad(0);
        assertEquals(EGamepadType.SWITCH_PRO, gamepad.getType());
        assertEquals(EGamepadButtonLabel.A, gamepad.buttonLabel(Gamepad.BUTTON_EAST));
    }

    @Test
    void thePlayerLedFollowsEachChangeOfPlayer() {
        source.plug(0, true);
        source.plug(1, true);
        manager.updateInputs();
        // Auto assignment at the connection
        assertEquals(List.of("0:0", "1:1"), source.playerIndices);

        source.playerIndices.clear();
        // Swapped: both are told
        manager.assignPlayer(manager.getGamepad(1), 0);
        assertEquals(List.of("0:1", "1:0"), source.playerIndices);

        source.playerIndices.clear();
        manager.unassignPlayer(manager.getGamepad(0));
        assertEquals(List.of("0:" + Gamepad.NO_PLAYER), source.playerIndices);

        source.playerIndices.clear();
        manager.setAutoAssign(false);
        source.plug(2, true);
        manager.updateInputs();
        // Connected without player: its LED off
        assertEquals(List.of("2:" + Gamepad.NO_PLAYER), source.playerIndices);
    }

    @Test
    void aVirtualGamepadHasNoLed() {
        manager.connectVirtual();
        manager.updateInputs();
        assertTrue(source.playerIndices.isEmpty());
    }
}
