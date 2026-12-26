package io.github.mightycode.mightylib.graphics.gui;

import io.github.mightycode.mightylib.utils.math.color.ColorList;

import java.util.Objects;

/**
 * How a Slider looks: its bar, the part of it before the handle and the handle (IGUIDrawable, drawn in the state of
 * the slider), and their sizes. By default a dark gray bar and a gray handle, lighter while selected. Shared by its
 * sliders, never copied: a change is seen by all of them at their next display. The owner of the style unloads it
 * (unload) after its sliders. Setters return this style.
 */
public final class SliderStyle {
    // Those of the style until others are given
    private final IGUIDrawable ownBar = new ColorDrawable(ColorList.DarkGrey());
    private final IGUIDrawable ownHandle = new ColorDrawable(ColorList.Grey())
            .setColor(EGUIState.HOVERED, ColorList.LightGrey())
            .setColor(EGUIState.PRESSED, ColorList.LightLightGrey());

    private IGUIDrawable bar = ownBar;
    private IGUIDrawable fill;
    private IGUIDrawable handle = ownHandle;
    // 0: by default, in proportion to the slider
    private float barThickness, handleLength, handleThickness;

    /** The bar, drawn all along the slider; null for none. */
    public SliderStyle setBar(IGUIDrawable bar) {
        this.bar = bar;
        return this;
    }

    public IGUIDrawable bar() {
        return bar;
    }

    /** The part of the bar before the handle (left of it, above it), drawn over the bar; null for none, the default. */
    public SliderStyle setFill(IGUIDrawable fill) {
        this.fill = fill;
        return this;
    }

    public IGUIDrawable fill() {
        return fill;
    }

    /** The handle, PRESSED while it is dragged: a drawing that shows HOVERED shows the slider selected. */
    public SliderStyle setHandle(IGUIDrawable handle) {
        this.handle = Objects.requireNonNull(handle, "handle");
        return this;
    }

    public IGUIDrawable handle() {
        return handle;
    }

    /** The thickness of the bar, in units of the camera; 0, the default, for a tenth of the slider. */
    public SliderStyle setBarThickness(float thickness) {
        barThickness = Math.max(0, thickness);
        return this;
    }

    public float barThickness() {
        return barThickness;
    }

    /**
     * The size of the handle along the bar and across it, in units of the camera; 0, the default, for about a third of
     * the thickness of the slider.
     */
    public SliderStyle setHandleSize(float length, float thickness) {
        handleLength = Math.max(0, length);
        handleThickness = Math.max(0, thickness);
        return this;
    }

    public float handleLength() {
        return handleLength;
    }

    public float handleThickness() {
        return handleThickness;
    }

    /** Unloads the drawings (one shared by several styles: unload it once, by its owner). */
    public void unload() {
        ownBar.unload();
        ownHandle.unload();
        if (bar != null)
            bar.unload();
        if (fill != null && fill != bar)
            fill.unload();
        if (handle != bar && handle != fill)
            handle.unload();
    }
}
