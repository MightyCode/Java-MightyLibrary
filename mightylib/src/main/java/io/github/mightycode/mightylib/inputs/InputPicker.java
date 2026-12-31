package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.inputType.Bindings;
import io.github.mightycode.mightylib.inputs.inputType.EInputType;
import io.github.mightycode.mightylib.inputs.inputType.IAction;
import io.github.mightycode.mightylib.inputs.inputType.InputAnd;
import io.github.mightycode.mightylib.inputs.inputType.InputByPlayer;
import io.github.mightycode.mightylib.inputs.inputType.InputGamepadAxis;
import io.github.mightycode.mightylib.inputs.inputType.InputGamepadButton;
import io.github.mightycode.mightylib.inputs.inputType.InputOnScheme;
import io.github.mightycode.mightylib.inputs.inputType.InputOr;
import io.github.mightycode.mightylib.inputs.inputType.InputSimple;
import io.github.mightycode.mightylib.inputs.internal.InputsAccess;
import io.github.mightycode.mightylib.main.Context;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.WindowContext;

import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;

/**
 * Waits for the next input of the player in a group, for a screen where they choose the ones of the actions: a key or a
 * mouse button for a scheme, a button, a trigger or a direction of a stick of any gamepad for the gamepads, also for the
 * group of one player. The first one pressed is taken at once, so never several together. What is held when it starts
 * does not count before it is released, and prevents nothing. Main thread.
 *
 * <pre>{@code
 * InputPicker picker = new InputPicker(inputs, group).start();
 * // At each tick
 * if (picker.isWaiting()) {
 *     picker.update(engine().time().realDeltaTime());
 *     if (picker.entry() != null)
 *         controls.choose(JUMP, group, 0, picker.entry());
 * }
 * }</pre>
 *
 * <p>Meanwhile it holds the focus of the inputs ({@link IInputManager#focus}): the scene, the menus and the game read
 * nothing. The input taken, or the one that cancelled, reads released for everyone until it is. It ends without input
 * when the player cancels ({@link #setCancelAction}), once the delay is over, when the last gamepad it waits for leaves,
 * when the window loses the focus of the system, when a screen opens or closes, and when the scene changes.</p>
 */
public final class InputPicker {
    public static final float DEFAULT_SECONDS = 5;

    // A stick or a trigger counts beyond the half
    private static final float THRESHOLD = InputGamepadAxis.DEFAULT_THRESHOLD;
    // Where each input is in the array of those ignored: the keys, the mouse buttons, then each gamepad with its
    // buttons and the two directions of its axes
    private static final int MOUSE = KeyboardManager.KEYS;
    private static final int GAMEPADS = MOUSE + MouseManager.MOUSE_BUTTONS;
    private static final int ANY_SLOT = -1;
    private static final int OF_GAMEPAD = Gamepad.BUTTONS + 2 * Gamepad.AXES;

    private final IInputManager inputs;
    private final InputGroup group;
    // Null: none
    private InputAction cancelAction;
    private float seconds = DEFAULT_SECONDS;

    private boolean waiting;
    private float left;
    private IAction entry;
    // Held since before the start
    private final boolean[] ignored = new boolean[GAMEPADS + GamepadManager.SLOTS * OF_GAMEPAD];
    private boolean simulationIgnored;
    // By slot, the connection the ignored ones are of
    private final int[] connections = new int[GamepadManager.SLOTS];
    // Whether the window has the focus of the system, null without window. Only its loss counts: a window driven by a
    // tool may never have had it
    private BooleanSupplier windowFocus;
    private boolean wasFocused;

    /**
     * Waits for nothing before {@link #start}. {@link MenuActions#PAUSE} cancels, unless the player may change its
     * inputs: Escape is one to choose then.
     * @param inputs those of the window, for every player
     */
    public InputPicker(IInputManager inputs, InputGroup group) {
        this.inputs = Objects.requireNonNull(inputs, "inputs");
        this.group = Objects.requireNonNull(group, "group");
        InputRegistry registry = inputs.registry();
        cancelAction = registry.isDeclared(MenuActions.PAUSE) && !registry.rules().isRemappable(MenuActions.PAUSE)
                ? MenuActions.PAUSE : null;
    }

    /**
     * Whether the window has a device for the group: false for the gamepads when none is connected, where
     * {@link #start} ends at once.
     */
    public static boolean isAvailable(IInputManager inputs, InputGroup group) {
        if (group.scheme() != null)
            return inputs.getKeyboardManager() != null || inputs.getMouseManager() != null;
        if (inputs.getGamepadManager() == null)
            return false;
        for (Gamepad gamepad : inputs.getGamepadManager().getConnectedGamepads()) {
            if (gamepad.isMapped())
                return true;
        }
        return false;
    }

    /**
     * The action that ends the wait without input, on any device whatever the group: its inputs can't be taken. Null for
     * none, the delay alone ends it then. An input written by the game is not seen.
     * @throws IllegalStateException if the action is not declared
     */
    public InputPicker setCancelAction(InputAction action) {
        if (action != null)
            inputs.registry().index(action);
        cancelAction = action;
        return this;
    }

    /** Null for none. */
    public InputAction cancelAction() { return cancelAction; }

    /** How long it waits, in real seconds; read by {@link #start}. */
    public InputPicker setSeconds(float seconds) {
        if (!(seconds > 0))
            throw new IllegalArgumentException("A delay of " + seconds + " seconds");
        this.seconds = seconds;
        return this;
    }

    /** Waits from now on, again if it did already. Nothing for a screen that is not on top, or without device. */
    public InputPicker start() {
        WindowContext window = window();
        return start(window == null ? null : window::isFocused);
    }

    // The focus of the window: null for none
    InputPicker start(BooleanSupplier windowFocus) {
        cancel();
        entry = null;
        if (!isAvailable(inputs, group) || !InputsAccess.layers().isReaderOnTop(inputs))
            return this;

        waiting = true;
        left = seconds;
        this.windowFocus = windowFocus;
        wasFocused = windowFocus != null && windowFocus.getAsBoolean();
        inputs.focus().request(this);
        InputsAccess.layers().endFocusWithLayer(inputs, this);
        for (int id = 0; id < GAMEPADS; ++id)
            ignored[id] = isHeld(id);
        for (int slot = 0; slot < GamepadManager.SLOTS; ++slot)
            ignoreHeld(slot);
        simulationIgnored = isCancelSimulated();
        return this;
    }

    // The one these inputs are of
    private WindowContext window() {
        Engine engine = Engine.currentOrNull();
        if (engine == null || engine.isHeadless())
            return null;
        for (Context context : engine.contexts().getContexts()) {
            for (WindowContext each : context.getWindows()) {
                if (each.getInputManager() == inputs)
                    return each;
            }
        }
        return null;
    }

    public InputGroup group() { return group; }

    public boolean isWaiting() { return waiting; }

    /**
     * The input taken, for {@link Controls#choose}, kept until the next {@link #start}; null while it waits, and when it
     * ended without any.
     */
    public IAction entry() { return entry; }

    /** The real seconds before it ends without input, 0 when it does not wait. */
    public float timeLeft() { return waiting ? left : 0; }

    /** Ends the wait without input. */
    public void cancel() {
        waiting = false;
        inputs.focus().release(this);
    }

    /**
     * Reads the inputs of the tick: once a tick while it waits.
     * @param seconds the real time since the previous one ({@code GameTime.realDeltaTime})
     */
    public void update(float seconds) {
        if (!waiting)
            return;
        // Taken away by the console, or by another screen
        if (!inputs.focus().isCurrent(this) || !isAvailable(inputs, group) || hasLostWindow()) {
            cancel();
            return;
        }

        seeReleased();
        if (isCancelHeld()) {
            cancel();
            InputsAccess.layers().hideHeld(inputs, cancelAction);
            return;
        }

        entry = firstPressed();
        if (entry != null) {
            cancel();
            InputsAccess.layers().hideHeld(inputs, entry);
            return;
        }
        left -= seconds;
        if (left <= 0)
            cancel();
    }

    private boolean hasLostWindow() {
        if (windowFocus == null)
            return false;
        boolean focused = windowFocus.getAsBoolean();
        boolean lost = wasFocused && !focused;
        wasFocused = focused;
        return lost;
    }

    // ---- What is held, whatever is hidden ----

    private boolean isHeld(int id) {
        if (id < MOUSE)
            return inputs.getKeyboardManager() != null && inputs.getKeyboardManager().getRawKeyState(id);
        if (id < GAMEPADS)
            return inputs.getMouseManager() != null && inputs.getMouseManager().getRawButton(id - MOUSE);

        Gamepad gamepad = gamepad((id - GAMEPADS) / OF_GAMEPAD);
        if (gamepad == null)
            return false;
        int input = (id - GAMEPADS) % OF_GAMEPAD;
        if (input < Gamepad.BUTTONS)
            return gamepad.getButton(input);
        return gamepad.getAxis(axisOf(input)) * directionOf(input) >= THRESHOLD;
    }

    private static int axisOf(int input) { return (input - Gamepad.BUTTONS) / 2; }

    private static int directionOf(int input) {
        return (input - Gamepad.BUTTONS) % 2 == 0 ? InputGamepadAxis.POSITIVE : InputGamepadAxis.NEGATIVE;
    }

    // Null for a slot nothing is read from
    private Gamepad gamepad(int slot) {
        if (inputs.getGamepadManager() == null)
            return null;
        Gamepad gamepad = inputs.getGamepadManager().getGamepad(slot);
        return gamepad != null && gamepad.isConnected() && gamepad.isMapped() ? gamepad : null;
    }

    private static int firstOf(int slot) { return GAMEPADS + slot * OF_GAMEPAD; }

    private void ignoreHeld(int slot) {
        Gamepad gamepad = gamepad(slot);
        connections[slot] = gamepad == null ? 0 : gamepad.connections();
        for (int id = firstOf(slot); id < firstOf(slot + 1); ++id)
            ignored[id] = isHeld(id);
    }

    private void seeReleased() {
        for (int slot = 0; slot < GamepadManager.SLOTS; ++slot) {
            Gamepad gamepad = gamepad(slot);
            // One that comes with a trigger already pushed
            if (gamepad != null && gamepad.connections() != connections[slot])
                ignoreHeld(slot);
        }
        for (int id = 0; id < ignored.length; ++id)
            ignored[id] = ignored[id] && isHeld(id);
        simulationIgnored = simulationIgnored && isCancelSimulated();
    }

    private IAction firstPressed() {
        boolean ofGamepads = group.scheme() == null;
        int end = ofGamepads ? ignored.length : GAMEPADS;
        for (int id = ofGamepads ? GAMEPADS : KeyboardManager.BEGIN_KEYS; id < end; ++id) {
            if (!ignored[id] && isHeld(id)) {
                IAction pressed = entryOf(id);
                if (pressed != null && group.accepts(pressed))
                    return pressed;
            }
        }
        return null;
    }

    // Null for a key without name, which the player could not read again
    private static IAction entryOf(int id) {
        if (id < MOUSE)
            return KeyNames.IsNamed(id) ? Bindings.key(id) : null;
        if (id < GAMEPADS)
            return Bindings.mouse(id - MOUSE);
        int input = (id - GAMEPADS) % OF_GAMEPAD;
        return input < Gamepad.BUTTONS ? Bindings.button(input) : Bindings.stick(axisOf(input), directionOf(input));
    }

    // ---- The action that cancels, read under the focus ----

    private boolean isCancelHeld() {
        if (cancelAction == null)
            return false;
        IAction binding = inputs.bindings(cancelAction).binding();
        return (binding != null && isHeld(binding, ANY_SLOT)) || (isCancelSimulated() && !simulationIgnored);
    }

    // For any player, as its real inputs
    private boolean isCancelSimulated() {
        if (cancelAction == null)
            return false;
        List<IPlayerInputs> players = inputs.playerViews();
        for (int i = 0; i < players.size(); ++i) {
            if (players.get(i).isSimulated(cancelAction))
                return true;
        }
        return false;
    }

    // An input held since before the start does not count here either: a stuck key hides no other way to cancel
    // onlySlot: the gamepad looked at, or any
    private boolean isHeld(IAction input, int onlySlot) {
        if (input instanceof InputOr)
            return isHeld(((InputOr) input).first(), onlySlot) || isHeld(((InputOr) input).second(), onlySlot);
        if (input instanceof InputAnd)
            return isHeld(((InputAnd) input).first(), onlySlot) && isHeld(((InputAnd) input).second(), onlySlot);
        if (input instanceof InputOnScheme)
            return isHeld(((InputOnScheme) input).input(), onlySlot);
        if (input instanceof InputByPlayer)
            return isHeldByPlayer((InputByPlayer) input);
        if (input instanceof InputSimple) {
            InputSimple simple = (InputSimple) input;
            return isSeen(simple.type() == EInputType.Mouse ? MOUSE : 0, simple.id(),
                    simple.type() == EInputType.Mouse ? MouseManager.MOUSE_BUTTONS : KeyboardManager.KEYS);
        }

        int button = -1;
        if (input instanceof InputGamepadButton)
            button = ((InputGamepadButton) input).button();
        else if (input instanceof InputGamepadAxis)
            button = Gamepad.BUTTONS + 2 * ((InputGamepadAxis) input).axis()
                    + (((InputGamepadAxis) input).direction() == InputGamepadAxis.POSITIVE ? 0 : 1);
        for (int slot = 0; slot < GamepadManager.SLOTS; ++slot) {
            if ((onlySlot == ANY_SLOT || onlySlot == slot) && isSeen(firstOf(slot), button, OF_GAMEPAD))
                return true;
        }
        return false;
    }

    private boolean isHeldByPlayer(InputByPlayer input) {
        for (int slot = 0; slot < GamepadManager.SLOTS; ++slot) {
            Gamepad gamepad = gamepad(slot);
            IAction own = gamepad == null ? null : input.of(gamepad.getPlayer());
            if (own != null && isHeld(own, slot))
                return true;
        }
        return false;
    }

    private boolean isSeen(int first, int index, int count) {
        return index >= 0 && index < count && !ignored[first + index] && isHeld(first + index);
    }
}
