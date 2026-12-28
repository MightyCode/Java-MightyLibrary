package io.github.mightycode.mightylib.scenes.screen;

import io.github.mightycode.mightylib.graphics.gui.ButtonStyle;
import io.github.mightycode.mightylib.graphics.gui.IGUIDrawable;
import io.github.mightycode.mightylib.graphics.gui.SliderStyle;
import io.github.mightycode.mightylib.inputs.IInputs;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.options.Option;
import io.github.mightycode.mightylib.options.OptionDraft;
import io.github.mightycode.mightylib.registry.Registrations;
import io.github.mightycode.mightylib.scenes.screen.internal.EngineOptionWidgets;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.color.ColorList;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * How the widgets and the blocks of a screen of options look ({@link IOptionWidgetFactory},
 * {@link IOptionBlockFactory}), and what they read: the same styles, font and inputs for all of them.
 * The screen makes it and unloads its styles and its drawings after the widgets. Setters return this look.
 */
public final class OptionWidgetLook {
    private final WindowContext context;
    private final ButtonStyle style;
    private final SliderStyle sliderStyle;
    private final IGUIDrawable checked, unchecked;
    private final Color4f textColor = ColorList.White();
    private String fontName;
    private float fontSize;
    // Null: those of the window
    private IInputs inputs;

    /**
     * @param style     the texts and the backgrounds; the size of its icon is the one of the check boxes
     * @param checked   the box of an option that is on
     * @param unchecked the box of an option that is off
     */
    public OptionWidgetLook(WindowContext context, ButtonStyle style, SliderStyle sliderStyle, IGUIDrawable checked,
                            IGUIDrawable unchecked) {
        this.context = Objects.requireNonNull(context, "context");
        this.style = Objects.requireNonNull(style, "style");
        this.sliderStyle = Objects.requireNonNull(sliderStyle, "sliderStyle");
        this.checked = Objects.requireNonNull(checked, "checked");
        this.unchecked = Objects.requireNonNull(unchecked, "unchecked");
    }

    /**
     * A new widget for this option, with this look: the one registered for its type of values
     * (EngineRegistry.options().widget), or else the text of its value, which the player can't change
     * ({@link IOptionWidget#isReadOnly}). It is drawn with the screen camera of the current view, whose engine gives the
     * widgets: call it from launch or update. Main thread.
     * @param option the option as the engine registered it ({@link EngineOptions#page})
     * @param change told each value the player chooses ({@link OptionDraft#choose}), never those of
     *               {@link IOptionWidget#show}
     */
    public <T> IOptionWidget<T> widget(Option<T> option, Consumer<T> change) {
        Objects.requireNonNull(change, "change");
        IOptionWidgetFactory<T> factory = Views.engine().registrations().optionWidget(option.type());
        return factory == null ? EngineOptionWidgets.Fixed(option, this) : factory.create(option, this, change);
    }

    /**
     * New blocks for those of these options whose type has one (EngineRegistry.options().block): the block that shows
     * each of them, the same for all those of a type. An option that is not in the result has a {@link #widget}. A
     * screen shows the rows of a block where the first of its options is, and unloads it. Called as {@link #widget}.
     * @param options those the screen shows, of a page, as the engine registered them ({@link EngineOptions#page})
     * @param draft   the values the player is choosing in the screen ({@link EngineOptions#draft})
     */
    public Map<Option<?>, IOptionBlock> blocks(Collection<? extends Option<?>> options, OptionDraft draft) {
        Objects.requireNonNull(draft, "draft");
        Registrations registrations = Views.engine().registrations();
        Map<Class<?>, List<Option<?>>> together = new LinkedHashMap<>();
        for (Option<?> option : options) {
            Class<?> type = registrations.optionBlockClass(option.type());
            if (type != null)
                together.computeIfAbsent(type, key -> new ArrayList<>()).add(option);
        }

        Map<Option<?>, IOptionBlock> blocks = new HashMap<>();
        together.forEach((type, ofType) -> {
            IOptionBlock block = create(registrations.optionBlock(type), ofType, draft);
            for (Option<?> option : ofType)
                blocks.put(option, block);
        });
        return blocks;
    }

    private <T> IOptionBlock create(IOptionBlockFactory<T> factory, List<Option<?>> options, OptionDraft draft) {
        List<Option<T>> ofType = new ArrayList<>(options.size());
        for (Option<?> option : options) {
            @SuppressWarnings("unchecked") // Registered with the class of a type of these values (OptionsSection)
            Option<T> same = (Option<T>) option;
            ofType.add(same);
        }
        return factory.create(ofType, this, draft);
    }

    /**
     * A new row with the text of a heading ({@link Option#heading()}), that the player can't select, of the font and the
     * color of the texts. Called as {@link #widget}, by a screen or by a block.
     */
    public IOptionRow heading(String text) {
        return new HeadingRow(Objects.requireNonNull(text, "text"), this);
    }

    /** The window of the widgets: its mouse. */
    public WindowContext context() { return context; }

    /** Who drives the screen ({@link Screen#setInputs}): those of the window by default. */
    public OptionWidgetLook setInputs(IInputs inputs) {
        this.inputs = Objects.requireNonNull(inputs, "inputs");
        return this;
    }

    /** What a block reads its actions in. */
    public IInputs inputs() { return inputs != null ? inputs : context.getInputManager(); }

    public ButtonStyle style() { return style; }

    public SliderStyle sliderStyle() { return sliderStyle; }

    public IGUIDrawable checked() { return checked; }

    public IGUIDrawable unchecked() { return unchecked; }

    /** Null for the font of the interface of the engine, the default. */
    public OptionWidgetLook setFont(String fontName) {
        this.fontName = fontName;
        return this;
    }

    /** Null for the font of the interface of the engine. */
    public String fontName() { return fontName; }

    /** In pixels of font (Text.setFontSize); 0, the default, for the size of each element by default. */
    public OptionWidgetLook setFontSize(float size) {
        if (!(size >= 0))
            throw new IllegalArgumentException("A font size of " + size);

        fontSize = size;
        return this;
    }

    /** 0 for the size of each element by default. */
    public float fontSize() { return fontSize; }

    /** The color of the texts a widget draws without the style (copied), white by default. */
    public OptionWidgetLook setTextColor(Color4f color) {
        textColor.set(color);
        return this;
    }

    /** Not to be changed. */
    public Color4f textColor() { return textColor; }
}
