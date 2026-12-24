package io.github.mightycode.mightylib.inputs;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// Who plays with what: the schemes of the keyboard and the gamepads given to the players
class InputPlayersTest {
    private static final InputScheme LEFT = InputScheme.of("test_players:left");
    private static final InputScheme RIGHT = InputScheme.of("test_players:right");
    private static final InputScheme FREE = InputScheme.of("test_players:free");

    private final InputRegistry registry = new InputRegistry().declareScheme(LEFT, 0).declareScheme(RIGHT, 1)
            .declareScheme(FREE, InputPlayers.NO_PLAYER).freeze();
    private FakeGamepadSource source;
    private GamepadManager gamepads;
    private InputPlayers players;

    @BeforeEach
    void setUp() {
        source = new FakeGamepadSource();
        gamepads = new GamepadManager(source);
        gamepads.init();
        players = new InputPlayers(registry, gamepads);
    }

    private Gamepad plug(int slot) {
        source.plug(slot, true);
        gamepads.updateInputs();
        return gamepads.getGamepad(slot);
    }

    @Test
    void theStartIsTheDeclaration() {
        assertEquals(List.of(InputScheme.KEYBOARD_MOUSE, LEFT), players.schemes(0));
        assertEquals(List.of(RIGHT), players.schemes(1));
        assertEquals(List.of(FREE), players.schemes(InputPlayers.NO_PLAYER));
        assertTrue(players.schemes(7).isEmpty());
        assertSame(gamepads, players.gamepads());
    }

    @Test
    void aSchemeHasOnePlayerAndAPlayerSeveralSchemes() {
        players.assign(RIGHT, 0);
        assertEquals(0, players.playerOf(RIGHT));
        assertEquals(List.of(InputScheme.KEYBOARD_MOUSE, LEFT, RIGHT), players.schemes(0));
        assertTrue(players.schemes(1).isEmpty());

        // The sides swapped
        players.assign(LEFT, 1);
        assertEquals(List.of(LEFT), players.schemes(1));

        players.unassign(LEFT);
        players.unassign(FREE);
        assertEquals(InputPlayers.NO_PLAYER, players.playerOf(LEFT));
        assertEquals(List.of(LEFT, FREE), players.schemes(InputPlayers.NO_PLAYER));
    }

    @Test
    void aGamepadGoesThroughItsManager() {
        Gamepad first = plug(0);
        Gamepad second = plug(1);
        assertEquals(0, players.playerOf(first));
        assertEquals(1, players.playerOf(second));

        // The place is taken: exchanged
        players.assign(second, 0);
        assertSame(second, gamepads.getPlayerGamepad(0));
        assertEquals(1, players.playerOf(first));

        players.unassign(second);
        assertEquals(InputPlayers.NO_PLAYER, players.playerOf(second));
        assertNull(gamepads.getPlayerGamepad(0));

        // Unplugged: nobody plays with it, although it keeps its player for its return
        source.unplug(0);
        gamepads.updateInputs();
        assertEquals(1, first.getPlayer());
        assertEquals(InputPlayers.NO_PLAYER, players.playerOf(first));
        assertThrows(IllegalArgumentException.class, () -> players.assign(first, 0));
    }

    @Test
    void resetGivesTheSchemesBackAndLeavesTheGamepads() {
        Gamepad gamepad = plug(0);
        players.assign(gamepad, 3);
        players.assign(LEFT, 4);
        players.assign(FREE, 2);
        players.unassign(InputScheme.KEYBOARD_MOUSE);

        players.reset();
        assertEquals(0, players.playerOf(LEFT));
        assertEquals(0, players.playerOf(InputScheme.KEYBOARD_MOUSE));
        assertEquals(InputPlayers.NO_PLAYER, players.playerOf(FREE));
        assertEquals(3, players.playerOf(gamepad));
    }

    @Test
    void theWrongDevicesAndPlayersAreRefused() {
        IInputDevice other = new IInputDevice() {};
        assertThrows(IllegalArgumentException.class, () -> players.assign(other, 0));
        assertThrows(IllegalArgumentException.class, () -> players.unassign(other));
        assertThrows(IllegalArgumentException.class, () -> players.playerOf(other));
        assertThrows(NullPointerException.class, () -> players.assign(null, 0));
        assertThrows(IllegalArgumentException.class, () -> players.assign(LEFT, -1));
        assertEquals(0, players.playerOf(LEFT));

        // The gamepad of another engine
        Gamepad gamepad = plug(0);
        InputPlayers elsewhere = new InputPlayers(registry, new GamepadManager(new FakeGamepadSource()));
        assertThrows(IllegalArgumentException.class, () -> elsewhere.assign(gamepad, 0));
    }

    @Test
    void withoutWindowThereAreOnlySchemes() {
        InputPlayers headless = new InputPlayers(registry, null);
        assertNull(headless.gamepads());
        headless.assign(LEFT, 2);
        assertEquals(2, headless.playerOf(LEFT));
        Gamepad gamepad = plug(0);
        assertThrows(IllegalArgumentException.class, () -> headless.assign(gamepad, 0));
        headless.reset();
        assertEquals(0, headless.playerOf(LEFT));
    }

    // The players of another registry would index other schemes
    @Test
    void theManagerWantsThePlayersOfItsRegistry() {
        InputRegistry other = TestInputs.Registry();
        assertThrows(IllegalArgumentException.class, () -> new InputManager(null, null, players, other));
        assertSame(players, new InputManager(null, null, players, registry).players());
    }
}
