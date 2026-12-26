package io.github.mightycode.mightylib.graphics.gui;

import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;
import org.joml.Vector4f;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * One value among several, shown by its name between two arrows: a language, a resolution. Left and Right (in a
 * GUIGroup) and a click on an arrow choose the neighbor value; a validation, or a click between the arrows, the next
 * one. Its rectangle is given by its top left corner and its size, in units of its camera (virtual pixels of the
 * screen by default). Its styles are shared, never copied (ButtonStyle).
 */
public final class ValueSelector<T> extends GUI {
    // An arrow is as wide as high, at most this part of the selector
    private static final float LARGEST_ARROW = 0.3f;

    private final WindowContext context;
    private List<T> values;
    private int selected;
    private boolean canLoop = true;
    private Function<? super T, String> names;
    private Consumer<? super T> changeListener;

    private float x, y, width, height;
    // The background and the name, on the whole rectangle, and the two arrows over it
    private final Button name, left, right;

    // -1 the left arrow, 1 the right one, 0 none: under the mouse, and the one the click held began on
    private int arrowOver, arrowPressed;
    private boolean clickHeld;
    private final Vector2f cursor = new Vector2f();

    /** A selector drawn with the screen camera of the current view, its values shown by String.valueOf. */
    public ValueSelector(WindowContext context, ButtonStyle style, ButtonStyle arrowStyle, List<T> values) {
        this(context, style, arrowStyle, values, String::valueOf, Views.current().screenCamera2D());
    }

    /** A selector drawn with the screen camera of the current view, its values shown by the names this gives. */
    public ValueSelector(WindowContext context, ButtonStyle style, ButtonStyle arrowStyle, List<T> values,
                         Function<? super T, String> names) {
        this(context, style, arrowStyle, values, names, Views.current().screenCamera2D());
    }

    /**
     * A selector drawn with this camera: its rectangle in its units.
     * @param style      the background and the name
     * @param arrowStyle the two arrows
     * @param values     copied, without null; the first one is selected
     * @throws IllegalArgumentException without value
     */
    public ValueSelector(WindowContext context, ButtonStyle style, ButtonStyle arrowStyle, List<T> values,
                         Function<? super T, String> names, Camera2D camera) {
        super(camera);
        this.context = Objects.requireNonNull(context, "context");
        this.names = Objects.requireNonNull(names, "names");
        this.values = Checked(values);
        name = new Button(context, style, camera);
        left = new Button(context, arrowStyle, camera).setText("<");
        right = new Button(context, arrowStyle, camera).setText(">");
        showName();
    }

    private static <V> List<V> Checked(List<V> values) {
        if (values.isEmpty())
            throw new IllegalArgumentException("A selector needs a value");
        return List.copyOf(values);
    }

    /** The top left corner, in units of the camera of the selector. */
    public ValueSelector<T> setPosition(float x, float y) {
        this.x = x;
        this.y = y;
        layout();
        return this;
    }

    /** The size of the whole selector, its arrows included, in units of its camera (negative values are taken as 0). */
    public ValueSelector<T> setSize(float width, float height) {
        this.width = Math.max(0, width);
        this.height = Math.max(0, height);
        layout();
        return this;
    }

    private void layout() {
        float arrow = Math.min(height, width * LARGEST_ARROW);
        name.setPosition(x, y).setSize(width, height);
        left.setPosition(x, y).setSize(arrow, height);
        right.setPosition(x + width - arrow, y).setSize(arrow, height);
    }

    /** The font of the name and of the arrows. */
    public ValueSelector<T> setFont(String fontName) {
        name.text().setFont(fontName);
        left.text().setFont(fontName);
        right.text().setFont(fontName);
        return this;
    }

    /** The size of the name and of the arrows, in pixels of font (Text.setFontSize). */
    public ValueSelector<T> setFontSize(float size) {
        name.text().setFontSize(size);
        left.text().setFontSize(size);
        right.text().setFontSize(size);
        return this;
    }

    // ---- Values ----

    public T getSelected() {
        return values.get(selected);
    }

    /** The text shown for the selected value. */
    public String getSelectedName() {
        return name.label();
    }

    /** The values, in their order; unmodifiable. */
    public List<T> getValues() {
        return values;
    }

    /** Selects a value without telling onChange; false if it is not one of them (the selection stays). */
    public boolean select(T value) {
        int index = values.indexOf(value);
        if (index < 0)
            return false;

        selected = index;
        showName();
        return true;
    }

    /**
     * Replaces the values, without telling onChange: the selected one stays if it is still there (equals), else the
     * first one is.
     * @throws IllegalArgumentException without value
     */
    public ValueSelector<T> setValues(List<T> values) {
        List<T> checked = Checked(values);
        T before = getSelected();
        this.values = checked;
        selected = Math.max(0, checked.indexOf(before));
        showName();
        return this;
    }

    /** What gives the text of a value, read again at once: after a change of language, too. */
    public ValueSelector<T> setNames(Function<? super T, String> names) {
        this.names = Objects.requireNonNull(names, "names");
        showName();
        return this;
    }

    /** Whether the first value comes after the last one, and back; true by default. */
    public ValueSelector<T> setCanLoop(boolean canLoop) {
        this.canLoop = canLoop;
        return this;
    }

    /** Told the value each time the player changes it, not by select nor setValues; one listener, null for none. */
    public ValueSelector<T> onChange(Consumer<? super T> listener) {
        changeListener = listener;
        return this;
    }

    private void showName() {
        name.setText(String.valueOf(names.apply(values.get(selected))));
    }

    private boolean canStep(int way) {
        return canLoop ? values.size() > 1 : selected + way >= 0 && selected + way < values.size();
    }

    // Chosen by the player: the next value (1) or the previous one (-1)
    private void step(int way) {
        if (!canStep(way))
            return;

        selected = Math.floorMod(selected + way, values.size());
        showName();
        if (changeListener != null)
            changeListener.accept(getSelected());
    }

    // ---- Inputs ----

    /** Left and Right choose the neighbor value, and never leave the selector. */
    @Override
    public boolean navigate(EDirection direction) {
        if (direction != EDirection.Left && direction != EDirection.Right)
            return false;

        step(direction == EDirection.Left ? -1 : 1);
        return true;
    }

    /** The arrows under the mouse. */
    @Override
    public void tick(GUITick tick) {
        boolean held = tick.isClickHeld();
        boolean clicked = tick.isClicked();
        arrowOver = state() == EGUIState.NORMAL || !tick.isMouseOver() ? 0 : arrowAt(tick);
        if (clicked)
            arrowPressed = arrowOver;
        // Kept at the tick of the release: it validates the selector with the trigger Released
        else if (!held && !clickHeld)
            arrowPressed = 0;
        clickHeld = held;

        // Last: the listener can do anything
        if (clicked && arrowPressed != 0)
            step(arrowPressed);
    }

    private int arrowAt(GUITick tick) {
        referenceCamera().screenToWorld(tick.mouse().posX(), tick.mouse().posY(), cursor);
        if (cursor.x <= left.getX() + left.getWidth())
            return -1;
        return cursor.x >= right.getX() ? 1 : 0;
    }

    /** The next value, unless the click was on an arrow. */
    @Override
    public void validated() {
        if (arrowPressed == 0)
            step(1);
    }

    @Override
    public void interrupted() {
        arrowPressed = 0;
        clickHeld = false;
    }

    /** True when the mouse is in the rectangle of the selector. */
    @Override
    public boolean GUIMouseSelected() {
        Vector2f mouse = referenceCamera().transformPosition(context.getMouseManager().pos());
        return Button.Contains(x, y, width, height, mouse.x, mouse.y);
    }

    @Override
    public void bounds(Vector4f destination) {
        destination.set(x, y, x + width, y + height);
    }

    @Override
    public boolean mouseDisableIt() {
        return true;
    }

    // ---- Drawing ----

    @Override
    public void display() {
        name.showState(state());
        name.display();
        displayArrow(left, -1);
        displayArrow(right, 1);
    }

    // An arrow is lit on its own; one that leads nowhere is shown disabled
    private void displayArrow(Button arrow, int way) {
        EGUIState state = state();
        if (!canStep(way))
            state = EGUIState.DISABLED;
        else if (state != EGUIState.DISABLED && arrowOver != way)
            state = EGUIState.NORMAL;
        arrow.showState(state);
        arrow.display();
    }

    /** Unloads the texts; the styles stay (their owner unloads them). */
    @Override
    public void unload() {
        name.unload();
        left.unload();
        right.unload();
    }
}
