package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.gui.ScrollList;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.inputType.EInputType;
import io.github.mightycode.mightylib.inputs.inputType.InputSimple;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.Scene;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static io.github.mightycode.mightylib.test.BatchPictures.inScene;
import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

/**
 * A scroll list driven by the mouse and the keyboard: the wheel scrolls it under the mouse only, the mouse in the band
 * of a row (moved, or the row brought under it by the wheel) hovers and selects it, a keyboard move hides the hover
 * until the mouse moves, a click activates the row under the mouse and Enter the selected one. Inputs simulated by the runner, the list updated in their tick.
 */
@MightySceneTest(config = ScrollListGLTest.Config.class)
class ScrollListGLTest {
    private static final InputAction CLICK = InputAction.of("scrolllist:click");
    private static final InputAction UP = InputAction.of("scrolllist:up");
    private static final InputAction DOWN = InputAction.of("scrolllist:down");
    private static final InputAction ENTER = InputAction.of("scrolllist:enter");

    // The list: from (100, 100), 300 x 200, rows of 40 (5 visible), 20 items
    private static final float X = 100f, Y = 100f, WIDTH = 300f, HEIGHT = 200f, ROW = 40f;
    // The center of the text of the rows (the scroll bar on the right is not part of them)
    private static final float TEXT_X = X + (WIDTH - 6f) * 0.5f;

    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return new SceneRunnerTest.Config().get().addPlugin(new IPlugin() {
                @Override
                public String namespace() {
                    return "scrolllist";
                }

                @Override
                public void register(EngineRegistry registry) {
                    registry.inputs().action(CLICK, new InputSimple(GLFW_MOUSE_BUTTON_1, EInputType.Mouse));
                    registry.inputs().action(UP, new InputSimple(GLFW_KEY_UP, EInputType.Keyboard));
                    registry.inputs().action(DOWN, new InputSimple(GLFW_KEY_DOWN, EInputType.Keyboard));
                    registry.inputs().action(ENTER, new InputSimple(GLFW_KEY_ENTER, EInputType.Keyboard));
                }
            });
        }
    }

    private static List<String> items(int count) {
        List<String> items = new ArrayList<>();
        for (int i = 0; i < count; ++i)
            items.add("item " + i);
        return items;
    }

    // The test with a list of 20 items in the scene of the runner, unloaded after it
    private static void withList(SceneRunner runner, Consumer<Fixture> test) {
        inScene(runner, scene -> {
            ScrollList list;
            try (Views.Scope ignored = Views.enter(scene)) {
                list = new ScrollList(scene.context(), X, Y, WIDTH, HEIGHT, ROW, EngineResources.DEFAULT_FONT, 20f);
                list.setItems(items(20));
                list.setupKeyboardActions(UP, DOWN, ENTER);
                list.setupActivationActions(CLICK);
            }
            try {
                Fixture fixture = new Fixture(runner, scene, list);
                fixture.update();
                test.accept(fixture);
            } finally {
                try (Views.Scope ignored = Views.enter(scene)) {
                    list.unload();
                }
            }
        });
    }

    private static final class Fixture {
        final SceneRunner runner;
        final Scene scene;
        final ScrollList list;

        Fixture(SceneRunner runner, Scene scene, ScrollList list) {
            this.runner = runner;
            this.scene = scene;
            this.list = list;
        }

        // One tick with the inputs given before, the list updated in it
        void update() {
            runner.frames(1);
            try (Views.Scope ignored = Views.enter(scene)) {
                list.update();
            }
        }

        // The center of the text of this visible row
        void mouseOnRow(int row) {
            runner.mouse(TEXT_X, Y + ROW * (row + 0.5f));
            update();
        }

        Integer activatedByClickOnRow(int row) {
            runner.click(GLFW_MOUSE_BUTTON_1, TEXT_X, Y + ROW * (row + 0.5f));
            update();
            try (Views.Scope ignored = Views.enter(scene)) {
                return list.getActivated();
            }
        }
    }

    @Test
    void theWheelScrollsTheListUnderTheMouseOnly(SceneRunner runner) {
        withList(runner, fixture -> {
            ScrollList list = fixture.list;
            assertEquals(5, list.getVisibleRows());
            assertEquals(0, list.getFirstVisible());

            // Outside the list: nothing
            runner.mouse(50f, 50f).scroll(0f, -1f);
            fixture.update();
            assertEquals(0, list.getFirstVisible(), "wheel outside the list");

            // Down by one notch: two rows
            runner.mouse(TEXT_X, Y + 10f).scroll(0f, -1f);
            fixture.update();
            assertEquals(2, list.getFirstVisible(), "one notch down");

            // Kept within the items: the last row shown at the bottom
            runner.scroll(0f, -20f);
            fixture.update();
            assertEquals(15, list.getFirstVisible(), "far down");
            runner.scroll(0f, 30f);
            fixture.update();
            assertEquals(0, list.getFirstVisible(), "far up");
        });
    }

    @Test
    void theMouseOverARowHoversAndSelectsItUntilAKeyboardMove(SceneRunner runner) {
        withList(runner, fixture -> {
            ScrollList list = fixture.list;
            // New items: the mouse resting on a row is not a choice until it moves
            assertNull(list.getHovered());

            fixture.mouseOnRow(2);
            assertEquals(2, list.getHovered());
            assertEquals(2, list.getSelected());
            assertEquals(2, list.getActive());

            // Scrolled under the mouse: the item brought under it is hovered and selected, as by a move
            runner.scroll(0f, -1f);
            fixture.update();
            assertEquals(2, list.getFirstVisible());
            assertEquals(4, list.getHovered());
            assertEquals(4, list.getSelected());

            // A keyboard move: the hover is hidden, the selection moves on from the row the wheel selected
            runner.key(GLFW_KEY_DOWN, 1);
            fixture.update();
            assertNull(list.getHovered(), "hidden by the keyboard");
            assertEquals(5, list.getSelected());
            assertEquals(5, list.getActive());

            // Until the mouse moves again
            fixture.update();
            assertNull(list.getHovered(), "the mouse did not move");
            fixture.mouseOnRow(0);
            assertEquals(2, list.getHovered());
            assertEquals(2, list.getSelected());

            // Beside the text, in the band of a row (its button): hovered; on the scroll bar: not
            runner.mouse(X + WIDTH - 15f, Y + ROW * 1.5f);
            fixture.update();
            // Scrolled by two: the second visible row is the item 3
            assertEquals(3, list.getHovered(), "in the band of the row");
            runner.mouse(X + WIDTH - 2f, Y + ROW * 1.5f);
            fixture.update();
            assertNull(list.getHovered(), "on the scroll bar");
            assertEquals(3, list.getSelected(), "the selection stays");
        });
    }

    @Test
    void aClickActivatesTheRowUnderTheMouseAndEnterTheSelectedOne(SceneRunner runner) {
        withList(runner, fixture -> {
            ScrollList list = fixture.list;
            assertEquals(3, fixture.activatedByClickOnRow(3));
            assertEquals(3, list.getSelected());

            // No input: nothing activated
            fixture.update();
            try (Views.Scope ignored = Views.enter(fixture.scene)) {
                assertNull(list.getActivated());
            }

            // The keyboard selection activated by Enter (the hover hidden by the move)
            runner.key(GLFW_KEY_UP, 1);
            fixture.update();
            assertEquals(2, list.getSelected());
            runner.key(GLFW_KEY_ENTER, 1);
            fixture.update();
            try (Views.Scope ignored = Views.enter(fixture.scene)) {
                assertEquals(2, list.getActivated());
            }
        });
    }

    @Test
    void theSelectionStaysOnItsItemWhenTheItemsChange(SceneRunner runner) {
        withList(runner, fixture -> {
            ScrollList list = fixture.list;
            try (Views.Scope ignored = Views.enter(fixture.scene)) {
                list.setSelected(12);
            }
            fixture.update();
            assertEquals(12, list.getSelected());
            assertTrue(list.getFirstVisible() <= 12 && 12 < list.getFirstVisible() + 5, "scrolled to show it");

            // The item "item 12" first: still selected
            List<String> changed = items(20);
            changed.add(0, changed.remove(12));
            try (Views.Scope ignored = Views.enter(fixture.scene)) {
                list.setItems(changed);
            }
            fixture.update();
            assertEquals(0, list.getSelected());

            // Gone: the first item
            try (Views.Scope ignored = Views.enter(fixture.scene)) {
                list.setItems(items(3));
            }
            fixture.update();
            assertEquals(0, list.getSelected());
            assertTrue(list.isSelectionAtStart());
        });
    }
}
