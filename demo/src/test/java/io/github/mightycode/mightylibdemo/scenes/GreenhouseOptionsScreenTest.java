package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.gui.Button;
import io.github.mightycode.mightylib.graphics.gui.GUI;
import io.github.mightycode.mightylib.graphics.gui.ValueSelector;
import io.github.mightycode.mightylib.graphics.text.DrawnTexts;
import io.github.mightycode.mightylib.inputs.MenuActions;
import io.github.mightycode.mightylib.inputs.ControlType;
import io.github.mightycode.mightylib.inputs.Controls;
import io.github.mightycode.mightylib.inputs.InputGroup;
import io.github.mightycode.mightylib.inputs.InputScheme;
import io.github.mightycode.mightylib.inputs.inputType.Bindings;
import io.github.mightycode.mightylib.options.EngineOptionKeys;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.options.Option;
import io.github.mightycode.mightylib.scenes.screen.ConfirmOptionsScreen;
import io.github.mightycode.mightylib.scenes.screen.MenuScreen;
import io.github.mightycode.mightylib.scenes.screen.OptionsScreen;
import io.github.mightycode.mightylib.scenes.screen.Screen;
import io.github.mightycode.mightylib.scenes.screen.ScreenStack;
import io.github.mightycode.mightylib.sounds.SoundOptions;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoOptions;
import io.github.mightycode.mightylibdemo.main.DemoTestConfig;
import io.github.mightycode.mightylibdemo.main.GreenhouseOptions;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.EBedSize;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.EMarker;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.EPalette;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.GreenhouseOptionsScreen;
import org.joml.Vector4f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

// The screen of options written by the demo, beside the one of the engine: the same options, the same results
@MightySceneTest(config = DemoTestConfig.class)
class GreenhouseOptionsScreenTest {
    private SceneRunner runner;
    private EngineOptions options;
    private ScreenStack screens;
    private Screen screen;

    private void open(SceneRunner runner, boolean ofTheEngine) {
        if (this.runner == null) {
            this.runner = runner;
            options = runner.engine().engine().options();
            runner.start("Greenhouse2D").untilLoaded();
            screens = runner.scene().screens();
            runner.mouse(1279, 719).frames(2);
        }
        screen = screens.open(ofTheEngine ? OptionsScreen.IDENTIFIER : GreenhouseOptionsScreen.IDENTIFIER);
        runner.frames(2);
        assertTrue(screen.isLaunched());
    }

    @AfterEach
    void tearDown() {
        if (options == null)
            return;
        options.setConfirmationSeconds(EngineOptions.DEFAULT_CONFIRMATION_SECONDS);
        options.resetAll();
        options.confirm();
    }

    private void press(int... keys) {
        for (int key : keys)
            runner.key(key, 1).frames(2);
    }

    private Button button(String label) {
        for (GUI element : screen.group().elements()) {
            if (element instanceof Button && ((Button) element).label().equals(label))
                return (Button) element;
        }
        return fail("No button " + label);
    }

    private void validate(String label) {
        assertTrue(screen.group().select(button(label)), label);
        press(GLFW_KEY_ENTER);
    }

    private List<Option<?>> shown(String page) {
        List<Option<?>> shown = new ArrayList<>(options.page(page));
        shown.removeIf(Option::isHidden);
        return shown;
    }

    // Those that have one each: the inputs of the actions are shown together
    private List<Option<?>> withWidget(String page) {
        List<Option<?>> withWidget = shown(page);
        withWidget.removeIf(option -> option.type() instanceof ControlType);
        return withWidget;
    }

    // The widgets of the options, without the choice of a device of the inputs
    private List<GUI> widgets() {
        List<GUI> widgets = new ArrayList<>(screen.group().elements());
        widgets.removeIf(element -> element instanceof Button || element == devices());
        return widgets;
    }

    // Both add their widgets in the order of the options, before three buttons
    private GUI widget(Option<?> option) {
        String page = options.registered(option).page();
        List<GUI> widgets = widgets();
        int index = withWidget(page).indexOf(options.registered(option));
        if (screen instanceof OptionsScreen) {
            while (!((OptionsScreen) screen).page().equals(page))
                press(GLFW_KEY_PAGE_DOWN);
            return widgets().get(index);
        }
        for (String before : options.pages().subList(0, options.pages().indexOf(page)))
            index += withWidget(before).size();
        return widgets.get(index);
    }

    private void change(Option<?> option, int... keys) {
        assertTrue(screen.group().select(widget(option)), option.toString());
        press(keys);
    }

    private void readTexts(Set<String> texts) {
        runner.frames(2);
        for (DrawnTexts.Entry entry : runner.engine().engine().drawnTexts().last())
            texts.add(entry.text());
    }

    private ValueSelector<?> devices() {
        for (GUI element : screen.group().elements()) {
            if (element instanceof ValueSelector
                    && ((ValueSelector<?>) element).getValues().get(0) instanceof InputGroup)
                return (ValueSelector<?>) element;
        }
        return null;
    }

    // With every element selected in turn, for each device of the inputs
    private void readAll(Set<String> texts) {
        int groups = devices() == null ? 1 : devices().getValues().size();
        for (int i = 0; i < groups; ++i) {
            for (GUI element : List.copyOf(screen.group().elements())) {
                screen.group().select(element);
                readTexts(texts);
            }
            if (devices() != null) {
                screen.group().select(devices());
                press(GLFW_KEY_RIGHT);
            }
        }
    }

    // ---- Content ----

    @Test
    void bothScreensShowEveryOption(SceneRunner runner) {
        open(runner, false);
        Set<String> ours = new TreeSet<>();
        readAll(ours);
        press(GLFW_KEY_ESCAPE);
        open(runner, true);
        Set<String> theirs = new TreeSet<>();
        for (int i = 0; i < options.pages().size(); ++i) {
            readAll(theirs);
            press(GLFW_KEY_PAGE_DOWN);
        }

        for (String page : options.pages()) {
            assertTrue(ours.contains(page) && theirs.contains(page), page);
            for (Option<?> option : shown(page)) {
                assertTrue(ours.contains(option.label()), option + " in " + ours);
                assertTrue(theirs.contains(option.label()), option + " in " + theirs);
                // The one of an option that can be selected
                assertEquals(theirs.contains(option.description()), ours.contains(option.description()),
                        option + ": " + option.description());
            }
        }
        for (Option<?> option : List.of(EngineOptionKeys.MASTER_VOLUME, DemoOptions.SUBTITLES, GreenhouseOptions.MARKER))
            assertTrue(ours.contains(options.registered(option).description()), option.toString());
    }

    // The labels of the options from the top to the bottom, as they are drawn
    private List<String> drawnLabels(String page) {
        runner.frames(2);
        List<String> labels = new ArrayList<>();
        shown(page).forEach(option -> labels.add(option.label()));
        List<DrawnTexts.Entry> drawn = new ArrayList<>(runner.engine().engine().drawnTexts().last());
        drawn.removeIf(entry -> !labels.contains(entry.text()));
        drawn.sort(Comparator.comparingDouble(DrawnTexts.Entry::y));
        List<String> texts = new ArrayList<>();
        drawn.forEach(entry -> texts.add(entry.text()));
        return texts;
    }

    // Neither screen has a line of code for it: two plugins and the engine say it in the registry
    @Test
    void bothScreensFollowTheOrderOfTheRegistry(SceneRunner runner) {
        List<String> first = List.of(DemoOptions.SUBTITLES_PAGE, GreenhouseOptions.RULES_PAGE,
                GreenhouseOptions.VIEW_PAGE, SoundOptions.PAGE);
        List<String> volumes = List.of("Volume", "Music", "Sounds");

        open(runner, true);
        assertEquals(first, options.pages().subList(0, first.size()));
        assertTrue(options.pages().size() > first.size(), "the other pages follow");
        for (String page : options.pages()) {
            assertEquals(page, ((OptionsScreen) screen).page());
            if (page.equals(SoundOptions.PAGE))
                assertEquals(volumes, drawnLabels(page).subList(0, volumes.size()));
            press(GLFW_KEY_PAGE_DOWN);
        }
        press(GLFW_KEY_ESCAPE);

        open(runner, false);
        List<String> headings = new ArrayList<>();
        for (GUI element : screen.group().elements()) {
            if (element instanceof Button && options.pages().contains(((Button) element).label()))
                headings.add(((Button) element).label());
        }
        assertEquals(options.pages(), headings);
        screen.group().select(widget(DemoOptions.EFFECTS_VOLUME));
        assertEquals(volumes, drawnLabels(SoundOptions.PAGE).subList(0, volumes.size()));
    }

    @Test
    void theMouseSelectsARowFromItsLabelInBoth(SceneRunner runner) {
        for (boolean ofTheEngine : new boolean[]{true, false}) {
            open(runner, ofTheEngine);
            GUI slider = widget(DemoOptions.SUBTITLE_OPACITY);
            assertNotSame(slider, screen.group().selected());
            Vector4f bounds = new Vector4f();
            slider.bounds(bounds);
            float x = 110, y = (bounds.y + bounds.w) / 2;
            assertTrue(x < bounds.x, "at the left of " + bounds);
            runner.mouse(x, y).frames(2);
            assertSame(slider, screen.group().selected());
            runner.click(GLFW_MOUSE_BUTTON_LEFT, x, y).frames(2);
            assertSame(slider, screen.group().selected());
            assertTrue(options.isDefault(DemoOptions.SUBTITLE_OPACITY), "a click on a label changes nothing");
            press(GLFW_KEY_LEFT);
            assertFalse(options.isDefault(DemoOptions.SUBTITLE_OPACITY));
            options.reset(DemoOptions.SUBTITLE_OPACITY);
            press(GLFW_KEY_ESCAPE);
            assertTrue(screens.isEmpty());
        }
    }

    @Test
    void theKeysGoFromTheFirstOptionToTheButtons(SceneRunner runner) {
        open(runner, false);
        GUI first = screen.group().selected();
        List<GUI> last = List.of(button("Defaults"), button("Back"));
        Set<GUI> seen = new HashSet<>();
        for (int i = 0; i < 100 && !last.contains(screen.group().selected()); ++i) {
            seen.add(screen.group().selected());
            press(GLFW_KEY_DOWN);
        }
        assertTrue(last.contains(screen.group().selected()));
        List<GUI> usable = widgets();
        usable.removeIf(element -> !element.isEnabled());
        assertTrue(seen.containsAll(usable), "every option on the way");
        for (int i = 0; i < 100 && first != screen.group().selected(); ++i)
            press(GLFW_KEY_UP);
        assertSame(first, screen.group().selected());
    }

    // The block of the engine in the screen of a game: a key alone takes it to the cell, and its rows change
    @Test
    void theInputsOfTheActionsAreChangedInBoth(SceneRunner runner) {
        InputGroup keyboard = InputGroup.of(InputScheme.KEYBOARD_MOUSE);
        for (boolean ofTheEngine : new boolean[]{false, true}) {
            open(runner, ofTheEngine);
            Controls controls = runner.engine().engine().controls();
            if (ofTheEngine) {
                while (!((OptionsScreen) screen).page().equals("Controls"))
                    press(GLFW_KEY_PAGE_DOWN);
            }
            Set<String> texts = new TreeSet<>();
            screen.group().select(widget(EngineOptionKeys.RUMBLE));
            press(GLFW_KEY_DOWN, GLFW_KEY_DOWN);
            readTexts(texts);
            assertTrue(texts.containsAll(List.of("Platformer", "Jump", "Strike")), texts.toString());

            for (int i = 0; i < 5; ++i)
                press(GLFW_KEY_LEFT);
            press(GLFW_KEY_ENTER, GLFW_KEY_F8);
            assertEquals("key:F8", Bindings.format(controls.entries(ActionId.JUMP, keyboard).get(0)));
            assertEquals("F8", ((Button) screen.group().selected()).label());

            // Another device: other rows, the selection stays on it
            for (int i = 0; i < 5 && !(screen.group().selected() instanceof ValueSelector); ++i)
                press(GLFW_KEY_UP);
            GUI device = screen.group().selected();
            assertInstanceOf(ValueSelector.class, device);
            press(GLFW_KEY_RIGHT);
            assertInstanceOf(ValueSelector.class, screen.group().selected());
            texts.clear();
            readTexts(texts);
            assertFalse(texts.contains("F8"));

            validate("Defaults");
            press(GLFW_KEY_DOWN, GLFW_KEY_ENTER);
            assertNotEquals("key:F8", Bindings.format(controls.entries(ActionId.JUMP, keyboard).get(0)));
            press(GLFW_KEY_ESCAPE);
            assertTrue(screens.isEmpty());
        }
    }

    // ---- Choices ----

    private void chooseALot() {
        change(GreenhouseOptions.SEASON, GLFW_KEY_LEFT, GLFW_KEY_LEFT);
        change(GreenhouseOptions.HINTS, GLFW_KEY_ENTER);
        change(GreenhouseOptions.PALETTE, GLFW_KEY_RIGHT);
        change(GreenhouseOptions.BED_SIZE, GLFW_KEY_RIGHT);
        change(GreenhouseOptions.MARKER, GLFW_KEY_RIGHT, GLFW_KEY_RIGHT, GLFW_KEY_LEFT, GLFW_KEY_RIGHT);
        change(DemoOptions.SUBTITLE_OPACITY, GLFW_KEY_LEFT);
        change(DemoOptions.SUBTITLE_COLOR, GLFW_KEY_RIGHT);
        change(DemoOptions.SUBTITLES, GLFW_KEY_ENTER);
        change(EngineOptionKeys.MASTER_VOLUME, GLFW_KEY_LEFT, GLFW_KEY_LEFT);
        change(EngineOptionKeys.RUMBLE, GLFW_KEY_LEFT);
        assertEquals(EBedSize.SMALL, options.get(GreenhouseOptions.BED_SIZE), "waits for Apply");
        validate("Apply");
        assertInstanceOf(ConfirmOptionsScreen.class, screens.top());
        press(GLFW_KEY_UP, GLFW_KEY_ENTER);
        assertEquals(List.of(), options.unconfirmed());
        press(GLFW_KEY_ESCAPE);
        assertTrue(screens.isEmpty());
    }

    private Map<String, String> state() throws IOException {
        Map<String, String> state = new LinkedHashMap<>();
        for (Option<?> option : options.list())
            state.put(option.toString(), String.valueOf(options.get(option)));
        for (String scope : new String[]{"player", "machine"}) {
            for (String namespace : new String[]{"mightylib", "demo", "greenhouse"}) {
                String path = "options/" + scope + "/" + namespace + ".json";
                state.put(path, runner.engine().engine().playerData().readString(path).orElse(""));
            }
        }
        return state;
    }

    @Test
    void theSameChoicesGiveTheSameValuesAndFiles(SceneRunner runner) throws IOException {
        open(runner, false);
        chooseALot();
        assertEquals(EBedSize.LARGE, options.get(GreenhouseOptions.BED_SIZE));
        assertEquals(EMarker.CYAN, options.get(GreenhouseOptions.MARKER));
        assertEquals(EPalette.CONTRAST, options.get(GreenhouseOptions.PALETTE));
        assertEquals(178, options.get(GreenhouseOptions.SEASON));
        assertFalse(options.get(DemoOptions.SUBTITLES));
        Map<String, String> ours = state();
        assertTrue(ours.get("options/player/greenhouse.json").contains("cyan"), ours.toString());

        options.resetAll();
        options.confirm();
        runner.frames(2);
        assertNotEquals(ours, state());
        open(runner, true);
        chooseALot();
        assertEquals(ours, state());
    }

    @Test
    void aBedSizeNotConfirmedIsUndoneInBoth(SceneRunner runner) {
        for (boolean ofTheEngine : new boolean[]{false, true}) {
            open(runner, ofTheEngine);
            options.setConfirmationSeconds(1);
            change(GreenhouseOptions.BED_SIZE, GLFW_KEY_RIGHT);
            validate("Apply");
            assertInstanceOf(ConfirmOptionsScreen.class, screens.top());
            assertEquals(EBedSize.LARGE, options.get(GreenhouseOptions.BED_SIZE));
            runner.ticks(150).frames(2);
            assertSame(screen, screens.top());
            assertEquals(EBedSize.SMALL, options.get(GreenhouseOptions.BED_SIZE));
            press(GLFW_KEY_ESCAPE);
            assertTrue(screens.isEmpty(), "nothing waits any more");
        }
    }

    @Test
    void whoLeavesIsAskedAboutWhatWaits(SceneRunner runner) {
        open(runner, false);
        change(GreenhouseOptions.BED_SIZE, GLFW_KEY_RIGHT);
        // Two ways to leave at the same tick ask once
        screen.group().select(button("Back"));
        runner.frames(1);
        runner.press(MenuActions.BACK, 1).press(MenuActions.VALIDATE, 1).frames(3);
        assertInstanceOf(MenuScreen.class, screens.top());
        assertEquals(2, screens.screens().size());
        press(GLFW_KEY_ESCAPE);
        assertSame(screen, screens.top());

        press(GLFW_KEY_ESCAPE, GLFW_KEY_DOWN, GLFW_KEY_ENTER);
        runner.frames(1);
        assertTrue(screens.isEmpty());
        assertEquals(EBedSize.SMALL, options.get(GreenhouseOptions.BED_SIZE));
    }

    @Test
    void theDefaultsAreAskedForThenWaitForApplyIfTheyMust(SceneRunner runner) {
        open(runner, false);
        options.set(GreenhouseOptions.BED_SIZE, EBedSize.LARGE);
        options.confirm();
        change(GreenhouseOptions.HINTS, GLFW_KEY_ENTER);
        validate("Defaults");
        press(GLFW_KEY_ENTER);
        assertFalse(options.get(GreenhouseOptions.HINTS), "cancelled");
        validate("Defaults");
        press(GLFW_KEY_DOWN, GLFW_KEY_ENTER);
        assertTrue(options.get(GreenhouseOptions.HINTS));
        assertEquals(EBedSize.LARGE, options.get(GreenhouseOptions.BED_SIZE));
        assertTrue(button("Apply").isEnabled());
    }

    @Test
    void nothingIsLeftOnceClosed(SceneRunner runner) {
        open(runner, false);
        press(GLFW_KEY_ESCAPE);
        runner.frames(2);
        Map<String, Integer> before = runner.leakSnapshot();
        open(runner, false);
        press(GLFW_KEY_DOWN, GLFW_KEY_ESCAPE);
        assertTrue(screens.isEmpty());
        runner.frames(2);
        runner.assertNoLeak(before);
    }
}
