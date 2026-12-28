package io.github.mightycode.mightylib.inputs.inputType;

import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.inputs.IInputDevice;
import io.github.mightycode.mightylib.inputs.InputScheme;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * What a binding is made of: the inputs that start the action, listed by device in the order of their declaration.
 * An entry is one key, button or axis, or several held together ({@link InputAnd}); any of them is enough. Read from a
 * binding by {@link #Of}, or from an action of a window by {@code IInputManager.bindings}. Immutable.
 */
public final class ActionBindings {
    /** Without any entry: an action that is not bound. */
    public static final ActionBindings NONE = new ActionBindings();

    // In the order the schemes appear; unmodifiable lists once built
    private final Map<InputScheme, List<IAction>> schemes = new LinkedHashMap<>();
    private final List<InputScheme> schemeKeys;
    private final List<IAction> gamepads;
    private final List<IAction> others;

    private ActionBindings() {
        schemeKeys = List.of();
        gamepads = List.of();
        others = List.of();
    }

    private ActionBindings(IAction binding) {
        List<IAction> gamepadEntries = new ArrayList<>();
        List<IAction> otherEntries = new ArrayList<>();
        add(binding, InputScheme.KEYBOARD_MOUSE, gamepadEntries, otherEntries);

        schemes.replaceAll((scheme, entries) -> Collections.unmodifiableList(entries));
        schemeKeys = List.copyOf(schemes.keySet());
        gamepads = Collections.unmodifiableList(gamepadEntries);
        others = Collections.unmodifiableList(otherEntries);
    }

    /** The entries of a binding: the choices ({@link InputOr}) taken apart, each input with its scheme. */
    public static ActionBindings Of(IAction binding) {
        return new ActionBindings(Objects.requireNonNull(binding, "binding"));
    }

    private void add(IAction input, InputScheme scheme, List<IAction> gamepadEntries, List<IAction> otherEntries) {
        if (input instanceof ActionInput) {
            add(((ActionInput) input).actionInput(), scheme, gamepadEntries, otherEntries);
        } else if (input instanceof InputOnScheme) {
            add(((InputOnScheme) input).input(), ((InputOnScheme) input).scheme(), gamepadEntries, otherEntries);
        } else if (input instanceof InputOr) {
            add(((InputOr) input).first(), scheme, gamepadEntries, otherEntries);
            add(((InputOr) input).second(), scheme, gamepadEntries, otherEntries);
        } else {
            Group group = groupOf(input, scheme);
            if (group == Group.GAMEPADS)
                gamepadEntries.add(withoutScheme(input));
            else if (group.scheme != null)
                schemes.computeIfAbsent(group.scheme, key -> new ArrayList<>()).add(withoutScheme(input));
            else
                // Read alone, it still needs the scheme that was around it
                otherEntries.add(scheme.equals(InputScheme.KEYBOARD_MOUSE) ? input : new InputOnScheme(scheme, input));
        }
    }

    // The devices an input reads, when they are all of one group
    private static final class Group {
        private static final Group GAMEPADS = new Group(null);
        private static final Group OTHER = new Group(null);

        // Null for the gamepads and for what is of no group
        private final InputScheme scheme;

        private Group(InputScheme scheme) {
            this.scheme = scheme;
        }

        private Group with(Group other) {
            boolean same = this == other || (scheme != null && scheme.equals(other.scheme));
            return same ? this : OTHER;
        }
    }

    private static Group groupOf(IAction input, InputScheme scheme) {
        if (input instanceof InputGamepadButton || input instanceof InputGamepadAxis)
            return Group.GAMEPADS;
        if (input instanceof InputSimple) {
            switch (((InputSimple) input).type()) {
                case Keyboard:
                case Mouse:
                    return ((InputSimple) input).hasCode() ? new Group(scheme) : Group.OTHER;
                case Controller:
                    return Group.GAMEPADS;
                default:
                    return Group.OTHER;
            }
        }

        if (input instanceof ActionInput)
            return groupOf(((ActionInput) input).actionInput(), scheme);
        if (input instanceof InputOnScheme)
            return groupOf(((InputOnScheme) input).input(), ((InputOnScheme) input).scheme());
        if (input instanceof InputAnd)
            return groupOf(((InputAnd) input).first(), scheme).with(groupOf(((InputAnd) input).second(), scheme));
        if (input instanceof InputOr)
            return groupOf(((InputOr) input).first(), scheme).with(groupOf(((InputOr) input).second(), scheme));
        return Group.OTHER;
    }

    // Not an entry of the others: its inputs are described, and of the same devices
    static boolean IsOfOneGroup(IAction entry) {
        return groupOf(entry, InputScheme.KEYBOARD_MOUSE) != Group.OTHER;
    }

    // An entry of a group does not repeat its scheme: all(on(LEFT, a), on(LEFT, b)) is all(a, b) of LEFT
    private static IAction withoutScheme(IAction input) {
        if (input instanceof ActionInput)
            return withoutScheme(((ActionInput) input).actionInput());
        if (input instanceof InputOnScheme)
            return withoutScheme(((InputOnScheme) input).input());

        if (input instanceof InputAnd) {
            InputAnd both = (InputAnd) input;
            IAction first = withoutScheme(both.first());
            IAction second = withoutScheme(both.second());
            return first == both.first() && second == both.second() ? both : new InputAnd(first, second);
        }
        if (input instanceof InputOr) {
            InputOr either = (InputOr) input;
            IAction first = withoutScheme(either.first());
            IAction second = withoutScheme(either.second());
            return first == either.first() && second == either.second() ? either : new InputOr(first, second);
        }
        return input;
    }

    /** The schemes that have an entry, in the order they appear in the binding; unmodifiable. */
    public List<InputScheme> schemes() { return schemeKeys; }

    /**
     * The entries of a scheme, or those of the gamepads for any {@link Gamepad} (they share theirs); empty if the
     * action has none there. Unmodifiable.
     * @throws IllegalArgumentException for a device that is neither a scheme nor a gamepad
     */
    public List<IAction> entries(IInputDevice device) {
        Objects.requireNonNull(device, "device");
        if (device instanceof Gamepad)
            return gamepads;
        if (!(device instanceof InputScheme))
            throw new IllegalArgumentException("A device is an InputScheme or a Gamepad, not a "
                    + device.getClass().getName());

        List<IAction> entries = schemes.get(device);
        return entries == null ? List.of() : entries;
    }

    /** The entries of the gamepads, the same for each of them; unmodifiable. */
    public List<IAction> gamepads() { return gamepads; }

    /**
     * The entries the engine cannot describe: an {@link IAction} of the game, inputs of several groups held together
     * (a key with a gamepad button), and a code that no keyboard or mouse has. They start the
     * action like the others, but have no text of {@link Bindings#format}. Unmodifiable.
     */
    public List<IAction> others() { return others; }
}
