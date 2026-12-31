package io.github.mightycode.mightylib.inputs;

import java.util.List;

/**
 * What a binding (IAction, IAxis) reads: the devices of who reads the action. A device that is not read answers like an
 * absent one, never pressed: a binding written by a game has nothing to know about who reads it.
 */
public interface IInputSource {
    /** The keyboard, null when it is not read: the current scheme is of someone else, or there is no window. */
    KeyboardManager keyboard();

    /** The mouse, null when it is not read: the current scheme is of someone else, or there is no window. */
    MouseManager mouse();

    /** Whether a gamepad that is read holds the button ({@code Gamepad.BUTTON_...}). */
    boolean gamepadButton(int button);

    /** Whether the button started to be held at this tick (among several gamepads, by the first that holds it). */
    boolean gamepadButtonPressed(int button);

    /** Whether the button stopped being held at this tick (among several gamepads, by the last that held it). */
    boolean gamepadButtonReleased(int button);

    /**
     * The axis ({@code Gamepad.AXIS_...}) at this tick: sticks from -1 to 1 (y positive downward), triggers from 0 to
     * 1, dead zone applied; among several gamepads the value farthest from 0.
     */
    float gamepadAxis(int axis);

    /**
     * Whether the axis is pushed at least to the threshold in a direction (1: right, down, a trigger; -1: left, up).
     * An axis used as a button asks this rather than its value: the threshold says when it is released.
     */
    default boolean isGamepadAxisBeyond(int axis, int direction, float threshold) {
        return gamepadAxis(axis) * direction >= threshold;
    }

    /** Same as {@link #gamepadAxis} at the previous tick. */
    float gamepadOldAxis(int axis);

    /**
     * The angle the gamepad turned around an axis during the last tick, in radians; among several gamepads the one
     * farthest from 0.
     */
    float gamepadGyroDelta(EGyroAxis axis);

    /**
     * The gamepads that are read, each one alone in its source: for a binding that depends on the player of the gamepad.
     * This source itself when it reads one at most.
     */
    default List<IInputSource> gamepads() { return List.of(this); }

    /** The player of the gamepad that is read, {@link InputPlayers#NO_PLAYER} for nobody and for several. */
    default int gamepadPlayer() { return InputPlayers.NO_PLAYER; }

    /**
     * The same devices with another current scheme, which says whether the keyboard and the mouse are read (the
     * gamepads do not change); {@link InputScheme#KEYBOARD_MOUSE} is the first one. The same object at each call.
     * @throws IllegalStateException if the scheme is not declared
     */
    IInputSource in(InputScheme scheme);

    /** The actions and axes of the same reader: a binding made of other actions. */
    IInputs actions();
}
