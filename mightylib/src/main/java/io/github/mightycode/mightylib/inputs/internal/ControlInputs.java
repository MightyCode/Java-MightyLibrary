package io.github.mightycode.mightylib.inputs.internal;

import io.github.mightycode.mightylib.inputs.inputType.Bindings;
import io.github.mightycode.mightylib.inputs.inputType.IAction;
import io.github.mightycode.mightylib.inputs.inputType.InputAnd;
import io.github.mightycode.mightylib.inputs.inputType.InputGamepadAxis;
import io.github.mightycode.mightylib.inputs.inputType.InputOr;

import java.util.ArrayList;
import java.util.List;

/**
 * When two entries are the same input: the same text (Bindings.format) without the threshold of an axis, which belongs
 * to the action. Its scheme is not in it: the schemes share one keyboard. A combination is compared as a whole.
 */
public final class ControlInputs {
    private ControlInputs() {}

    // Null for an input that has no text: one of the game, a code no device has
    public static String Key(IAction entry) {
        try {
            return Bindings.format(WithThreshold(entry, InputGamepadAxis.DEFAULT_THRESHOLD));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public static List<String> Keys(List<IAction> entries) {
        List<String> keys = new ArrayList<>(entries.size());
        for (IAction entry : entries)
            keys.add(Key(entry));
        return keys;
    }

    // Each key, button and axis of a combination, the entry itself when it is alone
    public static List<String> Parts(IAction entry) {
        List<String> parts = new ArrayList<>();
        addParts(entry, parts);
        return parts;
    }

    private static void addParts(IAction input, List<String> parts) {
        if (input instanceof InputAnd) {
            addParts(((InputAnd) input).first(), parts);
            addParts(((InputAnd) input).second(), parts);
        } else if (input instanceof InputOr) {
            addParts(((InputOr) input).first(), parts);
            addParts(((InputOr) input).second(), parts);
        } else {
            parts.add(Key(input));
        }
    }

    // The same entry with this threshold on its axes, itself when nothing changes
    public static IAction WithThreshold(IAction input, float threshold) {
        if (input instanceof InputGamepadAxis) {
            InputGamepadAxis axis = (InputGamepadAxis) input;
            return axis.threshold() == threshold ? axis
                    : new InputGamepadAxis(axis.axis(), axis.direction(), threshold);
        }
        if (input instanceof InputAnd) {
            InputAnd both = (InputAnd) input;
            IAction first = WithThreshold(both.first(), threshold);
            IAction second = WithThreshold(both.second(), threshold);
            return first == both.first() && second == both.second() ? both : new InputAnd(first, second);
        }
        if (input instanceof InputOr) {
            InputOr either = (InputOr) input;
            IAction first = WithThreshold(either.first(), threshold);
            IAction second = WithThreshold(either.second(), threshold);
            return first == either.first() && second == either.second() ? either : new InputOr(first, second);
        }
        return input;
    }

    // The threshold of the first axis of these entries, the usual one without any
    public static float ThresholdOf(List<IAction> entries) {
        for (IAction entry : entries) {
            InputGamepadAxis axis = firstAxis(entry);
            if (axis != null)
                return axis.threshold();
        }
        return InputGamepadAxis.DEFAULT_THRESHOLD;
    }

    private static InputGamepadAxis firstAxis(IAction input) {
        if (input instanceof InputGamepadAxis)
            return (InputGamepadAxis) input;
        IAction first = null;
        IAction second = null;
        if (input instanceof InputAnd) {
            first = ((InputAnd) input).first();
            second = ((InputAnd) input).second();
        } else if (input instanceof InputOr) {
            first = ((InputOr) input).first();
            second = ((InputOr) input).second();
        }
        if (first == null)
            return null;
        InputGamepadAxis found = firstAxis(first);
        return found != null ? found : firstAxis(second);
    }
}
