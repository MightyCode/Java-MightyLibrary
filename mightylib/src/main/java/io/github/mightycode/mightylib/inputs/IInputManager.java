package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.inputType.ActionBindings;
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
 *
 * <p>Its own readings are without player: every device, whoever has it, as a game for one player wants them. Several
 * players on the same actions read them through {@link #player}. Its own simulations are those of player 0, which its
 * readings see too.
 */
public interface IInputManager extends IInputs {
    /** The keyboard of the window, null without window. */
    KeyboardManager getKeyboardManager();

    /** The mouse of the window, null without window. */
    MouseManager getMouseManager();

    /** The gamepads, shared by all the windows; null without window. */
    GamepadManager getGamepadManager();

    /** Who plays with which part of the keyboard and which gamepad, shared by all the windows. */
    InputPlayers players();

    // The declared actions and axes, shared by all the windows of the engine
    InputRegistry registry();

    /**
     * The bindings of the registry, with the inputs the player chose (Engine.controls) in place of the defaults: those
     * of the engine (console...), and those of the plugins when the window has the inputs of the game
     * (WindowConfig.hasProjectInputs; not the detached console).
     */
    void bindDefaults(boolean pluginInputs);

    /**
     * Binds these actions again to the inputs the player chose, called by the engine at each change. An action bound by
     * {@link #init} keeps its binding, one this window does not have stays so. What holds an action whose inputs changed
     * reads released until it is: a key just chosen does not start its action.
     * @throws IllegalStateException if an action is not declared
     */
    void rebind(Collection<InputAction> actions);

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
     * the keyboard, nor the mouse, nor any action, except those of {@link EngineActions}.
     */
    InputFocus focus();

    /**
     * The same actions and axes read for one player, numbered from 0: the schemes and the gamepad {@link #players} give
     * them, and what is simulated for them. The same object at each call; the devices can change meanwhile, or be none.
     *
     * <p>The presses are remembered apart for each player and for the readings without player
     * ({@link #consumePressed} in one leaves the others): read an action either with a player or without, not both. A
     * press before the first call for a player is not known by its {@link #pressedWithin}: ask for the players when the
     * scene starts.
     * @throws IllegalArgumentException for a negative player
     */
    IPlayerInputs player(int player);

    /**
     * The players asked so far to {@link #player}, in the order of their first call, for a tool that shows them (a view
     * of the live list).
     */
    List<IPlayerInputs> playerViews();

    /**
     * The device without player that starts the action at this tick, for a "press a button to join" screen: the schemes
     * first in the order of their declaration, then the connected gamepads in the order of their connection, each read
     * alone (the other devices can hold the action). Null if there is none, or if the action is hidden (focus, blocked
     * manager) or not bound. Give it to a player ({@code players().assign(device, 1)}): the next call answers the next
     * one of the same tick. A connected gamepad has a player by itself unless
     * {@link GamepadManager#setAutoAssign} is false. The simulated actions belong to a player: they do not join.
     * @throws IllegalStateException if the action is not declared
     */
    IInputDevice joining(InputAction action);

    /**
     * Sets the axis of player 0 to a value, which replaces the real one, during a number of ticks (or
     * Simulation.UNTIL_RELEASE) from the next tick. Without player, the simulated value farthest from 0 is read.
     * @throws IllegalArgumentException if the axis is not bound in this window
     */
    void simulateAxis(InputAxis axis, float value, int ticks);

    /** Gives the axis of player 0 back to the devices from the next tick. */
    void simulateAxisRelease(InputAxis axis);

    // Bound axes matching the name (full identifier, or path alone case-insensitive) : one = found, several = ambiguous
    List<AxisInput> matchAxes(String name);

    // The only bound axis matching the name, null if unknown or ambiguous
    AxisInput findAxis(String name);

    Collection<AxisInput> getAxes();

    /**
     * The clock whose ticks {@link #pressedWithin} counts: that of the world the actions drive (a child clock paused
     * alone), the real clock for a memory that runs in a pause. The game clock of the engine of the thread by default
     * (given again to come back to it); never null. A tick weighs the ticks of the game that clock moved
     * ({@code GameTime.ticksMoved}): a long tick capped counts one. Main thread of the engine.
     */
    void setPressClock(IClock clock);

    /**
     * Real seconds since the last input of any device in this window, whoever plays: to go back to the title, or to
     * start a demonstration. 0 at a tick where a key, a mouse button or a gamepad button is held, a text is typed, the
     * wheel or the cursor moves (over another window too), a stick or a trigger is out of its dead zone, a finger is on
     * a touchpad, or an action or an axis is simulated. The movement of a gamepad (gyroscope) is not an input. What is
     * typed under the focus counts, and a blocked manager keeps its time. It goes on from one scene to the next
     * ({@link #resetIdleTime}).
     */
    float idleTime();

    /**
     * Counts {@link #idleTime} from 0 again: at the launch of a scene that waits for the player, which would else find
     * the time already passed in the previous one.
     */
    void resetIdleTime();

    // Bound actions matching the name (full identifier, or path alone case-insensitive) : one = found, several = ambiguous
    List<ActionInput> matchActions(String name);

    // The only bound action matching the name, null if unknown or ambiguous
    ActionInput findAction(String name);

    Collection<ActionInput> getActions();

    /**
     * The inputs that start an action in this window, by device ({@link ActionBindings#NONE} if it is not bound).
     * Changed by {@link #bindDefaults}, {@link #rebind} and {@link #init}.
     * @throws IllegalStateException if the action is not declared
     */
    ActionBindings bindings(InputAction action);

    /**
     * How this window names the inputs now, with its keyboard and the gamepad used last: for an entry alone, which
     * {@link #text} does not give ({@code entry.text(inputs.names())}). To ask again when {@link #textsVersion} changes.
     */
    IInputNames names();

    /** Presses the action for player 0 during a number of ticks (or Simulation.UNTIL_RELEASE) from the next tick. */
    void simulatePress(InputAction action, int ticks);

    /** Releases the simulated action of player 0 from the next tick. */
    void simulateRelease(InputAction action);

    /** Whether a simulation holds the action for player 0; {@link #player} tells it for another one. */
    boolean isSimulated(InputAction action);

    /**
     * Releases every simulated input from the next tick: the actions and axes of every player in this window, its keys
     * and mouse buttons (the simulated text and scroll not seen yet are dropped), the buttons and axes of the gamepads
     * (shared by the windows), forgets the presses remembered for {@link #pressedWithin} and resets {@link #idleTime}.
     * The simulated cursor stays, and the players keep their devices. The test kit calls it before each test.
     */
    void simulateReleaseAll();

    /**
     * Computes the inputs of the tick that starts, from the events read since the previous one and the simulated
     * inputs given meanwhile. Called by the engine at the start of each tick, before the services and the scenes.
     */
    void updateInputs();
}
