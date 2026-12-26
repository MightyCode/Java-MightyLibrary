package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.gui.Button;
import io.github.mightycode.mightylib.graphics.gui.ButtonStyle;
import io.github.mightycode.mightylib.graphics.gui.GUIGroup;
import io.github.mightycode.mightylib.graphics.gui.ScrollList;
import io.github.mightycode.mightylib.inputs.EInputState;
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
 * until the mouse moves, a click activates the row under the mouse and Enter the selected one. In a group, Up and Down
 * leave it at its ends and an empty one is skipped. Inputs simulated by the runner, the list updated in their tick.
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

    // ---- In a group ----

    // A button above the list and one below it, in a group with its actions by default
    private static final class Grouped {
        final SceneRunner runner;
        final Scene scene;
        final ButtonStyle style = new ButtonStyle();
        final GUIGroup group;
        final Button above, below;
        final ScrollList list;

        Grouped(SceneRunner runner, Scene scene) {
            this.runner = runner;
            this.scene = scene;
            group = new GUIGroup(scene.context());
            above = group.add(new Button(scene.context(), style).setText("above").setPosition(X, 40f).setSize(WIDTH, 40f));
            list = group.add(new ScrollList(scene.context(), X, Y, WIDTH, HEIGHT, ROW, EngineResources.DEFAULT_FONT, 20f));
            below = group.add(new Button(scene.context(), style).setText("below").setPosition(X, 340f).setSize(WIDTH, 40f));
            list.setItems(items(20));
        }

        void update() {
            runner.frames(1);
            try (Views.Scope ignored = Views.enter(scene)) {
                group.update(0);
                group.display();
            }
        }

        // The activated row is the one of the tick of the press, the key released at the next one
        Integer key(int key) {
            runner.key(key, 1);
            update();
            Integer activated = list.getActivated();
            update();
            return activated;
        }
    }

    private static void withGroup(SceneRunner runner, Consumer<Grouped> test) {
        inScene(runner, scene -> {
            runner.mouse(20f, 460f).frames(2);
            Grouped fixture;
            try (Views.Scope ignored = Views.enter(scene)) {
                fixture = new Grouped(runner, scene);
            }
            try {
                fixture.update();
                test.accept(fixture);
            } finally {
                try (Views.Scope ignored = Views.enter(scene)) {
                    fixture.group.unload();
                    fixture.style.unload();
                }
            }
        });
    }

    @Test
    void inAGroupUpAndDownMoveInTheListThenLeaveIt(SceneRunner runner) {
        withGroup(runner, fixture -> {
            ScrollList list = fixture.list;
            assertSame(fixture.above, fixture.group.selected());
            fixture.key(GLFW_KEY_DOWN);
            assertSame(list, fixture.group.selected());
            assertEquals(0, list.getSelected(), "entered on its selected row");

            fixture.key(GLFW_KEY_DOWN);
            assertEquals(1, list.getSelected());
            assertEquals(1, fixture.key(GLFW_KEY_ENTER));
            assertNull(list.getActivated(), "at one tick only");
            fixture.key(GLFW_KEY_UP);
            fixture.key(GLFW_KEY_UP);
            assertSame(fixture.above, fixture.group.selected(), "left by its first row");
            assertNull(fixture.key(GLFW_KEY_ENTER), "another element validated");

            fixture.key(GLFW_KEY_DOWN);
            try (Views.Scope ignored = Views.enter(fixture.scene)) {
                list.setSelected(19);
            }
            fixture.key(GLFW_KEY_DOWN);
            assertSame(fixture.below, fixture.group.selected(), "left by its last row");
            fixture.key(GLFW_KEY_UP);
            assertSame(list, fixture.group.selected());
            assertEquals(19, list.getSelected());
        });
    }

    @Test
    void inAGroupTheWheelLeavesTheSelectedElementAndAClickActivates(SceneRunner runner) {
        withGroup(runner, fixture -> {
            ScrollList list = fixture.list;
            runner.mouse(TEXT_X, Y + ROW * 1.5f);
            fixture.update();
            assertSame(list, fixture.group.selected());
            assertEquals(1, list.getHovered());

            // The keyboard leaves the list, the mouse still over it
            fixture.key(GLFW_KEY_UP);
            fixture.key(GLFW_KEY_UP);
            assertSame(fixture.above, fixture.group.selected());
            runner.scroll(0f, -1f);
            fixture.update();
            assertEquals(2, list.getFirstVisible(), "scrolled under the mouse");
            assertSame(fixture.above, fixture.group.selected());

            for (EInputState trigger : List.of(EInputState.Pressed, EInputState.Released)) {
                fixture.group.setTrigger(trigger);
                assertEquals(4, clicked(fixture, TEXT_X, 2.5f), trigger.name());
                assertSame(list, fixture.group.selected());
                assertNull(clicked(fixture, X + WIDTH - 2f, 0.5f), "the scroll bar, " + trigger);
                assertEquals(4, list.getSelected());
            }
        });
    }

    // The row activated by a click on this row, at its press or at its release
    private static Integer clicked(Grouped fixture, float x, float row) {
        fixture.runner.click(GLFW_MOUSE_BUTTON_1, x, Y + ROW * row);
        fixture.update();
        Integer atPress = fixture.list.getActivated();
        fixture.update();
        Integer atRelease = fixture.list.getActivated();
        assertTrue(atPress == null || atRelease == null, "activated once");
        return atPress != null ? atPress : atRelease;
    }

    @Test
    void inAGroupAnEmptyListIsSkipped(SceneRunner runner) {
        withGroup(runner, fixture -> {
            fixture.key(GLFW_KEY_DOWN);
            assertSame(fixture.list, fixture.group.selected());
            try (Views.Scope ignored = Views.enter(fixture.scene)) {
                fixture.list.setItems(List.of());
            }
            assertSame(fixture.below, fixture.group.selected(), "emptied: the next element");
            fixture.key(GLFW_KEY_UP);
            assertSame(fixture.above, fixture.group.selected());
            runner.mouse(TEXT_X, Y + 20f);
            fixture.update();
            assertSame(fixture.above, fixture.group.selected(), "not even by the mouse");

            try (Views.Scope ignored = Views.enter(fixture.scene)) {
                fixture.list.setItems(items(2));
            }
            fixture.key(GLFW_KEY_DOWN);
            assertSame(fixture.list, fixture.group.selected());
        });
    }

    @Test
    void inAGroupItsRowIsShownOnlyWhileItIsSelected(SceneRunner runner) {
        withGroup(runner, fixture -> {
            CapturedDrawing away = runner.captureDrawing(fixture.list::display);
            fixture.key(GLFW_KEY_DOWN);
            CapturedDrawing selected = runner.captureDrawing(fixture.list::display);
            assertFalse(ImageComparison.compare(away.image(), selected.image()).matches());
            fixture.key(GLFW_KEY_UP);
            CapturedDrawing left = runner.captureDrawing(fixture.list::display);
            assertTrue(ImageComparison.compare(away.image(), left.image()).matches());
        });
    }
}
