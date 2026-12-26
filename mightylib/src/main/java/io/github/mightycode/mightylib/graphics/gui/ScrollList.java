package io.github.mightycode.mightylib.graphics.gui;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.inputs.EInputState;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.inputs.KeyRepeat;
import io.github.mightycode.mightylib.inputs.MouseManager;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.List;

/**
 * Vertical list of text rows, scrolled with the mouse wheel.
 * Only the visible rows exist as GL objects (a fixed pool of buttons re-filled on scroll),
 * so the number of items does not matter.
 *
 * <p>One row is selected as long as there is an item: by the keyboard, by the mouse moving over a row, or by
 * setSelected. The list scrolls to keep it shown. The row under the mouse is getHovered() ; a keyboard move or new
 * items hide the hover until the mouse moves again. The rows are Buttons of a row style (setRowStyle): by default a
 * text on a faintly darkened band while hovered.
 *
 * <p>In a group (GUIGroup), Up and Down move the selected row until the ends of the list, then leave it; an empty list
 * is skipped, and the row is shown selected only while the list is. By itself, the scene gives it its actions
 * (setupKeyboardActions, setupActivationActions) and calls update() once a tick, its row always shown selected.
 */
public final class ScrollList extends GUI {
    private static final float SCROLLBAR_WIDTH = 6f;

    private final WindowContext context;

    private final float x, y, width, height;
    private final float rowHeight;
    private final int visibleRows;

    private final List<Button> rows;
    // The style of the rows by default, unloaded by the list; null once another one is given
    private ButtonStyle ownRowStyle;
    private final RectangleRenderer scrollTrack, scrollThumb;

    private final ListSelection<String> selection;
    private int hovered = -1;
    // After a keyboard move or new items: the mouse resting on a row is not a choice until it moves
    private boolean hoverSuppressed;
    private InputAction[] activationActions = new InputAction[0];

    private InputAction actionUp, actionDown;
    private final KeyRepeat repeatUp = new KeyRepeat();
    private final KeyRepeat repeatDown = new KeyRepeat();
    private InputAction[] keyboardActivationActions = new InputAction[0];

    // The row activated at this tick, -1 for none; the activation held shows it pressed
    private int activated = -1;
    private boolean pressed;
    // 1: the click began beside the rows (the scroll bar), it activates none
    private final ClickTarget clickedBeside = new ClickTarget();

    private boolean needRefill = true;
    private final Vector2f cursor = new Vector2f();

    /** @param x, y, width, height area in virtual pixels (x, y = top left) */
    public ScrollList(WindowContext context, float x, float y, float width, float height,
                      float rowHeight, String fontName, float fontSize) {
        super();
        this.context = context;
        // Its rows too are on the screen camera of the view
        Camera2D camera = referenceCamera();

        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.rowHeight = rowHeight;
        this.visibleRows = Math.max(1, (int) (height / rowHeight));
        this.selection = new ListSelection<>(visibleRows);

        ownRowStyle = DefaultRowStyle();
        rows = new ArrayList<>();
        for (int i = 0; i < visibleRows; i++) {
            Button row = new Button(context, ownRowStyle, camera);
            row.text().setFont(fontName).setFontSize(fontSize);
            row.setPosition(x, y + rowHeight * i).setSize(width - SCROLLBAR_WIDTH, rowHeight);
            rows.add(row);
        }

        scrollTrack = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
        scrollTrack.setReferenceCamera(camera);
        scrollTrack.setColorMode(new Color4f(0f, 0f, 0f, 0.15f));
        scrollTrack.setPosition(new Vector2f(x + width - SCROLLBAR_WIDTH, y));
        scrollTrack.setSizePix(SCROLLBAR_WIDTH, height);

        scrollThumb = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
        scrollThumb.setReferenceCamera(camera);
        scrollThumb.setColorMode(new Color4f(0f, 0f, 0f, 0.5f));
        scrollThumb.setPosition(new Vector2f(x + width - SCROLLBAR_WIDTH, y));
        scrollThumb.setSizePix(SCROLLBAR_WIDTH, height);
    }

    // A text, gray (0.3) on a faintly darkened band while hovered or pressed
    private static ButtonStyle DefaultRowStyle() {
        return ButtonStyle.textOnly().setBackground(new ColorDrawable(new Color4f(0f, 0f, 0f, 0f))
                .setColor(EGUIState.HOVERED, new Color4f(0f, 0f, 0f, 0.08f))
                .setColor(EGUIState.PRESSED, new Color4f(0f, 0f, 0f, 0.16f)));
    }

    /**
     * The style of the rows (their font stays): shared, unloaded by its owner; the style of the list by default is
     * unloaded at once.
     */
    public ScrollList setRowStyle(ButtonStyle style) {
        for (Button row : rows)
            row.setStyle(style);
        if (ownRowStyle != null && ownRowStyle != style) {
            ownRowStyle.unload();
            ownRowStyle = null;
        }
        return this;
    }

    public ButtonStyle getRowStyle() {
        return rows.get(0).style();
    }

    /**
     * Replaces the items. The selection stays on the same item if it is still there, otherwise it goes to the first.
     */
    public void setItems(List<String> newItems) {
        boolean wasUsable = isUsable();
        selection.setItems(newItems);
        hovered = -1;
        activated = -1;
        hoverSuppressed = true;
        needRefill = true;
        usableChanged(wasUsable);
    }

    /** Index in the items of the row under the mouse, null if none (or hidden by the keyboard, see above). */
    public Integer getHovered() {
        return hovered < 0 ? null : hovered;
    }

    /** Index in the items of the selected row, null if the list is empty. */
    public Integer getSelected() {
        return selection.selected() < 0 ? null : selection.selected();
    }

    /** The selected row, scrolling to show it. */
    public void setSelected(int index) {
        if (selection.select(index))
            hoverSuppressed = true;
        needRefill = true;
    }

    /**
     * The row to show information about : the hovered one, otherwise the selected one. Null if the list is empty.
     */
    public Integer getActive() {
        return hovered >= 0 ? Integer.valueOf(hovered) : getSelected();
    }

    /** One row up (negative) or down, without loop ; false when already at the end. */
    public boolean moveSelection(int delta) {
        boolean moved = selection.move(delta);
        if (moved) {
            hoverSuppressed = true;
            needRefill = true;
        }

        return moved;
    }

    public boolean isSelectionAtStart() { return selection.isAtStart(); }

    public boolean isSelectionAtEnd() { return selection.isAtEnd(); }

    /**
     * Keyboard : up and down move the selection (update), the activation actions (Enter...) activate the selected
     * row, each on its own trigger. For a list that is in no group.
     */
    public void setupKeyboardActions(InputAction up, InputAction down, InputAction... activationActions) {
        this.actionUp = up;
        this.actionDown = down;
        this.keyboardActivationActions = activationActions;
    }

    /**
     * Up and down held move the selection again and again : after the delay, one row at each interval (seconds).
     * By default, the repeat of the keyboards of the system (0.5 s, then 30 rows a second).
     */
    public void setKeyRepeat(float delay, float interval) {
        repeatUp.setRepeat(delay, interval);
        repeatDown.setRepeat(delay, interval);
    }

    /** Actions (left click...) that activate the row under the mouse, for a list that is in no group. */
    public void setupActivationActions(InputAction... actionIds) {
        this.activationActions = actionIds;
    }

    /**
     * Index in the items of the row activated by the last update (clicked, or selected and validated), null for none.
     */
    public Integer getActivated() {
        return activated < 0 ? null : activated;
    }

    public int getFirstVisible() {
        return selection.first();
    }

    public int getVisibleRows() {
        return visibleRows;
    }

    public void scrollTo(int newFirst) {
        if (selection.scrollTo(newFirst))
            needRefill = true;
    }

    /**
     * Updates by the real duration of the last tick of the engine of the current thread
     * ({@link GameTime#RealDeltaTime()}): the list keeps scrolling in a pause of the game.
     */
    public void update() {
        update(GameTime.RealDeltaTime());
    }

    /**
     * Reads the mouse and the actions given to the list, for a list that is in no group; the held actions repeat over
     * this time, in seconds.
     */
    public void update(float seconds) {
        activated = -1;
        pressed = false;
        if (!isUsable())
            return;

        IInputManager inputs = context.getInputManager();
        boolean wheeled = scrollByWheel(context.getMouseManager(), GUIMouseSelected());
        if (actionDown != null) {
            for (int steps = steps(repeatDown, actionDown, seconds); steps > 0; --steps)
                moveSelection(1);
        }
        if (actionUp != null) {
            for (int steps = steps(repeatUp, actionUp, seconds); steps > 0; --steps)
                moveSelection(-1);
        }

        // A click on a row is a choice even if the mouse did not move since the keyboard did
        boolean clicked = false;
        for (InputAction action : activationActions) {
            clicked |= inputs.isInput(action, getTrigger());
            pressed |= inputs.getState(action);
        }
        followMouse(context.getMouseManager(), GUIMouseSelected(), wheeled || clicked);

        if (clicked && hovered >= 0)
            activated = hovered;
        for (InputAction action : keyboardActivationActions) {
            if (activated < 0 && inputs.isInput(action, getTrigger()))
                activated = selection.selected();
        }
    }

    private int steps(KeyRepeat repeat, InputAction action, float seconds) {
        IInputManager inputs = context.getInputManager();
        return repeat.update(inputs.inputPressed(action), inputs.getState(action), seconds);
    }

    // ---- In a group ----

    /** Up and Down move the selected row; at the ends, they leave the list. */
    @Override
    public boolean navigate(EDirection direction) {
        if (direction == EDirection.Up)
            return moveSelection(-1);
        return direction == EDirection.Down && moveSelection(1);
    }

    /** The wheel and the row under the mouse. */
    @Override
    public void tick(GUITick tick) {
        activated = -1;
        pressed = state() == EGUIState.PRESSED;
        boolean over = tick.isMouseOver();
        boolean clicked = tick.isClicked();
        boolean wheeled = scrollByWheel(tick.mouse(), over);
        followMouse(tick.mouse(), over, wheeled || clicked);
        clickedBeside.update(tick, hovered < 0 ? 1 : 0);
    }

    /** Activates the selected row (getActivated), unless the click was on the scroll bar. */
    @Override
    public void validated() {
        if (clickedBeside.target() == 0)
            activated = selection.selected();
    }

    @Override
    public void interrupted() {
        hovered = -1;
        activated = -1;
        pressed = false;
        clickedBeside.clear();
    }

    @Override
    boolean hasContent() {
        return selection.count() > 0;
    }

    // ---- Mouse ----

    // True if the wheel turned over the list
    private boolean scrollByWheel(MouseManager mouse, boolean over) {
        float wheel = over ? mouse.getMouseScroll().y : 0;
        // Positive y : wheel up, so the list goes toward its start
        if (wheel != 0)
            scrollTo(selection.first() - Math.round(wheel * 2f));
        return wheel != 0;
    }

    // The row under the mouse, hovered; chosen: the wheel or a click makes it a choice, as a move of the mouse
    private void followMouse(MouseManager mouse, boolean over, boolean chosen) {
        boolean choice = chosen || (mouse != null
                && (mouse.posX() != mouse.oldPosX() || mouse.posY() != mouse.oldPosY()));
        if (choice)
            hoverSuppressed = false;
        hovered = over && !hoverSuppressed ? itemAt(mouse) : -1;

        // Up and Down go on from the row the mouse shows
        if (choice && hovered >= 0 && selection.select(hovered))
            needRefill = true;
    }

    // The item of the band of a row (the scroll bar excluded), -1 for none
    private int itemAt(MouseManager mouse) {
        referenceCamera().screenToWorld(mouse.posX(), mouse.posY(), cursor);
        int row = (int) ((cursor.y - y) / rowHeight);
        int item = selection.first() + row;
        boolean inBand = cursor.x <= x + width - SCROLLBAR_WIDTH && row >= 0 && row < visibleRows;
        return inBand && item < selection.count() ? item : -1;
    }

    /** True when the mouse is over the list, its scroll bar included. */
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

    @Override
    public boolean mouseDisableIt() {
        return true;
    }

    // ---- Drawing ----

    private void refill() {
        for (int i = 0; i < visibleRows; i++) {
            int item = selection.first() + i;
            rows.get(i).setText(item < selection.count() ? selection.items().get(item) : "");
        }

        needRefill = false;
    }

    private EGUIState rowState(int item) {
        if (!isEnabled())
            return EGUIState.DISABLED;
        // In a group, a single element is shown selected
        boolean shown = group() == null || state() != EGUIState.NORMAL;
        int active = hovered >= 0 ? hovered : selection.selected();
        if (!shown || item != active)
            return EGUIState.NORMAL;
        return pressed ? EGUIState.PRESSED : EGUIState.HOVERED;
    }

    private void updateThumb() {
        float ratio = Math.min(1f, visibleRows / (float) Math.max(1, selection.count()));
        float thumbHeight = Math.max(rowHeight * 0.5f, height * ratio);
        int maxFirst = Math.max(1, selection.count() - visibleRows);
        float thumbY = y + (height - thumbHeight) * (selection.first() / (float) maxFirst);

        scrollThumb.setSizePix(SCROLLBAR_WIDTH, thumbHeight);
        scrollThumb.setPosition(new Vector2f(x + width - SCROLLBAR_WIDTH, thumbY));
    }

    @Override
    public void display() {
        if (needRefill)
            refill();
        for (int i = 0; i < visibleRows; i++) {
            int item = selection.first() + i;
            // A row without item: neither text nor band
            if (item >= selection.count())
                break;
            rows.get(i).showState(rowState(item));
            rows.get(i).display();
        }

        if (selection.count() > visibleRows) {
            updateThumb();
            scrollTrack.display();
            scrollThumb.display();
        }
    }

    @Override
    public void unload() {
        for (Button row : rows)
            row.unload();
        if (ownRowStyle != null)
            ownRowStyle.unload();

        scrollTrack.unload();
        scrollThumb.unload();
    }
}
