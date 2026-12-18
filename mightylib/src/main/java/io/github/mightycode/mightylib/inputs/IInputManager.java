package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.inputType.ActionInput;
import io.github.mightycode.mightylib.inputs.inputType.AxisInput;
import io.github.mightycode.mightylib.main.utils.IClock;

import java.util.Collection;
import java.util.List;

/**
 * The actions and axes of a window, read from its keyboard, mouse and the gamepads (WindowContext.getInputManager). One
 * per window, created by the factory of the registry (registry.services().inputManager); the engine gives
 * InputManager::new. The engine without window has one too (Engine.inputs), without device: only the simulated actions
 * and axes reach it.
 */
public interface IInputManager {
    /** The keyboard of the window, null without window. */
    KeyboardManager getKeyboardManager();

    /** The mouse of the window, null without window. */
    MouseManager getMouseManager();

    /** The gamepads, shared by all the windows; null without window. */
    GamepadManager getGamepadManager();

    // The declared actions and axes, shared by all the windows of the engine
    InputRegistry registry();

    /**
     * The default bindings of the registry: those of the engine (console...), and those of the plugins when the window
     * has the inputs of the game (WindowConfig.hasProjectInputs; not the detached console).
     */
    void bindDefaults(boolean pluginInputs);

    void init(ActionInput[] actionInputs);

    /**
     * The default bindings of the engine, then the given ones (they replace a default one of the same key).
     * @throws IllegalStateException if a key is not declared in the registry
     */
    void init(ActionInput[] actionInputs, AxisInput[] axisInputs);

    // A blocked manager (its window waits for a modal window) answers nothing pressed, no value, no axis
    void setBlocked(boolean blocked);

    boolean isBlocked();

    /**
     * The focus: while an owner holds it (the console is typing in this window, a text field), the scene sees neither
     * the keyboard, nor the mouse, nor any action, except the actions of the engine (namespace mightylib).
     */
    InputFocus focus();

    // Value of the axis for this tick, 0 if not bound
    float getAxis(InputAxis axis);

    // Set the axis to a value during a number of ticks (or Simulation.UNTIL_RELEASE) from the next tick
    void simulateAxis(InputAxis axis, float value, int ticks);

    void simulateAxisRelease(InputAxis axis);

    // Bound axes matching the name (full identifier, or path alone case-insensitive) : one = found, several = ambiguous
    List<AxisInput> matchAxes(String name);

    // The only bound axis matching the name, null if unknown or ambiguous
    AxisInput findAxis(String name);

    Collection<AxisInput> getAxes();

    boolean getState(InputAction action);

    /**
     * Strength of the action, from 0 to 1 : 1 when a key or a button is held (or the action is simulated), progressive
     * for a gamepad axis. For a speed, a movement : value * maxSpeed.
     */
    float getValue(InputAction action);

    boolean inputPressed(InputAction action);

    boolean inputReleased(InputAction action);

    /**
     * Whether the action was pressed at this tick or in the given number of ticks of the game before it (a jump
     * pressed just before landing): 0 is {@link #inputPressed} of this tick. The manager remembers the last press of
     * each bound action at the start of each tick, simulated or not, unless the action was hidden then (blocked
     * manager, focus), a focus change later in that tick hid that press, or the clock of the presses was paused then
     * (a key of the pause menu), except at a tick a step of the pause moves ({@code Clock.step}). The ticks are those
     * of that clock ({@link #setPressClock}): a pause or a freeze keeps the press, a slow motion at 0.5 makes a tick
     * of the game last two.
     * @throws IllegalArgumentException for a negative number of ticks
     */
    boolean pressedWithin(InputAction action, int ticks);

    /**
     * Same as {@link #pressedWithin}, and when true forgets that press, so that it serves once: the next calls answer
     * false until the action is pressed again. {@link #inputPressed} of this tick is not changed.
     * @throws IllegalArgumentException for a negative number of ticks
     */
    boolean consumePressed(InputAction action, int ticks);

    /**
     * The clock whose ticks {@link #pressedWithin} counts: that of the world the actions drive (a child clock paused
     * alone), the real clock for a memory that runs in a pause. The game clock of the engine of the thread by default
     * (given again to come back to it); never null. A tick weighs the ticks of the game that clock moved
     * ({@code GameTime.ticksMoved}): a long tick capped counts one. Main thread of the engine.
     */
    void setPressClock(IClock clock);

    /** Same as getState (Press, Release) or inputPressed/inputReleased (Pressed, Released), chosen by the enum. */
    boolean isInput(InputAction action, EInputState state);

    // Bound actions matching the name (full identifier, or path alone case-insensitive) : one = found, several = ambiguous
    List<ActionInput> matchActions(String name);

    // The only bound action matching the name, null if unknown or ambiguous
    ActionInput findAction(String name);

    Collection<ActionInput> getActions();

    // Press the action during a number of ticks (or Simulation.UNTIL_RELEASE) from the next tick
    void simulatePress(InputAction action, int ticks);

    // Release the simulated action from the next tick
    void simulateRelease(InputAction action);

    boolean isSimulated(InputAction action);

    /**
     * Releases every simulated input from the next tick: the actions and axes of this window, its keys and mouse buttons
     * (the simulated text and scroll not seen yet are dropped), the buttons and axes of the gamepads (shared by the
     * windows), and forgets the presses remembered for {@link #pressedWithin}. The simulated cursor stays. The test
     * kit calls it before each test.
     */
    void simulateReleaseAll();

    /**
     * Computes the inputs of the tick that starts, from the events read since the previous one and the simulated
     * inputs given meanwhile. Called by the engine at the start of each tick, before the services and the scenes.
     */
    void updateInputs();
}
