package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.gui.Button;
import io.github.mightycode.mightylib.graphics.gui.GUI;
import io.github.mightycode.mightylib.graphics.gui.ValueSelector;
import io.github.mightycode.mightylib.inputs.Controls;
import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.inputs.GamepadManager;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.InputGroup;
import io.github.mightycode.mightylib.inputs.inputType.Bindings;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.screen.OptionsScreen;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import static io.github.mightycode.mightylib.inputs.inputType.Bindings.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

/** The buttons of each player in the ready-made screen of the options, for a game that gives each their own. */
@MightySceneTest(config = ControlsBlockPlayersGLTest.Config.class)
class ControlsBlockPlayersGLTest {
    private static final InputAction JUMP = InputAction.of("duel:jump"), HIT = InputAction.of("duel:hit");
    private static final InputGroup LEFT = InputGroup.gamepad(0), RIGHT = InputGroup.gamepad(1);

    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return new EngineConfig().setResourcesFolder(Paths.get("target", "no-game-folder").toString())
                    .addPlugin(new IPlugin() {
                        @Override
                        public String namespace() { return "duel"; }

                        @Override
                        public void register(EngineRegistry registry) {
                            registry.inputs().gamepad(0, "Left player").gamepad(1, "Right player")
                                    .action(JUMP, any(key(GLFW_KEY_F1), button(Gamepad.BUTTON_SOUTH)))
                                    .action(HIT, any(key(GLFW_KEY_F2), button(Gamepad.BUTTON_NORTH)))
                                    .remappable(JUMP, "Jump").remappable(HIT, "Hit");
                        }
                    });
        }
    }

    private static final class Stage extends Scene {
        @Override
        public void display() {
            setVirtualScene();
            clear();
            setAndDisplayRealScene();
        }
    }

    private SceneRunner runner;
    private Controls controls;
    private GamepadManager gamepads;
    private Gamepad gamepad;
    private OptionsScreen screen;

    @BeforeEach
    void setUp(SceneRunner runner) {
        this.runner = runner;
        controls = runner.engine().engine().controls();
        runner.start(Stage::new).untilLoaded();
        runner.mouse(2, 2).frames(2);
        gamepads = runner.engine().engine().contexts().getGamepadManager();
        gamepad = gamepads.connectVirtual();
        runner.frames(2);
        gamepads.assignPlayer(gamepad, 0);
    }

    @AfterEach
    void tearDown() {
        gamepads.disconnectVirtual(gamepad);
        runner.engine().engine().options().resetAll();
        runner.frames(1);
    }

    private void press(int... keys) {
        for (int key : keys)
            runner.key(key, 1).frames(2);
    }

    private void open() {
        screen = runner.scene().screens().open(new OptionsScreen().setFirstPage("Controls"));
        runner.frames(2);
    }

    private ValueSelector<?> selector() {
        return (ValueSelector<?>) screen.group().elements().stream().filter(ValueSelector.class::isInstance).findFirst()
                .orElseThrow();
    }

    private Button cell(String text) {
        for (GUI element : screen.group().elements()) {
            if (element instanceof Button && ((Button) element).label().equals(text))
                return (Button) element;
        }
        return fail("No cell " + text);
    }

    private List<String> inputs(InputAction action, InputGroup group) {
        return controls.entries(action, group).stream().map(Bindings::format).collect(Collectors.toList());
    }

    @Test
    void eachPlayerHasTheirDevice() {
        press(GLFW_KEY_F9);
        open();
        ValueSelector<?> selector = selector();
        assertEquals("Keyboard and mouse", selector.getSelectedName());
        screen.group().select(selector);
        press(GLFW_KEY_RIGHT);
        assertEquals("Left player", selector().getSelectedName());
        press(GLFW_KEY_RIGHT);
        assertEquals("Right player", selector().getSelectedName());

        // Any gamepad answers, here that of the left player
        screen.group().select(cell(runner.inputs().names().button(Gamepad.BUTTON_SOUTH)));
        runner.frames(1);
        press(GLFW_KEY_ENTER);
        assertTrue(runner.inputs().focus().isHeld());
        gamepad.simulateButton(Gamepad.BUTTON_NORTH, 1);
        runner.frames(3);
        assertEquals(List.of("button:NORTH"), inputs(JUMP, RIGHT));
        assertEquals(List.of("button:SOUTH"), inputs(HIT, RIGHT));
        assertEquals(List.of("button:SOUTH"), inputs(JUMP, LEFT));
        assertEquals("Right player", selector().getSelectedName());
    }

    @Test
    void theGamepadUsedLastShowsItsPlayer() {
        gamepad.simulateButton(Gamepad.BUTTON_LEFT_STICK, 1);
        runner.frames(2);
        open();
        assertEquals("Left player", selector().getSelectedName());
    }
}
