package io.github.mightycode.mightylib.graphics.gui;

import io.github.mightycode.mightylib.inputs.MouseManager;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;
import org.joml.Vector4f;

import java.util.Objects;
import java.util.function.DoubleConsumer;

/**
 * A value chosen by a handle along a bar, horizontal or vertical: a click on the slider brings the handle there and
 * drags it until the release; in a group (GUIGroup), the two directions of its axis move the value by a step, held too.
 * Its rectangle is given by its top left corner and its size, in units of its camera (virtual pixels of the screen by
 * default). Its style is shared, never copied (SliderStyle).
 */
public final class Slider extends GUI {
    private static final int MAX_DIGIT_PRECISION = 9;
    // The steps by default in the whole bar
    private static final int DEFAULT_STEPS = 20;
    // Of the thickness of the slider, for the sizes the style does not give
    private static final float BAR_THICKNESS = 0.1f, HANDLE_LENGTH = 0.28f, HANDLE_THICKNESS = 0.32f;
    // A value this close to a step counted from the minimum is on it: no error kept from one step to the next
    private static final double SNAP = 1e-6;

    private final WindowContext context;
    private final boolean horizontal;
    private SliderStyle style;

    private float x, y, width, height;
    // At the start of the bar (left, top) and at its end
    private double minValue, maxValue;
    private double currentValue;
    // 0: by default
    private double step;
    // Maximum number of digits after the decimal point, -1 for no rounding
    private int maxPrecision = -1;
    private DoubleConsumer changeListener;

    private boolean dragging;
    private final Vector2f cursor = new Vector2f();

    /** A slider drawn with the screen camera of the current view, at its minimum. */
    public Slider(WindowContext context, SliderStyle style, EOrientation orientation, double minValue,
                  double maxValue) {
        this(context, style, orientation, minValue, maxValue, Views.current().screenCamera2D());
    }

    /**
     * A slider drawn with this camera: its rectangle in its units.
     * @param minValue the value at the start of the bar: its left side, or its top
     * @param maxValue the value at its end, below the minimum if the values go down along the bar
     */
    public Slider(WindowContext context, SliderStyle style, EOrientation orientation, double minValue,
                  double maxValue, Camera2D camera) {
        super(camera);
        if (!Double.isFinite(minValue) || !Double.isFinite(maxValue) || minValue == maxValue)
            throw new IllegalArgumentException("A slider from " + minValue + " to " + maxValue);

        this.context = Objects.requireNonNull(context, "context");
        this.style = Objects.requireNonNull(style, "style");
        horizontal = Objects.requireNonNull(orientation, "orientation") == EOrientation.HORIZONTAL;
        this.minValue = minValue;
        this.maxValue = maxValue;
        currentValue = minValue;
    }

    /** The top left corner, in units of the camera of the slider. */
    public Slider setPosition(float x, float y) {
        this.x = x;
        this.y = y;
        return this;
    }

    /** The size of the whole slider, its handle included, in units of its camera (negative values are taken as 0). */
    public Slider setSize(float width, float height) {
        this.width = Math.max(0, width);
        this.height = Math.max(0, height);
        return this;
    }

    public SliderStyle style() {
        return style;
    }

    public Slider setStyle(SliderStyle style) {
        this.style = Objects.requireNonNull(style, "style");
        return this;
    }

    // ---- Value ----

    /** Sets the value, kept between the bounds, without telling onChange nor rounding it. */
    public Slider setValue(double value) {
        currentValue = clamp(value);
        return this;
    }

    public double getCurrentValue() {
        return currentValue;
    }

    /** Told the value each time the player changes it (a drag, a step), not by setValue; one listener, null for none. */
    public Slider onChange(DoubleConsumer listener) {
        changeListener = listener;
        return this;
    }

    /**
     * What a press of a direction adds or removes; 0, the default, for a twentieth of the whole. With a precision, a
     * step is at least its last digit.
     */
    public Slider setStep(double step) {
        if (!(step >= 0))
            throw new IllegalArgumentException("A step of " + step);

        this.step = step;
        return this;
    }

    public double getStep() {
        double wanted = step > 0 ? step : Math.abs(maxValue - minValue) / DEFAULT_STEPS;
        // Below the precision, the rounding would bring the value back
        return maxPrecision < 0 ? wanted : Math.max(wanted, Math.pow(10, -maxPrecision));
    }

    /** Puts the maximum at the start of the bar and the minimum at its end, or back; the value is kept. */
    public Slider invertMinMax() {
        double temp = minValue;
        minValue = maxValue;
        maxValue = temp;
        return this;
    }

    /** The digits kept after the decimal point of a value chosen by the player, 9 at most; negative for all of them. */
    public Slider setMaxPrecision(int digits) {
        maxPrecision = CapPrecision(digits);
        return this;
    }

    public int getMaxPrecision() {
        return maxPrecision;
    }

    /** The value at the start of the bar, above getMaxValue when they are inverted. */
    public double getMinValue() {
        return minValue;
    }

    /** The value at the end of the bar. */
    public double getMaxValue() {
        return maxValue;
    }

    public boolean isGettingDragged() {
        return dragging;
    }

    private double clamp(double value) {
        return Math.max(Math.min(minValue, maxValue), Math.min(Math.max(minValue, maxValue), value));
    }

    // Rounds to the nearest value with this number of digits after the decimal point, a tie upwards
    // (negative: no rounding)
    static double RoundToPrecision(double value, int precision) {
        if (precision < 0)
            return value;

        double scale = Math.pow(10, precision);
        return Math.floor(value * scale + 0.5) / scale;
    }

    // A negative value disables the rounding, a too large one is capped
    static int CapPrecision(int precision) {
        return precision < 0 ? -1 : Math.min(precision, MAX_DIGIT_PRECISION);
    }

    // Chosen by the player
    private void change(double value) {
        double rounded = clamp(RoundToPrecision(value, maxPrecision));
        if (rounded == currentValue)
            return;

        currentValue = rounded;
        if (changeListener != null)
            changeListener.accept(rounded);
    }

    // The value a step further along the bar (1) or back (-1)
    static double Stepped(double value, double min, double max, double step, int way) {
        double along = max > min ? step : -step;
        double steps = (value - min) / along;
        double nearest = Math.rint(steps);
        // The last step may be shorter than the others: back from the end, only that one
        if (way < 0 && value == max && Math.abs(steps - nearest) >= SNAP)
            return min + Math.floor(steps) * along;
        return min + ((Math.abs(steps - nearest) < SNAP ? nearest : steps) + way) * along;
    }

    // ---- Inputs ----

    /** The two directions of the bar move the handle by a step, even at its end: the other two leave the slider. */
    @Override
    public boolean navigate(EDirection direction) {
        boolean along = direction == (horizontal ? EDirection.Right : EDirection.Down);
        if (!along && direction != (horizontal ? EDirection.Left : EDirection.Up))
            return false;

        change(Stepped(currentValue, minValue, maxValue, getStep(), along ? 1 : -1));
        return true;
    }

    /** The drag of the handle. */
    @Override
    public void tick(GUITick tick) {
        if (tick.isClicked())
            dragging = true;
        // Held, not released: the release is not seen when the focus of the inputs changed meanwhile
        else if (dragging && !tick.isClickHeld())
            dragging = false;
        if (!dragging || tick.mouse() == null)
            return;

        referenceCamera().screenToWorld(tick.mouse().posX(), tick.mouse().posY(), cursor);
        float half = handleLength() * 0.5f;
        float travel = length() - handleLength();
        float place = horizontal ? cursor.x - x - half : cursor.y - y - half;
        double part = travel <= 0 ? 0 : Math.max(0, Math.min(1, place / (double) travel));
        change(minValue + part * (maxValue - minValue));
    }

    @Override
    public boolean holdsMouse() {
        return dragging;
    }

    @Override
    public void interrupted() {
        dragging = false;
    }

    /** True when the mouse is in the rectangle of the slider. */
    @Override
    public boolean GUIMouseSelected() {
        MouseManager mouse = context.getMouseManager();
        referenceCamera().screenToWorld(mouse.posX(), mouse.posY(), cursor);
        return Button.Contains(x, y, width, height, cursor.x, cursor.y);
    }

    @Override
    public void bounds(Vector4f destination) {
        destination.set(x, y, x + width, y + height);
    }

    // ---- Drawing ----

    private float length() {
        return horizontal ? width : height;
    }

    private float thickness() {
        return horizontal ? height : width;
    }

    private float handleLength() {
        float wanted = style.handleLength() > 0 ? style.handleLength() : Math.min(width, height) * HANDLE_LENGTH;
        return Math.min(wanted, length());
    }

    @Override
    public void display() {
        EGUIState state = dragging ? EGUIState.PRESSED : state();
        float handleLength = handleLength();
        double part = (currentValue - minValue) / (maxValue - minValue);
        float handleStart = (float) (part * (length() - handleLength));
        float barThickness = style.barThickness() > 0 ? style.barThickness() : thickness() * BAR_THICKNESS;
        float handleThickness = style.handleThickness() > 0 ? style.handleThickness()
                : Math.min(width, height) * HANDLE_THICKNESS;

        draw(style.bar(), 0, length(), barThickness, state);
        draw(style.fill(), 0, handleStart + handleLength * 0.5f, barThickness, state);
        draw(style.handle(), handleStart, handleLength, handleThickness, state);
    }

    // A part of the slider from this place along it, in the middle of its thickness
    private void draw(IGUIDrawable drawable, float start, float length, float thickness, EGUIState state) {
        if (drawable == null)
            return;

        float side = (thickness() - thickness) * 0.5f;
        if (horizontal)
            drawable.draw(referenceCamera(), x + start, y + side, length, thickness, state);
        else
            drawable.draw(referenceCamera(), x + side, y + start, thickness, length, state);
    }

    /** Nothing: the style stays (its owner unloads it). */
    @Override
    public void unload() {
        // The drawings are those of the style
    }
}
