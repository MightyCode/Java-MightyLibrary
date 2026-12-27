package io.github.mightycode.mightylib.graphics.gui;

import io.github.mightycode.mightylib.inputs.EInputState;
import io.github.mightycode.mightylib.inputs.IInputs;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.MouseManager;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.IView;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;
import org.joml.Vector4f;

/**
 * An element of interface selected by the mouse, the keyboard or a gamepad, in a group (GUIGroup) or alone (update):
 * each tick computes its state (EGUIState) and its activation, read by state() and isActivated(). An element of the
 * game extends it: GUIMouseSelected, bounds, display and unload are its own; navigate, tick, validated, holdsMouse and
 * interrupted do nothing unless it needs them. The camera it is drawn with is referenceCamera().
 */
public abstract class GUI {
    private final Camera2D referenceCamera;
    private boolean forceSelect;

    public GUI(Camera2D referenceCamera){
        this.referenceCamera = referenceCamera;
    }

    /** Drawn with the screen camera of the current view (IView.screenCamera2D): virtual pixels, never moved. */
    public GUI(){
        this(Views.current().screenCamera2D());
    }

    // The camera the element is drawn with: transforms the mouse position into its coordinates
    protected final Camera2D referenceCamera() {
        return referenceCamera;
    }

    // The group that has the element, told when it can no longer be selected; null for none
    private GUIGroup group;

    GUIGroup group() { return group; }

    void setGroup(GUIGroup group) { this.group = group; }

    // Its place in a scroll area of its group, null out of one
    private ScrollArea.Cell cell;

    ScrollArea.Cell cell() { return cell; }

    void setCell(ScrollArea.Cell cell) { this.cell = cell; }

    // False in a line its area does not show: neither drawn nor under the mouse, but the keyboard can go there
    final boolean isInView() {
        return cell == null || cell.isShown();
    }

    // True for an element that scrolls by itself: the wheel over it does not scroll its area
    boolean takesWheel() {
        return false;
    }

    public final void forceSelect(boolean state){
        this.forceSelect = state;
        this.forceUnselect = false;
    }

    boolean forceSelected() { return forceSelect; }

    private boolean forceUnselect;

    final void forceUnselect(boolean state){
        this.forceSelect = true;
        this.forceUnselect = state;
    }

    boolean forceUnselected() { return forceUnselect; }

    private EInputState trigger = EInputState.Pressed;

    public final EInputState getTrigger() { return trigger; }

    /** Moment of the input that activates the element : Pressed (default) or Released. */
    public final GUI setTrigger(EInputState trigger) {
        this.trigger = checkTrigger(trigger);
        return this;
    }

    static EInputState checkTrigger(EInputState trigger) {
        if (trigger != EInputState.Pressed && trigger != EInputState.Released)
            throw new IllegalArgumentException("A GUI is activated on Pressed or Released, not " + trigger);
        return trigger;
    }

    private boolean enabled = true;
    private boolean visible = true;
    private EGUIState state = EGUIState.NORMAL;
    private boolean activated;

    /**
     * A disabled element is never hovered nor activated, and its group skips it; its state is DISABLED at once.
     * Enabled again, it is NORMAL until the next update.
     */
    public final GUI setEnabled(boolean enabled) {
        boolean wasUsable = isUsable();
        this.enabled = enabled;
        usableChanged(wasUsable);
        return this;
    }

    public final boolean isEnabled() {
        return enabled;
    }

    /** A hidden element is neither drawn by its group, nor selected, nor activated; visible by default. */
    public final GUI setVisible(boolean visible) {
        boolean wasUsable = isUsable();
        this.visible = visible;
        usableChanged(wasUsable);
        return this;
    }

    public final boolean isVisible() {
        return visible;
    }

    // Visible, enabled and not empty: it can be selected
    final boolean isUsable() {
        return enabled && visible && hasContent();
    }

    // False for an element that has nothing to select now (an empty list): told by usableChanged when it changes
    boolean hasContent() {
        return true;
    }

    final void usableChanged(boolean wasUsable) {
        activated = false;
        if (!enabled)
            state = EGUIState.DISABLED;
        else if (!visible || state == EGUIState.DISABLED)
            state = EGUIState.NORMAL;

        if (wasUsable && !isUsable())
            interrupted();
        if (group != null && wasUsable != isUsable())
            group.usableChanged();
    }

    // Where the mouse selects it too, in units of its camera; nowhere while there is none
    private boolean hasHoverArea;
    private float hoverX, hoverY, hoverWidth, hoverHeight;

    /**
     * A rectangle the mouse selects the element from in its group, besides its own: its label, its icon or its whole
     * line, drawn by the game beside it. From its top left corner, in units of the camera of the element; give it again
     * when it moves. It only selects: a click in it does nothing to the element. What is right under the mouse goes
     * before it, and it is off while the element is disabled, hidden or out of the view of its scroll area. None by
     * default.
     */
    public final GUI setHoverArea(float x, float y, float width, float height) {
        if (!(width >= 0 && height >= 0))
            throw new IllegalArgumentException("A hover area of " + width + " x " + height);

        hasHoverArea = true;
        hoverX = x;
        hoverY = y;
        hoverWidth = width;
        hoverHeight = height;
        return this;
    }

    /** Only the element itself is selected by the mouse again. */
    public final GUI removeHoverArea() {
        hasHoverArea = false;
        return this;
    }

    // cursor: written, for nothing to be made at each tick
    final boolean isInHoverArea(MouseManager mouse, Vector2f cursor) {
        if (!hasHoverArea)
            return false;
        PlaceOf(mouse, referenceCamera, cursor);
        return Button.Contains(hoverX, hoverY, hoverWidth, hoverHeight, cursor.x, cursor.y);
    }

    // In units of the camera; without one (the tests), as the mouse gives it
    static void PlaceOf(MouseManager mouse, Camera2D camera, Vector2f destination) {
        if (camera == null)
            destination.set(mouse.posX(), mouse.posY());
        else
            camera.screenToWorld(mouse.posX(), mouse.posY(), destination);
    }

    // Under the mouse, or selected (keyboard, gamepad) and not forced unselected; never when disabled or hidden
    boolean isSelectedNow() {
        return isUsable() && !forceUnselected() && (forceSelected() || GUIMouseSelected());
    }

    // What an element updated by itself reads, made at its first update
    private GUITick aloneTick;

    /**
     * Updates an element that is in no group, once a tick before display: computes its state and its activation from
     * the mouse, the selection and the actions, then lets it work (tick, validated). PRESSED while one of the actions
     * is held during the selection, wherever the press began (a click held elsewhere then moved over it shows it
     * pressed); activated at the tick one of them is in the trigger state. For an element with parts of its own (the
     * arrows of a ValueSelector, the bar of a Slider), each of these actions, a key too, is a click where the mouse
     * is: a group reads them apart. The inputs are those of the window or of one player, the mouse the one of the
     * current view.
     */
    public final void update(IInputs inputs, InputAction... actionIds) {
        refresh(inputs, actionIds);
        if (!isUsable())
            return;

        if (aloneTick == null)
            aloneTick = new GUITick();
        boolean validated = activated;
        aloneTick.setAlone(this, inputs, CurrentMouse(), actionIds, CurrentSeconds());
        tick(aloneTick);
        // Disabled or hidden meanwhile by the game: no longer validated
        if (validated && isUsable())
            validated();
    }

    private static MouseManager CurrentMouse() {
        IView view = Views.currentOrNull();
        WindowContext context = view == null ? null : view.context();
        return context == null ? null : context.getMouseManager();
    }

    private static float CurrentSeconds() {
        Engine engine = Engine.currentOrNull();
        return engine == null ? 0 : engine.time().realDeltaTime();
    }

    // The state and the activation of this tick
    final void refresh(IInputs inputs, InputAction... actionIds) {
        activated = false;
        if (!enabled) {
            state = EGUIState.DISABLED;
            return;
        }

        if (!isSelectedNow()) {
            state = EGUIState.NORMAL;
            return;
        }

        boolean held = false;
        for (InputAction actionId : actionIds) {
            if (inputs.isInput(actionId, trigger))
                activated = true;
            if (inputs.getState(actionId))
                held = true;
        }

        state = held ? EGUIState.PRESSED : EGUIState.HOVERED;
    }

    // The selection changed by the code: shown at once, before the next update
    void showSelected(boolean selected) {
        if (!enabled)
            return;
        if (!selected)
            state = EGUIState.NORMAL;
        else if (state != EGUIState.PRESSED)
            state = EGUIState.HOVERED;
    }

    // An element drawn as a part of another one: in the state it is given
    void showState(EGUIState state) {
        this.state = state;
    }

    // Neither selected nor activated: its group stopped or left it
    void clearSelection() {
        activated = false;
        forceSelect(false);
        showSelected(false);
    }

    /** State computed by the last update (NORMAL before the first one, DISABLED as soon as disabled). */
    public final EGUIState state() {
        return state;
    }

    /** True when the last update saw one of its actions in the trigger state while the element was selected. */
    public final boolean isActivated() {
        return activated;
    }

    /** Hook: whether the mouse of its window is over the element, in the coordinates of referenceCamera(). */
    public abstract boolean GUIMouseSelected();

    /**
     * Hook: writes the rectangle of the element, left, top, right and bottom (x, y, z, w) in units of its camera, y
     * downwards. A group finds the neighbors of an element by them.
     */
    public abstract void bounds(Vector4f destination);

    /** Hook: draws the element, selected or not. */
    public abstract void display();

    /** Hook: releases the renderers of the element. */
    public abstract void unload();

    /**
     * Hook: a direction (Left, Right, Up or Down) is given to the selected element before it moves the selection, at
     * the press then at each repeat while it is held. True when the element took it (a slider changes its value): the
     * selection stays; false by default.
     */
    public boolean navigate(EDirection direction) {
        return false;
    }

    /**
     * Hook: the work of the element at each update, visible and enabled, after its state is computed: a drag, the
     * wheel, a typed text. Nothing by default.
     */
    public void tick(GUITick tick) {
        // Nothing for an element whose state is enough
    }

    /** Hook: the element was just validated (isActivated), at the very end of the update; nothing by default. */
    public void validated() {
        // Nothing: the scene reads isActivated
    }

    /**
     * Hook: whether the element follows the mouse (a drag), which then selects and clicks no other one of its group;
     * false by default.
     */
    public boolean holdsMouse() {
        return false;
    }

    /**
     * Hook: the element can no longer be used (disabled, hidden, its group inactive, or removed from it), maybe in the
     * middle of a drag or of a text to stop here; nothing by default.
     */
    public void interrupted() {
        // Nothing to stop
    }
}
