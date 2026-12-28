package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.inputs.ControlChange;
import io.github.mightycode.mightylib.inputs.Controls;
import io.github.mightycode.mightylib.inputs.EGyroAxis;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.inputs.IPlayerInputs;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.InputAxis;
import io.github.mightycode.mightylib.inputs.InputGroup;
import io.github.mightycode.mightylib.inputs.InputManager;
import io.github.mightycode.mightylib.inputs.InputPlayers;
import io.github.mightycode.mightylib.inputs.InputScheme;
import io.github.mightycode.mightylib.inputs.MenuActions;
import io.github.mightycode.mightylib.inputs.inputType.ActionInput;
import io.github.mightycode.mightylib.inputs.inputType.AxisButtons;
import io.github.mightycode.mightylib.inputs.inputType.AxisGamepad;
import io.github.mightycode.mightylib.inputs.inputType.AxisGamepadGyro;
import io.github.mightycode.mightylib.inputs.inputType.AxisInput;
import io.github.mightycode.mightylib.inputs.inputType.AxisMouse;
import io.github.mightycode.mightylib.inputs.inputType.Bindings;
import io.github.mightycode.mightylib.inputs.inputType.EInputType;
import io.github.mightycode.mightylib.inputs.inputType.IAction;
import io.github.mightycode.mightylib.inputs.inputType.IAxis;
import io.github.mightycode.mightylib.inputs.inputType.InputGamepadAxis;
import io.github.mightycode.mightylib.inputs.inputType.InputGamepadButton;
import io.github.mightycode.mightylib.inputs.inputType.InputSimple;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandCondition;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The inputs of an engine without window: no device, the default bindings of the game, only the simulation reaches
// them (kit, input command, module input of the scripts)
class HeadlessInputsTest {
    private static final InputAction JUMP = InputAction.of("kitinput:jump");
    private static final InputAxis MOVE = InputAxis.of("kitinput:move");
    private static final InputScheme LEFT = InputScheme.of("kitinput:left");
    private static final InputScheme RIGHT = InputScheme.of("kitinput:right");

    // A game with one action and one axis bound to keys (no key is read without window) and the schemes of two players
    private static final class Game implements IPlugin {
        @Override
        public String namespace() {
            return "kitinput";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.inputs()
                    .scheme(LEFT, 0)
                    .scheme(RIGHT, 1)
                    .action(JUMP, new InputSimple(GLFW.GLFW_KEY_SPACE, EInputType.Keyboard))
                    .axis(MOVE, new AxisButtons(new InputSimple(GLFW.GLFW_KEY_LEFT, EInputType.Keyboard),
                            new InputSimple(GLFW.GLFW_KEY_RIGHT, EInputType.Keyboard)));
        }
    }

    private static EngineConfig config() {
        return HeadlessTestEngineTest.config(Paths.get("target", "no-game-folder")).addPlugin(new Game());
    }

    // Each kind of binding reads its own device: none without window, so never pressed, 0, and no exception
    @Test
    void theBindingsOfAbsentDevicesAreNeverPressed() {
        try (TestEngine engine = MightyTest.headless(config()).start()) {
            IInputManager inputs = engine.inputs();
            engine.step();

            List<IAction> actions = Arrays.asList(
                    new InputSimple(GLFW.GLFW_KEY_A, EInputType.Keyboard),
                    new InputSimple(GLFW.GLFW_MOUSE_BUTTON_LEFT, EInputType.Mouse),
                    new InputSimple(GLFW.GLFW_GAMEPAD_BUTTON_A, EInputType.Controller),
                    new InputGamepadButton(GLFW.GLFW_GAMEPAD_BUTTON_A),
                    new InputGamepadAxis(GLFW.GLFW_GAMEPAD_AXIS_LEFT_X, 1));
            for (IAction action : actions) {
                String name = action.getClass().getSimpleName();
                inputs.init(new ActionInput[]{new ActionInput(JUMP, action)});
                assertFalse(inputs.getState(JUMP), name);
                assertFalse(inputs.inputPressed(JUMP), name);
                assertFalse(inputs.inputReleased(JUMP), name);
                assertEquals(0f, inputs.getValue(JUMP), name);
            }

            List<IAxis> axes = Arrays.asList(new AxisMouse(AxisMouse.X), new AxisMouse(AxisMouse.SCROLL_Y),
                    new AxisGamepad(GLFW.GLFW_GAMEPAD_AXIS_LEFT_X), new AxisGamepadGyro(EGyroAxis.YAW, 1f));
            for (IAxis axis : axes) {
                inputs.init(new ActionInput[0], new AxisInput[]{new AxisInput(MOVE, axis)});
                assertEquals(0f, inputs.getAxis(MOVE), axis.getClass().getSimpleName());
            }
        }
    }

    // Pressed at its first tick, held while the simulation lasts, released the tick after
    @Test
    void aPressedActionIsHeldUntilItsRelease() {
        try (TestEngine engine = MightyTest.headless(config()).start()) {
            IInputManager inputs = engine.inputs();
            assertInstanceOf(InputManager.class, inputs);
            assertNull(inputs.getKeyboardManager());
            assertNull(inputs.getMouseManager());
            assertNull(inputs.getGamepadManager());

            engine.step();
            assertFalse(inputs.getState(JUMP));

            engine.hold("jump").step();
            assertTrue(inputs.inputPressed(JUMP));
            assertTrue(inputs.getState(JUMP));
            assertEquals(1f, inputs.getValue(JUMP));

            engine.step(3);
            assertFalse(inputs.inputPressed(JUMP));
            assertTrue(inputs.getState(JUMP));

            engine.release(JUMP).step();
            assertTrue(inputs.inputReleased(JUMP));
            assertFalse(inputs.getState(JUMP));

            // A press of 2 ticks, then nothing
            engine.press(JUMP, 2).step();
            assertTrue(inputs.inputPressed(JUMP));
            engine.step();
            assertTrue(inputs.getState(JUMP));
            assertFalse(inputs.inputPressed(JUMP));
            engine.step();
            assertFalse(inputs.getState(JUMP));

            // The axis without device: 0, its simulated value while it lasts
            assertEquals(0f, inputs.getAxis(MOVE));
            engine.run(() -> inputs.simulateAxis(MOVE, -1f, 1));
            engine.step();
            assertEquals(-1f, inputs.getAxis(MOVE));

            // releaseInputs drops what the test held
            engine.hold(JUMP).step();
            engine.releaseInputs().step();
            assertFalse(inputs.getState(JUMP));
        }
    }

    // The command input without window: actions and axes only, the keyboard and the mouse need a window
    @Test
    void theCommandSimulatesActionsWithoutWindow() {
        try (TestEngine engine = MightyTest.headless(config()).start()) {
            CommandResult list = engine.execute("input list");
            assertTrue(list.isSuccess(), list.getMessage());
            assertTrue(list.getData().getJSONArray("actions").toList().contains(JUMP.toString()));

            CommandResult press = engine.execute("input hold jump");
            assertTrue(press.isSuccess(), press.getMessage());
            engine.step();
            CommandResult state = engine.execute("input state");
            assertTrue(state.isSuccess(), state.getMessage());
            JSONObject data = state.getData();
            assertTrue(data.getJSONArray("actions").toList().contains(JUMP.toString()), data.toString());
            assertFalse(data.has("mouse"));
            assertFalse(data.has("keys"));

            assertTrue(engine.execute("input release jump").isSuccess());
            engine.step();
            assertTrue(engine.execute("input jump 2").isSuccess());
            assertTrue(engine.execute("input axis move 0.5").isSuccess());
            engine.step();
            assertTrue(engine.inputs().inputPressed(JUMP));
            assertEquals(0.5f, engine.inputs().getAxis(MOVE));

            for (String line : Arrays.asList("input key ENTER", "input mouse 10 10", "input click", "input scroll 1",
                    "input text abc")) {
                CommandResult refused = engine.execute(line);
                assertFalse(refused.isSuccess(), line);
                assertTrue(refused.getMessage().contains(CommandCondition.NO_WINDOW), line + ": " + refused.getMessage());
            }
        }
    }

    // Two players on the same action, each with its own simulation; that without player is that of player 0
    @Test
    void eachPlayerHasItsOwnSimulatedActions() {
        try (TestEngine engine = MightyTest.headless(config()).start()) {
            TestPlayer second = engine.player(1);
            engine.hold(JUMP);
            second.press("jump", 1);
            engine.step();
            assertTrue(engine.player(0).inputs().inputPressed(JUMP));
            assertTrue(second.inputs().inputPressed(JUMP));

            engine.step();
            assertTrue(engine.player(0).inputs().getState(JUMP));
            assertTrue(second.inputs().inputReleased(JUMP));
            assertTrue(engine.inputs().getState(JUMP));

            engine.player(0).release(JUMP);
            second.hold(JUMP);
            engine.step();
            assertFalse(engine.player(0).inputs().getState(JUMP));
            assertTrue(second.inputs().getState(JUMP));

            engine.releaseInputs().step();
            assertFalse(second.inputs().getState(JUMP));
            assertThrows(IllegalArgumentException.class, () -> engine.player(-1));
        }
    }

    @Test
    void resetPlayersGivesTheSchemesBack() {
        try (TestEngine engine = MightyTest.headless(config()).start()) {
            InputPlayers players = engine.inputs().players();
            players.assign(LEFT, 1);
            players.unassign(RIGHT);
            engine.resetPlayers();
            assertEquals(0, players.playerOf(LEFT));
            assertEquals(1, players.playerOf(RIGHT));
        }
    }

    // The player is the last word of the command, 0 without it
    @Test
    void theCommandSimulatesAPlayer() {
        try (TestEngine engine = MightyTest.headless(config()).start()) {
            IPlayerInputs first = engine.inputs().player(0);
            IPlayerInputs second = engine.inputs().player(1);

            assertEquals("kitinput:jump pressed from the next tick until -> input release kitinput:jump 1 <-",
                    execute(engine, "input hold jump 1").getMessage());
            execute(engine, "input axis move hold 0.5 1");
            engine.step();
            assertTrue(second.inputPressed(JUMP));
            assertFalse(first.getState(JUMP));
            assertEquals(0.5f, second.getAxis(MOVE));
            assertEquals(0f, first.getAxis(MOVE));

            JSONObject held = execute(engine, "input state").getData().getJSONObject("players");
            assertEquals(List.of(JUMP.toString()), held.getJSONObject("1").getJSONArray("actions").toList());
            assertEquals(List.of(), held.getJSONObject("0").getJSONArray("actions").toList());
            assertEquals(RIGHT.toString(), held.getJSONObject("1").getString("lastDevice"));

            execute(engine, "input release jump 1");
            execute(engine, "input axis move release 1");
            engine.step();
            assertFalse(second.getState(JUMP));
            assertEquals(0f, second.getAxis(MOVE));

            for (String line : Arrays.asList("input press jump 1 1", "input jump 1 1")) {
                execute(engine, line);
                execute(engine, "input axis move -1 1 1");
                engine.step();
                assertTrue(second.inputPressed(JUMP), line);
                assertFalse(first.getState(JUMP), line);
                assertEquals(-1f, second.getAxis(MOVE), line);
                engine.step();
                assertFalse(second.getState(JUMP), line);
            }

            assertFalse(engine.execute("input hold jump -1").isSuccess());
            CommandResult unknown = engine.execute("input hold fly 1");
            assertFalse(unknown.isSuccess());
            assertTrue(unknown.getMessage().contains("Unknown action ->fly<-"), unknown.getMessage());
        }
    }

    @Test
    void theCommandGivesTheSchemesToThePlayers() {
        try (TestEngine engine = MightyTest.headless(config()).start()) {
            JSONObject data = execute(engine, "input players").getData();
            assertEquals(List.of(Map.of("scheme", InputScheme.KEYBOARD_MOUSE.toString(), "player", 0),
                    Map.of("scheme", LEFT.toString(), "player", 0),
                    Map.of("scheme", RIGHT.toString(), "player", 1)), data.getJSONArray("schemes").toList());
            assertTrue(data.getJSONArray("gamepads").isEmpty());

            InputPlayers players = engine.inputs().players();
            assertEquals(3, execute(engine, "input assign left 3").getData().getInt("player"));
            assertEquals(3, players.playerOf(LEFT));
            assertTrue(execute(engine, "input state").getData().getJSONObject("players").has("3"));

            assertTrue(execute(engine, "input assign kitinput:left none").getData().isNull("player"));
            assertEquals(InputPlayers.NO_PLAYER, players.playerOf(LEFT));

            CommandResult unknown = engine.execute("input assign middle 0");
            assertFalse(unknown.isSuccess());
            assertTrue(unknown.getMessage().contains("Unknown scheme ->middle<-"), unknown.getMessage());
            assertFalse(engine.execute("input assign left -1").isSuccess());
        }
    }

    private static CommandResult execute(TestEngine engine, String line) {
        CommandResult result = engine.execute(line);
        assertTrue(result.isSuccess(), line + ": " + result.getMessage());
        return result;
    }

    // A script of an engine without window reads the simulated actions
    @Test
    void aScriptReadsTheActionsWithoutWindow() {
        try (TestEngine engine = MightyTest.headless(config()).start()) {
            assertEquals("false", engine.execute("lua eval input.held('kitinput:jump')").getMessage());

            engine.hold(JUMP).step();
            assertEquals("true", engine.execute("lua eval input.pressed('kitinput:jump')").getMessage());
            engine.step();
            assertEquals("true", engine.execute("lua eval input.held('kitinput:jump')").getMessage());
            assertEquals("false", engine.execute("lua eval input.pressed('kitinput:jump')").getMessage());
        }
    }

    // ---- The inputs the player chooses ----

    private static final InputGroup KEYBOARD = InputGroup.of(InputScheme.KEYBOARD_MOUSE);

    // A game whose player can change the key of the jump
    private static EngineConfig remappable(Path player) {
        return config().setPlayerDataFolder(player.toString()).addPlugin(new IPlugin() {
            @Override
            public String namespace() {
                return "kitcontrols";
            }

            @Override
            public void register(EngineRegistry registry) {
                registry.inputs().remappable(JUMP, "Jump");
            }
        });
    }

    @Test
    void aChoiceReachesTheInputsAndTheNextEngine(@TempDir Path player) {
        try (TestEngine engine = MightyTest.headless(remappable(player)).start()) {
            Controls controls = engine.engine().controls();
            assertEquals("Space", engine.inputs().text(JUMP));
            ControlChange change = controls.choose(JUMP, KEYBOARD, 0, Bindings.key(GLFW.GLFW_KEY_F5));
            assertTrue(change.isDone(), change.toString());
            assertEquals("F5", engine.inputs().text(JUMP));
            assertThrows(IllegalArgumentException.class,
                    () -> controls.choose(MenuActions.VALIDATE, KEYBOARD, 0, Bindings.key(GLFW.GLFW_KEY_F5)));
        }
        try (TestEngine engine = MightyTest.headless(remappable(player)).start()) {
            assertFalse(engine.engine().controls().isDefault(JUMP));
            assertEquals("F5", engine.inputs().text(JUMP));
            engine.engine().controls().resetAll();
            assertEquals("Space", engine.inputs().text(JUMP));
        }
    }

    // The factory of a plugin makes the manager without window too, with no device
    @Test
    void anInjectedFactoryReceivesNoDevice() {
        List<Object> received = new ArrayList<>();
        IPlugin factory = new IPlugin() {
            @Override
            public String namespace() {
                return "kitfactory";
            }

            @Override
            public void register(EngineRegistry registry) {
                registry.services().inputManager((keyboard, mouse, players, inputs, controls) -> {
                    received.add(keyboard);
                    received.add(mouse);
                    received.add(players.gamepads());
                    return new InputManager(keyboard, mouse, players, inputs, controls);
                });
            }
        };

        try (TestEngine engine = MightyTest.headless(config().addPlugin(factory)).start()) {
            assertNotNull(engine.inputs());
            assertEquals(Arrays.asList(null, null, null), received);
            // Its default bindings are those of the game
            assertNotNull(engine.inputs().findAction("jump"));
        }
    }
}
