package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.gui.TextMenuEntry;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.GaugeRenderer;
import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.inputs.GamepadManager;
import io.github.mightycode.mightylib.inputs.InputScheme;
import io.github.mightycode.mightylib.main.utils.Clock;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.sounds.ESoundState;
import io.github.mightycode.mightylib.sounds.ISound;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoTestConfig;
import io.github.mightycode.mightylibdemo.scenes.throwing.EThrowPhase;
import io.github.mightycode.mightylibdemo.scenes.throwing.ThrowField;
import io.github.mightycode.mightylibdemo.scenes.throwing.ThrowLevel;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_DOWN;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE;

// Throw2D with its menus and its keys, from the start to the result (the rules are in ThrowLevelTest, without GL)
@MightySceneTest(config = DemoTestConfig.class)
class Throw2DTest {
    private static final int LONGEST_TURN = 1500;

    private Throw2D scene;
    private ThrowLevel level;

    private void open(SceneRunner runner) {
        runner.start("Throw2D").untilLoaded();
        scene = assertInstanceOf(Throw2D.class, runner.scene());
        level = scene.level();
        runner.frames(2);
        assertEquals(EThrowPhase.MENU, level.phase());
    }

    // Down to this entry of the menu shown, then validated
    private void choose(SceneRunner runner, String label) {
        for (int i = 0; i < 10 && !selected().equals(label); ++i)
            runner.key(GLFW_KEY_DOWN, 1).frames(2);
        assertEquals(label, selected());
        runner.key(GLFW_KEY_ENTER, 1).frames(2);
    }

    private String selected() {
        TextMenuEntry selected = scene.menus().shown().selected();
        return selected.label();
    }

    // Not drawn: the flights of every test would take minutes without graphics card; one frame at the end
    private void until(SceneRunner runner, EThrowPhase phase) {
        for (int i = 0; i < LONGEST_TURN && level.phase() != phase; ++i)
            runner.ticks(1);
        runner.engine().frames(1);
        assertEquals(phase, level.phase());
    }

    private static void press(SceneRunner runner, int ticks) {
        runner.key(GLFW_KEY_SPACE, ticks).frames(ticks + 2);
    }

    // Every turn thrown, the winds met
    private List<Float> playToTheResult(SceneRunner runner) {
        List<Float> winds = new ArrayList<>();
        for (int turn = 0; turn < level.playerCount() * ThrowLevel.ROUNDS; ++turn) {
            winds.add(level.wind());
            choose(runner, "Light stone");
            press(runner, 10);
            until(runner, EThrowPhase.LANDED);
            for (int i = 0; i < LONGEST_TURN && level.phase() == EThrowPhase.LANDED; ++i)
                runner.ticks(1);
        }
        assertEquals(EThrowPhase.RESULT, level.phase());
        return winds;
    }

    @Test
    void aGameGoesFromTheMenuToTheResult(SceneRunner runner) {
        open(runner);
        choose(runner, "1 player");
        assertEquals(1, level.playerCount());
        playToTheResult(runner);
        assertEquals(ThrowLevel.ROUNDS, level.distances(0).size());
        choose(runner, "Menu");
        assertEquals(EThrowPhase.MENU, level.phase());
        runner.key(GLFW_KEY_ESCAPE, 1).frames(2).untilLoaded();
        assertInstanceOf(Menu2D.class, runner.scene());
    }

    @Test
    void theSameWindIsPlayedAgainAndAnotherOne(SceneRunner runner) {
        open(runner);
        choose(runner, "2 players");
        assertEquals(2, level.playerCount());
        long seed = scene.seed();
        List<Float> winds = playToTheResult(runner);
        assertEquals(2 * ThrowLevel.ROUNDS, winds.stream().distinct().count());
        float ground = level.ground(10);

        choose(runner, "Same wind again");
        assertEquals(seed, scene.seed());
        assertEquals(ground, level.ground(10));
        assertEquals(winds, playToTheResult(runner));

        choose(runner, "New wind");
        assertNotEquals(seed, scene.seed());
        assertNotEquals(ground, level.ground(10));
        assertEquals(2, level.playerCount());
        assertNotEquals(winds, playToTheResult(runner));
    }

    @Test
    void theSharedKeyboardGoesToThePlayerOfTheTurnThenBack(SceneRunner runner) {
        open(runner);
        choose(runner, "2 players");
        choose(runner, "Light stone");
        assertEquals(0, runner.inputs().players().playerOf(InputScheme.KEYBOARD_MOUSE));
        press(runner, 5);
        until(runner, EThrowPhase.CHOICE);
        choose(runner, "Light stone");
        assertEquals(1, level.player());
        assertEquals(1, runner.inputs().players().playerOf(InputScheme.KEYBOARD_MOUSE));
        press(runner, 5);
        until(runner, EThrowPhase.LANDED);
        assertEquals(1, level.distances(1).size());

        until(runner, EThrowPhase.CHOICE);
        choose(runner, "Light stone");
        press(runner, 5);
        until(runner, EThrowPhase.CHOICE);
        choose(runner, "Light stone");
        assertEquals(1, runner.inputs().players().playerOf(InputScheme.KEYBOARD_MOUSE));
        runner.toEmptyScene();
        assertEquals(0, runner.inputs().players().playerOf(InputScheme.KEYBOARD_MOUSE));
    }

    // The devices of a player who waits: nothing moves in the menu of the turn
    @Test
    void onlyThePlayerOfTheTurnMovesItsMenu(SceneRunner runner) {
        open(runner);
        choose(runner, "2 players");
        runner.player(1).press(ActionId.MOVE_DOWN_2D, 1);
        runner.frames(2);
        assertEquals("Light stone", selected());
        runner.player(1).press(ActionId.THROW, 1);
        runner.frames(2);
        assertEquals(EThrowPhase.CHOICE, level.phase());
        runner.player(0).press(ActionId.MOVE_DOWN_2D, 1);
        runner.frames(2);
        assertEquals("Heavy stone", selected());
        runner.player(0).press(ActionId.THROW, 1);
        runner.frames(2);
        assertEquals(EThrowPhase.AIM, level.phase());
        assertTrue(level.isHeavy());
    }

    // The first player keeps the key down after the throw: the menu of the next one opens without validating
    @Test
    void aKeyHeldThroughTheChangeOfTurnChoosesNothing(SceneRunner runner) {
        open(runner);
        choose(runner, "2 players");
        choose(runner, "Light stone");
        press(runner, 5);
        runner.keyHold(GLFW_KEY_SPACE);
        until(runner, EThrowPhase.CHOICE);
        assertEquals(1, level.player());
        runner.frames(20);
        assertEquals(EThrowPhase.CHOICE, level.phase());
        runner.keyRelease(GLFW_KEY_SPACE).frames(2);
        assertEquals(EThrowPhase.CHOICE, level.phase());
        press(runner, 1);
        assertEquals(EThrowPhase.AIM, level.phase());
    }

    @Test
    void theHeavyStoneOnceThrownIsSkipped(SceneRunner runner) {
        open(runner);
        choose(runner, "1 player");
        choose(runner, "Heavy stone");
        press(runner, 5);
        until(runner, EThrowPhase.CHOICE);
        assertFalse(scene.menus().shown().entries().get(1).isEnabled());
        runner.key(GLFW_KEY_DOWN, 1).frames(2);
        assertEquals("Light stone", selected());
        runner.key(GLFW_KEY_ENTER, 1).frames(2);
        assertFalse(level.isHeavy());

        // The next game gives it back
        press(runner, 5);
        until(runner, EThrowPhase.CHOICE);
        runner.key(GLFW_KEY_ESCAPE, 1).frames(2);
        choose(runner, "Menu");
        choose(runner, "1 player");
        choose(runner, "Heavy stone");
        assertTrue(level.isHeavy());
    }

    @Test
    void thePauseStopsTheGameUnderItsMenu(SceneRunner runner) {
        open(runner);
        choose(runner, "1 player");
        choose(runner, "Light stone");
        press(runner, 5);
        until(runner, EThrowPhase.FLIGHT);
        runner.key(GLFW_KEY_ESCAPE, 1).frames(3);
        String trace = level.trace();
        runner.ticks(200);
        assertEquals(trace, level.trace());
        choose(runner, "Resume");
        until(runner, EThrowPhase.LANDED);

        // Escape closes it as well; the menu of the turn comes back
        until(runner, EThrowPhase.CHOICE);
        runner.key(GLFW_KEY_ESCAPE, 1).frames(2);
        assertEquals("Resume", selected());
        runner.key(GLFW_KEY_ESCAPE, 1).frames(2);
        assertEquals("Light stone", selected());
        assertFalse(game(runner).isPaused());
    }

    @Test
    void theGaugeGoesUpThenDown() {
        assertEquals(0, Throw2D.gauge(0));
        assertEquals(0.5f, Throw2D.gauge(Throw2D.FULL / 2), 1e-5f);
        assertEquals(1, Throw2D.gauge(Throw2D.FULL));
        assertEquals(0.5f, Throw2D.gauge(Throw2D.FULL * 1.5f), 1e-5f);
        assertEquals(0, Throw2D.gauge(Throw2D.FULL * 2), 1e-5f);
        assertEquals(0.5f, Throw2D.gauge(Throw2D.FULL * 2.5f), 1e-5f);
    }

    // Held half the time of the full strength; the throw keeps the one of the last tick held
    @Test
    void theStrengthIsTheTimeTheThrowIsHeld(SceneRunner runner) {
        open(runner);
        choose(runner, "1 player");
        choose(runner, "Light stone");
        int half = ticks(runner, Throw2D.FULL / 2);
        runner.keyHold(GLFW_KEY_SPACE).frames(half + 1);
        assertTrue(level.isCharging());
        assertEquals(0.5f, level.strength(), 0.02f);
        float held = level.strength();
        runner.keyRelease(GLFW_KEY_SPACE).frames(2);
        assertEquals(EThrowPhase.FLIGHT, level.phase());
        assertEquals(held, level.strength(), 0.02f);
    }

    // The gauge drawn over the thrower: the strength of the level while it goes up and down, the color of the player
    @Test
    void theGaugeShowsTheStrengthInTheColorOfThePlayer(SceneRunner runner) {
        open(runner);
        choose(runner, "2 players");
        GaugeRenderer gauge = scene.field().strengthGauge();
        choose(runner, "Light stone");
        runner.keyHold(GLFW_KEY_SPACE).frames(ticks(runner, Throw2D.FULL * 0.8f));
        assertTrue(level.isCharging());
        float up = gauge.getValue();
        assertEquals(level.strength(), up);
        assertEquals(0.8f, up, 0.05f);
        Color4f first = gauge.getFilledColor().copy();
        runner.frames(ticks(runner, Throw2D.FULL * 0.8f));
        assertEquals(level.strength(), gauge.getValue());
        assertEquals(0.4f, gauge.getValue(), 0.05f, "it comes down");
        runner.keyRelease(GLFW_KEY_SPACE);

        until(runner, EThrowPhase.CHOICE);
        assertEquals(1, level.player());
        choose(runner, "Light stone");
        runner.keyHold(GLFW_KEY_SPACE).frames(5);
        assertTrue(level.isCharging());
        assertNotEquals(first, gauge.getFilledColor());
        runner.keyRelease(GLFW_KEY_SPACE);
    }

    // The key that validated the menu of the turn, still down for a while: nothing charges before another press
    @Test
    void theKeyOfTheMenuDoesNotCharge(SceneRunner runner) {
        open(runner);
        choose(runner, "1 player");
        runner.keyHold(GLFW_KEY_SPACE).frames(60);
        assertEquals(EThrowPhase.AIM, level.phase());
        assertFalse(level.isCharging());
        runner.keyRelease(GLFW_KEY_SPACE).frames(5);
        assertEquals(EThrowPhase.AIM, level.phase());
        runner.keyHold(GLFW_KEY_SPACE).frames(3);
        assertTrue(level.isCharging());
        assertTrue(level.strength() < 0.1f, "counted from this press");
        runner.keyRelease(GLFW_KEY_SPACE);
    }

    @Test
    void aPauseForgetsTheCharge(SceneRunner runner) {
        open(runner);
        choose(runner, "1 player");
        choose(runner, "Light stone");
        runner.keyHold(GLFW_KEY_SPACE).frames(20);
        assertTrue(level.isCharging());
        runner.key(GLFW_KEY_ESCAPE, 1).frames(60);
        assertFalse(level.isCharging());
        // Closed with the key still down: neither charged nor thrown, even once let go
        runner.key(GLFW_KEY_ESCAPE, 1).frames(20);
        assertFalse(level.isCharging());
        runner.keyRelease(GLFW_KEY_SPACE).frames(5);
        assertEquals(EThrowPhase.AIM, level.phase());

        // "Resume" validated by the key of the throw does not charge either
        runner.key(GLFW_KEY_ESCAPE, 1).frames(2);
        runner.keyHold(GLFW_KEY_SPACE).frames(20);
        assertFalse(game(runner).isPaused());
        assertFalse(level.isCharging());
        runner.keyRelease(GLFW_KEY_SPACE).frames(2);

        // The console pauses too
        runner.keyHold(GLFW_KEY_SPACE).frames(20);
        assertTrue(level.isCharging());
        assertTrue(runner.execute("time pause").isSuccess());
        runner.frames(60);
        assertTrue(runner.execute("time resume").isSuccess());
        runner.frames(5);
        assertFalse(level.isCharging());
        runner.keyRelease(GLFW_KEY_SPACE);
    }

    private static int ticks(SceneRunner runner, float seconds) {
        return Math.round(seconds / runner.engine().engine().time().fixedDeltaTime());
    }

    @Test
    void aPlayerWhoDoesNothingIsWarnedThenPassed(SceneRunner runner) {
        open(runner);
        choose(runner, "2 players");
        runner.ticks(ticks(runner, Throw2D.WARN_AFTER - 0.5f));
        assertFalse(texts(runner).contains("it is your turn"));
        runner.ticks(ticks(runner, 1));
        assertTrue(texts(runner).contains("Player 1, it is your turn"));

        // An input puts both off
        runner.key(GLFW_KEY_DOWN, 1).frames(3);
        assertFalse(texts(runner).contains("it is your turn"));
        runner.ticks(ticks(runner, Throw2D.PASS_AFTER - 0.5f));
        assertEquals(EThrowPhase.CHOICE, level.phase());
        runner.ticks(ticks(runner, 0.6f));
        assertEquals(EThrowPhase.LANDED, level.phase());
        assertTrue(level.isPassed());
        assertEquals(List.of(0f), level.distances(0));

        // The next player has the whole time, the wait of the aim as that of the choice
        until(runner, EThrowPhase.CHOICE);
        assertEquals(1, level.player());
        runner.ticks(ticks(runner, Throw2D.PASS_AFTER - 0.5f));
        assertEquals(EThrowPhase.CHOICE, level.phase());
        choose(runner, "Light stone");
        runner.ticks(ticks(runner, Throw2D.PASS_AFTER - 0.5f));
        assertEquals(EThrowPhase.AIM, level.phase());
        runner.ticks(ticks(runner, 0.6f));
        assertTrue(level.isPassed());
    }

    @Test
    void aTurnDoesNotPassInAPauseNorInTheFlight(SceneRunner runner) {
        open(runner);
        choose(runner, "1 player");
        runner.ticks(ticks(runner, Throw2D.PASS_AFTER - 1));
        runner.key(GLFW_KEY_ESCAPE, 1).ticks(ticks(runner, Throw2D.PASS_AFTER * 2));
        assertEquals(EThrowPhase.CHOICE, level.phase());
        choose(runner, "Resume");
        runner.ticks(ticks(runner, 1));
        assertEquals(EThrowPhase.CHOICE, level.phase());

        // Lifted without any input of the window
        assertTrue(runner.execute("time pause").isSuccess());
        runner.ticks(ticks(runner, Throw2D.PASS_AFTER * 2));
        assertTrue(runner.execute("time resume").isSuccess());
        runner.ticks(ticks(runner, 1));
        assertEquals(EThrowPhase.CHOICE, level.phase());

        // A flight that a slow motion makes longer than the wait
        choose(runner, "Light stone");
        press(runner, 60);
        assertEquals(EThrowPhase.FLIGHT, level.phase());
        game(runner).setScale(0.01f);
        runner.ticks(ticks(runner, Throw2D.PASS_AFTER + 1));
        assertEquals(EThrowPhase.FLIGHT, level.phase());
        game(runner).setScale(1);
        until(runner, EThrowPhase.LANDED);
        assertFalse(level.isPassed());
    }

    // The first turn whose wind blows to this side
    private void windTo(SceneRunner runner, boolean right) {
        for (int turn = 0; turn < ThrowLevel.ROUNDS * level.playerCount(); ++turn) {
            until(runner, EThrowPhase.CHOICE);
            if (level.wind() > 0 == right)
                return;
            runner.engine().run(level::pass);
            runner.frames(1);
        }
        throw new AssertionError("No wind to this side");
    }

    @Test
    void theCloudsGoWithTheWindSlowerInTheDistance(SceneRunner runner) {
        open(runner);
        choose(runner, "4 players");
        for (boolean right : new boolean[]{true, false}) {
            windTo(runner, right);
            runner.frames(2);
            double far = scene.field().cloudScroll(0).x();
            double near = scene.field().cloudScroll(2).x();
            runner.frames(30);
            far = scene.field().cloudScroll(0).x() - far;
            near = scene.field().cloudScroll(2).x() - near;
            assertEquals(right, far > 0);
            assertEquals(right, near > 0);
            assertTrue(Math.abs(near) > Math.abs(far));
        }

        runner.key(GLFW_KEY_ESCAPE, 1).frames(3);
        double stopped = scene.field().cloudScroll(2).x();
        runner.frames(30);
        assertEquals(stopped, scene.field().cloudScroll(2).x());
    }

    @Test
    void theGroundGoesByInAFarFlightOnly(SceneRunner runner) {
        open(runner);
        choose(runner, "4 players");
        windTo(runner, true);
        choose(runner, "Light stone");
        runner.keyHold(GLFW_KEY_SPACE).ticks(ticks(runner, Throw2D.FULL));
        assertEquals(0, scene.field().groundScroll().x());
        runner.keyRelease(GLFW_KEY_SPACE).frames(5);
        assertEquals(EThrowPhase.FLIGHT, level.phase());
        assertEquals(0, scene.field().groundScroll().x(), "still near the thrower");
        until(runner, EThrowPhase.LANDED);

        // The projectile stays on the screen, the dust of its impact on the ground
        double gone = scene.field().groundScroll().x();
        assertTrue(gone < -5, () -> "gone " + gone);
        assertEquals(ThrowField.WIDTH * 2 / 3, scene.field().screenX(level.x()), 1);
        runner.frames(1);
        assertTrue(scene.field().dustCount() > 0);
        assertEquals(gone, scene.field().dustFrame().x(), 1e-3);
        runner.frames(20);
        assertEquals(gone, scene.field().groundScroll().x());

        until(runner, EThrowPhase.CHOICE);
        runner.frames(1);
        assertEquals(0, scene.field().groundScroll().x());
        assertEquals(0, scene.field().dustFrame().x());
    }

    @Test
    void theWindIsHeardOnTheSideItBlowsTo(SceneRunner runner) {
        open(runner);
        choose(runner, "4 players");
        assertNull(wind());
        for (boolean right : new boolean[]{true, false}) {
            windTo(runner, right);
            choose(runner, "Light stone");
            runner.frames(2);
            assertEquals(ESoundState.PLAYING, wind().state());
            assertEquals(right, wind().pan() > 0);
            assertEquals(Math.abs(level.wind()) / ThrowLevel.MAX_WIND, wind().volume(), 1e-5f);
            press(runner, 10);
            assertEquals(EThrowPhase.FLIGHT, level.phase());
            assertEquals(ESoundState.PLAYING, wind().state());
            until(runner, EThrowPhase.LANDED);
            runner.frames(40);
            assertEquals(ESoundState.ENDED, wind().state());
        }

        // Left while it blows
        until(runner, EThrowPhase.CHOICE);
        choose(runner, "Light stone");
        runner.frames(2);
        ISound left = wind();
        assertEquals(ESoundState.PLAYING, left.state());
        runner.toEmptyScene();
        assertEquals(ESoundState.ENDED, left.state());
    }

    // Under the menu of the pause as under the pause of the console, even when the wind begins in it
    @Test
    void aPauseHoldsTheWind(SceneRunner runner) {
        open(runner);
        choose(runner, "1 player");
        choose(runner, "Light stone");
        runner.frames(2);
        runner.key(GLFW_KEY_ESCAPE, 1).frames(3);
        assertEquals(ESoundState.PAUSED, wind().state());
        choose(runner, "Resume");
        assertEquals(ESoundState.PLAYING, wind().state());
        runner.key(GLFW_KEY_ESCAPE, 1).frames(3);
        choose(runner, "Menu");
        assertEquals(ESoundState.ENDED, wind().state());

        choose(runner, "1 player");
        assertTrue(runner.execute("time pause").isSuccess());
        level.choose(false);
        runner.frames(3);
        assertEquals(EThrowPhase.AIM, level.phase());
        assertEquals(ESoundState.PAUSED, wind().state());
        assertTrue(runner.execute("time resume").isSuccess());
        runner.frames(2);
        assertEquals(ESoundState.PLAYING, wind().state());
    }

    // A sound its batch does not load is only skipped, with a line of DEBUG
    @Test
    void theSoundsOfTheMenusAreLoaded(SceneRunner runner) {
        open(runner);
        for (String sound : new String[]{"menumove", "menuvalidate"})
            assertTrue(runner.engine().resources().getResource(SoundData.class, sound).isLoaded(), sound);
    }

    private ISound wind() {
        return scene.sounds().wind();
    }

    // Player 2 has a gamepad, player 1 the keyboard; unplugged while it charges, the keyboard takes its place
    @Test
    void aGamepadLostInAChargeDoesNotThrow(SceneRunner runner) {
        open(runner);
        GamepadManager gamepads = runner.inputs().getGamepadManager();
        Gamepad gamepad = gamepads.connectVirtual();
        try {
            runner.frames(1);
            gamepads.assignPlayer(gamepad, 1);
            choose(runner, "2 players");
            choose(runner, "Light stone");
            press(runner, 5);
            until(runner, EThrowPhase.CHOICE);
            assertEquals(1, level.player());

            // The keyboard stays with player 1: it chooses nothing
            press(runner, 1);
            assertEquals(EThrowPhase.CHOICE, level.phase());
            gamepad.simulateButton(Gamepad.BUTTON_SOUTH, 1);
            runner.frames(3);
            assertEquals(EThrowPhase.AIM, level.phase());
            gamepad.simulateButton(Gamepad.BUTTON_SOUTH, 1000);
            runner.frames(30);
            assertTrue(level.isCharging());
            gamepads.disconnectVirtual(gamepad);
            runner.frames(3);
            assertEquals(EThrowPhase.AIM, level.phase());
            assertFalse(level.isCharging());
            press(runner, 5);
            until(runner, EThrowPhase.LANDED);
        } finally {
            if (gamepad.isConnected())
                gamepads.disconnectVirtual(gamepad);
            runner.frames(1);
        }
    }

    @Test
    void thePauseOfTheConsoleIsNotLifted(SceneRunner runner) {
        open(runner);
        choose(runner, "1 player");
        assertTrue(runner.execute("time pause").isSuccess());
        runner.key(GLFW_KEY_ESCAPE, 1).frames(2);
        choose(runner, "Resume");
        assertTrue(game(runner).isPaused());
        assertTrue(runner.execute("time resume").isSuccess());
        assertFalse(game(runner).isPaused());
    }

    @Test
    void theMenuOfThePauseGivesEverythingBack(SceneRunner runner) {
        open(runner);
        choose(runner, "2 players");
        runner.key(GLFW_KEY_ESCAPE, 1).frames(2);
        choose(runner, "Menu");
        assertEquals(EThrowPhase.MENU, level.phase());
        assertFalse(game(runner).isPaused());
        // Left in a pause
        choose(runner, "2 players");
        runner.key(GLFW_KEY_ESCAPE, 1).frames(2);
        assertTrue(game(runner).isPaused());
        runner.toEmptyScene();
        assertFalse(game(runner).isPaused());
    }

    @Test
    void theEntryBackLeavesTheScene(SceneRunner runner) {
        open(runner);
        choose(runner, "Back");
        runner.untilLoaded();
        assertInstanceOf(Menu2D.class, runner.scene());
    }

    private static Clock game(SceneRunner runner) {
        return runner.engine().engine().time().game();
    }

    @Test
    void theTextsFollowTheGame(SceneRunner runner) {
        open(runner);
        assertTrue(texts(runner).contains("Throwing contest"));
        choose(runner, "1 player");
        String playing = texts(runner);
        assertTrue(playing.contains("Player 1") && playing.contains("Wind number " + scene.seed()), playing);
        playToTheResult(runner);
        runner.frames(1);
        String result = texts(runner);
        assertTrue(result.contains("Ranking") && result.contains("Record"), result);
    }

    private static String texts(SceneRunner runner) {
        runner.frames(2);
        return runner.execute("gl text").getData().toString();
    }
}
