package io.github.mightycode.mightylib.scenes.screen;

import io.github.mightycode.mightylib.graphics.gui.ButtonStyle;
import io.github.mightycode.mightylib.graphics.gui.IGUIDrawable;
import io.github.mightycode.mightylib.graphics.gui.SliderStyle;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.color.ColorList;

import java.util.Objects;

/**
 * How the widgets of a screen of options look ({@link IOptionWidgetFactory}): the same styles and font for all of them.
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

    /** The window of the widgets: its mouse. */
    public WindowContext context() { return context; }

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
