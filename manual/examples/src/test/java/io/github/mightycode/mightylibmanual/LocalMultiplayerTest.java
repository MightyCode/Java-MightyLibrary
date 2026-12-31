package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.inputs.Controls;
import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.inputs.GamepadManager;
import io.github.mightycode.mightylib.inputs.InputGroup;
import io.github.mightycode.mightylib.inputs.InputPlayers;
import io.github.mightycode.mightylib.inputs.inputType.Bindings;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.utils.Clock;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_DOWN;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_S;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE;

// The example of the guide about several players: a gamepad and a half of the keyboard join, each one moves its paddle,
// the gamepad lost pauses the game until the other half takes its place, the scene left gives the inputs back
@MightySceneTest(config = LocalMultiplayerTest.Config.class)
class LocalMultiplayerTest {
    public static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return LocalMultiplayer.config().setResourcesFolder(Paths.get("target", "no-game-folder").toString());
        }
    }

    @Test
    void eachPlayerChoosesTheirButtons(SceneRunner runner) {
        Controls controls = runner.engine().engine().controls();
        InputGroup left = InputGroup.gamepad(0), right = InputGroup.gamepad(1);
        assertEquals("Gamepad - Right player", controls.groups(LocalMultiplayer.START).get(3).label());
        try {
            assertTrue(controls.choose(LocalMultiplayer.START, left, 0, Bindings.button(Gamepad.BUTTON_NORTH)).isDone());
            assertFalse(controls.isDefault(LocalMultiplayer.START, left));
            assertTrue(controls.isDefault(LocalMultiplayer.START, right));
        } finally {
            controls.resetAll();
        }
    }

    @Test
    void theyJoinPlayLoseADeviceAndLeave(SceneRunner runner) {
        GamepadManager gamepads = runner.inputs().getGamepadManager();
        InputPlayers players = runner.inputs().players();
        Clock game = runner.engine().engine().time().game();
        runner.start(LocalMultiplayer.Match::new).untilLoaded().frames(1);
        LocalMultiplayer.Match match = (LocalMultiplayer.Match) runner.scene();

        Gamepad gamepad = gamepads.connectVirtual();
        runner.frames(1);
        assertEquals(Gamepad.NO_PLAYER, gamepad.getPlayer());
        gamepad.simulateButton(Gamepad.BUTTON_SOUTH, 1);
        runner.frames(2);
        assertSame(gamepad, match.device(0));
        assertFalse(match.isStarted());
        assertFalse(game.isPaused(), "nobody is lost before the match");
        runner.key(GLFW_KEY_ENTER, 1).frames(2);
        assertEquals(LocalMultiplayer.RIGHT_KEYS, match.device(1));
        assertTrue(match.isStarted());

        runner.key(GLFW_KEY_DOWN, 5).frames(6);
        assertEquals(0, match.paddle(0).y());
        float right = match.paddle(1).y();
        assertTrue(right > 0);
        gamepad.simulateAxis(Gamepad.AXIS_LEFT_Y, 1, 5);
        runner.frames(6);
        float left = match.paddle(0).y();
        assertTrue(left > 0);
        assertEquals(right, match.paddle(1).y());

        gamepads.disconnectVirtual(gamepad);
        runner.frames(2);
        assertTrue(game.isPaused());
        runner.key(GLFW_KEY_DOWN, 5).frames(6);
        assertEquals(right, match.paddle(1).y());
        runner.key(GLFW_KEY_SPACE, 1).frames(2);
        assertEquals(LocalMultiplayer.LEFT_KEYS, match.device(0));
        assertFalse(game.isPaused());
        runner.key(GLFW_KEY_S, 5).frames(6);
        assertTrue(match.paddle(0).y() > left);

        players.unassign(LocalMultiplayer.LEFT_KEYS);
        Gamepad plugged = gamepads.connectVirtual();
        runner.frames(2);
        assertTrue(game.isPaused());
        runner.toEmptyScene();
        assertFalse(game.isPaused());
        assertEquals(0, players.playerOf(LocalMultiplayer.LEFT_KEYS));
        assertEquals(1, players.playerOf(LocalMultiplayer.RIGHT_KEYS));
        assertEquals(0, plugged.getPlayer());
        gamepads.disconnectVirtual(plugged);
        runner.frames(1);
    }

    // Player 1 of the match, the only gamepad is player 0 of what comes next
    @Test
    void theGamepadsAreNumberedFromZeroAtTheEnd(SceneRunner runner) {
        GamepadManager gamepads = runner.inputs().getGamepadManager();
        runner.start(LocalMultiplayer.Match::new).untilLoaded().frames(1);
        Gamepad gamepad = gamepads.connectVirtual();
        runner.frames(1);
        runner.key(GLFW_KEY_SPACE, 1).frames(2);
        gamepad.simulateButton(Gamepad.BUTTON_SOUTH, 1);
        runner.frames(2);
        assertEquals(1, gamepad.getPlayer());
        runner.toEmptyScene();
        assertEquals(0, gamepad.getPlayer());
        gamepads.disconnectVirtual(gamepad);
        runner.frames(1);
    }
}
