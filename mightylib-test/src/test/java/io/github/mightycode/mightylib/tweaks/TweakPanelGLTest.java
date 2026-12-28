package io.github.mightycode.mightylib.tweaks;

import io.github.mightycode.mightylib.main.EEngineMode;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import org.joml.Vector4i;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_BACKSPACE;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER;
import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_1;

/**
 * The panel of the debug window of the tweaks driven by the mouse and the keyboard of its window, in two zones: a node
 * chosen in the hierarchy, a node folded by its arrow, a section of the inspector folded, the reset of a node, a
 * checkbox clicked, a slider pressed and dragged along its bar, the reset of a value changed, the fields of a vector
 * submitted by Enter, a refused value named in the status line, a button pressed, a monitor read again, the search
 * typed, the scroll bar of each zone dragged, the state found again by a new panel. The panel in the window of the
 * scene of the kit, updated in the tick of the inputs; the entries of a group of the test. Then its own window, filled
 * at any size.
 */
@MightySceneTest(config = TweakPanelGLTest.Config.class)
class TweakPanelGLTest {
    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return new EngineConfig().setResourcesFolder(Paths.get("target", "no-game-folder").toString());
        }
    }

    private static final float WIDTH = 900f, HEIGHT = 680f;

    private static final class Fixture {
        final SceneRunner runner;
        final Scene scene;
        final TweakGroup group;
        final TweakInspectorModel model;
        TweakPanel panel;
        final BoolTweak debug;
        final Vector2Tweak gravity;
        final FloatTweak speed;
        final IntTweak count;
        final int[] ticks = {0};
        final int[] presses = {0};

        Fixture(SceneRunner runner, Scene scene, TweakGroup group, TweakWindowState store) {
            this.runner = runner;
            this.scene = scene;
            this.group = group;
            debug = group.boolValue("debug", false);
            gravity = group.vector2Value("gravity", 0f, -10f);
            speed = group.floatValue("speed", 15f).range(0f, 40f).step(0.5f);
            group.watchInt("ticks", () -> ticks[0]);
            group.button("hit", () -> ++presses[0]);
            count = group.intValue("sub.count", 3);
            model = new TweakInspectorModel(Engine.current());
            model.choose(group.name());
            panel = new TweakPanel(scene.context(), WIDTH, HEIGHT, model, store);
        }

        // One tick with the inputs given before, the panel updated in it
        void update() {
            runner.frames(1);
            try (Views.Scope ignored = Views.enter(scene)) {
                panel.update();
            }
        }

        // Enough ticks for the panel to read the values again
        void refreshed() {
            for (int i = 0; i < 11; ++i)
                update();
        }

        // Released at the next tick: the next click is a new press
        void click(float x, float y) {
            runner.click(GLFW_MOUSE_BUTTON_1, x, y);
            update();
            update();
        }

        String id(String name) {
            return group.name() + "." + name;
        }

        float top(String name) {
            float top = panel.entryTop(id(name));
            assertFalse(Float.isNaN(top), name + " is shown");
            return top;
        }

        float left(String name) {
            return panel.entryLeft(id(name));
        }

        float controlY(String name) {
            return top(name) + TweakPanel.CONTROL_TOP + TweakPanel.CONTROL_HEIGHT / 2f;
        }

        // The x of this place of the slider of the speed (0 to 1)
        float sliderX(float fraction) {
            float left = left("speed");
            return left + fraction * TweakPanel.SliderBarWidth(panel.inspectorRight() - left);
        }

        void clickReset(String name) {
            click(panel.inspectorRight() - TweakPanel.RESET_WIDTH / 2f, top(name) + 10f);
        }

        // A click on the name of the node in the hierarchy
        void clickNode(String path) {
            float top = panel.nodeTop(path);
            assertFalse(Float.isNaN(top), path + " is shown");
            click(panel.splitX() - 60f, top + TweakPanel.NODE_HEIGHT / 2f);
        }
    }

    private static void withPanel(SceneRunner runner, Consumer<Fixture> test) {
        withPanel(runner, null, test);
    }

    private static void withPanel(SceneRunner runner, TweakWindowState store, Consumer<Fixture> test) {
        runner.frames(1);
        Scene scene = runner.scene();
        Fixture fixture;
        TweakGroup group;
        try (Views.Scope ignored = Views.enter(scene)) {
            group = Tweaks.group("panel");
            fixture = new Fixture(runner, scene, group, store);
        }
        try {
            test.accept(fixture);
        } finally {
            try (Views.Scope ignored = Views.enter(scene)) {
                fixture.panel.unload();
                group.close();
            }
        }
    }

    @Test
    void aCheckboxClickedChangesTheValueAndResetGivesBackTheDefault(SceneRunner runner) {
        withPanel(runner, fixture -> {
            float boxX = fixture.left("debug") + TweakPanel.CONTROL_HEIGHT / 2f;
            fixture.click(boxX, fixture.controlY("debug"));
            assertTrue(fixture.debug.get());
            assertEquals("panel.debug = true", fixture.panel.status());

            // Beside the box: nothing
            fixture.click(boxX + 100f, fixture.controlY("debug"));
            assertTrue(fixture.debug.get());

            fixture.click(boxX, fixture.controlY("debug"));
            assertFalse(fixture.debug.get());
            assertFalse(fixture.debug.isChanged());

            fixture.click(boxX, fixture.controlY("debug"));
            assertTrue(fixture.debug.isChanged());
            fixture.clickReset("debug");
            assertFalse(fixture.debug.isChanged(), "reset by its button");
            assertFalse(fixture.debug.get());
        });
    }

    @Test
    void aSliderPressedAndDraggedGivesTheNearestStep(SceneRunner runner) {
        withPanel(runner, fixture -> {
            float y = fixture.controlY("speed");
            fixture.click(fixture.sliderX(0.25f), y);
            assertEquals(10f, fixture.speed.get(), "pressed at a quarter of the bar");

            // Held and dragged, also beyond the bar and away from it
            fixture.runner.mouse(fixture.sliderX(0.5f), y);
            fixture.runner.mouseHold(GLFW_MOUSE_BUTTON_1);
            fixture.update();
            fixture.runner.mouse(fixture.sliderX(0.34f), y + 200f);
            fixture.update();
            assertEquals(13.5f, fixture.speed.get(), "0.34 x 40 = 13.6: the nearest step of 0.5");
            fixture.runner.mouse(WIDTH + 100f, y);
            fixture.update();
            assertEquals(40f, fixture.speed.get());

            // Released: the mouse moves without changing the value
            fixture.runner.mouseRelease(GLFW_MOUSE_BUTTON_1);
            fixture.update();
            fixture.runner.mouse(fixture.sliderX(0.1f), y);
            fixture.update();
            fixture.update();
            assertEquals(40f, fixture.speed.get());
        });
    }

    @Test
    void aSliderValueCanBeTypedInItsField(SceneRunner runner) {
        withPanel(runner, fixture -> {
            float y = fixture.controlY("speed");
            // The field is right of the bar
            float x = fixture.sliderX(1f) + 40f;
            fixture.click(x, y);
            for (int i = 0; i < 4; ++i) {
                fixture.runner.key(GLFW_KEY_BACKSPACE, 1);
                fixture.update();
                fixture.update();
            }
            fixture.runner.text("7.5");
            fixture.update();
            fixture.runner.key(GLFW_KEY_ENTER, 1);
            fixture.update();
            assertEquals(7.5f, fixture.speed.get());
        });
    }

    @Test
    void theFieldsAreSubmittedByEnterARefusalIsShownAndTheSearchKeepsTheEntries(SceneRunner runner) {
        withPanel(runner, fixture -> {
            float y = fixture.controlY("gravity");
            float x = fixture.left("gravity") + 20f;
            // The first of the two fields of the vector: its text replaced (the field was "0")
            fixture.click(x, y);
            fixture.runner.key(GLFW_KEY_BACKSPACE, 1);
            fixture.update();
            fixture.runner.text("2.5");
            fixture.update();
            fixture.runner.key(GLFW_KEY_ENTER, 1);
            fixture.update();
            assertEquals(2.5f, fixture.gravity.x());
            assertEquals(-10f, fixture.gravity.y());
            assertEquals("panel.gravity = 2.5 -10", fixture.panel.status());

            // A word that is not a number: refused, its reason in the status line, the value kept
            fixture.click(x, y);
            fixture.runner.text("x");
            fixture.update();
            fixture.runner.key(GLFW_KEY_ENTER, 1);
            fixture.update();
            assertEquals(2.5f, fixture.gravity.x());
            assertTrue(fixture.panel.status().startsWith("panel.gravity: "), fixture.panel.status());
            fixture.gravity.reset();

            // The search, at the top: the entries found only
            fixture.click(WIDTH / 2f, TweakPanel.PADDING + TweakPanel.SEARCH_HEIGHT / 2f);
            fixture.runner.text("panel.spe");
            fixture.update();
            assertEquals("panel.spe", fixture.model.search());
            assertEquals(1, fixture.model.entryRows().size());
            assertSame(fixture.speed, fixture.model.entryRows().get(0).entry);
            assertTrue(Float.isNaN(fixture.panel.entryTop("panel.debug")));
        });
    }

    @Test
    void nodesChosenAndFoldedSectionsFoldedAndNodesReset(SceneRunner runner) {
        withPanel(runner, fixture -> {
            assertEquals("panel", fixture.model.shown().path());
            assertFalse(Float.isNaN(fixture.panel.entryTop("panel.sub")), "the section of the sub-node");
            assertEquals(3, fixture.count.get());

            // The section folded by a click on its header: its value goes
            fixture.click(fixture.left("sub") + 40f, fixture.top("sub") + 10f);
            assertTrue(fixture.model.isFolded("panel.sub"));
            assertTrue(Float.isNaN(fixture.panel.entryTop("panel.sub.count")));
            fixture.click(fixture.left("sub") + 40f, fixture.top("sub") + 10f);
            assertFalse(fixture.model.isFolded("panel.sub"));

            // The node of the section chosen in the hierarchy (its parent unfolded by the arrow)
            float panelTop = fixture.panel.nodeTop("panel");
            float arrowX = TweakPanel.PADDING + fixture.model.nodeRows().stream()
                    .filter(row -> row.node.path().equals("panel")).findFirst().orElseThrow().depth
                    * TweakPanel.INDENT + 4f;
            assertTrue(Float.isNaN(fixture.panel.nodeTop("panel.sub")), "folded at first");
            fixture.click(arrowX, panelTop + TweakPanel.NODE_HEIGHT / 2f);
            assertTrue(fixture.model.isUnfolded("panel"));
            assertEquals("panel", fixture.model.shown().path(), "the arrow does not choose");
            fixture.clickNode("panel.sub");
            assertEquals("panel.sub", fixture.model.shown().path());
            assertFalse(Float.isNaN(fixture.panel.entryTop("panel.sub.count")));

            // The values of the node reset by the title
            fixture.count.set(7);
            fixture.debug.set(true);
            fixture.refreshed();
            assertEquals(1, fixture.model.shown().changed());
            fixture.click(fixture.panel.inspectorRight() - TweakPanel.RESET_WIDTH / 2f,
                    TweakPanel.ZONES_TOP + TweakPanel.TITLE_HEIGHT / 2f);
            assertFalse(fixture.count.isChanged());
            assertTrue(fixture.debug.isChanged(), "not under the node");
            assertEquals("panel.sub: 1 value reset", fixture.panel.status());

            // Back to the group: the reset of its section resets the values under it
            fixture.clickNode("panel");
            fixture.count.set(8);
            fixture.refreshed();
            fixture.click(fixture.panel.inspectorRight() - TweakPanel.RESET_WIDTH / 2f, fixture.top("sub") + 10f);
            assertFalse(fixture.count.isChanged());
            assertTrue(fixture.debug.isChanged());
            fixture.debug.reset();
        });
    }

    @Test
    void aZoneWithHiddenRowsHasAScrollBarThatCanBeDragged(SceneRunner runner) {
        withPanel(runner, fixture -> {
            assertFalse(fixture.panel.hasEntriesBar(), "every entry is shown");
            for (int i = 0; i < 40; ++i)
                fixture.group.intValue("more.item" + i, i);
            fixture.refreshed();
            assertTrue(fixture.panel.hasEntriesBar());
            assertEquals(0, fixture.model.firstEntry());

            // Held by the thumb at the top, dragged under the window: the last entry is shown
            float x = fixture.panel.entriesBarX() + TweakPanel.SCROLL_BAR_WIDTH / 2f;
            fixture.runner.mouse(x, fixture.panel.entriesTop() + 5f);
            fixture.runner.mouseHold(GLFW_MOUSE_BUTTON_1);
            fixture.update();
            assertEquals(0, fixture.model.firstEntry(), "held without moving");
            fixture.runner.mouse(x - 200f, HEIGHT + 100f);
            fixture.update();
            assertFalse(Float.isNaN(fixture.panel.entryTop("panel.more.item39")));
            int last = fixture.model.firstEntry();

            // Released: the mouse moves without scrolling
            fixture.runner.mouseRelease(GLFW_MOUSE_BUTTON_1);
            fixture.update();
            fixture.runner.mouse(x, fixture.panel.entriesTop() + 5f);
            fixture.update();
            assertEquals(last, fixture.model.firstEntry());

            // A click on the track brings the thumb there
            fixture.click(x, fixture.panel.entriesTop() + 5f);
            assertEquals(0, fixture.model.firstEntry());

            // The hierarchy has its own
            assertFalse(fixture.panel.hasNodesBar());
            for (int i = 0; i < 40; ++i)
                fixture.group.intValue("node" + i + ".value", i);
            fixture.model.toggleNode("panel");
            fixture.refreshed();
            assertTrue(fixture.panel.hasNodesBar());
            fixture.click(fixture.panel.nodesBarX() + TweakPanel.SCROLL_BAR_WIDTH / 2f,
                    fixture.panel.zonesBottom() - 5f);
            assertEquals(fixture.model.nodeRows().size() - fixture.panel.visibleNodes(), fixture.model.firstNode());
            assertEquals("panel", fixture.model.shown().path(), "the bar does not choose a node");
        });
    }

    @Test
    void thePanelFillsItsWindowAtAnySize(SceneRunner runner) {
        runner.frames(1);
        assertTrue(runner.execute("tweak window").isSuccess());
        TweakWindowView view = EngineTweaks.of(runner.engine().engine()).window();
        try {
            runner.frames(2);
            assertPanelFills(view, TweakWindowView.WIDTH, TweakWindowView.HEIGHT);
            int rows = view.panel().visibleNodes();
            view.panel().model().setSplit(0.5f);

            view.window().getWindow().setSize(1000, 500);
            runner.frames(2);
            assertPanelFills(view, 1000, 500);
            assertTrue(view.panel().visibleNodes() < rows, "fewer rows in a lower window");
            assertEquals(500f, view.panel().splitX(), "the state of the panel is kept");
            assertEquals(1000f, view.panel().entriesBarX() + TweakPanel.SCROLL_BAR_WIDTH, "bar at the right edge");

            // Too small: the panel keeps its smallest size, reduced
            view.window().getWindow().setSize(400, 250);
            runner.frames(2);
            assertEquals(TweakWindowView.MIN_WIDTH, view.panel().width());
            assertEquals(TweakWindowView.MIN_HEIGHT, view.panel().height());
        } finally {
            view.close();
            runner.frames(2);
        }
    }

    // One pixel of the panel by pixel of the window, without borders around it
    private static void assertPanelFills(TweakWindowView view, int width, int height) {
        assertEquals(width, view.panel().width());
        assertEquals(height, view.panel().height());
        assertEquals(new Vector4i(0, 0, width, height),
                view.window().getWindow().getInfo().getImageRect(new Vector4i()));
    }

    @Test
    void aButtonPressedAndAMonitorReadAgain(SceneRunner runner) {
        withPanel(runner, fixture -> {
            fixture.click(fixture.left("hit") + 20f, fixture.top("hit") + 10f);
            assertEquals(1, fixture.presses[0]);
            assertEquals("panel.hit pressed", fixture.panel.status());

            fixture.ticks[0] = 42;
            fixture.refreshed();
            assertEquals("42", ((TweakMonitor) fixture.group.findEntry("ticks")).text());
            assertTrue(fixture.panel.labelOf("panel.ticks").endsWith("42"), fixture.panel.labelOf("panel.ticks"));
        });
    }

    @Test
    void theStateIsFoundAgainByANewPanel(SceneRunner runner) {
        Path folder;
        try {
            folder = Files.createTempDirectory("tweak-window");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        PlayerData data = new PlayerData(folder);
        TweakWindowState store = TweakWindowState.Of(EEngineMode.DEBUG, data);
        withPanel(runner, store, fixture -> {
            fixture.click(fixture.left("sub") + 40f, fixture.top("sub") + 10f);
            assertTrue(fixture.model.isFolded("panel.sub"));

            try (Views.Scope ignored = Views.enter(fixture.scene)) {
                fixture.panel.unload();
                TweakInspectorModel reopened = new TweakInspectorModel(Engine.current());
                TweakWindowState.Of(EEngineMode.DEBUG, data).load(reopened);
                fixture.panel = new TweakPanel(fixture.scene.context(), WIDTH, HEIGHT, reopened, store);
                assertEquals("panel", reopened.shown().path());
                assertTrue(reopened.isFolded("panel.sub"));
                assertTrue(Float.isNaN(fixture.panel.entryTop("panel.sub.count")));
            }
        });
    }
}
