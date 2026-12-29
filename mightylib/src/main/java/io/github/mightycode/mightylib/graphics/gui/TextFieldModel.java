package io.github.mightycode.mightylib.graphics.gui;

import io.github.mightycode.mightylib.inputs.InputFocus;
import io.github.mightycode.mightylib.inputs.KeyEvent;
import io.github.mightycode.mightylib.inputs.text.ClickCounter;
import io.github.mightycode.mightylib.inputs.text.CommandLineEditor;
import io.github.mightycode.mightylib.inputs.text.IClipboard;
import io.github.mightycode.mightylib.inputs.text.LineEditKeys;

import java.util.Collections;
import java.util.List;
import java.util.function.ToDoubleFunction;

import static org.lwjgl.glfw.GLFW.*;

/**
 * What a text field does with the inputs of a tick, without GL: takes the focus on a click inside, gives it back on
 * a click outside, Escape, Enter, Up, Down or Tab, edits the line with the keys the console shares (LineEditKeys), and
 * keeps the part of the line shown around the cursor. The TextField draws it.
 */
public final class TextFieldModel {
    /** The inputs of one tick, read raw (what the owner of the focus reads). */
    static final class Tick {
        String typedText = "";
        List<KeyEvent> keys = Collections.emptyList();
        IClipboard clipboard;
        // The left button of the mouse
        boolean mousePressed;
        boolean mouseHeld;
        boolean shift;
        // The cursor is over the field
        boolean mouseInside;
        // Pixels from the left of the text area, and from the top of the field
        float mouseX;
        float mouseY;
        // Time of the tick (System.nanoTime): double and triple clicks
        long nanoTime;
    }

    private final Object owner;
    private final CommandLineEditor editor = new CommandLineEditor(1);
    private final ToDoubleFunction<CharSequence> width;

    private boolean changed;
    private boolean submitted;
    private int leftWith = -1;
    private boolean leftBackward;
    private boolean dragging;
    // Double click: the word, triple click: the whole line (like the command line of the console)
    private final ClickCounter clicks = new ClickCounter();

    // First character shown (the line scrolls around the cursor) and width of the text area
    private int scroll;
    private float available = 1;

    /**
     * @param owner the object that holds the focus of the window (the field)
     * @param width width of a text in the font of the field, linear in its length
     */
    public TextFieldModel(Object owner, ToDoubleFunction<CharSequence> width) {
        this.owner = owner;
        this.width = width;
    }

    public CommandLineEditor editor() { return editor; }

    public String getText() { return editor.getText(); }

    /** Replaces the text (cursor at the end); not told as a change. */
    public void setText(String text) {
        editor.setText(text == null ? "" : text);
        scroll = 0;
    }

    /** The most characters of the text; a longer one is cut at once, not told as a change. */
    public void setMaxLength(int maxLength) {
        editor.setMaxLength(maxLength);
        keepCursorVisible();
    }

    /** True at the tick the text changed (typed, deleted, pasted). */
    public boolean isChanged() { return changed; }

    /** True at the tick Enter was pressed in the field. */
    public boolean isSubmitted() { return submitted; }

    /**
     * The key (GLFW_KEY_ESCAPE, ENTER, KP_ENTER, UP, DOWN, TAB) that gave the focus back at this tick, -1 if none (a click
     * elsewhere is not a key): the scene decides what Down or Escape mean.
     */
    public int getLeftWith() { return leftWith; }

    /** True when that key was held with Shift: Tab then goes to the previous element. */
    public boolean isLeftBackward() { return leftBackward; }

    public boolean hasFocus(InputFocus focus) { return focus.isCurrent(owner); }

    /** The width of the text area; another one shows the line from its start, as setText does. */
    public void setAvailableWidth(float available) {
        float wanted = Math.max(1, available);
        if (wanted == this.available)
            return;

        this.available = wanted;
        scroll = 0;
    }

    // No longer updated: neither what the last tick told, nor a drag, stays
    void stop() {
        clearTick();
        dragging = false;
    }

    private void clearTick() {
        changed = false;
        submitted = false;
        leftWith = -1;
        leftBackward = false;
    }

    void update(InputFocus focus, Tick tick) {
        clearTick();

        boolean focusedAtStart = focus.isCurrent(owner);
        if (tick.mousePressed)
            press(focus, tick);

        if (!tick.mouseHeld)
            dragging = false;
        else if (dragging && !tick.mousePressed && focus.isCurrent(owner))
            editor.moveTo(indexAt(tick.mouseX), true);

        // What was typed before the focus came is not for the field (InputFocus)
        if (!focusedAtStart || !focus.isCurrent(owner))
            return;

        String before = editor.getText();
        // The text and the keys in the order they came: what follows a key that gives the focus back is lost
        String text = tick.typedText == null ? "" : tick.typedText;
        int inserted = 0;
        boolean left = false;
        for (KeyEvent key : tick.keys) {
            int typedBefore = key.textBefore(text.length());
            if (typedBefore > inserted) {
                editor.insert(text.substring(inserted, typedBefore));
                inserted = typedBefore;
            }

            boolean leaving = IsLeavingKey(key.key());
            // A held key that leaves the field repeats: only the first one counts
            if (leaving && key.isRepeat())
                continue;

            if (leaving) {
                submitted = key.key() == GLFW_KEY_ENTER || key.key() == GLFW_KEY_KP_ENTER;
                leftWith = key.key();
                leftBackward = key.isShift();
                focus.release(owner);
                left = true;
                break;
            }

            if (!LineEditKeys.Handle(editor, key))
                LineEditKeys.HandleShortcut(editor, key, tick.clipboard);
        }
        if (!left && inserted < text.length())
            editor.insert(text.substring(inserted));

        changed = !before.equals(editor.getText());
        keepCursorVisible();
    }

    // The keys that give the focus back: Escape, Enter, and Up, Down and Tab (a one-line field has no use for them)
    private static boolean IsLeavingKey(int key) {
        return key == GLFW_KEY_ESCAPE || key == GLFW_KEY_ENTER || key == GLFW_KEY_KP_ENTER
                || key == GLFW_KEY_UP || key == GLFW_KEY_DOWN || key == GLFW_KEY_TAB;
    }

    private void press(InputFocus focus, Tick tick) {
        if (tick.mouseInside) {
            focus.request(owner);
            int index = indexAt(tick.mouseX);
            switch (clicks.press(tick.mouseX, tick.mouseY, tick.nanoTime)) {
                case 2:
                    editor.selectWordAt(index);
                    dragging = false;
                    break;
                case 3:
                    editor.selectAll();
                    dragging = false;
                    break;
                default:
                    editor.moveTo(index, tick.shift);
                    dragging = true;
                    break;
            }
        } else {
            // A click elsewhere ends the series: the next one in the field is a single click
            clicks.reset();
            if (focus.isRequested(owner)) {
                // The click is still for what is under the cursor
                focus.releaseForClick(owner);
                dragging = false;
            }
        }
    }

    // ---- What is shown ----

    /** First character of the line shown. */
    public int visibleStart() { return scroll; }

    /** After the last character of the line shown. */
    public int visibleEnd() {
        String text = editor.getText();
        int end = scroll;
        float used = 0;
        while (end < text.length()) {
            float advance = (float) width.applyAsDouble(text.subSequence(end, end + 1));
            if (used + advance > available)
                break;
            used += advance;
            ++end;
        }
        return end;
    }

    /** Pixels from the left of the text area to the character of the line. */
    public float xOf(int index) {
        String text = editor.getText();
        int clamped = Math.max(scroll, Math.min(index, text.length()));
        return (float) width.applyAsDouble(text.subSequence(scroll, clamped));
    }

    // The index of the line under x (pixels from the left of the text area), the nearest one
    int indexAt(float x) {
        String text = editor.getText();
        int index = scroll;
        float position = 0;
        while (index < text.length()) {
            float advance = (float) width.applyAsDouble(text.subSequence(index, index + 1));
            if (x < position + advance * 0.5f)
                break;
            position += advance;
            ++index;
        }
        return index;
    }

    // The line scrolls so that the cursor stays in the text area
    void keepCursorVisible() {
        String text = editor.getText();
        int cursor = editor.getCursor();
        scroll = Math.min(scroll, Math.min(cursor, text.length()));
        while (scroll < cursor && width.applyAsDouble(text.subSequence(scroll, cursor)) > available)
            ++scroll;
    }
}
