package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.gui.Button;
import io.github.mightycode.mightylib.graphics.gui.ButtonStyle;
import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.gui.GUIGroup;
import io.github.mightycode.mightylib.graphics.gui.TextField;
import io.github.mightycode.mightylib.graphics.gui.ValueSelector;
import io.github.mightycode.mightylib.inputs.EInputState;
import io.github.mightycode.mightylib.inputs.MenuActions;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import static io.github.mightycode.mightylib.test.BatchPictures.inScene;
import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

/**
 * A selector over values in a group: Left, Right and the arrows choose the neighbor value (round the ends or not), a
 * validation or a click between the arrows the next one; a value chosen by the code, the values replaced.
 */
@MightySceneTest(config = SceneRunnerTest.Config.class)
class ValueSelectorGLTest {
    // 300 x 40 from (100, 100): arrows of 40
    private static final float LEFT_ARROW = 120f, MIDDLE = 250f, RIGHT_ARROW = 380f, Y = 120f;

    private static final class Fixture {
        final SceneRunner runner;
        final Scene scene;
        final ButtonStyle style = new ButtonStyle();
        final ButtonStyle arrows = ButtonStyle.textOnly();
        final GUIGroup group;
        final ValueSelector<String> selector;
        final List<String> heard = new ArrayList<>();

        Fixture(SceneRunner runner, Scene scene) {
            this.runner = runner;
            this.scene = scene;
            group = new GUIGroup(scene.context());
            selector = group.add(new ValueSelector<>(scene.context(), style, arrows, List.of("low", "medium", "high"))
                    .setPosition(100, 100).setSize(300, 40).onChange(heard::add));
        }

        void update() {
            runner.frames(1);
            try (Views.Scope ignored = Views.enter(scene)) {
                group.update(0);
                group.display();
            }
        }

        void key(int key) {
            runner.key(key, 1);
            update();
            update();
        }

        void click(float x) {
            runner.click(GLFW_MOUSE_BUTTON_LEFT, x, Y);
            update();
            update();
        }
    }

    private static void withSelector(SceneRunner runner, Consumer<Fixture> test) {
        inScene(runner, scene -> {
            runner.mouse(20f, 400f).frames(2);
            Fixture fixture;
            try (Views.Scope ignored = Views.enter(scene)) {
                fixture = new Fixture(runner, scene);
            }
            try {
                test.accept(fixture);
            } finally {
                try (Views.Scope ignored = Views.enter(scene)) {
                    fixture.group.unload();
                    fixture.style.unload();
                    fixture.arrows.unload();
                }
            }
        });
    }

    @Test
    void aSelectorDisabledByItsListenerChangesOnce(SceneRunner runner) {
        withSelector(runner, fixture -> {
            fixture.selector.onChange(value -> {
                fixture.heard.add(value);
                fixture.selector.setEnabled(false);
            });
            fixture.click(RIGHT_ARROW);
            assertEquals(List.of("medium"), fixture.heard);
        });
    }

    @Test
    void anUpdateAllocatesNothing(SceneRunner runner) {
        withSelector(runner, fixture -> {
            runner.mouse(MIDDLE, Y);
            fixture.update();
            fixture.update();
            Scene scene = fixture.scene;
            try (Views.Scope ignored = Views.enter(scene)) {
                TextField field = fixture.group.add(new TextField(scene.context(), 100, 200, 300, 40,
                        EngineResources.DEFAULT_FONT, 20f));
                fixture.group.add(new Button(scene.context(), fixture.style)).setPosition(100, 260);
                Allocations.assertNoAllocationPerOperation(count -> {
                    for (int i = 0; i < count; ++i)
                        fixture.group.update(0.01f);
                }, 2000);
                assertFalse(field.hasFocus());
            }
        });
    }

    @Test
    void leftAndRightChooseTheNeighborValue(SceneRunner runner) {
        withSelector(runner, fixture -> {
            ValueSelector<String> selector = fixture.selector;
            assertEquals("low", selector.getSelected());
            fixture.key(GLFW_KEY_RIGHT);
            assertEquals("medium", selector.getSelected());
            fixture.key(GLFW_KEY_LEFT);
            fixture.key(GLFW_KEY_LEFT);
            assertEquals("high", selector.getSelected(), "before the first, the last");
            fixture.key(GLFW_KEY_ENTER);
            assertEquals("low", selector.getSelected(), "validated: the next one");
            assertEquals(List.of("medium", "low", "high", "low"), fixture.heard);

            selector.setCanLoop(false);
            fixture.key(GLFW_KEY_LEFT);
            assertEquals("low", selector.getSelected());
            assertTrue(selector.select("high"));
            fixture.key(GLFW_KEY_RIGHT);
            fixture.key(GLFW_KEY_ENTER);
            assertEquals("high", selector.getSelected());
            assertEquals(4, fixture.heard.size(), "neither select nor a move at the end is told");
        });
    }

    @Test
    void theArrowsAndTheMiddleAreClicked(SceneRunner runner) {
        withSelector(runner, fixture -> {
            fixture.click(RIGHT_ARROW);
            assertEquals("medium", fixture.selector.getSelected(), "one step only");
            fixture.click(LEFT_ARROW);
            fixture.click(LEFT_ARROW);
            assertEquals("high", fixture.selector.getSelected());
            fixture.click(MIDDLE);
            assertEquals("low", fixture.selector.getSelected());
            fixture.click(500f);
            assertEquals("low", fixture.selector.getSelected());

            // Validated at the release: an arrow still counts once, and leaves the next validation alone
            fixture.group.setTrigger(EInputState.Released);
            fixture.click(LEFT_ARROW);
            assertEquals("high", fixture.selector.getSelected());
            fixture.click(MIDDLE);
            assertEquals("low", fixture.selector.getSelected());
            fixture.key(GLFW_KEY_ENTER);
            assertEquals("medium", fixture.selector.getSelected());
        });
    }

    @Test
    void theValuesAreReplacedWhileItIsSelected(SceneRunner runner) {
        withSelector(runner, fixture -> {
            ValueSelector<String> selector = fixture.selector;
            assertTrue(selector.select("medium"));
            assertFalse(selector.select("ultra"));
            selector.setValues(List.of("medium", "ultra"));
            assertEquals("medium", selector.getSelected());
            fixture.key(GLFW_KEY_RIGHT);
            assertEquals("ultra", selector.getSelected());
            selector.setValues(List.of("one", "two"));
            assertEquals("one", selector.getSelected(), "gone: the first one");
            assertEquals("one", selector.getSelectedName());
            assertSame(selector, fixture.group.selected());
            assertEquals(EGUIState.HOVERED, selector.state());
            assertEquals(List.of("one", "two"), selector.getValues());
            assertEquals(List.of("ultra"), fixture.heard);

            // A single value stays
            selector.setValues(List.of("one"));
            fixture.key(GLFW_KEY_RIGHT);
            assertEquals(List.of("ultra"), fixture.heard);
            assertThrows(IllegalArgumentException.class, () -> selector.setValues(List.of()));
            assertEquals("one", selector.getSelected());
        });
    }

    @Test
    void theNamesAreThoseGiven(SceneRunner runner) {
        withSelector(runner, fixture -> {
            try (Views.Scope ignored = Views.enter(fixture.scene)) {
                ValueSelector<EDirection> selector = new ValueSelector<>(fixture.scene.context(), fixture.style,
                        fixture.arrows, List.of(EDirection.Left, EDirection.Right));
                assertEquals("Left", selector.getSelectedName());
                selector.setNames(direction -> direction.name().toUpperCase(Locale.ROOT));
                assertEquals("LEFT", selector.getSelectedName());

                // By itself, without group: the click given to its update
                selector.setPosition(100, 200).setSize(300, 40);
                runner.click(GLFW_MOUSE_BUTTON_LEFT, RIGHT_ARROW, 220f).frames(1);
                selector.update(fixture.scene.context().getInputManager(), MenuActions.CLICK);
                assertEquals("RIGHT", selector.getSelectedName());
                assertTrue(selector.isActivated());
                selector.unload();
            }
        });
    }
}
