package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.gui.Button;
import io.github.mightycode.mightylib.graphics.gui.GUI;
import io.github.mightycode.mightylib.graphics.text.DrawnTexts;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.options.IOptionValues;
import io.github.mightycode.mightylib.options.Option;
import io.github.mightycode.mightylib.options.OptionDraft;
import io.github.mightycode.mightylib.options.OptionType;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.screen.IOptionBlock;
import io.github.mightycode.mightylib.scenes.screen.IOptionRow;
import io.github.mightycode.mightylib.scenes.screen.OptionWidgetLook;
import io.github.mightycode.mightylib.scenes.screen.OptionsScreen;
import org.joml.Vector2f;
import org.joml.Vector4f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

/** Options of a type shown together, as lines of several elements, in the ready-made screen of the options. */
@MightySceneTest(config = OptionBlocksGLTest.Config.class)
class OptionBlocksGLTest {
    private static class PointsType implements OptionType<Integer> {
        @Override
        public Class<Integer> valueClass() { return Integer.class; }

        @Override
        public Object write(Integer value) { return value; }

        @Override
        public Integer read(Object json) { return (Integer) json; }

        @Override
        public Integer constrain(Integer value, IOptionValues values) { return Math.max(0, value); }
    }

    // Shown by the block of the type it extends
    private static final class MorePointsType extends PointsType {}

    private static final class OtherType extends PointsType {}

    private static Option<Integer> points(String name, PointsType type, String page) {
        return Option.of(Identifier.of("blocks", name.toLowerCase()), type, 5).label(name).page(page);
    }

    private static final Option<Boolean> BEFORE = Option.toggle("blocks:before", false).label("Before").page("Team")
            .description("Above the block");
    private static final Option<Integer> SPEED = points("Speed", new PointsType(), "Team");
    private static final Option<Boolean> AFTER = Option.toggle("blocks:after", false).label("After").page("Team");
    private static final Option<Integer> FORCE = points("Force", new MorePointsType(), "Team");
    private static final Option<Integer> OTHER = points("Other", new OtherType(), "Replaced");
    // In the page: a line of the block without heading, one with; a check box without, one of each heading
    private static final Option<Integer> BARE_POINTS = points("Bare", new PointsType(), "Headings");
    private static final Option<Integer> HEADED_POINTS = points("Headed", new PointsType(), "Headings").heading("Points");
    private static final Option<Boolean> BARE = Option.toggle("blocks:bare_box", false).label("Plain").page("Headings");
    private static final Option<Boolean> UP = Option.toggle("blocks:up", false).label("Up").page("Headings")
            .heading("Moves");
    private static final Option<Boolean> LOOK = Option.toggle("blocks:look", false).label("Look").page("Headings")
            .heading("Views");
    private static final Option<Boolean> DOWN = Option.toggle("blocks:down", false).label("Down").page("Headings")
            .heading("Moves");
    // A block between two rows of the same heading, that ends under another one
    private static final Option<Boolean> FIRST = Option.toggle("blocks:first", false).label("First").page("Between")
            .heading("Fight");
    private static final Option<Integer> BETWEEN = points("Between", new PointsType(), "Between").heading("Fight");
    private static final Option<Boolean> LAST = Option.toggle("blocks:last", false).label("Last").page("Between")
            .heading("Fight");
    private static final Option<Integer> END = points("End", new PointsType(), "Between").heading("Walk");
    private static final int LONG = 20;
    private static final List<Option<Integer>> LINES = lines();

    private static List<Option<Integer>> lines() {
        List<Option<Integer>> lines = new ArrayList<>();
        for (int i = 0; i < LONG; ++i)
            lines.add(points("Line" + i, new PointsType(), "Long"));
        return lines;
    }

    // Its block fails after a row of the screen and one of its own
    private static final class FailingType extends PointsType {}

    private static final Option<Boolean> FINE = Option.toggle("blocks:fine", false).label("Fine").page("Failing");
    private static final Option<Integer> FAILING = points("Failing", new FailingType(), "Failing");

    // Every block made and not unloaded, and the rows of all of them
    private static final List<Points> OPEN = new ArrayList<>();
    private static int openRows, madeRows;
    private static float seconds;

    /** A line by option: its label, one point less, one point more; "Reset" on request, in a third column. */
    private static class Points implements IOptionBlock {
        final List<Option<Integer>> options;
        private final OptionWidgetLook look;
        private final OptionDraft draft;
        private final List<Line> lines = new ArrayList<>();
        // The number of the lines that are blocked, from the first one
        int blocked;
        boolean resettable, changed;

        Points(List<Option<Integer>> options, OptionWidgetLook look, OptionDraft draft) {
            this.options = options;
            this.look = look;
            this.draft = draft;
            OPEN.add(this);
        }

        @Override
        public List<? extends IOptionRow> createRows() {
            lines.clear();
            for (Option<Integer> option : options)
                lines.add(new Line(option));
            return lines;
        }

        @Override
        public void show() {
            for (Line line : lines)
                line.show();
        }

        @Override
        public boolean update(float realSeconds) {
            seconds += realSeconds;
            for (Line line : lines)
                line.update();
            boolean again = changed;
            changed = false;
            return again;
        }

        @Override
        public void setDefaults() { draft.chooseDefaults(options); }

        @Override
        public void unload() {
            assertEquals(0, openRows, "the rows before their block");
            assertTrue(OPEN.remove(this));
        }

        private final class Line implements IOptionRow {
            private final Option<Integer> option;
            private final List<Button> buttons = new ArrayList<>();
            private final Text label;

            Line(Option<Integer> option) {
                this.option = option;
                ++openRows;
                ++madeRows;
                for (String text : resettable ? new String[]{"-", "+", "Reset"} : new String[]{"-", "+"})
                    buttons.add(new Button(look.context(), look.style()).setText(option.label() + text));
                label = new Text();
                label.setReferenceCamera(Views.current().screenCamera2D());
                label.setFontSize(look.fontSize());
            }

            void show() {
                label.setText(option.label() + "=" + draft.get(option));
                for (Button button : buttons)
                    button.setEnabled(lines.indexOf(this) >= blocked);
            }

            void update() {
                for (int i = 0; i < buttons.size(); ++i) {
                    if (buttons.get(i).isActivated())
                        draft.choose(option, i == 2 ? 5 : draft.get(option) + (i == 0 ? -1 : 1));
                }
            }

            @Override
            public List<? extends GUI> elements() { return buttons; }

            @Override
            public float height(float width) { return look.fontSize() * 2; }

            @Override
            public void place(float x, float y, float width, float height) {
                float part = width / 4;
                label.setPosition(new Vector2f(x, y));
                for (int i = 0; i < buttons.size(); ++i)
                    buttons.get(i).setPosition(x + (i + 1) * part, y).setSize(part, height);
            }

            @Override
            public void display() { label.display(); }

            @Override
            public String description(GUI element) {
                return option.label() + " now " + draft.get(option) + ", column " + elements().indexOf(element);
            }

            @Override
            public Object key() { return option; }

            @Override
            public void unload() {
                --openRows;
                label.unload();
            }
        }
    }

    static final class Config implements Supplier<EngineConfig> {
        private static IPlugin plugin(String name, Consumer<EngineRegistry> register) {
            return new IPlugin() {
                @Override
                public String namespace() { return name; }

                @Override
                public void register(EngineRegistry registry) { register.accept(registry); }
            };
        }

        @Override
        public EngineConfig get() {
            return new EngineConfig().setResourcesFolder(Paths.get("target", "no-game-folder").toString())
                    .addPlugin(plugin("blocks", registry -> {
                        registry.options().register(BEFORE).register(SPEED).register(AFTER).register(FORCE)
                                .register(OTHER).register(BARE_POINTS).register(BARE).register(UP).register(LOOK)
                                .register(DOWN).register(HEADED_POINTS)
                                .register(FIRST).register(BETWEEN).register(LAST).register(END)
                                .register(FINE).register(FAILING)
                                .pages("Team", "Long", "Replaced", "Headings")
                                .block(PointsType.class, Points::new)
                                .block(FailingType.class, (options, look, draft) -> new Points(options, look, draft) {
                                    @Override
                                    public List<? extends IOptionRow> createRows() {
                                        throw new IllegalStateException("No row for " + options);
                                    }
                                })
                                .block(OtherType.class, (options, look, draft) -> fail("replaced"));
                        LINES.forEach(line -> registry.options().register(line));
                    }))
                    .addPlugin(plugin("mod", registry -> registry.options().replaceBlock(OtherType.class, Points::new)));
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
    private EngineOptions options;
    private OptionsScreen screen;

    @BeforeEach
    void setUp(SceneRunner runner) {
        this.runner = runner;
        options = runner.engine().engine().options();
        runner.start(Stage::new).untilLoaded();
        runner.mouse(2, 2).frames(2);
        OPEN.clear();
        openRows = madeRows = 0;
    }

    @AfterEach
    void tearDown() { options.resetAll(); }

    private void open(String page) { open(page, new OptionsScreen()); }

    private void open(String page, OptionsScreen opened) {
        screen = runner.scene().screens().open(opened.setFirstPage(page));
        runner.frames(2);
        assertTrue(screen.isLaunched());
    }

    private void press(int... keys) {
        for (int key : keys)
            runner.key(key, 1).frames(2);
    }

    private GUI selected() { return screen.group().selected(); }

    private String selectedLabel() { return assertInstanceOf(Button.class, selected()).label(); }

    private Button button(String label) {
        for (GUI element : screen.group().elements()) {
            if (element instanceof Button && ((Button) element).label().equals(label))
                return (Button) element;
        }
        return fail("No button " + label);
    }

    private List<String> texts() {
        runner.frames(2);
        List<String> texts = new ArrayList<>();
        for (DrawnTexts.Entry entry : runner.engine().engine().drawnTexts().last())
            texts.add(entry.text());
        return texts;
    }

    // ---- Content ----

    // The options of a type and of those that extend it, at the place of the first one
    @Test
    void theOptionsOfATypeAreTogetherAtThePlaceOfTheFirst() {
        open("Team");
        assertEquals(1, OPEN.size());
        assertEquals(List.of(SPEED, FORCE), OPEN.get(0).options);
        List<GUI> elements = screen.group().elements();
        int block = elements.indexOf(button("Speed-"));
        assertSame(button("Force-"), elements.get(block + 2));
        List<String> texts = texts();
        assertTrue(texts.containsAll(List.of("Before", "After", "Speed=5", "Force=5")), texts.toString());
        assertFalse(texts.contains("Speed"), "no widget: " + texts);
        assertTrue(button("Speed-").getY() < button("Force-").getY());
        assertTrue(seconds > 0);
    }

    @Test
    void aModReplacesTheBlockOfTheGame() {
        open("Replaced");
        assertEquals(List.of(OTHER), OPEN.get(0).options);
        assertTrue(texts().contains("Other=5"));
    }

    @Test
    void thePageOfTheOpeningIsTheFirstOneWhenItIsUnknown() {
        open("Long");
        assertEquals("Long", screen.page());
        press(GLFW_KEY_ESCAPE);
        open("Nowhere");
        assertEquals("Team", screen.page());
    }

    // Drawn once each, skipped by the directions; the block, that ends under one, after what has none
    @Test
    void theHeadingsAreReadBetweenTheRows() {
        open("Headings", new OptionsScreen().setFontSize(20));
        List<String> texts = texts();
        texts.retainAll(List.of("Plain", "Bare=5", "Headed=5", "Moves", "Up", "Down", "Views", "Look"));
        assertEquals(List.of("Plain", "Bare=5", "Headed=5", "Moves", "Up", "Down", "Views", "Look"), texts);
        assertTrue(button("Bare-").getY() < button("Headed-").getY());

        press(GLFW_KEY_DOWN);
        assertTrue(selectedLabel().startsWith("Bare"));
        press(GLFW_KEY_DOWN, GLFW_KEY_DOWN);
        press(GLFW_KEY_ENTER);
        assertTrue(options.get(UP));
        press(GLFW_KEY_DOWN, GLFW_KEY_ENTER, GLFW_KEY_DOWN, GLFW_KEY_ENTER);
        assertTrue(options.get(DOWN));
        assertTrue(options.get(LOOK));
        press(GLFW_KEY_DOWN);
        assertEquals("Defaults", selectedLabel());
    }

    // The rows of the block are together: what follows it is not read under its last heading
    @Test
    void aHeadingIsWrittenAgainAfterABlock() {
        open("Between", new OptionsScreen().setFontSize(20));
        List<String> texts = texts();
        texts.retainAll(List.of("Fight", "First", "Between=5", "End=5", "Last"));
        assertEquals(List.of("Fight", "First", "Between=5", "End=5", "Fight", "Last"), texts);
    }

    // A few lines at a time: the heading comes back with the first row under it
    @Test
    void aHeadingIsSeenAgainWithTheRowBelowIt() {
        open("Headings", new OptionsScreen().setFontSize(45));
        press(GLFW_KEY_DOWN, GLFW_KEY_DOWN, GLFW_KEY_DOWN, GLFW_KEY_DOWN, GLFW_KEY_DOWN);
        assertFalse(texts().contains("Moves"), texts().toString());
        press(GLFW_KEY_UP, GLFW_KEY_UP);
        assertTrue(texts().containsAll(List.of("Moves", "Up")), texts().toString());
    }

    // ---- Navigation ----

    @Test
    void theDirectionsKeepTheColumnAndTheSidesStayInTheRow() {
        open("Team");
        GUI before = selected();
        press(GLFW_KEY_DOWN);
        String first = selectedLabel();
        assertTrue(first.startsWith("Speed"), first);
        press(GLFW_KEY_LEFT, GLFW_KEY_LEFT);
        assertEquals("Speed-", selectedLabel());
        press(GLFW_KEY_RIGHT, GLFW_KEY_RIGHT);
        assertEquals("Speed+", selectedLabel());
        press(GLFW_KEY_DOWN);
        assertEquals("Force+", selectedLabel());
        press(GLFW_KEY_LEFT, GLFW_KEY_UP);
        assertEquals("Speed-", selectedLabel());
        press(GLFW_KEY_UP);
        assertSame(before, selected());

        press(GLFW_KEY_DOWN, GLFW_KEY_DOWN, GLFW_KEY_DOWN, GLFW_KEY_DOWN);
        assertEquals("Defaults", selectedLabel());
        press(GLFW_KEY_UP, GLFW_KEY_UP);
        assertTrue(selectedLabel().startsWith("Force"));
    }

    @Test
    void aRowWithoutAnyElementEnabledIsSkipped() {
        open("Team");
        GUI before = selected();
        OPEN.get(0).blocked = 1;
        OPEN.get(0).changed = true;
        runner.frames(2);
        assertSame(before.getClass(), selected().getClass());
        press(GLFW_KEY_DOWN);
        assertTrue(selectedLabel().startsWith("Force"), selectedLabel());
        press(GLFW_KEY_UP);
        assertSame(before.getClass(), selected().getClass());
    }

    @Test
    void aLongBlockScrolls() {
        open("Long");
        assertFalse(texts().contains("Line" + (LONG - 1) + "=5"));
        press(GLFW_KEY_RIGHT);
        for (int i = 1; i < LONG; ++i)
            press(GLFW_KEY_DOWN);
        assertEquals("Line" + (LONG - 1) + "+", selectedLabel());
        List<String> texts = texts();
        assertTrue(texts.contains("Line" + (LONG - 1) + "=5"), texts.toString());
        assertFalse(texts.contains("Line0=5"), texts.toString());
        press(GLFW_KEY_DOWN);
        assertEquals("Defaults", selectedLabel());
    }

    // ---- Values ----

    @Test
    void aBlockChangesItsOptionsAndSaysWhatItWants() {
        open("Team");
        assertTrue(texts().contains("Above the block"));
        press(GLFW_KEY_DOWN, GLFW_KEY_RIGHT);
        assertTrue(texts().contains("Speed now 5, column 1"));
        press(GLFW_KEY_ENTER);
        assertEquals(6, options.get(SPEED));
        List<String> texts = texts();
        assertTrue(texts.containsAll(List.of("Speed=6", "Speed now 6, column 1")), texts.toString());

        options.set(FORCE, 9);
        assertTrue(texts().contains("Force=9"));
        Vector4f bounds = new Vector4f();
        button("Force-").bounds(bounds);
        runner.click(GLFW_MOUSE_BUTTON_LEFT, (bounds.x + bounds.z) / 2, (bounds.y + bounds.w) / 2).frames(2);
        assertEquals(8, options.get(FORCE));
        assertEquals("Force-", selectedLabel());
    }

    @Test
    void theDefaultsOfThePageAreThoseOfTheBlockToo() {
        options.set(BEFORE, true);
        options.set(FORCE, 9);
        options.set(LINES.get(0), 9);
        open("Team");
        press(GLFW_KEY_UP, GLFW_KEY_UP);
        screen.group().select(button("Defaults"));
        press(GLFW_KEY_ENTER, GLFW_KEY_UP, GLFW_KEY_ENTER);
        assertEquals(5, options.get(FORCE));
        assertFalse(options.get(BEFORE));
        assertEquals(9, options.get(LINES.get(0)), "another page");
        assertTrue(texts().contains("Force=5"));
    }

    // ---- Rows made again ----

    @Test
    void theSelectionAndTheScrollSurviveOtherRows() {
        open("Long");
        press(GLFW_KEY_RIGHT);
        for (int i = 1; i < LONG; ++i)
            press(GLFW_KEY_DOWN);
        for (int i = 0; i < 4; ++i)
            press(GLFW_KEY_UP);
        List<String> texts = texts();
        assertEquals("Line" + (LONG - 5) + "+", selectedLabel());

        OPEN.get(0).resettable = true;
        OPEN.get(0).changed = true;
        runner.frames(2);
        assertEquals(2 * LONG, madeRows);
        assertEquals(LONG, openRows);
        assertEquals("Line" + (LONG - 5) + "+", selectedLabel());
        texts.removeIf(text -> !text.contains("="));
        assertTrue(texts().containsAll(texts), "scrolled: " + texts());

        // The column is gone: the nearest one
        press(GLFW_KEY_RIGHT);
        assertEquals("Line" + (LONG - 5) + "Reset", selectedLabel());
        OPEN.get(0).resettable = false;
        OPEN.get(0).changed = true;
        runner.frames(2);
        assertEquals("Line" + (LONG - 5) + "+", selectedLabel());
    }

    // The rows made before the failure are in no group yet
    @Test
    void aPageThatFailsLeavesNothing() {
        open("Team");
        press(GLFW_KEY_ESCAPE);
        runner.frames(2);
        Map<String, Integer> before = runner.leakSnapshot();
        open("Between");
        screen.group().select(button("Failing"));
        runner.frames(1);
        assertThrows(IllegalStateException.class, () -> press(GLFW_KEY_ENTER));
        runner.scene().screens().closeAll();
        runner.frames(2);
        runner.assertNoLeak(before);
    }

    @Test
    void everythingIsUnloadedWithThePage() {
        open("Team");
        Points team = OPEN.get(0);
        press(GLFW_KEY_PAGE_DOWN);
        assertEquals("Long", screen.page());
        assertEquals(1, OPEN.size());
        assertNotSame(team, OPEN.get(0));
        assertEquals(LONG, openRows);
        press(GLFW_KEY_ESCAPE);
        runner.frames(2);
        assertTrue(OPEN.isEmpty());
        assertEquals(0, openRows);
        Map<String, Integer> before = runner.leakSnapshot();

        open("Team");
        press(GLFW_KEY_PAGE_DOWN, GLFW_KEY_PAGE_UP, GLFW_KEY_ESCAPE);
        runner.frames(2);
        runner.assertNoLeak(before);
    }
}
