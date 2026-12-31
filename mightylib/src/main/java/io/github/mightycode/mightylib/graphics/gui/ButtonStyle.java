package io.github.mightycode.mightylib.graphics.gui;

import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.utils.math.color.Color4f;

import java.util.Objects;

/**
 * How a Button looks: its background and its icon (IGUIDrawable, drawn in the state of the button), the size and the
 * place of the icon, the color of the text and what is written around it by state, its alignment, what a text too wide
 * becomes and the padding around the content. Shared by its buttons, never copied: a change is seen by all of them at
 * their next display. The owner of the style unloads it (unload) after its buttons. Setters return this style.
 */
public final class ButtonStyle {
    private IGUIDrawable background;
    private IGUIDrawable icon;
    private float iconWidth = 16f, iconHeight = 16f;
    private EIconPlace iconPlace = EIconPlace.LEFT;
    private float iconGap = 4f;
    private final StateColors textColors = new StateColors(new Color4f(0f, 0f, 0f, 1f));
    // What is written around the label by state, null for a state without its own (textPrefix, textSuffix)
    private final String[] textPrefixes = new String[EGUIState.values().length];
    private final String[] textSuffixes = new String[EGUIState.values().length];
    private ETextAlignment textAlign = ETextAlignment.Center;
    private ETextOverflow textOverflow = ETextOverflow.VISIBLE;
    private float paddingLeft = 4f, paddingTop = 4f, paddingRight = 4f, paddingBottom = 4f;

    /**
     * A text without background: the look of a plain text button. While hovered or pressed, its color is the NORMAL one
     * made lighter if it is dark, darker if it is light (gray 0.3 for a black text, 0.7 for a white one), also when the
     * NORMAL one is given later; {@link #setTextColor} gives these states another one, or none with null.
     */
    public static ButtonStyle textOnly() {
        ButtonStyle style = new ButtonStyle().setPadding(0, 0, 0, 0);
        style.textColors.deduce(EGUIState.HOVERED);
        style.textColors.deduce(EGUIState.PRESSED);
        return style;
    }

    /** The background drawn in the whole rectangle of the button, null for none (the default). */
    public ButtonStyle setBackground(IGUIDrawable background) {
        this.background = background;
        return this;
    }

    public IGUIDrawable background() {
        return background;
    }

    /** The icon drawn in the content, null for none (the default). */
    public ButtonStyle setIcon(IGUIDrawable icon) {
        this.icon = icon;
        return this;
    }

    public IGUIDrawable icon() {
        return icon;
    }

    /** The size the icon is drawn at, in units of the camera of the button; 16 x 16 by default. */
    public ButtonStyle setIconSize(float width, float height) {
        if (width < 0 || height < 0)
            throw new IllegalArgumentException("An icon of " + width + " x " + height);

        iconWidth = width;
        iconHeight = height;
        return this;
    }

    public float iconWidth() {
        return iconWidth;
    }

    public float iconHeight() {
        return iconHeight;
    }

    public ButtonStyle setIconPlace(EIconPlace place) {
        iconPlace = Objects.requireNonNull(place, "place");
        return this;
    }

    public EIconPlace iconPlace() {
        return iconPlace;
    }

    /** The space between the icon and the text, in units of the camera; 4 by default. */
    public ButtonStyle setIconGap(float gap) {
        iconGap = Math.max(0, gap);
        return this;
    }

    public float iconGap() {
        return iconGap;
    }

    /**
     * The color of the text in a state (copied); null removes it, except for NORMAL (black by default). A state
     * without its own color takes the NORMAL one, DISABLED the NORMAL one faded; see also {@link #textOnly}.
     */
    public ButtonStyle setTextColor(EGUIState state, Color4f color) {
        textColors.set(state, color);
        return this;
    }

    /** The color of the text in this state, after the fallbacks (not to be changed). */
    public Color4f textColor(EGUIState state) {
        return textColors.get(state);
    }

    /**
     * What is written before and after the label of the button in a state ("&gt; " and " &lt;" while HOVERED); null for
     * both removes it. Without its own, PRESSED takes the one of HOVERED, the other states have none.
     */
    public ButtonStyle setTextDecoration(EGUIState state, String prefix, String suffix) {
        boolean removed = prefix == null && suffix == null;
        textPrefixes[state.ordinal()] = removed ? null : Objects.requireNonNullElse(prefix, "");
        textSuffixes[state.ordinal()] = removed ? null : Objects.requireNonNullElse(suffix, "");
        return this;
    }

    /** What is written before the label in this state, after the fallback; empty for nothing. */
    public String textPrefix(EGUIState state) {
        return decoration(textPrefixes, state);
    }

    /** What is written after the label in this state, after the fallback; empty for nothing. */
    public String textSuffix(EGUIState state) {
        return decoration(textSuffixes, state);
    }

    private static String decoration(String[] byState, EGUIState state) {
        String own = byState[state.ordinal()];
        // A press would make the text blink if it lost the decoration of the hover
        if (own == null && state == EGUIState.PRESSED)
            own = byState[EGUIState.HOVERED.ordinal()];
        return own == null ? "" : own;
    }

    /** The side of the content the text is against, or its center (the default). */
    public ButtonStyle setTextAlign(ETextAlignment align) {
        textAlign = Objects.requireNonNull(align, "align");
        return this;
    }

    public ETextAlignment textAlign() {
        return textAlign;
    }

    /**
     * What a label wider than its room becomes, VISIBLE by default. The room counts the widest decoration of the
     * states: the label is cut or broken at the same place whatever the state.
     */
    public ButtonStyle setTextOverflow(ETextOverflow overflow) {
        textOverflow = Objects.requireNonNull(overflow, "overflow");
        return this;
    }

    public ETextOverflow textOverflow() {
        return textOverflow;
    }

    /** The space between the rectangle of the button and its content, in units of the camera; 4 on each side. */
    public ButtonStyle setPadding(float left, float top, float right, float bottom) {
        paddingLeft = Math.max(0, left);
        paddingTop = Math.max(0, top);
        paddingRight = Math.max(0, right);
        paddingBottom = Math.max(0, bottom);
        return this;
    }

    public float paddingLeft() {
        return paddingLeft;
    }

    public float paddingTop() {
        return paddingTop;
    }

    public float paddingRight() {
        return paddingRight;
    }

    public float paddingBottom() {
        return paddingBottom;
    }

    /** Unloads the background and the icon (a drawing shared by several styles: unload it once, by its owner). */
    public void unload() {
        if (background != null)
            background.unload();
        if (icon != null && icon != background)
            icon.unload();
    }
}
