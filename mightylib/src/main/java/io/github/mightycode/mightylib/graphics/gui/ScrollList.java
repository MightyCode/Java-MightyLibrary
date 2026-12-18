package io.github.mightycode.mightylib.graphics.gui;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.inputs.EInputState;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.inputs.KeyRepeat;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;

/**
 * Vertical list of text rows, scrolled with the mouse wheel.
 * Only the visible rows exist as GL objects (a fixed pool of buttons re-filled on scroll),
 * so the number of items does not matter.
 *
 * <p>One row is selected (ListSelection) : by the keyboard (setupKeyboardActions), by the mouse moving over a row,
 * or by setSelected. The list scrolls to keep it shown. The row under the mouse is getHovered() ; a keyboard move
 * or new items hide the hover until the mouse moves again. The rows are Buttons of a row style (setRowStyle): by
 * default a text on a faintly darkened band while hovered.
 */
public final class ScrollList {
    private static final float SCROLLBAR_WIDTH = 6f;

    private final WindowContext context;
    private final Camera2D camera;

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

    private boolean needRefill = true;

    /** @param x, y, width, height area in virtual pixels (x, y = top left) */
    public ScrollList(WindowContext context, float x, float y, float width, float height,
                      float rowHeight, String fontName, float fontSize) {
        this.context = context;
        // The camera of its rows (GUI): the screen camera of the view
        this.camera = Views.current().screenCamera2D();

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
        selection.setItems(newItems);
        hoverSuppressed = true;
        needRefill = true;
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
     * row, each on its own trigger. For a list that is not driven by a GUIList : the keys act at each tick.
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

    /** Actions (left click...) that activate the row under the mouse. */
    public void setupActivationActions(InputAction... actionIds) {
        this.activationActions = actionIds;
    }

    /** Moment of the input that activates a row : Pressed (default) or Released. */
    public ScrollList setTrigger(EInputState trigger) {
        for (Button row : rows)
            row.setTrigger(trigger);

        return this;
    }

    public EInputState getTrigger() {
        return rows.get(0).getTrigger();
    }

    /** Index in the items of the row activated at this tick (clicked, or selected and Enter), null otherwise. */
    public Integer getActivated() {
        IInputManager inputManager = context.getInputManager();
        if (hovered >= 0) {
            Button row = rows.get(hovered - selection.first());
            if (row.isActivated())
                return hovered;
        }

        if (selection.selected() >= 0) {
            for (InputAction action : keyboardActivationActions) {
                if (inputManager.isInput(action, getTrigger()))
                    return selection.selected();
            }
        }

        return null;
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

    private boolean mouseInArea(Vector2f mouse) {
        return mouse.x >= x && mouse.x <= x + width && mouse.y >= y && mouse.y <= y + height;
    }

    /**
     * Updates by the real duration of the last tick of the engine of the current thread
     * ({@link GameTime#RealDeltaTime()}): the list keeps scrolling in a pause of the game.
     */
    public void update() {
        update(GameTime.RealDeltaTime());
    }

    /** Reads the mouse and the actions; the held actions repeat over this time, in seconds. */
    public void update(float seconds) {
        IInputManager inputManager = context.getInputManager();
        Vector2f mouse = camera.transformPosition(context.getMouseManager().pos());
        boolean inArea = mouseInArea(mouse);
        boolean mouseMoved = !context.getMouseManager().oldPos().equals(context.getMouseManager().pos());

        boolean wheeled = false;
        if (inArea) {
            // Positive y : wheel up, so the list goes toward its start
            float wheel = context.getMouseManager().getMouseScroll().y;
            if (wheel != 0) {
                scrollTo(selection.first() - Math.round(wheel * 2f));
                wheeled = true;
            }
        }

        if (actionDown != null) {
            int steps = repeatDown.update(inputManager.inputPressed(actionDown), inputManager.getState(actionDown), seconds);
            for (int i = 0; i < steps; ++i)
                moveSelection(1);
        }
        if (actionUp != null) {
            int steps = repeatUp.update(inputManager.inputPressed(actionUp), inputManager.getState(actionUp), seconds);
            for (int i = 0; i < steps; ++i)
                moveSelection(-1);
        }

        // A click on a row is a choice even if the mouse did not move since the keyboard did
        boolean clicked = false;
        for (InputAction action : activationActions)
            clicked |= inputManager.isInput(action, getTrigger());

        // The mouse moving, the wheel turning under it or a click make the hover a choice again
        if (mouseMoved || wheeled || clicked)
            hoverSuppressed = false;

        // The rows show what the hover is tested against
        if (needRefill)
            refill();

        // Hovered : the mouse is in the band of a row (its button, the scroll bar excluded)
        int newHovered = -1;
        if (inArea && !hoverSuppressed) {
            int row = (int) ((mouse.y - y) / rowHeight);
            int item = selection.first() + row;
            if (row >= 0 && row < visibleRows && item < selection.count() && rows.get(row).GUIMouseSelected())
                newHovered = item;
        }
        hovered = newHovered;

        // The mouse moving over a row, the wheel bringing a row under it, or a click selects it: Up and Down go on from
        // the row the mouse shows
        if ((mouseMoved || wheeled || clicked) && hovered >= 0 && selection.select(hovered))
            needRefill = true;

        if (needRefill)
            refill();

        Integer activeRow = getActive();
        int active = activeRow == null ? -1 : activeRow;
        for (int i = 0; i < visibleRows; i++) {
            boolean over = selection.first() + i == active;
            rows.get(i).forceSelect(over);
            if (!over)
                rows.get(i).forceUnselect(true);
            rows.get(i).update(inputManager, activationActions);
        }

        updateThumb();
    }

    private void refill() {
        for (int i = 0; i < visibleRows; i++) {
            int item = selection.first() + i;
            Button row = rows.get(i);
            row.setText(item < selection.count() ? selection.items().get(item) : "");
            // A row without item is never hovered
            row.setEnabled(item < selection.count());
        }

        needRefill = false;
    }

    private void updateThumb() {
        float ratio = Math.min(1f, visibleRows / (float) Math.max(1, selection.count()));
        float thumbHeight = Math.max(rowHeight * 0.5f, height * ratio);
        int maxFirst = Math.max(1, selection.count() - visibleRows);
        float thumbY = y + (height - thumbHeight) * (selection.first() / (float) maxFirst);

        scrollThumb.setSizePix(SCROLLBAR_WIDTH, thumbHeight);
        scrollThumb.setPosition(new Vector2f(x + width - SCROLLBAR_WIDTH, thumbY));
    }

    public void display() {
        for (Button row : rows) {
            // A row without item: neither text nor band
            if (row.isEnabled())
                row.display();
        }

        if (selection.count() > visibleRows) {
            scrollTrack.display();
            scrollThumb.display();
        }
    }

    public void unload() {
        for (Button row : rows)
            row.unload();
        if (ownRowStyle != null)
            ownRowStyle.unload();

        scrollTrack.unload();
        scrollThumb.unload();
    }
}
