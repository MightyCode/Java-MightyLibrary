package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.Allocations;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GamepadManagerTest {

    private FakeGamepadSource source;
    private GamepadManager manager;

    @BeforeEach
    void setUp() {
        source = new FakeGamepadSource();
        manager = new GamepadManager(source);
    }

    // A tick of a connected pad without simulated input allocates nothing, also once a simulation has ended (the
    // simulated buttons and axes of each pad were walked with iterators at each tick)
    @Test
    void aTickOfAConnectedPadAllocatesNothing() {
        source.plug(0, true);
        manager.init();
        manager.updateInputs();
        Gamepad gamepad = manager.getGamepad(0);
        gamepad.simulateButton(Gamepad.BUTTON_WEST, 1);
        gamepad.simulateAxis(Gamepad.AXIS_LEFT_TRIGGER, 1, 1);
        manager.updateInputs();
        assertTrue(gamepad.getButton(Gamepad.BUTTON_WEST));
        manager.updateInputs();
        assertFalse(gamepad.getButton(Gamepad.BUTTON_WEST));

        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i)
                manager.updateInputs();
        }, 4000);
    }

    @Test
    void mappingsAreSentToTheSource() {
        assertTrue(manager.addMappings("guid,Pad,a:b0\n"));
        assertEquals("guid,Pad,a:b0\n", source.addedMappings.get(0));

        assertFalse(manager.addMappings(""), "An empty text holds no mapping");
    }

    @Test
    void gamepadsAlreadyPluggedAreFoundAtInit() {
        source.plug(0, true);
        manager.init();
        assertTrue(manager.getConnectedGamepads().isEmpty(), "Applied at the next updateInputs");

        manager.updateInputs();
        Gamepad gamepad = manager.getGamepad(0);
        assertTrue(gamepad.isConnected());
        assertTrue(gamepad.connectedThisTick());
        assertEquals("Fake 0", gamepad.getName());
        assertEquals(0, gamepad.getPlayer());
        assertSame(gamepad, manager.getPlayerGamepad(0));

        manager.updateInputs();
        assertFalse(gamepad.connectedThisTick(), "The flag lasts one tick");
    }

    @Test
    void buttonsArePressedHeldAndReleased() {
        manager.init();
        source.plug(0, true);
        manager.updateInputs();

        source.buttons.get(0)[Gamepad.BUTTON_SOUTH] = true;
        manager.updateInputs();
        Gamepad gamepad = manager.getGamepad(0);
        assertTrue(gamepad.getButton(Gamepad.BUTTON_SOUTH));
        assertTrue(gamepad.buttonPressed(Gamepad.BUTTON_SOUTH));
        assertTrue(manager.buttonPressed(Gamepad.BUTTON_SOUTH, GamepadManager.ANY_PLAYER));
        assertTrue(manager.buttonPressed(Gamepad.BUTTON_SOUTH, 0));
        assertFalse(manager.buttonPressed(Gamepad.BUTTON_SOUTH, 1));

        manager.updateInputs();
        assertTrue(gamepad.getButton(Gamepad.BUTTON_SOUTH));
        assertFalse(gamepad.buttonPressed(Gamepad.BUTTON_SOUTH));

        source.buttons.get(0)[Gamepad.BUTTON_SOUTH] = false;
        manager.updateInputs();
        assertTrue(gamepad.buttonReleased(Gamepad.BUTTON_SOUTH));
        assertTrue(manager.buttonReleased(Gamepad.BUTTON_SOUTH, GamepadManager.ANY_PLAYER));
    }

    @Test
    void playersFollowTheConnectionOrderAndAreKeptOnReconnection() {
        manager.init();
        source.plug(3, true);
        source.plug(1, true);
        manager.updateInputs();
        assertEquals(0, manager.getGamepad(3).getPlayer());
        assertEquals(1, manager.getGamepad(1).getPlayer());

        source.unplug(3);
        manager.updateInputs();
        assertNull(manager.getPlayerGamepad(0));
        assertTrue(manager.getGamepad(3).disconnectedThisTick());
        assertEquals(0, manager.getGamepad(3).getPlayer(), "A disconnected gamepad keeps its last player");

        source.plug(3, true);
        manager.updateInputs();
        assertSame(manager.getGamepad(3), manager.getPlayerGamepad(0), "Takes back its player");
    }

    @Test
    void newGamepadTakesTheLowestFreePlayer() {
        manager.init();
        source.plug(0, true);
        source.plug(1, true);
        manager.updateInputs();

        source.unplug(0);
        manager.updateInputs();
        source.plug(2, true);
        manager.updateInputs();
        assertEquals(0, manager.getGamepad(2).getPlayer());

        // Its player is taken : the first one gets a new player
        source.plug(0, true);
        manager.updateInputs();
        assertEquals(2, manager.getGamepad(0).getPlayer());
    }

    @Test
    void assignPlayerSwapsThePlayers() {
        manager.init();
        source.plug(0, true);
        source.plug(1, true);
        manager.updateInputs();

        manager.assignPlayer(manager.getGamepad(1), 0);
        assertEquals(0, manager.getGamepad(1).getPlayer());
        assertEquals(1, manager.getGamepad(0).getPlayer());
        assertSame(manager.getGamepad(0), manager.getPlayerGamepad(1));
    }

    @Test
    void noAutoAssignLeavesGamepadsWithoutPlayer() {
        manager.setAutoAssign(false);
        manager.init();
        source.plug(0, true);
        manager.updateInputs();

        Gamepad gamepad = manager.getGamepad(0);
        assertEquals(Gamepad.NO_PLAYER, gamepad.getPlayer());
        assertNull(manager.getPlayerGamepad(0));

        manager.assignPlayer(gamepad, 2);
        assertSame(gamepad, manager.getPlayerGamepad(2));
        assertEquals(3, manager.getPlayerSlots());

        manager.unassignPlayer(gamepad);
        assertNull(manager.getPlayerGamepad(2));
    }

    // The way out of a "press a button to join" screen: the gamepads plugged meanwhile are served in their order
    @Test
    void autoAssignSetBackGivesAPlayerToThePluggedGamepads() {
        manager.setAutoAssign(false);
        manager.init();
        source.plug(4, true);
        source.plug(2, true);
        source.plug(0, false);
        manager.updateInputs();

        manager.setAutoAssign(true);
        assertEquals(0, manager.getGamepad(4).getPlayer());
        assertEquals(1, manager.getGamepad(2).getPlayer());
        assertSame(manager.getGamepad(2), manager.getPlayerGamepad(1));
        assertEquals(Gamepad.NO_PLAYER, manager.getGamepad(0).getPlayer(), "No mapping");
        assertEquals(2, manager.getPlayerSlots());
    }

    @Test
    void autoAssignSetBackLeavesThePlayersAlreadyGiven() {
        manager.setAutoAssign(false);
        manager.init();
        source.plug(0, true);
        source.plug(1, true);
        source.plug(2, true);
        manager.updateInputs();
        manager.assignPlayer(manager.getGamepad(2), 0);

        manager.setAutoAssign(true);
        assertEquals(0, manager.getGamepad(2).getPlayer());
        assertEquals(1, manager.getGamepad(0).getPlayer());
        assertEquals(2, manager.getGamepad(1).getPlayer());
    }

    private void plug(int... ids) {
        for (int id : ids)
            source.plug(id, true);
        manager.updateInputs();
    }

    private void unplug(int id) {
        source.unplug(id);
        manager.updateInputs();
    }

    @Test
    void aGamepadLostIsKnownUntilThePlayerHasOne() {
        manager.init();
        plug(0, 1);
        assertFalse(manager.isGamepadLost(0));
        assertFalse(manager.isGamepadLost(7), "never had one");

        unplug(1);
        assertTrue(manager.isGamepadLost(1));
        assertFalse(manager.isGamepadLost(0));
        manager.updateInputs();
        assertTrue(manager.isGamepadLost(1), "a state, not the signal of a tick");
        plug(1);
        assertFalse(manager.isGamepadLost(1), "the same one is back");

        unplug(1);
        plug(2);
        assertSame(manager.getGamepad(2), manager.getPlayerGamepad(1));
        assertFalse(manager.isGamepadLost(1), "another one");
        assertThrows(IllegalArgumentException.class, () -> manager.isGamepadLost(-1));
        assertThrows(IllegalArgumentException.class, () -> manager.forgetLostGamepad(-1));
    }

    @Test
    void whatIsNotALoss() {
        manager.init();
        manager.setAutoAssign(false);
        plug(0, 1);
        unplug(0);
        assertFalse(manager.isGamepadLost(0), "of nobody");

        manager.assignPlayer(manager.getGamepad(1), 0);
        manager.unassignPlayer(manager.getGamepad(1));
        assertFalse(manager.isGamepadLost(0));
        unplug(1);
        assertFalse(manager.isGamepadLost(0));
    }

    // Without automatic assignment, the one that comes back has no player until the game gives it
    @Test
    void withoutAutoAssignAGamepadStaysLost() {
        manager.init();
        plug(0);
        manager.setAutoAssign(false);
        unplug(0);
        plug(0);
        assertTrue(manager.isGamepadLost(0));
        manager.assignPlayer(manager.getGamepad(0), 0);
        assertFalse(manager.isGamepadLost(0));
    }

    @Test
    void aLossIsForgottenOnDemand() {
        manager.init();
        plug(0);
        unplug(0);
        manager.forgetLostGamepad(0);
        assertFalse(manager.isGamepadLost(0));
        plug(0);
        assertSame(manager.getGamepad(0), manager.getPlayerGamepad(0), "its place was kept");
        unplug(0);
        assertTrue(manager.isGamepadLost(0));
    }

    @Test
    void aVirtualGamepadIsLostAsAnotherOne() {
        manager.init();
        Gamepad gamepad = manager.connectVirtual();
        manager.updateInputs();
        manager.disconnectVirtual(gamepad);
        assertFalse(manager.isGamepadLost(0));
        manager.updateInputs();
        assertTrue(manager.isGamepadLost(0));
    }

    @Test
    void thePlayersAreCompacted() {
        manager.init();
        plug(0, 1, 2, 3);
        manager.assignPlayer(manager.getGamepad(3), 5);
        unplug(0);
        unplug(2);
        source.playerIndices.clear();
        manager.compactPlayers();
        assertSame(manager.getGamepad(1), manager.getPlayerGamepad(0));
        assertSame(manager.getGamepad(3), manager.getPlayerGamepad(1));
        assertEquals(1, manager.getGamepad(3).getPlayer());
        assertEquals(2, manager.getPlayerSlots());
        assertEquals(java.util.List.of("1:0", "3:1"), source.playerIndices, "the light of each player");
        assertFalse(manager.isGamepadLost(0) || manager.isGamepadLost(2));

        // The former player of the first one is taken, the one of the other is not one any more
        plug(2);
        assertEquals(2, manager.getGamepad(2).getPlayer());
        source.playerIndices.clear();
        manager.compactPlayers();
        assertTrue(source.playerIndices.isEmpty(), "nothing moves");

        // The place of a gamepad that left is not kept for it
        unplug(1);
        unplug(2);
        manager.compactPlayers();
        plug(2);
        assertEquals(1, manager.getGamepad(2).getPlayer());
    }

    @Test
    void autoAssignTurnedOffKeepsThePlayers() {
        manager.init();
        source.plug(0, true);
        manager.updateInputs();

        manager.setAutoAssign(false);
        assertSame(manager.getGamepad(0), manager.getPlayerGamepad(0));
        manager.updateInputs();
        assertEquals(0, manager.getGamepad(0).getPlayer());
    }

    @Test
    void unmappedJoystickIsConnectedWithoutPlayer() {
        manager.init();
        source.plug(0, false);
        manager.updateInputs();

        Gamepad joystick = manager.getGamepad(0);
        assertTrue(joystick.isConnected());
        assertFalse(joystick.isMapped());
        assertEquals(Gamepad.NO_PLAYER, joystick.getPlayer());
        assertThrows(IllegalArgumentException.class, () -> manager.assignPlayer(joystick, 0));
    }

    @Test
    void disconnectionReleasesTheHeldButtons() {
        manager.init();
        source.plug(0, true);
        manager.updateInputs();
        source.buttons.get(0)[Gamepad.BUTTON_EAST] = true;
        manager.updateInputs();

        source.unplug(0);
        manager.updateInputs();
        assertFalse(manager.getButton(Gamepad.BUTTON_EAST, GamepadManager.ANY_PLAYER));
        assertTrue(manager.buttonReleased(Gamepad.BUTTON_EAST, GamepadManager.ANY_PLAYER));

        manager.updateInputs();
        assertFalse(manager.buttonReleased(Gamepad.BUTTON_EAST, GamepadManager.ANY_PLAYER));
    }

    @Test
    void lostReadIsSeenAsDisconnection() {
        manager.init();
        source.plug(0, true);
        manager.updateInputs();

        // Gone without callback
        source.callback = null;
        source.unplug(0);
        manager.updateInputs();
        assertFalse(manager.getGamepad(0).isConnected());
        assertTrue(manager.getConnectedGamepads().isEmpty());
    }

    @Test
    void sticksUseARadialDeadZone() {
        manager.init();
        source.plug(0, true);
        manager.updateInputs();
        Gamepad gamepad = manager.getGamepad(0);

        float[] axes = source.axes.get(0);
        axes[Gamepad.AXIS_LEFT_X] = 0.15f;
        axes[Gamepad.AXIS_LEFT_Y] = -0.1f;
        manager.updateInputs();
        assertEquals(0, gamepad.getAxis(Gamepad.AXIS_LEFT_X));
        assertEquals(0, gamepad.getAxis(Gamepad.AXIS_LEFT_Y));
        assertFalse(gamepad.isAnyInputActive());

        axes[Gamepad.AXIS_LEFT_X] = 1;
        axes[Gamepad.AXIS_LEFT_Y] = 0;
        manager.updateInputs();
        assertEquals(1, gamepad.getAxis(Gamepad.AXIS_LEFT_X), 1e-6);

        // Halfway between the dead zone and the border
        axes[Gamepad.AXIS_LEFT_X] = 0;
        axes[Gamepad.AXIS_LEFT_Y] = -0.6f;
        manager.updateInputs();
        assertEquals(-0.5f, gamepad.getAxis(Gamepad.AXIS_LEFT_Y), 1e-6);

        // A raw diagonal beyond 1 is clamped to a length of 1
        axes[Gamepad.AXIS_LEFT_X] = 1;
        axes[Gamepad.AXIS_LEFT_Y] = 1;
        manager.updateInputs();
        float x = gamepad.getAxis(Gamepad.AXIS_LEFT_X);
        float y = gamepad.getAxis(Gamepad.AXIS_LEFT_Y);
        assertEquals(1, Math.sqrt(x * x + y * y), 1e-6);
    }

    @Test
    void triggersGoFromZeroToOne() {
        manager.init();
        source.plug(0, true);
        manager.updateInputs();
        Gamepad gamepad = manager.getGamepad(0);
        assertEquals(0, gamepad.getAxis(Gamepad.AXIS_RIGHT_TRIGGER));

        source.axes.get(0)[Gamepad.AXIS_RIGHT_TRIGGER] = 1;
        manager.updateInputs();
        assertEquals(1, gamepad.getAxis(Gamepad.AXIS_RIGHT_TRIGGER), 1e-6);

        // 0.5 after the dead zone of 0.1
        source.axes.get(0)[Gamepad.AXIS_RIGHT_TRIGGER] = 0.55f;
        manager.updateInputs();
        assertEquals(0.5f, gamepad.getAxis(Gamepad.AXIS_RIGHT_TRIGGER), 1e-6);
    }

    @Test
    void anyPlayerAxisIsTheFarthestFromZero() {
        manager.init();
        source.plug(0, true);
        source.plug(1, true);
        manager.updateInputs();

        source.axes.get(0)[Gamepad.AXIS_LEFT_X] = 0.6f;
        source.axes.get(1)[Gamepad.AXIS_LEFT_X] = -1f;
        manager.updateInputs();
        assertEquals(-1, manager.getAxis(Gamepad.AXIS_LEFT_X, GamepadManager.ANY_PLAYER), 1e-6);
        assertEquals(0.5f, manager.getAxis(Gamepad.AXIS_LEFT_X, 0), 1e-6);
    }

    @Test
    void anyPlayerPressIsIgnoredWhileAnotherGamepadHoldsTheButton() {
        manager.init();
        source.plug(0, true);
        source.plug(1, true);
        manager.updateInputs();

        source.buttons.get(0)[Gamepad.BUTTON_SOUTH] = true;
        manager.updateInputs();
        source.buttons.get(1)[Gamepad.BUTTON_SOUTH] = true;
        manager.updateInputs();
        assertFalse(manager.buttonPressed(Gamepad.BUTTON_SOUTH, GamepadManager.ANY_PLAYER));
        assertTrue(manager.buttonPressed(Gamepad.BUTTON_SOUTH, 1));

        source.buttons.get(0)[Gamepad.BUTTON_SOUTH] = false;
        manager.updateInputs();
        assertFalse(manager.buttonReleased(Gamepad.BUTTON_SOUTH, GamepadManager.ANY_PLAYER), "Still held by the second one");
    }

    @Test
    void virtualGamepadsAreSimulated() {
        manager.init();
        Gamepad first = manager.connectVirtual();
        Gamepad second = manager.connectVirtual();
        assertNotSame(first, second, "A pending slot is not given twice");
        manager.updateInputs();

        assertTrue(first.isVirtual());
        assertEquals(0, first.getPlayer());
        assertEquals(1, second.getPlayer());

        second.simulateButton(Gamepad.BUTTON_WEST, 2);
        second.simulateAxis(Gamepad.AXIS_LEFT_TRIGGER, 1, Simulation.UNTIL_RELEASE);
        assertFalse(second.getButton(Gamepad.BUTTON_WEST), "Applied at the next updateInputs");

        manager.updateInputs();
        assertTrue(second.buttonPressed(Gamepad.BUTTON_WEST));
        assertEquals(1, second.getAxis(Gamepad.AXIS_LEFT_TRIGGER), 1e-6);
        manager.updateInputs();
        assertTrue(second.getButton(Gamepad.BUTTON_WEST));
        manager.updateInputs();
        assertTrue(second.buttonReleased(Gamepad.BUTTON_WEST));
        assertEquals(1, second.getAxis(Gamepad.AXIS_LEFT_TRIGGER), 1e-6);

        second.simulateAxisRelease(Gamepad.AXIS_LEFT_TRIGGER);
        manager.updateInputs();
        assertEquals(0, second.getAxis(Gamepad.AXIS_LEFT_TRIGGER));

        manager.disconnectVirtual(first);
        manager.updateInputs();
        assertFalse(first.isConnected());
        assertSame(second, manager.getPlayerGamepad(1));
        assertThrows(IllegalArgumentException.class, () -> manager.disconnectVirtual(manager.getGamepad(0)));
    }

    // Every simulated button and axis of every gamepad released at once, the virtual gamepads still connected
    @Test
    void simulateReleaseAllReleasesEveryGamepad() {
        manager.init();
        Gamepad first = manager.connectVirtual();
        Gamepad second = manager.connectVirtual();
        manager.updateInputs();
        first.simulateButton(Gamepad.BUTTON_WEST, Simulation.UNTIL_RELEASE);
        second.simulateAxis(Gamepad.AXIS_LEFT_TRIGGER, 1, Simulation.UNTIL_RELEASE);
        // Pending, not applied yet: dropped too
        second.simulateButton(Gamepad.BUTTON_SOUTH, 5);
        manager.updateInputs();
        assertTrue(first.getButton(Gamepad.BUTTON_WEST));
        assertEquals(1, second.getAxis(Gamepad.AXIS_LEFT_TRIGGER), 1e-6);

        second.simulateButton(Gamepad.BUTTON_EAST, 5);
        manager.simulateReleaseAll();
        manager.updateInputs();
        assertFalse(first.getButton(Gamepad.BUTTON_WEST));
        assertTrue(first.buttonReleased(Gamepad.BUTTON_WEST));
        assertFalse(second.getButton(Gamepad.BUTTON_SOUTH));
        assertFalse(second.getButton(Gamepad.BUTTON_EAST));
        assertEquals(0, second.getAxis(Gamepad.AXIS_LEFT_TRIGGER));
        assertTrue(first.isConnected());
        assertTrue(second.isConnected());
    }

    @Test
    void simulatedValuesAreChecked() {
        Gamepad gamepad = manager.getGamepad(0);
        assertThrows(IllegalArgumentException.class, () -> gamepad.simulateAxis(Gamepad.AXIS_LEFT_TRIGGER, -0.5f, 1));
        assertThrows(IllegalArgumentException.class, () -> gamepad.simulateAxis(Gamepad.AXIS_LEFT_X, 2, 1));
        assertThrows(IllegalArgumentException.class, () -> gamepad.simulateButton(Gamepad.BUTTONS, 1));
        assertThrows(IllegalArgumentException.class, () -> gamepad.setStickDeadZone(1));
    }
}
