package io.github.mightycode.mightylib.inputs;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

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
