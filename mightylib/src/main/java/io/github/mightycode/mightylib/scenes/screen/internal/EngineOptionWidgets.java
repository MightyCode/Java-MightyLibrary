package io.github.mightycode.mightylib.scenes.screen.internal;

import io.github.mightycode.mightylib.graphics.gui.Button;
import io.github.mightycode.mightylib.graphics.gui.CheckBox;
import io.github.mightycode.mightylib.graphics.gui.EOrientation;
import io.github.mightycode.mightylib.graphics.gui.GUI;
import io.github.mightycode.mightylib.graphics.gui.Slider;
import io.github.mightycode.mightylib.graphics.gui.ValueSelector;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.options.ChoiceType;
import io.github.mightycode.mightylib.options.IOptionValues;
import io.github.mightycode.mightylib.options.IntegerType;
import io.github.mightycode.mightylib.options.Option;
import io.github.mightycode.mightylib.options.RangeType;
import io.github.mightycode.mightylib.options.ToggleType;
import io.github.mightycode.mightylib.registry.OptionsSection;
import io.github.mightycode.mightylib.scenes.screen.IOptionWidget;
import io.github.mightycode.mightylib.scenes.screen.OptionWidgetLook;
import io.github.mightycode.mightylib.utils.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.DoubleFunction;

/** The widgets of the types of options of the engine, and the text of an option whose type has none. */
public final class EngineOptionWidgets {
    // Those already told by a warning, which would come back at each opening
    private static final Set<Class<?>> TYPES_WITHOUT_WIDGET = ConcurrentHashMap.newKeySet();

    private EngineOptionWidgets() {}

    public static void Register(OptionsSection options) {
        options.widget(ToggleType.class, Box::new)
                .widget(RangeType.class, (option, look, change) -> {
                    RangeType type = (RangeType) option.type();
                    return new Bar<>(option, look, change, type.min(), type.max(), type.step(), value -> (float) value);
                })
                .widget(IntegerType.class, (option, look, change) -> {
                    IntegerType type = (IntegerType) option.type();
                    return new Bar<>(option, look, change, type.min(), type.max(), 1, value -> (int) Math.rint(value));
                })
                .widget(ChoiceType.TypeClass(), Choices::new);
    }

    private static void GiveFont(Text text, OptionWidgetLook look) {
        if (look.fontName() != null)
            text.setFont(look.fontName());
        if (look.fontSize() > 0)
            text.setFontSize(look.fontSize());
    }

    /** The text of the value, that the player can't change: nothing registered a widget for this type. */
    public static <T> IOptionWidget<T> Fixed(Option<T> option, OptionWidgetLook look) {
        Class<?> type = option.type().getClass();
        if (TYPES_WITHOUT_WIDGET.add(type))
            Logger.Warn(Logger.CATEGORY_CONFIG, "No widget for the options of the type " + type.getName() + " ("
                    + option + "): a screen of options only shows their value (registry.options().widget)");
        return new Fixed<>(option, look);
    }

    private static final class Fixed<T> implements IOptionWidget<T> {
        private final Option<T> option;
        private final Button button;

        Fixed(Option<T> option, OptionWidgetLook look) {
            this.option = option;
            button = new Button(look.context(), look.style());
            GiveFont(button.text(), look);
            button.setEnabled(false);
        }

        @Override
        public GUI element() { return button; }

        @Override
        public void place(float x, float y, float width, float height) {
            button.setPosition(x, y).setSize(width, height);
        }

        @Override
        public void show(T value, IOptionValues values) { button.setText(option.text(value)); }

        @Override
        public boolean isReadOnly() { return true; }
    }

    // On or off, with the text of the value beside the box
    private static final class Box implements IOptionWidget<Boolean> {
        private final Option<Boolean> option;
        private final CheckBox box;

        Box(Option<Boolean> option, OptionWidgetLook look, Consumer<Boolean> change) {
            this.option = option;
            box = new CheckBox(look.context(), look.style(), look.checked(), look.unchecked());
            GiveFont(box.text(), look);
            box.onChange(value -> {
                box.setLabel(option.text(value));
                change.accept(value);
            });
        }

        @Override
        public GUI element() { return box; }

        @Override
        public void place(float x, float y, float width, float height) {
            box.setPosition(x, y).setSize(width, height);
        }

        @Override
        public void show(Boolean value, IOptionValues values) { box.setChecked(value).setLabel(option.text(value)); }
    }

    // A number: the handle stays on the values the option allows, even while it is dragged
    private static final class Bar<N extends Number> implements IOptionWidget<N> {
        private final Option<N> option;
        private final Consumer<N> change;
        private final DoubleFunction<N> ofBar;
        private final Slider slider;
        private N shown;
        private IOptionValues values = IOptionValues.DEFAULTS;

        Bar(Option<N> option, OptionWidgetLook look, Consumer<N> change, double min, double max, double step,
            DoubleFunction<N> ofBar) {
            this.option = option;
            this.change = change;
            this.ofBar = ofBar;
            slider = new Slider(look.context(), look.sliderStyle(), EOrientation.HORIZONTAL, min, max);
            slider.setStep(step).onChange(this::choose);
            show(option.defaultValue(), values);
        }

        private void choose(double place) {
            N value = option.type().constrain(ofBar.apply(place), values);
            slider.setValue(value.doubleValue());
            if (value.equals(shown))
                return;
            shown = value;
            change.accept(value);
        }

        @Override
        public GUI element() { return slider; }

        @Override
        public void place(float x, float y, float width, float height) {
            slider.setPosition(x, y).setSize(width, height);
        }

        @Override
        public void show(N value, IOptionValues values) {
            this.values = values;
            shown = value;
            slider.setValue(value.doubleValue());
        }

        @Override
        public boolean showsText() { return false; }
    }

    // One of a list, read again at each show: it may follow the other options
    private static final class Choices<T> implements IOptionWidget<T> {
        private final ChoiceType<T> type;
        private final ValueSelector<T> selector;

        Choices(Option<T> option, OptionWidgetLook look, Consumer<T> change) {
            type = (ChoiceType<T>) option.type();
            selector = new ValueSelector<>(look.context(), look.style(), look.style(), List.of(option.defaultValue()),
                    option::text);
            if (look.fontName() != null)
                selector.setFont(look.fontName());
            if (look.fontSize() > 0)
                selector.setFontSize(look.fontSize());
            selector.onChange(change);
        }

        @Override
        public GUI element() { return selector; }

        @Override
        public void place(float x, float y, float width, float height) {
            selector.setPosition(x, y).setSize(width, height);
        }

        @Override
        public void show(T value, IOptionValues values) {
            List<T> choices = type.choices(values);
            if (!choices.contains(value)) {
                // Kept by the engine though it is not in the list now: a resolution the screen has not
                choices = new ArrayList<>(choices);
                choices.add(0, value);
            }
            if (!choices.equals(selector.getValues()))
                selector.setValues(choices);
            selector.select(value);
        }
    }
}
