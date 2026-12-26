package io.github.mightycode.mightylib.graphics.gui;

import io.github.mightycode.mightylib.inputs.IInputs;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.MouseManager;

/**
 * What an element of interface reads in one tick (GUI.tick): the inputs, the mouse, the clicks on it and the time gone
 * by. Valid during the call only: the same object is given to every element of a group.
 */
public final class GUITick {
    private IInputs inputs;
    private MouseManager mouse;
    private InputAction[] clicks;
    private float seconds;

    private GUI element;
    // In a group: the element the clicks reach, and whether an element follows the mouse, which is over no other then
    private boolean inGroup;
    private GUI pointed;
    private boolean mouseHeld;

    GUITick() {}

    // An element updated by itself: every action it is given is a click
    void setAlone(GUI element, IInputs inputs, MouseManager mouse, InputAction[] actions, float seconds) {
        this.element = element;
        this.inputs = inputs;
        this.mouse = mouse;
        this.clicks = actions;
        this.seconds = seconds;
    }

    void setGroup(IInputs inputs, MouseManager mouse, InputAction[] clicks, float seconds) {
        inGroup = true;
        this.inputs = inputs;
        this.mouse = mouse;
        this.clicks = clicks;
        this.seconds = seconds;
        setPointed(null, false);
    }

    void setPointed(GUI pointed, boolean mouseHeld) {
        this.pointed = pointed;
        this.mouseHeld = mouseHeld;
    }

    boolean isPointed(GUI element) {
        return pointed == element;
    }

    GUITick of(GUI element) {
        this.element = element;
        return this;
    }

    /** Where the actions are read: the inputs of the window or those of one player. */
    public IInputs inputs() {
        return inputs;
    }

    /** The mouse the element follows, null for an element driven without mouse. */
    public MouseManager mouse() {
        return mouse;
    }

    /** The real duration of the tick, in seconds. */
    public float seconds() {
        return seconds;
    }

    /** True when the mouse is over the element and no other element of its group follows it (GUI.holdsMouse). */
    public boolean isMouseOver() {
        return mouse != null && !mouseHeld && element.GUIMouseSelected();
    }

    /** True at the tick a click goes down on the element; alone (GUI.update), any of the actions given to it. */
    public boolean isClicked() {
        if (inGroup ? pointed != element : !isMouseOver())
            return false;

        for (InputAction click : clicks) {
            if (inputs.inputPressed(click))
                return true;
        }
        return false;
    }

    /** True while a click is held, wherever the mouse is: a drag goes on out of the element. */
    public boolean isClickHeld() {
        for (InputAction click : clicks) {
            if (inputs.getState(click))
                return true;
        }
        return false;
    }
}
