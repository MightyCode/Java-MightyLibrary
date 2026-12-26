package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.gui.Button;
import io.github.mightycode.mightylib.graphics.gui.ButtonStyle;
import io.github.mightycode.mightylib.graphics.gui.GUI;
import io.github.mightycode.mightylib.graphics.gui.GUIGroup;
import io.github.mightycode.mightylib.graphics.gui.TextField;
import io.github.mightycode.mightylib.inputs.MenuActions;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.screen.Screen;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

/*
 * The group of a screen, over a scene that has its own: only the screen on top reads the keys, the clicks and the
 * typing; the press that opens or closes does nothing in the next one; going back closes.
 */
@MightySceneTest(config = SceneRunnerTest.Config.class)
class ScreenGroupGLTest {
    // The same places in the scene and in the screens
    private static final float X = 300f, FIRST_Y = 100f, SECOND_Y = 200f, FIELD_Y = 300f, WIDTH = 200f, HEIGHT = 40f;

    // The elements of a group: two buttons then a field
    private static final class Elements {
        final Button first, second;
        final TextField field;
        // Validated since the start, "first" or "second"
        final List<String> done = new ArrayList<>();

        Elements(Scene scene, GUIGroup group) {
            ButtonStyle style = ButtonStyle.textOnly();
            first = group.add(new Button(scene.context(), style)).setText("first");
            first.setPosition(X, FIRST_Y).setSize(WIDTH, HEIGHT);
            second = group.add(new Button(scene.context(), style)).setText("second");
            second.setPosition(X, SECOND_Y).setSize(WIDTH, HEIGHT);
            field = group.add(new TextField(scene.context(), X, FIELD_Y, WIDTH, HEIGHT, EngineResources.DEFAULT_FONT,
                    20f));
        }

        void read(GUI activated) {
            if (activated == first)
                done.add("first");
            else if (activated == second)
                done.add("second");
        }
    }

    private static final class Stage extends Scene {
        GUIGroup group;
        Elements elements;

        @Override
        public void launch(String[] args) {
            group = new GUIGroup(context());
            elements = new Elements(this, group);
        }

        @Override
        public void update() {
            group.update();
            elements.read(group.activated());
        }

        @Override
        public void display() {
            setVirtualScene();
            clear();
            group.display();
            setAndDisplayRealScene();
        }

        @Override
        public void unload() {
            super.unload();
            group.unload();
        }
    }

    private static final class Menu extends Screen {
        private final Scene scene;
        Elements elements;
        int backs;

        Menu(Scene scene) {
            this.scene = scene;
        }

        @Override
        protected void launch() { elements = new Elements(scene, group()); }

        @Override
        protected void update() { elements.read(group().activated()); }

        @Override
        protected void back() {
            ++backs;
            super.back();
        }
    }

    private static Stage started(SceneRunner runner) {
        runner.start(Stage::new).untilLoaded();
        // Out of the elements: the first real position is not a movement of a test
        runner.mouse(10, 10).frames(2);
        return (Stage) runner.scene();
    }

    private static Menu opened(SceneRunner runner, Stage scene) {
        Menu menu = scene.screens().open(new Menu(scene));
        runner.frames(2);
        assertTrue(menu.group().isActive());
        return menu;
    }

    private static void key(SceneRunner runner, int key) {
        runner.key(key, 1).frames(2);
    }

    private static void click(SceneRunner runner, float y) {
        runner.click(GLFW_MOUSE_BUTTON_LEFT, X, y).frames(2);
    }

    @Test
    void theScreenAloneIsDrivenByTheKeysAndTheMouse(SceneRunner runner) {
        Stage scene = started(runner);
        Menu menu = opened(runner, scene);
        key(runner, GLFW_KEY_DOWN);
        key(runner, GLFW_KEY_ENTER);
        click(runner, FIRST_Y);
        assertEquals(List.of("second", "first"), menu.elements.done);
        assertEquals(List.of(), scene.elements.done);
        assertSame(scene.elements.first, scene.group.selected());

        menu.close();
        runner.frames(1);
        key(runner, GLFW_KEY_ENTER);
        assertEquals(List.of("first"), scene.elements.done);
    }

    @Test
    void goingBackClosesUnlessTheScreenSaysOtherwise(SceneRunner runner) {
        Stage scene = started(runner);
        Menu menu = opened(runner, scene);
        menu.setClosesOnBack(false);
        key(runner, GLFW_KEY_ESCAPE);
        assertTrue(menu.isOpen());
        assertEquals(1, menu.backs);

        menu.setClosesOnBack(true);
        key(runner, GLFW_KEY_ESCAPE);
        assertFalse(menu.isOpen());

        // Without group too
        Screen bare = scene.screens().open(new Screen() {});
        runner.frames(2);
        key(runner, GLFW_KEY_ESCAPE);
        assertFalse(bare.isOpen());
    }

    @Test
    void theEscapeThatEndsATypingDoesNotCloseTheScreen(SceneRunner runner) {
        Stage scene = started(runner);
        Menu menu = opened(runner, scene);
        click(runner, FIELD_Y + HEIGHT / 2);
        assertTrue(menu.elements.field.hasFocus());
        runner.text("ab").frames(1);
        assertEquals("ab", menu.elements.field.getText());
        assertEquals("", scene.elements.field.getText());

        key(runner, GLFW_KEY_ESCAPE);
        assertFalse(menu.elements.field.hasFocus());
        assertTrue(menu.isOpen());
        key(runner, GLFW_KEY_ESCAPE);
        assertFalse(menu.isOpen());
    }

    // The typing of a field reads the raw mouse, whatever is over it
    @Test
    void aClickOnAScreenStartsNoTypingUnderIt(SceneRunner runner) {
        Stage scene = started(runner);
        Screen screen = scene.screens().open(new Screen() {});
        runner.frames(2);
        click(runner, FIELD_Y + HEIGHT / 2);
        assertFalse(scene.elements.field.hasFocus());

        screen.close();
        runner.frames(1);
        click(runner, FIELD_Y + HEIGHT / 2);
        assertTrue(scene.elements.field.hasFocus());
    }

    // The game lost the focus of the system while the player typed: the pause has the keys, not the field under it
    @Test
    void aScreenEndsTheTypingUnderIt(SceneRunner runner) {
        Stage scene = started(runner);
        click(runner, FIELD_Y + HEIGHT / 2);
        assertTrue(scene.elements.field.hasFocus());
        Screen screen = scene.screens().open(new Screen() {});
        runner.frames(2);
        assertFalse(scene.elements.field.hasFocus());
        runner.text("ab").frames(1);
        assertEquals("", scene.elements.field.getText());
        scene.elements.field.requestFocus();
        assertFalse(scene.elements.field.hasFocus(), "asked by the scene under a screen");
        key(runner, GLFW_KEY_ESCAPE);
        assertFalse(screen.isOpen());
    }

    @Test
    void theTypingOfAScreenClosedGivesTheInputsBack(SceneRunner runner) {
        Stage scene = started(runner);
        Menu menu = opened(runner, scene);
        click(runner, FIELD_Y + HEIGHT / 2);
        menu.close();
        runner.frames(2);
        assertFalse(scene.inputs().focus().isHeld());
        key(runner, GLFW_KEY_ENTER);
        assertEquals(List.of("first"), scene.elements.done);
    }

    @Test
    void theSelectionIsKeptUnderAnotherScreen(SceneRunner runner) {
        Stage scene = started(runner);
        Menu menu = opened(runner, scene);
        key(runner, GLFW_KEY_DOWN);
        Menu confirmation = opened(runner, scene);
        assertFalse(menu.group().isActive());
        key(runner, GLFW_KEY_DOWN);
        key(runner, GLFW_KEY_DOWN);
        assertSame(menu.elements.second, menu.group().selected());

        // The validation is still held when the first one is on top again
        runner.keyHold(GLFW_KEY_ENTER).frames(1);
        confirmation.close();
        runner.frames(3);
        assertTrue(menu.group().isActive());
        assertSame(menu.elements.second, menu.group().selected());
        runner.keyRelease(GLFW_KEY_ENTER).frames(2);
        assertEquals(List.of(), menu.elements.done);
        key(runner, GLFW_KEY_ENTER);
        assertEquals(List.of("second"), menu.elements.done);
    }

    @Test
    void theClickThatClosesDoesNothingBelow(SceneRunner runner) {
        Stage scene = started(runner);
        Menu menu = scene.screens().open(new Menu(scene));
        runner.frames(2);
        runner.mouse(X, SECOND_Y).mouseHold(GLFW_MOUSE_BUTTON_LEFT).frames(1);
        assertEquals(List.of("second"), menu.elements.done);
        menu.close();
        runner.frames(3);
        runner.mouseRelease(GLFW_MOUSE_BUTTON_LEFT).frames(2);
        assertEquals(List.of(), scene.elements.done);
        click(runner, SECOND_Y);
        assertEquals(List.of("second"), scene.elements.done);
    }

    @Test
    void aScreenOfOnePlayerIgnoresTheOthers(SceneRunner runner) {
        Stage scene = started(runner);
        Menu menu = new Menu(scene);
        menu.setInputs(scene.inputs().player(1));
        scene.screens().open(menu);
        runner.frames(2);
        runner.player(0).press(MenuActions.VALIDATE, 1);
        runner.player(0).press(MenuActions.BACK, 1);
        runner.frames(2);
        assertTrue(menu.isOpen());
        assertEquals(List.of(), menu.elements.done);

        runner.player(1).press(MenuActions.VALIDATE, 1);
        runner.frames(2);
        assertEquals(List.of("first"), menu.elements.done);
        runner.player(1).press(MenuActions.BACK, 1);
        runner.frames(2);
        assertFalse(menu.isOpen());
    }

    @Test
    void theGroupIsReleasedWithItsScreen(SceneRunner runner) {
        assertThrows(IllegalStateException.class, () -> new Screen() {}.group());
        runner.toEmptyScene();
        Map<String, Integer> before = runner.leakSnapshot();
        Stage scene = started(runner);
        opened(runner, scene).close();
        runner.frames(2);
        opened(runner, scene);
        runner.toEmptyScene();
        runner.assertNoLeak(before);
    }
}
