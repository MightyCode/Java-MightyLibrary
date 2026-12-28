package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.inputs.ControlChange;
import io.github.mightycode.mightylib.inputs.Controls;
import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.inputs.GamepadManager;
import io.github.mightycode.mightylib.inputs.InputGroup;
import io.github.mightycode.mightylib.inputs.InputPlayers;
import io.github.mightycode.mightylib.inputs.Simulation;
import io.github.mightycode.mightylib.inputs.inputType.Bindings;
import io.github.mightycode.mightylib.main.utils.Clock;
import io.github.mightycode.mightylib.scheduling.Phases;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoTestConfig;
import io.github.mightycode.mightylibdemo.main.SchemeId;
import io.github.mightycode.mightylibdemo.scenes.duel.EDuelPhase;
import io.github.mightycode.mightylibdemo.scenes.duel.SeatLostScreen;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_S;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE;

// Who plays in Duel2D: the devices that join, the one lost during a round, what the scene gives back. In a window: a
// device joins by its real or virtual keys only (the rules are in DuelLevelTest, without GL).
@MightySceneTest(config = DemoTestConfig.class)
class Duel2DTest {
    private static final int LONGEST_ROUND = 3000;

    private Duel2D scene;
    private Phases<EDuelPhase> phases;

    private void open(SceneRunner runner) {
        runner.start("Duel2D").untilLoaded();
        scene = assertInstanceOf(Duel2D.class, runner.scene());
        phases = scene.phases(EDuelPhase.class);
        runner.frames(2);
    }

    // The virtual gamepads belong to the engine, kept for the next tests
    @AfterEach
    void unplugTheGamepads(SceneRunner runner) {
        GamepadManager gamepads = gamepads(runner);
        for (Gamepad gamepad : List.copyOf(gamepads.getConnectedGamepads()))
            gamepads.disconnectVirtual(gamepad);
        runner.frames(1);
    }

    private static GamepadManager gamepads(SceneRunner runner) {
        return runner.inputs().getGamepadManager();
    }

    private static Clock game(SceneRunner runner) {
        return runner.engine().engine().time().game();
    }

    private static Gamepad plug(SceneRunner runner) {
        Gamepad gamepad = gamepads(runner).connectVirtual();
        runner.frames(1);
        assertTrue(gamepad.isConnected());
        return gamepad;
    }

    private static void unplug(SceneRunner runner, Gamepad gamepad) {
        gamepads(runner).disconnectVirtual(gamepad);
        runner.frames(2);
    }

    private static void fire(SceneRunner runner, Gamepad gamepad) {
        gamepad.simulateButton(Gamepad.BUTTON_SOUTH, 1);
        runner.frames(2);
    }

    private static void fire(SceneRunner runner, int key) {
        runner.key(key, 1).frames(2);
    }

    private void until(SceneRunner runner, EDuelPhase phase) {
        for (int i = 0; i < LONGEST_ROUND && !phases.is(phase); ++i)
            runner.frames(1);
        assertTrue(phases.is(phase), () -> "Never " + phase + ", in " + phases.current());
    }

    @Test
    void theHalvesOfTheKeyboardJoinInBothOrders(SceneRunner runner) {
        open(runner);
        assertNull(scene.seats().device(0));
        fire(runner, GLFW_KEY_SPACE);
        assertEquals(SchemeId.DUEL_LEFT, scene.seats().device(0));
        assertTrue(phases.is(EDuelPhase.WAITING));
        // Again: the half that has joined does not take the other seat
        fire(runner, GLFW_KEY_SPACE);
        assertEquals(1, scene.seats().missing());
        fire(runner, GLFW_KEY_ENTER);
        assertEquals(SchemeId.DUEL_RIGHT, scene.seats().device(1));
        assertTrue(phases.is(EDuelPhase.COUNTDOWN));

        open(runner);
        fire(runner, GLFW_KEY_ENTER);
        fire(runner, GLFW_KEY_SPACE);
        assertEquals(SchemeId.DUEL_RIGHT, scene.seats().device(0));
        assertEquals(SchemeId.DUEL_LEFT, scene.seats().device(1));
        assertTrue(phases.is(EDuelPhase.COUNTDOWN));

        // Player 1 has the left half: its keys drive the tank on the right
        until(runner, EDuelPhase.FIGHT);
        float left = scene.level().tank(0).y();
        float right = scene.level().tank(1).y();
        runner.key(GLFW_KEY_S, 10).frames(10);
        assertEquals(left, scene.level().tank(0).y());
        assertTrue(scene.level().tank(1).y() > right);
    }

    // The key of the right half chosen for the left one: the halves exchange, each player still fires for themself alone
    @Test
    void theLeftPlayerTakesTheKeyOfTheRightOne(SceneRunner runner) {
        Controls controls = runner.engine().engine().controls();
        ControlChange change = controls.choose(ActionId.DUEL_FIRE, InputGroup.of(SchemeId.DUEL_LEFT), 0,
                Bindings.key(GLFW_KEY_ENTER));
        try {
            assertTrue(change.isDone(), change.toString());
            open(runner);
            fire(runner, GLFW_KEY_ENTER);
            assertEquals(SchemeId.DUEL_LEFT, scene.seats().device(0));
            assertEquals(1, scene.seats().missing());
            fire(runner, GLFW_KEY_SPACE);
            assertEquals(SchemeId.DUEL_RIGHT, scene.seats().device(1));

            until(runner, EDuelPhase.FIGHT);
            runner.key(GLFW_KEY_ENTER, 1).frames(1);
            assertTrue(runner.inputs().player(0).pressedWithin(ActionId.DUEL_FIRE, 2));
            assertFalse(runner.inputs().player(1).pressedWithin(ActionId.DUEL_FIRE, 2));
        } finally {
            // The engine is that of every test of the class
            controls.resetAll();
        }
    }

    @Test
    void bothJoinAtTheSameTick(SceneRunner runner) {
        open(runner);
        runner.key(GLFW_KEY_ENTER, 1).key(GLFW_KEY_SPACE, 1).frames(2);
        assertEquals(InputPlayers.NO_PLAYER, scene.seats().missing());
        assertTrue(phases.is(EDuelPhase.COUNTDOWN));
    }

    // Plugged before the scene, then during it: neither has a player until its fire
    @Test
    void twoGamepadsJoin(SceneRunner runner) {
        Gamepad first = plug(runner);
        assertEquals(0, first.getPlayer());
        open(runner);
        Gamepad second = plug(runner);
        assertEquals(Gamepad.NO_PLAYER, first.getPlayer());
        assertEquals(Gamepad.NO_PLAYER, second.getPlayer());

        fire(runner, second);
        fire(runner, first);
        assertSame(second, scene.seats().device(0));
        assertSame(first, scene.seats().device(1));
        assertTrue(phases.is(EDuelPhase.COUNTDOWN));
    }

    @Test
    void aSeatIsFreeAgainWhileWaiting(SceneRunner runner) {
        open(runner);
        Gamepad gamepad = plug(runner);
        fire(runner, gamepad);
        assertEquals(1, scene.seats().missing());
        unplug(runner, gamepad);
        assertEquals(0, scene.seats().missing());
        assertFalse(game(runner).isPaused());
        fire(runner, GLFW_KEY_ENTER);
        assertEquals(SchemeId.DUEL_RIGHT, scene.seats().device(0));
    }

    @Test
    void aGamepadLostPausesTheDuelUntilAFreeDeviceTakesTheSeat(SceneRunner runner) {
        open(runner);
        Gamepad gamepad = plug(runner);
        fire(runner, gamepad);
        fire(runner, GLFW_KEY_ENTER);
        assertEquals(SchemeId.DUEL_RIGHT, scene.seats().device(1));

        // A round won by the gamepad, whose hits make nothing rumble for the keyboard; then in the next one
        until(runner, EDuelPhase.FIGHT);
        gamepad.simulateButton(Gamepad.BUTTON_SOUTH, LONGEST_ROUND);
        until(runner, EDuelPhase.RESULT);
        gamepad.simulateReleaseAll();
        until(runner, EDuelPhase.FIGHT);
        assertEquals(1, scene.level().score(0));

        unplug(runner, gamepad);
        assertTrue(game(runner).isPaused());
        assertEquals(0, scene.seats().missing());
        double elapsed = phases.elapsed();
        // The device of the other player does not take the seat
        fire(runner, GLFW_KEY_ENTER);
        runner.frames(20);
        assertTrue(game(runner).isPaused());
        assertEquals(elapsed, phases.elapsed());

        fire(runner, GLFW_KEY_SPACE);
        assertEquals(SchemeId.DUEL_LEFT, scene.seats().device(0));
        assertFalse(game(runner).isPaused());
        runner.frames(5);
        assertTrue(phases.is(EDuelPhase.FIGHT));
        assertTrue(phases.elapsed() > elapsed);
        assertEquals(1, scene.level().score(0));
    }

    // The same button fires and goes on: not both at once
    @Test
    void theFireThatTakesTheSeatBackShootsNothing(SceneRunner runner) {
        open(runner);
        Gamepad gamepad = plug(runner);
        fire(runner, gamepad);
        fire(runner, GLFW_KEY_ENTER);
        until(runner, EDuelPhase.FIGHT);
        unplug(runner, gamepad);
        assertInstanceOf(SeatLostScreen.class, scene.screens().top());
        plug(runner);
        gamepad.simulateButton(Gamepad.BUTTON_SOUTH, Simulation.UNTIL_RELEASE);
        runner.frames(10);
        assertSame(gamepad, scene.seats().device(0));
        assertTrue(scene.screens().isEmpty());
        assertEquals(2, scene.level().world().entities().size(), "the two tanks, no shell");
        gamepad.simulateButtonRelease(Gamepad.BUTTON_SOUTH);
        runner.frames(2);
        gamepad.simulateButton(Gamepad.BUTTON_SOUTH, 1);
        runner.frames(2);
        assertEquals(3, scene.level().world().entities().size());
    }

    // Nobody comes back: Escape or Start, once
    @Test
    void theDuelGoesOnWithoutTheLostGamepad(SceneRunner runner) {
        open(runner);
        Gamepad first = plug(runner);
        Gamepad second = plug(runner);
        fire(runner, first);
        fire(runner, second);
        until(runner, EDuelPhase.FIGHT);
        unplug(runner, first);
        assertTrue(game(runner).isPaused());
        second.simulateButton(Gamepad.BUTTON_START, 1);
        runner.frames(5);
        assertTrue(scene.screens().isEmpty());
        assertFalse(game(runner).isPaused());
        assertEquals(0, scene.seats().missing());
        fire(runner, GLFW_KEY_SPACE);
        assertEquals(SchemeId.DUEL_LEFT, scene.seats().device(0));
    }

    // The seat of the first player is empty, but it is the second one who comes back
    @Test
    void theSeatOfTheLostGamepadIsTakenBeforeAnEmptyOne(SceneRunner runner) {
        open(runner);
        Gamepad first = plug(runner);
        Gamepad second = plug(runner);
        fire(runner, first);
        fire(runner, second);
        until(runner, EDuelPhase.FIGHT);
        unplug(runner, first);
        second.simulateButton(Gamepad.BUTTON_START, 1);
        runner.frames(5);
        assertTrue(scene.screens().isEmpty());

        unplug(runner, second);
        assertEquals(1, assertInstanceOf(SeatLostScreen.class, scene.screens().top()).player());
        fire(runner, GLFW_KEY_ENTER);
        runner.frames(5);
        assertEquals(SchemeId.DUEL_RIGHT, scene.seats().device(1));
        assertTrue(scene.screens().isEmpty());
        assertEquals(0, scene.seats().missing());
    }

    // Both lost: the screen names the one it still waits for
    @Test
    void theScreenNamesTheSecondLostGamepadOnceTheFirstIsBack(SceneRunner runner) {
        open(runner);
        Gamepad first = plug(runner);
        Gamepad second = plug(runner);
        fire(runner, first);
        fire(runner, second);
        until(runner, EDuelPhase.FIGHT);
        unplug(runner, first);
        unplug(runner, second);
        SeatLostScreen screen = assertInstanceOf(SeatLostScreen.class, scene.screens().top());
        assertEquals(0, screen.player());
        fire(runner, GLFW_KEY_SPACE);
        runner.frames(2);
        assertSame(screen, scene.screens().top());
        assertEquals(1, screen.player());
        fire(runner, GLFW_KEY_ENTER);
        runner.frames(5);
        assertTrue(scene.screens().isEmpty());
        assertFalse(game(runner).isPaused());
    }

    // Unplugged then plugged again, it has no player until it fires; another gamepad can be faster
    @Test
    void aGamepadPluggedAgainOrAnotherOneTakesTheSeat(SceneRunner runner) {
        open(runner);
        Gamepad first = plug(runner);
        Gamepad second = plug(runner);
        fire(runner, first);
        fire(runner, GLFW_KEY_SPACE);
        until(runner, EDuelPhase.COUNTDOWN);

        unplug(runner, first);
        assertTrue(game(runner).isPaused());
        assertSame(first, plug(runner));
        runner.frames(5);
        assertTrue(game(runner).isPaused(), "plugged again is not enough");
        fire(runner, first);
        assertSame(first, scene.seats().device(0));
        assertFalse(game(runner).isPaused());

        unplug(runner, first);
        fire(runner, second);
        assertSame(second, scene.seats().device(0));
        assertFalse(game(runner).isPaused());
    }

    @Test
    void aHitMakesTheGamepadOfThatPlayerRumble(SceneRunner runner) {
        open(runner);
        Gamepad first = plug(runner);
        Gamepad second = plug(runner);
        fire(runner, first);
        fire(runner, second);
        until(runner, EDuelPhase.FIGHT);
        first.simulateButton(Gamepad.BUTTON_SOUTH, 1);
        for (int i = 0; i < LONGEST_ROUND && second.getRumbleHigh() == 0; ++i)
            runner.frames(1);
        assertTrue(second.getRumbleHigh() > 0);
        assertEquals(0, first.getRumbleHigh());
    }

    @Test
    void thePauseOfTheConsoleIsNotLifted(SceneRunner runner) {
        open(runner);
        Gamepad gamepad = plug(runner);
        fire(runner, gamepad);
        fire(runner, GLFW_KEY_ENTER);
        assertTrue(runner.execute("time pause").isSuccess());
        runner.frames(2);

        unplug(runner, gamepad);
        fire(runner, GLFW_KEY_SPACE);
        assertEquals(InputPlayers.NO_PLAYER, scene.seats().missing());
        assertTrue(game(runner).isPaused());
        runner.toEmptyScene();
        assertTrue(game(runner).isPaused(), "nor when the scene is left");
        assertTrue(runner.execute("time resume").isSuccess());
    }

    // The console pauses a duel already paused by a gamepad lost: neither lifts the pause of the other
    @Test
    void theConsoleDoesNotLiftThePauseOfALostGamepad(SceneRunner runner) {
        open(runner);
        Gamepad gamepad = plug(runner);
        fire(runner, gamepad);
        fire(runner, GLFW_KEY_ENTER);
        until(runner, EDuelPhase.FIGHT);
        unplug(runner, gamepad);
        assertTrue(runner.execute("time pause").isSuccess());
        assertTrue(runner.execute("time resume").isSuccess());
        runner.frames(2);
        assertTrue(game(runner).isPaused());
        fire(runner, GLFW_KEY_SPACE);
        assertFalse(game(runner).isPaused());
    }

    @Test
    void theInputsAndTheTimeAreGivenBack(SceneRunner runner) {
        open(runner);
        Gamepad first = plug(runner);
        Gamepad second = plug(runner);
        fire(runner, second);
        fire(runner, GLFW_KEY_SPACE);
        until(runner, EDuelPhase.FIGHT);
        unplug(runner, second);
        assertTrue(game(runner).isPaused());
        assertSame(second, plug(runner));

        runner.toEmptyScene();
        assertFalse(game(runner).isPaused());
        InputPlayers players = runner.inputs().players();
        assertEquals(0, players.playerOf(SchemeId.DUEL_LEFT));
        assertEquals(1, players.playerOf(SchemeId.DUEL_RIGHT));
        assertEquals(0, players.playerOf(first));
        assertEquals(1, players.playerOf(second));
        assertTrue(gamepads(runner).isAutoAssign());
        assertEquals(2, plug(runner).getPlayer());
    }

    @Test
    void theAutoAssignmentTurnedOffStaysOff(SceneRunner runner) {
        gamepads(runner).setAutoAssign(false);
        try {
            open(runner);
            runner.toEmptyScene();
            assertFalse(gamepads(runner).isAutoAssign());
        } finally {
            gamepads(runner).setAutoAssign(true);
        }
    }
}
