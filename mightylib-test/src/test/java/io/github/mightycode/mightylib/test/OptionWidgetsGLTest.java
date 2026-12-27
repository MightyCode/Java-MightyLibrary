package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.gui.ButtonStyle;
import io.github.mightycode.mightylib.graphics.gui.CheckBox;
import io.github.mightycode.mightylib.graphics.gui.ColorDrawable;
import io.github.mightycode.mightylib.graphics.gui.Slider;
import io.github.mightycode.mightylib.graphics.gui.SliderStyle;
import io.github.mightycode.mightylib.graphics.gui.ValueSelector;
import io.github.mightycode.mightylib.options.IOptionValues;
import io.github.mightycode.mightylib.options.Option;
import io.github.mightycode.mightylib.options.RangeType;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.screen.IOptionWidget;
import io.github.mightycode.mightylib.scenes.screen.IOptionWidgetFactory;
import io.github.mightycode.mightylib.scenes.screen.OptionWidgetLook;
import io.github.mightycode.mightylib.scenes.screen.Screen;
import io.github.mightycode.mightylib.utils.math.color.ColorList;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

/**
 * The widget the engine gives to each type of options: it shows a value without telling a change, and tells the values
 * the player chooses, always allowed by the option.
 */
@MightySceneTest(config = SceneRunnerTest.Config.class)
class OptionWidgetsGLTest {
    private static final float X = 100, Y = 100, WIDTH = 200, HEIGHT = 40;

    private static final class Stage extends Scene {
        @Override
        public void display() {
            setVirtualScene();
            clear();
            setAndDisplayRealScene();
        }
    }

    // One widget, alone in its group
    private static final class Page<T> extends Screen {
        private final Option<T> option;
        private final IOptionValues values;
        final List<T> changes = new ArrayList<>();
        IOptionWidget<T> widget;
        private OptionWidgetLook look;

        Page(Option<T> option, IOptionValues values) {
            this.option = option;
            this.values = values;
        }

        @Override
        protected void launch() {
            look = new OptionWidgetLook(context(), ButtonStyle.textOnly(), new SliderStyle(),
                    new ColorDrawable(ColorList.White()), new ColorDrawable(ColorList.Black())).setFontSize(20);
            IOptionWidgetFactory<T> factory = engine().registrations().optionWidget(option.type());
            widget = factory.create(option, look, changes::add);
            group().add(widget.element());
            widget.place(X, Y, WIDTH, HEIGHT);
            widget.show(option.defaultValue(), values);
        }

        @Override
        protected void unload() {
            widget.unload();
            look.style().unload();
            look.sliderStyle().unload();
            look.checked().unload();
            look.unchecked().unload();
        }
    }

    private static <T> Page<T> open(SceneRunner runner, Option<T> option, IOptionValues values) {
        runner.start(Stage::new).untilLoaded();
        runner.mouse(10, 10).frames(2);
        Page<T> page = runner.scene().screens().open(new Page<>(option, values));
        runner.frames(2);
        assertTrue(page.isLaunched());
        return page;
    }

    private static void press(SceneRunner runner, int key) { runner.key(key, 1).frames(2); }

    @Test
    void aToggleIsACheckBox(SceneRunner runner) {
        Page<Boolean> page = open(runner, Option.toggle("game:hints", true)
                .valueText(on -> on ? "Shown" : "Hidden"), IOptionValues.DEFAULTS);
        CheckBox box = assertInstanceOf(CheckBox.class, page.widget.element());
        assertTrue(box.isChecked());
        assertEquals("Shown", box.label());
        press(runner, GLFW_KEY_ENTER);
        runner.click(GLFW_MOUSE_BUTTON_LEFT, X + 10, Y + 10).frames(2);
        assertEquals(List.of(false, true), page.changes);

        page.widget.show(false, IOptionValues.DEFAULTS);
        assertFalse(box.isChecked());
        assertEquals("Hidden", box.label());
        assertEquals(2, page.changes.size(), "not told by the code");
    }

    // The keys go from a step to the next one; a drag stays on them
    @Test
    void aRangeIsASliderOnItsSteps(SceneRunner runner) {
        Page<Float> page = open(runner, Option.range("game:speed", 1f, 0.5f, 2f, 0.1f), IOptionValues.DEFAULTS);
        Slider slider = assertInstanceOf(Slider.class, page.widget.element());
        assertEquals(1, slider.getCurrentValue());
        press(runner, GLFW_KEY_RIGHT);
        press(runner, GLFW_KEY_LEFT);
        press(runner, GLFW_KEY_LEFT);
        assertEquals(List.of(1.1f, 1f, 0.9f), page.changes);

        page.changes.clear();
        runner.mouse(X + WIDTH / 2, Y + HEIGHT / 2).frames(1).mouseHold(GLFW_MOUSE_BUTTON_LEFT).frames(1);
        for (int i = 1; i <= 10; ++i)
            runner.mouse(X + WIDTH / 2 + i, Y + HEIGHT / 2).frames(1);
        runner.mouseRelease(GLFW_MOUSE_BUTTON_LEFT).frames(2);
        assertFalse(page.changes.isEmpty());
        assertTrue(page.changes.size() <= 2, page.changes + ": only when the value changes");
        RangeType type = (RangeType) page.option.type();
        for (float value : page.changes)
            assertEquals(value, type.constrain(value, IOptionValues.DEFAULTS));
        assertEquals(page.changes.get(page.changes.size() - 1), (float) slider.getCurrentValue());
    }

    @Test
    void anIntegerIsASliderOfWholeNumbers(SceneRunner runner) {
        Page<Integer> page = open(runner, Option.integer("game:lives", 3, 1, 9), IOptionValues.DEFAULTS);
        press(runner, GLFW_KEY_RIGHT);
        page.widget.show(9, IOptionValues.DEFAULTS);
        press(runner, GLFW_KEY_RIGHT);
        assertEquals(List.of(4), page.changes, "nothing told at the end");
    }

    // The list follows the other options; a value it has not is shown all the same, before the others
    @Test
    void aChoiceIsASelectorOfItsList(SceneRunner runner) {
        List<String> machine = new ArrayList<>(List.of("same", "720"));
        Page<String> page = open(runner, Option.choice("game:resolution", "same", values -> machine)
                .valueText(value -> value + " lines"), IOptionValues.DEFAULTS);
        ValueSelector<?> selector = assertInstanceOf(ValueSelector.class, page.widget.element());
        assertEquals("same lines", selector.getSelectedName());
        press(runner, GLFW_KEY_RIGHT);
        assertEquals(List.of("720"), page.changes);

        machine.add("1080");
        page.widget.show("720", IOptionValues.DEFAULTS);
        assertEquals(List.of("same", "720", "1080"), selector.getValues());
        page.widget.show("2160", IOptionValues.DEFAULTS);
        assertEquals("2160 lines", selector.getSelectedName());
        assertEquals(List.of("2160", "same", "720", "1080"), selector.getValues());
        press(runner, GLFW_KEY_RIGHT);
        page.widget.show("same", IOptionValues.DEFAULTS);
        assertEquals(List.of("same", "720", "1080"), selector.getValues());
        assertEquals(List.of("720", "same"), page.changes);
    }
}
