package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.gui.Button;
import io.github.mightycode.mightylib.graphics.gui.CheckBox;
import io.github.mightycode.mightylib.graphics.gui.EOrientation;
import io.github.mightycode.mightylib.graphics.gui.GUI;
import io.github.mightycode.mightylib.graphics.gui.Slider;
import io.github.mightycode.mightylib.graphics.gui.ValueSelector;
import io.github.mightycode.mightylib.graphics.text.DrawnTexts;
import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.inputs.GamepadManager;
import io.github.mightycode.mightylib.inputs.MenuActions;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.options.EngineOptionKeys;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.options.IOptionValues;
import io.github.mightycode.mightylib.options.Option;
import io.github.mightycode.mightylib.options.OptionType;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.screen.ConfirmOptionsScreen;
import io.github.mightycode.mightylib.scenes.screen.IOptionWidget;
import io.github.mightycode.mightylib.scenes.screen.MenuScreen;
import io.github.mightycode.mightylib.scenes.screen.OptionWidgetLook;
import io.github.mightycode.mightylib.scenes.screen.OptionsScreen;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.Logger;
import org.joml.Vector4f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

/** The ready-made screen of the options, with those of the engine and those of a game, by each device alone. */
@MightySceneTest(config = OptionsScreenGLTest.Config.class, sources = HeardSounds.SCREEN_SOUNDS)
class OptionsScreenGLTest {
    private enum EDifficulty { EASY, NORMAL, HARD }

    // A type without any widget
    private static final class NameType implements OptionType<String> {
        @Override
        public Class<String> valueClass() { return String.class; }

        @Override
        public Object write(String value) { return value; }

        @Override
        public String read(Object json) { return json.toString(); }

        @Override
        public String constrain(String value, IOptionValues values) { return value; }
    }

    private static final Option<Boolean> HINTS = Option.toggle("optscreen:hints", true).label("Hints")
            .description("Shows the hints of the levels").page("Game");
    private static final Option<Integer> HINT_DELAY = Option.integer("optscreen:hint_delay", 5, 0, 10)
            .label("Delay of the hints").valueText(value -> value + " s").page("Game")
            .enabledWhen(values -> values.get(HINTS));
    private static final Option<EDifficulty> DIFFICULTY = Option.choice("optscreen:difficulty", EDifficulty.NORMAL)
            .label("Difficulty").page("Game");
    private static final Option<Boolean> SECRET = Option.toggle("optscreen:secret", false).label("Secret")
            .page("Game").hidden();
    private static final Option<String> NAME = Option.of(Identifier.of("optscreen", "name"), new NameType(), "Ada")
            .label("Name").page("Game");
    // A game type, whose widget tells values its type does not allow
    private static final class EvenType implements OptionType<Integer> {
        @Override
        public Class<Integer> valueClass() { return Integer.class; }

        @Override
        public Object write(Integer value) { return value; }

        @Override
        public Integer read(Object json) { return (Integer) json; }

        @Override
        public Integer constrain(Integer value, IOptionValues values) { return value / 2 * 2; }
    }

    private static final class EvenWidget implements IOptionWidget<Integer> {
        private final Slider slider;

        EvenWidget(OptionWidgetLook look, Consumer<Integer> change) {
            slider = new Slider(look.context(), look.sliderStyle(), EOrientation.HORIZONTAL, 0, 10);
            slider.setStep(1).onChange(value -> change.accept((int) value));
        }

        @Override
        public GUI element() { return slider; }

        @Override
        public void place(float x, float y, float width, float height) {
            slider.setPosition(x, y).setSize(width, height);
        }

        @Override
        public void show(Integer value, IOptionValues values) { slider.setValue(value); }
    }

    private static final Option<Integer> EVEN = Option.of(Identifier.of("optscreen", "even"), new EvenType(), 4)
            .label("Even").page("Even");
    // A list of the machine
    private static final List<String> DEVICES = new ArrayList<>(List.of("desk"));
    private static final Option<String> DEVICE = Option.choice("optscreen:device", "desk", values -> DEVICES)
            .label("Device").page("Even");
    private static final Option<Boolean> BURIED = Option.toggle("optscreen:buried", false).page("Buried").hidden();
    // Two options to confirm, a list that depends on one of them, and one written at once
    private static final Option<String> SIZE = Option.choice("optscreen:size", "small", List.of("small", "medium", "large"))
            .label("Size").page("Image").toConfirm();
    private static final Option<String> RATE = Option.choice("optscreen:rate", "60",
            values -> values.get(SIZE).equals("large") ? List.of("30", "60") : List.of("60", "144"))
            .label("Rate").page("Image").toConfirm();
    private static final Option<String> FILTER = Option.choice("optscreen:filter", "none",
            values -> values.get(SIZE).equals("large") ? List.of("none", "sharp") : List.of("none", "soft"))
            .label("Filter").page("Image");
    private static final List<String> EFFECTS = new ArrayList<>();
    // The names of the sounds asked to the service
    private static final List<String> HEARD = new ArrayList<>();
    private static final int LONG = 20;
    private static final List<Option<Boolean>> LINES = lines();

    private static List<Option<Boolean>> lines() {
        List<Option<Boolean>> lines = new ArrayList<>();
        for (int i = 0; i < LONG; ++i)
            lines.add(Option.toggle("optscreen:line_" + i, false).label("Line " + i).page("Long"));
        return lines;
    }

    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return new EngineConfig()
                    .setResourcesFolder(Paths.get("target", "no-game-folder").toString())
                    .addPlugin(new IPlugin() {
                        @Override
                        public String namespace() { return "optscreen"; }

                        @Override
                        public void register(EngineRegistry registry) {
                            registry.options().register(HINTS).register(HINT_DELAY).register(DIFFICULTY)
                                    .register(SECRET).register(NAME).register(BURIED);
                            registry.options().register(EVEN).register(DEVICE)
                                    .widget(EvenType.class, (option, look, change) -> new EvenWidget(look, change));
                            for (Option<Boolean> line : LINES)
                                registry.options().register(line);
                            registry.options()
                                    .register(SIZE, (engine, size) -> EFFECTS.add(size + " "
                                            + engine.options().get(RATE)))
                                    .register(RATE, (engine, rate) -> EFFECTS.add("rate " + rate))
                                    .register(FILTER, (engine, filter) -> EFFECTS.add(filter))
                                    .pages("Game", "Long");
                            HeardSounds.Wrap(registry, sound -> HEARD.add(sound.getDataName()));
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
    private EngineOptions options;
    private OptionsScreen screen;
    private int labelX;

    private OptionsScreen open(SceneRunner runner) {
        return open(runner, new OptionsScreen());
    }

    private OptionsScreen open(SceneRunner runner, OptionsScreen opened) {
        if (this.runner == null) {
            this.runner = runner;
            options = runner.engine().engine().options();
            runner.start(Stage::new).untilLoaded();
            runner.mouse(2, 2).frames(2);
        }
        screen = runner.scene().screens().open(opened);
        runner.frames(2);
        assertTrue(screen.isLaunched());
        return screen;
    }

    private void openAt(SceneRunner runner, String page, OptionsScreen opened) {
        open(runner, opened);
        goTo(page);
    }

    // From tab to tab, and the first row is selected again
    private void goTo(String page) {
        for (int i = 0; i < options.pages().size() && !page.equals(screen.page()); ++i)
            runner.press(MenuActions.NEXT_PAGE, 1).frames(2);
        assertEquals(page, screen.page());
    }

    @AfterEach
    void tearDown() {
        if (options == null)
            return;
        options.resetAll();
        options.confirm();
    }

    private void press(int... keys) {
        for (int key : keys)
            runner.key(key, 1).frames(2);
    }

    private GUI selected() { return screen.group().selected(); }

    private Button button(String label) {
        for (GUI element : screen.group().elements()) {
            if (element instanceof Button && ((Button) element).label().equals(label))
                return (Button) element;
        }
        return fail("No button " + label);
    }

    // What the player reads, in the last complete frame
    private List<String> texts() {
        runner.frames(2);
        List<String> texts = new ArrayList<>();
        for (DrawnTexts.Entry entry : runner.engine().engine().drawnTexts().last())
            texts.add(entry.text());
        return texts;
    }

    private void click(GUI element) {
        Vector4f bounds = new Vector4f();
        element.bounds(bounds);
        runner.click(GLFW_MOUSE_BUTTON_LEFT, (bounds.x + bounds.z) / 2, (bounds.y + bounds.w) / 2).frames(2);
    }

    private boolean isClosed() { return runner.scene().screens().isEmpty(); }

    private MenuScreen question() {
        return assertInstanceOf(MenuScreen.class, runner.scene().screens().top());
    }

    // ---- Content ----

    @Test
    void thePagesOfTheEngineFollowThoseChosenByTheGame(SceneRunner runner) {
        open(runner);
        List<String> pages = new ArrayList<>(options.pages());
        assertEquals(List.of("Game", "Long"), pages.subList(0, 2));
        assertTrue(pages.remove("Buried"), pages.toString());
        assertTrue(pages.contains(EngineOptionKeys.MASTER_VOLUME.page()), pages.toString());
        for (String page : pages) {
            assertEquals(page, screen.page());
            press(GLFW_KEY_PAGE_DOWN);
        }
        assertEquals("Game", screen.page(), "round the end, without the page of hidden options");
    }

    @Test
    void aRowShowsItsLabelItsValueAndItsDescription(SceneRunner runner) {
        open(runner);
        List<String> texts = texts();
        assertTrue(texts.containsAll(List.of("Options", "Game", "Long", "Hints", "Delay of the hints", "5 s",
                "Difficulty", "Shows the hints of the levels")), texts.toString());
        assertFalse(texts.contains("Secret"), texts.toString());

        press(GLFW_KEY_DOWN);
        assertInstanceOf(Slider.class, selected());
        assertFalse(texts().contains("Shows the hints of the levels"));
    }

    @Test
    void anOptionWithoutWidgetShowsItsValueOnly(SceneRunner runner) {
        open(runner);
        assertTrue(texts().containsAll(List.of("Name", "Ada")));
        assertFalse(button("Ada").isEnabled());
        options.set(NAME, "Grace");
        assertTrue(texts().contains("Grace"));
        assertFalse(button("Grace").isEnabled(), "still not to be selected");
    }

    @Test
    void aRowWithoutEffectIsSkipped(SceneRunner runner) {
        open(runner);
        press(GLFW_KEY_ENTER);
        assertFalse(options.get(HINTS));
        press(GLFW_KEY_DOWN);
        assertInstanceOf(ValueSelector.class, selected());
        press(GLFW_KEY_UP, GLFW_KEY_ENTER, GLFW_KEY_DOWN);
        assertInstanceOf(Slider.class, selected());
    }

    // Nothing changed, so no version moved: the widget is told all the same. It writes its value: no text beside it
    @Test
    void aWidgetShowsTheValueKeptAndNotTheOneItTold(SceneRunner runner) {
        openAt(runner, "Even", new OptionsScreen());
        assertFalse(texts().contains("4"));
        press(GLFW_KEY_RIGHT);
        assertEquals(4, options.get(EVEN));
        assertEquals(4, ((Slider) selected()).getCurrentValue());
    }

    // A check box does not take the sides: a tab or a button must not either
    @Test
    void theSidesDoNotLeaveARow(SceneRunner runner) {
        open(runner);
        GUI hints = selected();
        assertInstanceOf(CheckBox.class, hints);
        press(GLFW_KEY_LEFT);
        assertSame(hints, selected());
        press(GLFW_KEY_RIGHT);
        assertSame(hints, selected());
    }

    @Test
    void aValueChangedElsewhereIsShown(SceneRunner runner) {
        open(runner);
        assertTrue(runner.execute("option set optscreen:hint_delay 8").isSuccess());
        assertTrue(texts().contains("8 s"));
        assertTrue(runner.execute("option set optscreen:hints off").isSuccess());
        runner.frames(1);
        assertFalse(((CheckBox) selected()).isChecked());
    }

    @Test
    void thePageGoesBackToItsDefaultsAfterAQuestion(SceneRunner runner) {
        open(runner);
        options.set(HINT_DELAY, 9);
        options.set(DIFFICULTY, EDifficulty.HARD);
        options.set(SECRET, true);
        options.set(LINES.get(0), true);

        click(button("Defaults"));
        assertEquals("Cancel", question().menu().selected().label());
        press(GLFW_KEY_ENTER);
        assertEquals(9, options.get(HINT_DELAY));

        click(button("Defaults"));
        press(GLFW_KEY_UP, GLFW_KEY_ENTER);
        assertSame(screen, runner.scene().screens().top());
        assertEquals(5, options.get(HINT_DELAY));
        assertEquals(EDifficulty.NORMAL, options.get(DIFFICULTY));
        assertTrue(options.get(SECRET), "not on the page");
        assertTrue(options.get(LINES.get(0)), "another page");
        assertTrue(texts().contains("5 s"));
    }

    // The selection goes down to the last row, then to the buttons, and the page follows it
    @Test
    void aLongPageScrolls(SceneRunner runner) {
        open(runner);
        press(GLFW_KEY_PAGE_DOWN);
        assertFalse(texts().contains("Line " + (LONG - 1)));
        for (int i = 1; i < LONG; ++i)
            press(GLFW_KEY_DOWN);
        press(GLFW_KEY_ENTER);
        assertTrue(options.get(LINES.get(LONG - 1)));
        List<String> texts = texts();
        assertTrue(texts.contains("Line " + (LONG - 1)), texts.toString());
        assertFalse(texts.contains("Line 0"), texts.toString());

        press(GLFW_KEY_DOWN);
        assertSame(button("Defaults"), selected());
        press(GLFW_KEY_UP, GLFW_KEY_ENTER);
        assertFalse(options.get(LINES.get(LONG - 1)));
    }

    // Too many pages for the width: what is chosen is seen, with what follows it
    @Test
    void theTabsSlideWhenTheyDoNotFit(SceneRunner runner) {
        open(runner, new OptionsScreen().setFontSize(80));
        assertTrue(button("Game").isVisible());
        press(GLFW_KEY_PAGE_UP);
        assertFalse(button("Game").isVisible());
        assertTrue(button(screen.page()).isVisible());
        press(GLFW_KEY_PAGE_DOWN);
        assertEquals("Game", screen.page());
        assertTrue(button("Game").isVisible());

        // From tab to tab, without choosing them
        press(GLFW_KEY_UP);
        for (int i = 0; i < 10; ++i)
            press(GLFW_KEY_RIGHT);
        assertEquals("Game", screen.page());
        assertFalse(button("Game").isVisible());
        press(GLFW_KEY_ENTER);
        assertSame(button(screen.page()), selected());
        assertNotEquals("Game", screen.page());

        // And all the way back
        for (int i = 0; i < 10; ++i)
            press(GLFW_KEY_LEFT);
        assertSame(button("Game"), selected());
        assertTrue(button("Game").isVisible());
    }

    @Test
    void theMouseGoesToTheTabsThatDoNotFit(SceneRunner runner) {
        open(runner, new OptionsScreen().setFontSize(80));
        List<String> seen = new ArrayList<>(List.of(screen.page()));
        while (texts().contains(">")) {
            clickSide(0.95f);
            assertFalse(seen.contains(screen.page()), seen + " then " + screen.page());
            assertTrue(button(screen.page()).isVisible());
            seen.add(screen.page());
        }
        assertTrue(seen.size() > 1, seen.toString());
        assertTrue(button(lastPage()).isVisible());

        while (texts().contains("<")) {
            String before = screen.page();
            clickSide(0.05f);
            assertNotEquals(before, screen.page());
        }
        assertTrue(button("Game").isVisible());
    }

    private String lastPage() {
        List<String> pages = new ArrayList<>(options.pages());
        pages.remove("Buried");
        return pages.get(pages.size() - 1);
    }

    // At an end of the line of the tabs, inside the margin of the screen
    private void clickSide(float part) {
        Vector4f bounds = new Vector4f();
        button(screen.page()).bounds(bounds);
        float width = runner.scene().screenCamera2D().getViewWidth(), inside = part < 0.5f ? 5 : -5;
        runner.click(GLFW_MOUSE_BUTTON_LEFT, width * part + inside, (bounds.y + bounds.w) / 2).frames(2);
    }

    @Test
    void aListOfTheMachineIsReadAgainWhileTheScreenIsOpen(SceneRunner runner) {
        openAt(runner, "Even", new OptionsScreen());
        ValueSelector<?> selector = null;
        for (GUI element : screen.group().elements()) {
            if (element instanceof ValueSelector)
                selector = (ValueSelector<?>) element;
        }
        assertNotNull(selector);
        assertEquals(List.of("desk"), selector.getValues());
        try {
            DEVICES.add("wall");
            runner.ticks(60).frames(2);
            assertEquals(List.of("desk", "wall"), selector.getValues());
            assertEquals("desk", selector.getSelected());
        } finally {
            DEVICES.remove("wall");
        }
    }

    // ---- Options to confirm ----

    private void openImage(SceneRunner runner) {
        openAt(runner, "Image", new OptionsScreen());
        EFFECTS.clear();
    }

    private void assertChosen(String size, String rate) {
        List<GUI> elements = screen.group().elements();
        List<Object> values = new ArrayList<>();
        for (GUI element : elements) {
            if (element instanceof ValueSelector)
                values.add(((ValueSelector<?>) element).getSelected());
        }
        assertEquals(List.of(size, rate), values.subList(0, 2));
    }

    @Test
    void theValuesToConfirmWaitForApply(SceneRunner runner) {
        openImage(runner);
        assertFalse(button("Apply").isEnabled());
        press(GLFW_KEY_DOWN, GLFW_KEY_RIGHT, GLFW_KEY_UP, GLFW_KEY_RIGHT, GLFW_KEY_RIGHT);
        assertEquals(List.of(), EFFECTS, "going through the sizes changes nothing");
        assertEquals("small", options.get(SIZE));
        assertChosen("large", "60");
        assertTrue(button("Apply").isEnabled());

        // Kept from a page to the other
        press(GLFW_KEY_PAGE_DOWN, GLFW_KEY_PAGE_UP);
        press(GLFW_KEY_DOWN, GLFW_KEY_LEFT);
        assertChosen("large", "30");
        click(button("Apply"));
        assertEquals(List.of("large 30", "rate 30"), EFFECTS, "both values before the first effect");
        assertInstanceOf(ConfirmOptionsScreen.class, runner.scene().screens().top());
        press(GLFW_KEY_UP, GLFW_KEY_ENTER);
        assertEquals(List.of(), options.unconfirmed());
        assertSame(screen, runner.scene().screens().top());
        assertFalse(button("Apply").isEnabled());
        assertChosen("large", "30");
    }

    @Test
    void theEndOfTheDelayGivesTheValuesBack(SceneRunner runner) {
        openImage(runner);
        options.setConfirmationSeconds(1);
        try {
            press(GLFW_KEY_RIGHT);
            click(button("Apply"));
            assertEquals("medium", options.get(SIZE));
            runner.ticks(150).frames(2);
        } finally {
            options.setConfirmationSeconds(EngineOptions.DEFAULT_CONFIRMATION_SECONDS);
        }
        assertSame(screen, runner.scene().screens().top());
        assertEquals("small", options.get(SIZE));
        assertChosen("small", "60");
    }

    @Test
    void whoLeavesIsAskedWhatToDoOfTheValuesThatWait(SceneRunner runner) {
        openImage(runner);
        press(GLFW_KEY_RIGHT, GLFW_KEY_ESCAPE);
        assertEquals(List.of("Apply", "Discard", "Stay"), labels(question()));
        press(GLFW_KEY_UP, GLFW_KEY_ENTER);
        assertSame(screen, runner.scene().screens().top());
        assertChosen("medium", "60");

        click(button("Back"));
        press(GLFW_KEY_DOWN, GLFW_KEY_ENTER);
        runner.frames(1);
        assertTrue(isClosed());
        assertEquals("small", options.get(SIZE));
        assertEquals(List.of(), EFFECTS);

        openImage(runner);
        press(GLFW_KEY_RIGHT, GLFW_KEY_ESCAPE, GLFW_KEY_ENTER);
        assertEquals("medium", options.get(SIZE));
        assertInstanceOf(ConfirmOptionsScreen.class, runner.scene().screens().top());
        press(GLFW_KEY_UP, GLFW_KEY_ENTER);
        assertSame(screen, runner.scene().screens().top(), "still open under the confirmation");
        press(GLFW_KEY_ESCAPE);
        assertTrue(isClosed());
    }

    // The screen closes at the end of the tick: nothing opens over it meanwhile
    @Test
    void noQuestionOpensOverAScreenThatCloses(SceneRunner runner) {
        open(runner);
        screen.group().select(button("Defaults"));
        runner.frames(1);
        runner.press(MenuActions.BACK, 1).press(MenuActions.VALIDATE, 1).frames(3);
        assertTrue(isClosed());
    }

    private static List<String> labels(MenuScreen question) {
        List<String> labels = new ArrayList<>();
        question.menu().entries().forEach(entry -> labels.add(entry.label()));
        return labels;
    }

    @Test
    void thePauseActionAsksToo(SceneRunner runner) {
        openImage(runner);
        press(GLFW_KEY_ESCAPE);
        screen = runner.scene().screens().openPause(new OptionsScreen());
        runner.frames(2);
        goTo("Image");
        press(GLFW_KEY_RIGHT);
        runner.press(MenuActions.PAUSE, 1).frames(2);
        assertEquals(3, question().menu().entries().size());
        press(GLFW_KEY_DOWN, GLFW_KEY_ENTER);
        assertTrue(isClosed());
    }

    @Test
    void theDefaultsWaitForApplyToo(SceneRunner runner) {
        openImage(runner);
        options.set(SIZE, "medium");
        options.set(FILTER, "soft");
        options.confirm();
        EFFECTS.clear();
        click(button("Defaults"));
        press(GLFW_KEY_UP, GLFW_KEY_ENTER);
        assertEquals(List.of("none"), EFFECTS);
        assertEquals("medium", options.get(SIZE));
        assertChosen("small", "60");
        click(button("Apply"));
        assertEquals("small", options.get(SIZE));
    }

    // Sharp is only for the large size, which is not applied yet
    @Test
    void aValueTheOthersMakePossibleWaitsWithThem(SceneRunner runner) {
        openImage(runner);
        press(GLFW_KEY_LEFT, GLFW_KEY_DOWN, GLFW_KEY_DOWN, GLFW_KEY_RIGHT);
        assertEquals(List.of(), EFFECTS);
        assertEquals("none", options.get(FILTER));
        click(button("Apply"));
        assertEquals("sharp", options.get(FILTER));
        assertEquals("large", options.get(SIZE));
    }

    @Test
    void theConfirmationOfTheGame(SceneRunner runner) {
        MenuScreen own = new MenuScreen().setTitle("Mine");
        openAt(runner, "Image", new OptionsScreen().setConfirmScreen(() -> own));
        press(GLFW_KEY_RIGHT);
        click(button("Apply"));
        assertSame(own, runner.scene().screens().top());
    }

    // ---- Devices ----

    @Test
    void theKeyboardAlone(SceneRunner runner) {
        open(runner);
        press(GLFW_KEY_DOWN, GLFW_KEY_RIGHT, GLFW_KEY_RIGHT, GLFW_KEY_DOWN, GLFW_KEY_LEFT);
        assertEquals(7, options.get(HINT_DELAY));
        assertEquals(EDifficulty.EASY, options.get(DIFFICULTY));

        press(GLFW_KEY_UP, GLFW_KEY_UP, GLFW_KEY_UP, GLFW_KEY_RIGHT);
        assertSame(button("Long"), selected());
        assertEquals("Game", screen.page(), "not chosen yet");
        press(GLFW_KEY_ENTER, GLFW_KEY_DOWN, GLFW_KEY_ENTER);
        assertEquals("Long", screen.page());
        assertTrue(options.get(LINES.get(0)));
        press(GLFW_KEY_ESCAPE);
        assertTrue(isClosed());

        // By its button
        open(runner);
        // Apply, without anything to apply, is skipped
        press(GLFW_KEY_DOWN, GLFW_KEY_DOWN, GLFW_KEY_DOWN, GLFW_KEY_RIGHT);
        assertSame(button("Back"), selected());
        press(GLFW_KEY_ENTER);
        assertTrue(isClosed());
    }

    @Test
    void aGamepadAlone(SceneRunner runner) {
        GamepadManager gamepads = runner.engine().engine().contexts().getGamepadManager();
        Gamepad gamepad = gamepads.connectVirtual();
        try {
            open(runner);
            buttons(gamepad, Gamepad.BUTTON_DPAD_DOWN, Gamepad.BUTTON_DPAD_LEFT);
            assertEquals(4, options.get(HINT_DELAY));
            buttons(gamepad, Gamepad.BUTTON_RIGHT_SHOULDER, Gamepad.BUTTON_SOUTH);
            assertEquals("Long", screen.page());
            assertTrue(options.get(LINES.get(0)), "the first row of the page is selected");
            buttons(gamepad, Gamepad.BUTTON_LEFT_SHOULDER);
            assertEquals("Game", screen.page());
            buttons(gamepad, Gamepad.BUTTON_EAST);
            assertTrue(isClosed());
        } finally {
            gamepads.disconnectVirtual(gamepad);
            runner.frames(1);
        }
    }

    private void buttons(Gamepad gamepad, int... pressed) {
        for (int button : pressed) {
            gamepad.simulateButton(button, 1);
            runner.frames(2);
        }
    }

    @Test
    void theMouseAlone(SceneRunner runner) {
        open(runner);
        click(selected());
        assertFalse(options.get(HINTS));

        Vector4f tab = new Vector4f();
        button("Long").bounds(tab);
        runner.mouse((tab.x + tab.z) / 2, (tab.y + tab.w) / 2).frames(2);
        assertSame(button("Long"), selected());
        assertEquals("Game", screen.page(), "under the mouse only");
        click(button("Long"));
        assertEquals("Long", screen.page());

        // Over the rows: the wheel shows the last ones
        runner.mouse((tab.x + tab.z) / 2, tab.w + 100).frames(1);
        for (int i = 0; i < LONG; ++i)
            runner.scroll(0, -1).frames(1);
        assertTrue(texts().contains("Line " + (LONG - 1)));
        click(button("Back"));
        assertTrue(isClosed());
    }

    // Over the label of a row, at the left of its widget; at another place each time, for the mouse to move
    private void pointAtLabel(GUI element) {
        Vector4f bounds = new Vector4f();
        element.bounds(bounds);
        labelX = labelX == 100 ? 110 : 100;
        assertTrue(labelX < bounds.x, "at the left of " + bounds);
        runner.mouse(labelX, (bounds.y + bounds.w) / 2).frames(2);
    }

    private void clickLabel(GUI element) {
        pointAtLabel(element);
        assertSame(element, selected());
        Vector4f bounds = new Vector4f();
        element.bounds(bounds);
        runner.click(GLFW_MOUSE_BUTTON_LEFT, labelX, (bounds.y + bounds.w) / 2).frames(2);
        assertSame(element, selected());
    }

    private <T extends GUI> T widget(Class<T> type) {
        for (GUI element : screen.group().elements()) {
            if (type.isInstance(element))
                return type.cast(element);
        }
        return fail("No " + type.getSimpleName());
    }

    // Its label shows it; a slider clicked there would go to its minimum
    @Test
    void theMouseChoosesARowByItsLabelWithoutChangingIt(SceneRunner runner) {
        open(runner);
        clickLabel(widget(Slider.class));
        assertEquals(5, options.get(HINT_DELAY));
        clickLabel(widget(ValueSelector.class));
        assertEquals(EDifficulty.NORMAL, options.get(DIFFICULTY));
        clickLabel(widget(CheckBox.class));
        assertTrue(options.get(HINTS));

        // Without effect, or read only
        options.set(HINTS, false);
        runner.frames(1);
        pointAtLabel(widget(Slider.class));
        assertSame(widget(CheckBox.class), selected());
        pointAtLabel(button("Ada"));
        assertSame(widget(CheckBox.class), selected());
    }

    @Test
    void theLabelFollowsItsRowWhenThePageScrolls(SceneRunner runner) {
        open(runner);
        goTo("Long");
        GUI first = selected();
        pointAtLabel(first);
        for (int i = 0; i < LONG; ++i)
            runner.scroll(0, -1).frames(1);
        runner.frames(1);
        assertSame(first, selected(), "the mouse is at rest");
        // Another line is where the first one was
        runner.mouse(labelX + 5, 0).frames(1);
        GUI last = null;
        for (GUI element : screen.group().elements()) {
            if (element instanceof CheckBox)
                last = element;
        }
        clickLabel(last);
        assertFalse(options.get(LINES.get(LONG - 1)));
        press(GLFW_KEY_ENTER);
        assertTrue(options.get(LINES.get(LONG - 1)));
    }

    // ---- Sounds ----

    private void openWithSounds(SceneRunner runner) {
        open(runner, new OptionsScreen().setMoveSound("move").setValidateSound("validate").setBackSound("back"));
        HEARD.clear();
    }

    private void assertHeard(String... expected) {
        assertEquals(List.of(expected), HEARD);
        HEARD.clear();
    }

    @Test
    void theSoundsOfTheScreen(SceneRunner runner) {
        openWithSounds(runner);
        press(GLFW_KEY_DOWN);
        assertHeard("move");
        press(GLFW_KEY_PAGE_DOWN);
        assertHeard("move");
        press(GLFW_KEY_PAGE_UP, GLFW_KEY_UP, GLFW_KEY_RIGHT);
        assertHeard("move", "move", "move");
        assertSame(button("Long"), selected());
        press(GLFW_KEY_ENTER);
        assertHeard("validate");
        assertEquals("Long", screen.page());

        // From a label too, and a click there validates nothing
        goTo("Game");
        HEARD.clear();
        clickLabel(widget(Slider.class));
        assertHeard("move");

        // The mouse comes over the button, then validates it
        click(button("Back"));
        assertHeard("move", "validate");
        assertTrue(isClosed());

        openWithSounds(runner);
        press(GLFW_KEY_ESCAPE);
        assertHeard("back");
        assertTrue(isClosed());
    }

    // What the screen opens itself is heard as it is; the confirmation of the game has its own
    @Test
    void theQuestionsAndTheConfirmationHaveTheSoundsOfTheScreen(SceneRunner runner) {
        openWithSounds(runner);
        goTo("Image");
        press(GLFW_KEY_RIGHT);
        HEARD.clear();
        press(GLFW_KEY_ESCAPE);
        assertHeard("back");
        press(GLFW_KEY_DOWN);
        assertEquals("Discard", question().menu().selected().label());
        assertHeard("move");
        press(GLFW_KEY_ESCAPE);
        assertHeard("back");
        press(GLFW_KEY_ESCAPE, GLFW_KEY_ENTER);
        assertHeard("back", "validate");

        assertInstanceOf(ConfirmOptionsScreen.class, runner.scene().screens().top());
        press(GLFW_KEY_UP, GLFW_KEY_ESCAPE);
        assertHeard("move", "back");
        assertSame(screen, runner.scene().screens().top());

        MenuScreen own = new MenuScreen().setTitle("Mine").add("Keep").add("Undo");
        openAt(runner, "Image", new OptionsScreen().setMoveSound("move").setValidateSound("validate").setBackSound("back")
                .setConfirmScreen(() -> own));
        press(GLFW_KEY_RIGHT);
        click(button("Apply"));
        assertSame(own, runner.scene().screens().top());
        HEARD.clear();
        press(GLFW_KEY_DOWN);
        assertHeard();
    }

    @Test
    void aSoundThatIsNotFoundIsReportedOnce(SceneRunner runner) {
        List<String> warnings = new CopyOnWriteArrayList<>();
        ILogListener listener = entry -> {
            if (entry.level() == ELogLevel.WARNING && entry.message().contains("nowhere"))
                warnings.add(entry.message());
        };
        Logger.AddListener(listener);
        try {
            open(runner, new OptionsScreen().setMoveSound("nowhere").setValidateSound("validate"));
            HEARD.clear();
            press(GLFW_KEY_DOWN, GLFW_KEY_PAGE_DOWN, GLFW_KEY_PAGE_DOWN, GLFW_KEY_PAGE_UP, GLFW_KEY_ENTER);
        } finally {
            Logger.RemoveListener(listener);
        }
        assertHeard("validate");
        assertEquals(1, warnings.size(), warnings.toString());
    }

    // ---- Look ----

    @Test
    void nothingIsLeftOnceClosed(SceneRunner runner) {
        open(runner);
        press(GLFW_KEY_ESCAPE);
        runner.frames(2);
        Map<String, Integer> before = runner.leakSnapshot();

        open(runner);
        press(GLFW_KEY_PAGE_DOWN, GLFW_KEY_PAGE_DOWN, GLFW_KEY_PAGE_UP, GLFW_KEY_PAGE_UP, GLFW_KEY_ESCAPE);
        assertTrue(isClosed());
        runner.frames(2);
        runner.assertNoLeak(before);
    }

    @Test
    void theScreenIsOpenedByItsIdentifier(SceneRunner runner) {
        runner.start(Stage::new).untilLoaded();
        assertInstanceOf(OptionsScreen.class, runner.scene().screens().open(OptionsScreen.IDENTIFIER));
        runner.frames(2);
        runner.key(GLFW_KEY_ESCAPE, 1).frames(2);
        assertTrue(runner.scene().screens().isEmpty());
    }
}
