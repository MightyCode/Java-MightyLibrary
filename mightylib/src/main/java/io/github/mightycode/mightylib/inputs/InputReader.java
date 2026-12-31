package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.inputType.ActionBindings;
import io.github.mightycode.mightylib.inputs.inputType.ActionInput;
import io.github.mightycode.mightylib.inputs.inputType.AxisInput;
import io.github.mightycode.mightylib.inputs.inputType.EInputType;
import io.github.mightycode.mightylib.inputs.inputType.IAction;
import io.github.mightycode.mightylib.inputs.inputType.InputAnd;
import io.github.mightycode.mightylib.inputs.inputType.InputByPlayer;
import io.github.mightycode.mightylib.inputs.inputType.InputGamepadAxis;
import io.github.mightycode.mightylib.inputs.inputType.InputGamepadButton;
import io.github.mightycode.mightylib.inputs.inputType.InputOnScheme;
import io.github.mightycode.mightylib.inputs.inputType.InputOr;
import io.github.mightycode.mightylib.inputs.inputType.InputSimple;

import java.util.ArrayList;
import java.util.List;

/*
 * The actions and axes of a window for one reader: everyone (the readings without player), a player, or a device
 * alone. The bindings, the focus, the blocking and the count of the ticks are those of the InputManager; the reader
 * gives what the bindings read (its source) and what is simulated for it, and has its own memory of the presses.
 */
abstract class InputReader implements IInputs {
    final InputManager inputs;
    private final PressMemory presses = new PressMemory();
    private final HoldTimes holds = new HoldTimes();

    InputReader(InputManager inputs) {
        this.inputs = inputs;
    }

    abstract IInputSource source();

    // By InputRegistry.index. Asked at each reading: an assignment applies at once
    abstract boolean hasScheme(int scheme);

    // Null: none
    abstract Gamepad gamepad();

    // The tick of the last use of the scheme for this reader
    long lastUse(int scheme) { return inputs.uses().ofScheme(scheme); }

    // The simulated actions and axes of the reader, by InputRegistry.index
    abstract boolean isSimulatedHeld(int action);
    abstract boolean isSimulatedPressed(int action);
    abstract boolean isSimulatedReleased(int action);
    abstract boolean isAxisSimulated(int axis);
    // Read when isAxisSimulated only
    abstract float simulatedAxis(int axis);

    @Override
    public boolean getState(InputAction action) {
        int index = inputs.registry().index(action);
        ActionInput binding = inputs.shownBinding(action);
        if (binding == null)
            return false;

        boolean raw = inputs.beginRead(action);
        try {
            return binding.getState(source()) || isSimulatedHeld(index);
        } finally {
            inputs.endRead(raw);
        }
    }

    @Override
    public float getValue(InputAction action) {
        int index = inputs.registry().index(action);
        ActionInput binding = inputs.shownBinding(action);
        if (binding == null)
            return 0;

        boolean raw = inputs.beginRead(action);
        try {
            return isSimulatedHeld(index) ? 1 : binding.getValue(source());
        } finally {
            inputs.endRead(raw);
        }
    }

    @Override
    public boolean inputPressed(InputAction action) {
        int index = inputs.registry().index(action);
        ActionInput binding = inputs.shownBinding(action);
        if (binding == null || inputs.areEdgesDropped())
            return false;

        boolean raw = inputs.beginRead(action);
        try {
            // One action, real or simulated: pressed by one while the other held it, it is not pressed again
            if (binding.actionPressed(source()))
                return !wasSimulatedHeld(index);
            return isSimulatedPressed(index) && !binding.getOldState(source());
        } finally {
            inputs.endRead(raw);
        }
    }

    @Override
    public boolean inputReleased(InputAction action) {
        int index = inputs.registry().index(action);
        ActionInput binding = inputs.shownBinding(action);
        if (binding == null || inputs.areEdgesDropped())
            return false;

        boolean raw = inputs.beginRead(action);
        try {
            // Released by the last of the two that holds it
            if (binding.actionReleased(source()))
                return !isSimulatedHeld(index);
            return isSimulatedReleased(index) && !binding.getState(source());
        } finally {
            inputs.endRead(raw);
        }
    }

    // Simulated at the previous tick
    private boolean wasSimulatedHeld(int action) {
        return isSimulatedReleased(action) || (isSimulatedHeld(action) && !isSimulatedPressed(action));
    }

    @Override
    public boolean isInput(InputAction action, EInputState state) {
        // An action not bound is never in any state
        if (action == null)
            return false;
        inputs.registry().index(action);
        if (!inputs.isBound(action))
            return false;

        switch (state) {
            case Press:
                return getState(action);
            case Release:
                return !getState(action);
            case Pressed:
                return inputPressed(action);
            case Released:
                return inputReleased(action);
            default:
                return false;
        }
    }

    @Override
    public float getAxis(InputAxis axis) {
        int index = inputs.registry().index(axis);
        AxisInput binding = inputs.shownBinding(axis);
        if (binding == null)
            return 0;

        return isAxisSimulated(index) ? simulatedAxis(index) : binding.axisBinding().getAxis(source());
    }

    @Override
    public boolean pressedWithin(InputAction action, int ticks) {
        checkTicks(ticks);
        int index = inputs.registry().index(action);
        if (inputs.hides(action))
            return false;

        return ticks == 0 ? presses.isPressedAt(index, inputs.tick())
                : presses.isPressedWithin(index, ticks, inputs.gameTicks());
    }

    @Override
    public boolean consumePressed(InputAction action, int ticks) {
        if (!pressedWithin(action, ticks))
            return false;

        presses.forget(inputs.registry().index(action));
        return true;
    }

    @Override
    public float heldTime(InputAction action) {
        int index = inputs.registry().index(action);
        return inputs.shownBinding(action) == null ? 0 : holds.get(index);
    }

    // ---- The texts of the actions ----

    // What the texts were made of when their version was last asked
    private int textsVersion;
    private boolean[] namedSchemes;
    private IInputDevice namedDevice;
    private Gamepad namedGamepad;
    private int namedConnection;
    private int namedPlayer = InputPlayers.NO_PLAYER;
    private int namedBindings;
    private int namedLayout;

    // The schemes come first: at the same tick, or without any use, the keyboard is kept
    @Override
    public IInputDevice lastDevice() {
        List<InputScheme> schemes = inputs.registry().getSchemes();
        int last = -1;
        for (int scheme = 0; scheme < schemes.size(); ++scheme) {
            if (hasScheme(scheme) && (last < 0 || lastUse(scheme) > lastUse(last)))
                last = scheme;
        }

        Gamepad gamepad = gamepad();
        if (gamepad != null && (last < 0 || inputs.uses().ofGamepad(gamepad) > lastUse(last)))
            return gamepad;
        return last < 0 ? null : schemes.get(last);
    }

    @Override
    public String text(InputAction action) {
        ActionBindings bindings = inputs.bindings(action);
        IInputNames names = names();
        IInputDevice device = lastDevice();
        String text = device == null ? "" : firstText(bindings.entries(device), names);

        List<InputScheme> schemes = inputs.registry().getSchemes();
        for (int scheme = 0; text.isEmpty() && scheme < schemes.size(); ++scheme) {
            if (hasScheme(scheme))
                text = firstText(bindings.entries(schemes.get(scheme)), names);
        }
        if (text.isEmpty())
            text = firstText(gamepadEntries(bindings), names);
        List<IAction> others = bindings.others();
        for (int i = 0; text.isEmpty() && i < others.size(); ++i) {
            if (canRead(others.get(i), null))
                text = others.get(i).text(names);
        }
        return text;
    }

    // Those read here, with or without gamepad now
    List<IAction> gamepadEntries(ActionBindings bindings) {
        Gamepad gamepad = gamepad();
        return gamepad == null ? bindings.gamepads() : bindings.entries(gamepad);
    }

    // Those of the devices read here
    IInputNames names() { return new DeviceNames(inputs.getKeyboardManager(), gamepad()); }

    // Whether an entry of no group has no key of a scheme this reader does not have: it would name the key of someone
    // else. Scheme null: none is around the input, so an input of the game may read anything
    private boolean canRead(IAction input, InputScheme scheme) {
        if (input instanceof ActionInput)
            return canRead(((ActionInput) input).actionInput(), scheme);
        if (input instanceof InputOnScheme)
            return canRead(((InputOnScheme) input).input(), ((InputOnScheme) input).scheme());
        if (input instanceof InputAnd)
            return canRead(((InputAnd) input).first(), scheme) && canRead(((InputAnd) input).second(), scheme);
        if (input instanceof InputOr)
            return canRead(((InputOr) input).first(), scheme) && canRead(((InputOr) input).second(), scheme);
        if (input instanceof InputGamepadButton || input instanceof InputGamepadAxis || input instanceof InputByPlayer)
            return true;
        if (input instanceof InputSimple) {
            EInputType type = ((InputSimple) input).type();
            if (type != EInputType.Keyboard && type != EInputType.Mouse)
                return true;
            return reads(scheme == null ? InputScheme.KEYBOARD_MOUSE : scheme);
        }
        return scheme == null || reads(scheme);
    }

    private boolean reads(InputScheme scheme) {
        return inputs.registry().isDeclared(scheme) && hasScheme(inputs.registry().index(scheme));
    }

    @Override
    public String text(InputAction action, IInputDevice device) {
        return firstText(entries(action, device), namesOf(device));
    }

    @Override
    public List<String> texts(InputAction action) {
        ActionBindings bindings = inputs.bindings(action);
        IInputDevice device = lastDevice();
        return device == null ? List.of() : allTexts(bindings.entries(device), names());
    }

    @Override
    public List<String> texts(InputAction action, IInputDevice device) {
        return allTexts(entries(action, device), namesOf(device));
    }

    // An error if the device is a scheme that is not declared
    private List<IAction> entries(InputAction action, IInputDevice device) {
        List<IAction> entries = inputs.bindings(action).entries(device);
        if (device instanceof InputScheme)
            inputs.registry().index((InputScheme) device);
        return entries;
    }

    private IInputNames namesOf(IInputDevice device) {
        return new DeviceNames(inputs.getKeyboardManager(), device instanceof Gamepad ? (Gamepad) device : null);
    }

    private static List<String> allTexts(List<IAction> entries, IInputNames names) {
        List<String> texts = new ArrayList<>();
        for (IAction entry : entries) {
            String text = entry.text(names);
            if (!text.isEmpty())
                texts.add(text);
        }
        return texts;
    }

    private static String firstText(List<IAction> entries, IInputNames names) {
        for (IAction entry : entries) {
            String text = entry.text(names);
            if (!text.isEmpty())
                return text;
        }
        return "";
    }

    // Compared when it is asked: an assignment and a gamepad unplugged count at once
    @Override
    public int textsVersion() {
        IInputDevice device = lastDevice();
        Gamepad gamepad = gamepad();
        int connection = gamepad == null ? 0 : gamepad.connections();
        // Another player may have other buttons
        int player = gamepad == null ? InputPlayers.NO_PLAYER : gamepad.getPlayer();
        KeyboardManager keyboard = inputs.getKeyboardManager();
        int layout = keyboard == null ? 0 : keyboard.layoutVersion();
        boolean changed = device != namedDevice || gamepad != namedGamepad || connection != namedConnection
                || player != namedPlayer || inputs.bindingsVersion() != namedBindings || layout != namedLayout;
        namedDevice = device;
        namedGamepad = gamepad;
        namedConnection = connection;
        namedPlayer = player;
        namedBindings = inputs.bindingsVersion();
        namedLayout = layout;

        if (namedSchemes == null)
            namedSchemes = new boolean[inputs.registry().getSchemes().size()];
        for (int scheme = 0; scheme < namedSchemes.length; ++scheme) {
            boolean has = hasScheme(scheme);
            changed |= has != namedSchemes[scheme];
            namedSchemes[scheme] = has;
        }
        if (changed)
            ++textsVersion;
        return textsVersion;
    }

    static void checkTicks(int ticks) {
        if (ticks < 0)
            throw new IllegalArgumentException("A number of ticks is positive or zero, not " + ticks);
    }

    // The press of the tick that starts, if any (InputManager.updateInputs)
    void rememberPress(InputAction action) {
        if (inputPressed(action))
            presses.remember(inputs.registry().index(action), inputs.tick(), inputs.gameTicks());
    }

    // A press remembered at the start of this tick that a focus change hid since is not remembered either (a press
    // under the console would act when it closes)
    void forgetHiddenPress(InputAction action) {
        int index = inputs.registry().index(action);
        if (presses.isPressedAt(index, inputs.tick()) && !inputPressed(action))
            presses.forget(index);
    }

    void forgetPresses() {
        presses.forgetAll();
    }

    // The action at the tick that starts, realSeconds after the previous one (InputManager.updateInputs)
    void updateHold(InputAction action, float realSeconds) {
        holds.update(inputs.registry().index(action), getState(action), realSeconds);
    }

    void forgetHold(InputAction action) {
        holds.forget(inputs.registry().index(action));
    }

    void forgetHolds() {
        holds.forgetAll();
    }
}
