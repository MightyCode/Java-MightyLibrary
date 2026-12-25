package io.github.mightycode.mightylib.graphics.gui;

import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.inputs.EInputState;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.IInputs;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;

/**
 * An element of interface selected by the mouse, the keyboard or a gamepad: update computes its state (EGUIState) and
 * its activation at each tick, read by state() and isActivated(). Hooks: GUIMouseSelected, mouseDisableIt, display and
 * unload. The camera it is drawn with is referenceCamera().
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

    public final void forceSelect(boolean state){
        this.forceSelect = state;
        this.forceUnselect = false;
    }

    boolean forceSelected() { return forceSelect; }

    private boolean forceUnselect;

    public final void forceUnselect(boolean state){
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
    private EGUIState state = EGUIState.NORMAL;
    private boolean activated;

    /**
     * A disabled element is never hovered nor activated, and a GUIList skips it; its state is DISABLED at once.
     * Enabled again, it is NORMAL until the next update.
     */
    public final GUI setEnabled(boolean enabled) {
        this.enabled = enabled;
        activated = false;
        if (!enabled)
            state = EGUIState.DISABLED;
        else if (state == EGUIState.DISABLED)
            state = EGUIState.NORMAL;

        return this;
    }

    public final boolean isEnabled() {
        return enabled;
    }

    // Under the mouse, or selected (keyboard, gamepad) and not forced unselected; never when disabled
    boolean isSelectedNow() {
        return enabled && (GUIMouseSelected() || forceSelected()) && !forceUnselected();
    }

    /**
     * Computes the state and the activation of this tick from the mouse, the selection and the actions: once a tick,
     * before display (a GUIList does it for its elements, with its activation actions). PRESSED while one of the
     * actions is held during the selection, wherever the press began (a click held elsewhere then moved over it shows
     * it pressed); activated at the tick one of them is in the trigger state. The inputs are those of the window or of
     * one player.
     */
    public final void update(IInputs inputs, InputAction... actionIds) {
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

    /** State computed by the last update (NORMAL before the first one, DISABLED as soon as disabled). */
    public final EGUIState state() {
        return state;
    }

    /** True when the last update saw one of its actions in the trigger state while the element was selected. */
    public final boolean isActivated() {
        return activated;
    }

    // Hook: the mouse is over the element (in the coordinates of referenceCamera())
    public abstract boolean GUIMouseSelected();

    // Hook: draws the element, selected or not
    public abstract void display();

    // Hook: true when the mouse takes the selection away from the keyboard and gamepad (it moved over another place)
    public abstract boolean mouseDisableIt();

    // Hook: releases the renderers of the element
    public abstract void unload();
}
