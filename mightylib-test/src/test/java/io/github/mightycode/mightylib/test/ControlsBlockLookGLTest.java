package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.gui.Button;
import io.github.mightycode.mightylib.graphics.gui.ButtonStyle;
import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.gui.GUI;
import io.github.mightycode.mightylib.graphics.text.DrawnTexts;
import io.github.mightycode.mightylib.inputs.ControlType;
import io.github.mightycode.mightylib.inputs.Controls;
import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.InputGroup;
import io.github.mightycode.mightylib.inputs.InputScheme;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.screen.ControlsBlock;
import io.github.mightycode.mightylib.scenes.screen.OptionsScreen;
import io.github.mightycode.mightylib.utils.math.color.ColorList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import static io.github.mightycode.mightylib.inputs.inputType.Bindings.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

/** The page of the inputs of a game that changes its texts, its number of cells, its delay and its style. */
@MightySceneTest(config = ControlsBlockLookGLTest.Config.class)
class ControlsBlockLookGLTest {
    private static final InputAction JUMP = InputAction.of("look:jump"), DUCK = InputAction.of("look:duck");
    private static final InputGroup KEYBOARD = InputGroup.of(InputScheme.KEYBOARD_MOUSE);

    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return new EngineConfig().setResourcesFolder(Paths.get("target", "no-game-folder").toString())
                    .addPlugin(new IPlugin() {
                        @Override
                        public String namespace() { return "look"; }

                        @Override
                        public void register(EngineRegistry registry) {
                            registry.inputs().action(JUMP, any(key(GLFW_KEY_KP_1), button(Gamepad.BUTTON_SOUTH)))
                                    .action(DUCK, key(GLFW_KEY_KP_2))
                                    .remappable(JUMP, "Sauter", "Touches").remappable(DUCK, "Se baisser", "Touches")
                                    .slots(3);
                            registry.options().replaceBlock(ControlType.class, (options, look, draft) ->
                                    new ControlsBlock(options, look, draft).setDeviceText("Appareil").setEmptyText("vide")
                                            .setWaitingText("?").setPrompts("Touche", "Bouton").setHelp("changer", "", "")
                                            .setNoGamepadText("Pas de manette").setSharedText("aussi")
                                            .setGroupNames(group -> group.scheme() == null ? "Manettes" : "Clavier")
                                            .setMessages((change, inputs) -> "Fait : " + change.isDone())
                                            .setupPicker(picker -> picker.setSeconds(0.1f).setCancelAction(null)));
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
    private OptionsScreen screen;

    @BeforeEach
    void setUp(SceneRunner runner) {
        this.runner = runner;
        controls = runner.engine().engine().controls();
        runner.start(Stage::new).untilLoaded();
        runner.mouse(2, 2).frames(2);
        runner.key(GLFW_KEY_F9, 1).frames(2);
    }

    @AfterEach
    void tearDown() { controls.resetAll(); }

    private void open(OptionsScreen opened) {
        screen = runner.scene().screens().open(opened.setFirstPage("Touches"));
        runner.frames(2);
    }

    private void press(int... keys) {
        for (int key : keys)
            runner.key(key, 1).frames(2);
    }

    private List<String> texts() {
        runner.frames(2);
        List<String> texts = new ArrayList<>();
        for (DrawnTexts.Entry entry : runner.engine().engine().drawnTexts().last())
            texts.add(entry.text());
        return texts;
    }

    private void assertRead(String expected) {
        List<String> texts = texts();
        assertTrue(texts.stream().anyMatch(text -> text.contains(expected)), expected + " not in " + texts);
    }

    private long cellsOf(String label) {
        return screen.group().elements().stream()
                .filter(element -> element instanceof Button && ((Button) element).label().equals(label)).count();
    }

    @Test
    void theTextsAndTheNumberOfCellsAreThoseOfTheGame() {
        open(new OptionsScreen());
        assertEquals(4, cellsOf("vide"), "three cells for each of the two actions");
        assertRead("Appareil");
        assertRead("Clavier");
        press(GLFW_KEY_DOWN, GLFW_KEY_LEFT);
        List<String> texts = texts();
        assertTrue(texts.stream().anyMatch(text -> text.endsWith(": changer")), texts.toString());

        press(GLFW_KEY_LEFT, GLFW_KEY_ENTER);
        runner.key(GLFW_KEY_K, 1).frames(2);
        assertRead("Fait : true");
        assertEquals("key:K", format(controls.entries(JUMP, KEYBOARD).get(0)));

        press(GLFW_KEY_UP, GLFW_KEY_RIGHT);
        assertRead("Manettes");
        press(GLFW_KEY_DOWN, GLFW_KEY_ENTER);
        assertRead("Pas de manette");
    }

    // Escape is an input like the others for the picker of this game: the delay alone ends it
    @Test
    void theDelayEndsTheWait() {
        open(new OptionsScreen());
        press(GLFW_KEY_DOWN, GLFW_KEY_LEFT, GLFW_KEY_LEFT);
        runner.key(GLFW_KEY_ENTER, 1).frames(1);
        assertTrue(runner.inputs().focus().isHeld());
        assertEquals(1, cellsOf("?"));
        runner.frames(60);
        assertFalse(runner.inputs().focus().isHeld());
        assertEquals(0, cellsOf("?"));
        assertEquals("key:KP_1", format(controls.entries(JUMP, KEYBOARD).get(0)));
    }

    @Test
    void theCellsHaveTheStyleOfTheScreen() {
        ButtonStyle style = ButtonStyle.textOnly().setTextColor(EGUIState.NORMAL, ColorList.Yellow());
        try {
            open(new OptionsScreen().setStyle(style).setFontSize(20));
            int cells = 0;
            for (GUI element : screen.group().elements()) {
                if (element instanceof Button && ((Button) element).label().equals("vide")) {
                    assertSame(style, ((Button) element).style());
                    assertEquals(20, ((Button) element).text().getFontSize());
                    ++cells;
                }
            }
            assertEquals(4, cells);
        } finally {
            runner.scene().screens().closeAll();
            runner.frames(2);
            style.unload();
        }
    }
}
