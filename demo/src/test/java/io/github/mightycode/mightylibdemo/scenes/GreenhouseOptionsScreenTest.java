package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.gui.Button;
import io.github.mightycode.mightylib.graphics.gui.GUI;
import io.github.mightycode.mightylib.graphics.text.DrawnTexts;
import io.github.mightycode.mightylib.inputs.MenuActions;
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

    // Both add their widgets in the order of the options, before three buttons
    private GUI widget(Option<?> option) {
        String page = options.registered(option).page();
        List<GUI> widgets = new ArrayList<>(screen.group().elements());
        widgets.removeIf(element -> element instanceof Button);
        int index = shown(page).indexOf(options.registered(option));
        if (screen instanceof OptionsScreen) {
            while (!((OptionsScreen) screen).page().equals(page))
                press(GLFW_KEY_PAGE_DOWN);
            widgets = new ArrayList<>(screen.group().elements());
            widgets.removeIf(element -> element instanceof Button);
            return widgets.get(index);
        }
        for (String before : options.pages().subList(0, options.pages().indexOf(page)))
            index += shown(before).size();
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

    // ---- Content ----

    @Test
    void bothScreensShowEveryOption(SceneRunner runner) {
        open(runner, false);
        Set<String> ours = new TreeSet<>();
        for (GUI element : List.copyOf(screen.group().elements())) {
            screen.group().select(element);
            readTexts(ours);
        }
        press(GLFW_KEY_ESCAPE);
        open(runner, true);
        Set<String> theirs = new TreeSet<>();
        for (int i = 0; i < options.pages().size(); ++i) {
            for (GUI element : List.copyOf(screen.group().elements())) {
                screen.group().select(element);
                readTexts(theirs);
            }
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
        List<Option<?>> all = new ArrayList<>();
        options.pages().forEach(page -> all.addAll(shown(page)));
        long usable = all.stream().filter(option -> option.isEnabled(options)).count();
        for (int i = 0; i < usable - 1; ++i)
            press(GLFW_KEY_DOWN);
        assertFalse(screen.group().selected() instanceof Button, "the last option");
        press(GLFW_KEY_DOWN);
        assertInstanceOf(Button.class, screen.group().selected());
        for (int i = 0; i < usable; ++i)
            press(GLFW_KEY_UP);
        assertSame(first, screen.group().selected());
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
