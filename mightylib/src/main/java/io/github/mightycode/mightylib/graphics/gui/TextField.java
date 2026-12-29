package io.github.mightycode.mightylib.graphics.gui;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.InputFocus;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.inputs.MouseManager;
import io.github.mightycode.mightylib.inputs.internal.InputsAccess;
import io.github.mightycode.mightylib.inputs.text.IClipboard;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;
import org.joml.Vector4f;

import static org.lwjgl.glfw.GLFW.*;

/**
 * A one-line text field. A click in it, or a validation in a group (GUIGroup), starts the typing: it takes the focus of
 * the inputs of its window, so that the scene reads no key (IInputManager.focus: InputFocus). A click elsewhere,
 * Escape and Enter give it back; Up, Down, Tab and Shift+Tab too, and select another element of the group. Edits with
 * the keys of the console command line (cursor, selection, words, Ctrl+A/C/X/V) and a hint is shown while it is empty.
 * Without group, the scene calls update() once per tick; it then reads isChanged(), isSubmitted() and getLeftWith().
 */
public final class TextField extends GUI {
    private static final float PADDING = 8f;
    private static final long CURSOR_BLINK_NANOSECONDS = 500_000_000L;

    // Background: focused (typing), selected (under the mouse or in its group), or neither
    private static final Color4f FOCUSED_COLOR = new Color4f(0.2f, 0.24f, 0.36f, 1f);
    private static final Color4f SELECTED_COLOR = new Color4f(0.17f, 0.18f, 0.26f, 1f);
    private static final Color4f IDLE_COLOR = new Color4f(0.12f, 0.12f, 0.16f, 1f);

    // The text of a disabled field is as gray as the hint
    private static final Color4f TEXT_COLOR = new Color4f(1f, 1f, 1f, 1f);
    private static final Color4f HINT_COLOR = new Color4f(0.55f, 0.55f, 0.6f, 1f);

    private final WindowContext context;
    private float x, y, width, height;

    private final TextFieldModel model;
    private final TextFieldModel.Tick tick = new TextFieldModel.Tick();

    private final RectangleRenderer background;
    private final RectangleRenderer selection;
    private final RectangleRenderer cursor;
    private final Text text;
    private final Text hint;
    // The color the background has now, set again only when it changes
    private Color4f backgroundColor;
    // Reused by display, called at each frame
    private final Vector2f drawPosition = new Vector2f();
    // Reused by GUIMouseSelected
    private final Vector2f pointer = new Vector2f();

    private final IClipboard clipboard;

    /** @param x, y, width, height area in virtual pixels (x, y = top left) */
    public TextField(WindowContext context, float x, float y, float width, float height, String fontName, float fontSize) {
        super();
        this.context = context;

        // Every part drawn with the camera that reads the mouse (the screen camera), before its sizes
        text = new Text();
        text.setReferenceCamera(referenceCamera());
        text.setFont(fontName)
                .setFontSize(fontSize)
                .setReference(EDirection.LeftUp)
                .setAlignment(ETextAlignment.Left)
                .setColor(TEXT_COLOR);

        hint = text.createCopy();
        hint.setColor(HINT_COLOR);

        model = new TextFieldModel(this, text::measureWidth);

        background = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
        background.setReferenceCamera(referenceCamera());

        selection = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
        selection.setReferenceCamera(referenceCamera());
        selection.setColorMode(new Color4f(0.25f, 0.45f, 0.9f, 0.6f));

        cursor = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
        cursor.setReferenceCamera(referenceCamera());
        cursor.setColorMode(new Color4f(1f, 1f, 1f, 1f));

        clipboard = new IClipboard() {
            @Override
            public String get() {
                return TextField.this.context.getSystemInfo().getClipboardContent();
            }

            @Override
            public void set(String content) {
                TextField.this.context.getSystemInfo().setClipboardContent(content);
            }
        };

        setPosition(x, y);
        setSize(width, height);
    }

    /** The top left corner, in units of the camera of the field; the typing goes on. */
    public TextField setPosition(float x, float y) {
        this.x = x;
        this.y = y;
        background.setPosition(drawPosition.set(x, y));
        return this;
    }

    /**
     * The size of the whole field, in units of its camera (negative values are taken as 0). The text keeps its own size:
     * too long for another width, it is shown from its start, or around the cursor while it is typed in.
     */
    public TextField setSize(float width, float height) {
        this.width = Math.max(0, width);
        this.height = Math.max(0, height);
        background.setSizePix(this.width, this.height);
        model.setAvailableWidth(this.width - 2 * PADDING);
        if (hasFocus())
            model.keepCursorVisible();
        return this;
    }

    public String getText() { return model.getText(); }

    /** Replaces the text (cursor at the end); isChanged() is not set. */
    public TextField setText(String content) {
        model.setText(content);
        return this;
    }

    /**
     * The most characters of the text ({@code String.length()}), no limit by default: what is typed or pasted beyond
     * is lost, and a longer text, there already or given to {@link #setText}, is cut without isChanged().
     * @throws IllegalArgumentException if the length is not positive
     */
    public TextField setMaxLength(int maxLength) {
        model.setMaxLength(maxLength);
        return this;
    }

    /** Shown in gray while the text is empty. */
    public TextField setHint(String content) {
        hint.setText(content);
        return this;
    }

    /** True at the tick the text changed (typed, deleted, pasted). */
    public boolean isChanged() { return model.isChanged(); }

    /** True at the tick Enter was pressed in the field. */
    public boolean isSubmitted() { return model.isSubmitted(); }

    /** The key that gave the focus back at this tick (Escape, Enter, Up, Down, Tab: GLFW_KEY_...), -1 if none. */
    public int getLeftWith() { return model.getLeftWith(); }

    /** True when that key was held with Shift: Tab then goes to the previous element. */
    public boolean isLeftBackward() { return model.isLeftBackward(); }

    public boolean hasFocus() { return focus().isCurrent(this); }

    /**
     * Starts the typing, as a click does, and selects the field in its group; nothing if it is hidden, disabled or under
     * a screen. A screen that opens or closes ends it.
     */
    public void requestFocus() {
        if (!isUsable() || !isReaderOnTop())
            return;

        focus().request(this);
        endFocusWithLayer();
    }

    private boolean isReaderOnTop() { return InputsAccess.layers().isReaderOnTop(context.getInputManager()); }

    private void endFocusWithLayer() { InputsAccess.layers().endFocusWithLayer(context.getInputManager(), this); }

    public void releaseFocus() { focus().release(this); }

    private InputFocus focus() { return context.getInputManager().focus(); }

    private boolean isInside(Vector2f point) {
        return point.x >= x && point.x <= x + width && point.y >= y && point.y <= y + height;
    }

    /** Reads the keyboard and the mouse of the window: once a tick, for a field that is in no group. */
    public void update() {
        if (isUsable())
            read(true);
    }

    /** The typing, and the click that starts it. */
    @Override
    public void tick(GUITick tick) {
        read(tick.mouse() != null);
    }

    /** Starts the typing. */
    @Override
    public void validated() {
        requestFocus();
    }

    @Override
    public void interrupted() {
        releaseFocus();
        // What the last tick told is not true forever: the field is no longer updated
        model.stop();
    }

    private void read(boolean withMouse) {
        MouseManager mouse = context.getMouseManager();
        KeyboardManager keyboard = context.getKeyboardManager();

        tick.typedText = keyboard.getRawTypedText();
        tick.keys = keyboard.getRawKeyEvents();
        tick.clipboard = clipboard;
        // Under a screen, no click starts the typing
        boolean clickable = withMouse && isReaderOnTop();
        tick.mousePressed = clickable && mouse.rawButtonPressed(GLFW_MOUSE_BUTTON_LEFT);
        tick.mouseHeld = clickable && mouse.getRawButton(GLFW_MOUSE_BUTTON_LEFT);
        tick.shift = keyboard.getRawKeyState(GLFW_KEY_LEFT_SHIFT) || keyboard.getRawKeyState(GLFW_KEY_RIGHT_SHIFT);
        // Read for a click or a drag only
        if (tick.mousePressed || tick.mouseHeld) {
            // The cursor of the window in the virtual space of the GUI, whatever the focus
            Vector2f at = referenceCamera().transformPosition(mouse.getRawVirtualPos());
            // Scrolled out of its area while typing, it may be where another element is
            tick.mouseInside = isInView() && isInside(at);
            tick.mouseX = at.x - x - PADDING;
            tick.mouseY = at.y - y;
        }
        tick.nanoTime = System.nanoTime();

        model.update(focus(), tick);
        // A click may have started the typing
        if (tick.mousePressed)
            endFocusWithLayer();
    }

    @Override
    public boolean GUIMouseSelected() {
        // Hidden by the focus of another owner: not over the field then
        MouseManager mouse = context.getMouseManager();
        return !mouse.isCaptured()
                && isInside(referenceCamera().screenToWorld(mouse.posX(), mouse.posY(), pointer));
    }

    @Override
    public void bounds(Vector4f destination) {
        destination.set(x, y, x + width, y + height);
    }

    // Updated by itself, the field has no state
    private boolean isShownSelected() {
        return group() == null ? isSelectedNow() : state() == EGUIState.HOVERED || state() == EGUIState.PRESSED;
    }

    @Override
    public void display() {
        boolean focused = hasFocus();
        Color4f color = focused ? FOCUSED_COLOR : isShownSelected() ? SELECTED_COLOR : IDLE_COLOR;
        if (color != backgroundColor) {
            backgroundColor = color;
            background.setColorMode(color);
        }
        background.display();

        float textY = y + (height - text.lineHeight()) * 0.5f;
        float textX = x + PADDING;
        String content = model.getText();

        if (content.isEmpty()) {
            hint.setPosition(drawPosition.set(textX, textY));
            hint.display();
        } else {
            int start = model.visibleStart();
            int end = model.visibleEnd();

            int from = Math.max(start, model.editor().selectionStart());
            int to = Math.min(end, model.editor().selectionEnd());
            if (focused && model.editor().hasSelection() && to > from) {
                selection.setPosition(drawPosition.set(textX + model.xOf(from), textY));
                selection.setSizePix(model.xOf(to) - model.xOf(from), text.lineHeight());
                selection.display();
            }

            text.setText(content.substring(start, end));
            text.setColor(isEnabled() ? TEXT_COLOR : HINT_COLOR);
            text.setPosition(drawPosition.set(textX, textY));
            text.display();
        }

        boolean blinkOn = (System.nanoTime() / CURSOR_BLINK_NANOSECONDS) % 2 == 0;
        if (focused && blinkOn) {
            cursor.setPosition(drawPosition.set(textX + model.xOf(model.editor().getCursor()), textY));
            cursor.setSizePix(2, text.lineHeight());
            cursor.display();
        }
    }

    @Override
    public void unload() {
        // A scene left while typing must not keep the focus
        releaseFocus();

        background.unload();
        selection.unload();
        cursor.unload();
        text.unload();
        hint.unload();
    }
}
