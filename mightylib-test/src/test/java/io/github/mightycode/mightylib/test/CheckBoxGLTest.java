package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.gui.ButtonStyle;
import io.github.mightycode.mightylib.graphics.gui.CheckBox;
import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.gui.GUIGroup;
import io.github.mightycode.mightylib.graphics.gui.IGUIDrawable;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static io.github.mightycode.mightylib.test.BatchPictures.inScene;
import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

/**
 * Two boxes side by side in a group: a click or a validation switches one, left and right go from one to the other,
 * and the box drawn is that of its state, at the place of the icon of the style.
 */
@MightySceneTest(config = SceneRunnerTest.Config.class)
class CheckBoxGLTest {
    private final List<String> drawn = new ArrayList<>();
    private final List<Boolean> heard = new ArrayList<>();

    private IGUIDrawable drawing(String name) {
        return new IGUIDrawable() {
            @Override
            public void draw(Camera2D camera, float x, float y, float width, float height, EGUIState state) {
                drawn.add(name + " " + Math.round(x) + " " + Math.round(y) + " " + Math.round(width) + " " + state);
            }

            @Override
            public void unload() {
                fail("The drawings are those of the owner");
            }
        };
    }

    private static void update(SceneRunner runner, Scene scene, GUIGroup group) {
        runner.frames(1);
        try (Views.Scope ignored = Views.enter(scene)) {
            group.update(0);
        }
    }

    private static void key(SceneRunner runner, Scene scene, GUIGroup group, int key) {
        runner.key(key, 1);
        update(runner, scene, group);
        update(runner, scene, group);
    }

    @Test
    void aClickOrAValidationSwitchesTheBox(SceneRunner runner) {
        inScene(runner, scene -> {
            runner.mouse(20f, 400f).frames(2);
            ButtonStyle style = new ButtonStyle().setIconSize(20, 20);
            GUIGroup group;
            CheckBox first, second;
            try (Views.Scope ignored = Views.enter(scene)) {
                group = new GUIGroup(scene.context());
                first = group.add(new CheckBox(scene.context(), style, drawing("on"), drawing("off")))
                        .setPosition(100, 100).setSize(150, 28).setLabel("Sound").onChange(heard::add);
                second = group.add(new CheckBox(scene.context(), style, drawing("on"), drawing("off")))
                        .setPosition(300, 100).setSize(150, 28).setChecked(true);
            }

            assertFalse(first.isChecked());
            assertEquals("Sound", first.label());
            key(runner, scene, group, GLFW_KEY_ENTER);
            assertTrue(first.isChecked());
            key(runner, scene, group, GLFW_KEY_RIGHT);
            assertSame(second, group.selected());
            key(runner, scene, group, GLFW_KEY_SPACE);
            assertFalse(second.isChecked());
            runner.click(GLFW_MOUSE_BUTTON_LEFT, 110f, 110f);
            update(runner, scene, group);
            assertFalse(first.isChecked());
            assertEquals(List.of(true, false), heard);
            first.setChecked(true);
            assertEquals(2, heard.size(), "not told by the code");

            update(runner, scene, group);
            try (Views.Scope ignored = Views.enter(scene)) {
                group.display();
                assertEquals(List.of("on 104 104 20 HOVERED", "off 304 104 20 NORMAL"), drawn);
                group.unload();
                style.unload();
            }
        });
    }
}
