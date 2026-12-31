package io.github.mightycode.mightylib.inputs.inputType;

import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.inputs.MouseManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/*
 * The text of one entry of a binding, written in the file of the player (Bindings.format and parse):
 *   entry   = part { "+" part }                     several parts are held together
 *   part    = input | "(" choice { "|" choice } ")"  two choices at least; a choice is an entry
 *   input   = "key:" name | "mouse:" name | "button:" name | "axis:" name ":" direction [ ":" threshold ]
 */
final class BindingText {
    private static final String KEY = "key";
    private static final String MOUSE = "mouse";
    private static final String BUTTON = "button";
    private static final String AXIS = "axis";

    private static final String POSITIVE = "POSITIVE";
    private static final String NEGATIVE = "NEGATIVE";

    // By button; the next ones have their number, from 4
    private static final String[] MOUSE_NAMES = {"LEFT", "RIGHT", "MIDDLE"};

    private static final String MIXED = "the keyboard or the mouse held with a gamepad has no text";

    // The inputs are read inside each other: a damaged file is refused before it fills the stack
    static final int MAX_LENGTH = 1000;

    private BindingText() {}

    // ---- Writing ----

    static String Format(IAction entry) {
        if (entry instanceof ActionInput)
            throw new IllegalArgumentException("The binding of an action is several entries: write each of them"
                    + " (ActionBindings)");
        if (entry instanceof InputOr)
            throw new IllegalArgumentException("A choice between inputs is several entries: write each of them"
                    + " (ActionBindings)");

        StringBuilder text = new StringBuilder();
        append(entry, text);
        if (!ActionBindings.IsOfOneGroup(entry))
            throw new IllegalArgumentException(MIXED + ": ->" + text + "<-");
        return text.toString();
    }

    private static void append(IAction input, StringBuilder text) {
        if (input instanceof InputAnd) {
            append(((InputAnd) input).first(), text);
            text.append('+');
            append(((InputAnd) input).second(), text);
        } else if (input instanceof InputOr) {
            text.append('(');
            appendChoices((InputOr) input, text);
            text.append(')');
        } else {
            text.append(leaf(input));
        }
    }

    private static void appendChoices(InputOr either, StringBuilder text) {
        appendChoice(either.first(), text);
        text.append('|');
        appendChoice(either.second(), text);
    }

    private static void appendChoice(IAction choice, StringBuilder text) {
        if (choice instanceof InputOr)
            appendChoices((InputOr) choice, text);
        else
            append(choice, text);
    }

    private static String leaf(IAction input) {
        if (input instanceof InputSimple) {
            InputSimple simple = (InputSimple) input;
            switch (simple.type()) {
                case Keyboard:
                    return KEY + ":" + KeyboardManager.keyName(simple.id());
                case Mouse:
                    return MOUSE + ":" + mouseName(simple.id());
                case Controller:
                    return BUTTON + ":" + Gamepad.buttonName(simple.id());
                default:
                    throw new IllegalArgumentException("An input of no device has no text");
            }
        }
        if (input instanceof InputGamepadButton)
            return BUTTON + ":" + Gamepad.buttonName(((InputGamepadButton) input).button());
        if (input instanceof InputGamepadAxis) {
            InputGamepadAxis axis = (InputGamepadAxis) input;
            return AXIS + ":" + Gamepad.axisName(axis.axis())
                    + ":" + (axis.direction() == InputGamepadAxis.POSITIVE ? POSITIVE : NEGATIVE)
                    + (axis.threshold() == InputGamepadAxis.DEFAULT_THRESHOLD ? "" : ":" + axis.threshold());
        }

        if (input instanceof InputOnScheme)
            throw new IllegalArgumentException("The scheme " + ((InputOnScheme) input).scheme()
                    + " is not written in the text of an entry: write the input it is around");
        if (input instanceof InputByPlayer)
            throw new IllegalArgumentException("The players are not written in the text of an entry: write the inputs of"
                    + " each of them (ActionBindings)");
        throw new IllegalArgumentException("An input of the game has no text: "
                + (input == null ? "null" : input.getClass().getName()));
    }

    private static String mouseName(int button) {
        if (button < 0 || button >= MouseManager.MOUSE_BUTTONS)
            throw new IllegalArgumentException("Mouse button must be between 0 and " + (MouseManager.MOUSE_BUTTONS - 1)
                    + ", not " + button);
        return button < MOUSE_NAMES.length ? MOUSE_NAMES[button] : String.valueOf(button + 1);
    }

    // ---- Reading ----

    static IAction Parse(String text) {
        Objects.requireNonNull(text, "text");
        if (text.length() > MAX_LENGTH)
            throw new IllegalArgumentException("Cannot read an input of " + text.length() + " characters, "
                    + MAX_LENGTH + " at most: ->" + text.substring(0, 40) + "...<-");

        Reader reader = new Reader(text);
        IAction entry = reader.entry();
        String rest = text.substring(reader.at).trim();
        if (!rest.isEmpty())
            throw reader.error("nothing is expected from ->" + rest + "<-");
        if (entry instanceof InputOr)
            throw reader.error("a choice alone is several entries, not one");
        if (!ActionBindings.IsOfOneGroup(entry))
            throw reader.error(MIXED);
        return entry;
    }

    private static final class Reader {
        private final String text;
        private int at;

        private Reader(String text) {
            this.text = text;
        }

        private IllegalArgumentException error(String reason) {
            return new IllegalArgumentException("Cannot read the input ->" + text + "<-: " + reason);
        }

        private boolean skip(char expected) {
            while (at < text.length() && Character.isWhitespace(text.charAt(at)))
                ++at;
            if (at >= text.length() || text.charAt(at) != expected)
                return false;
            ++at;
            return true;
        }

        private IAction entry() {
            IAction result = part();
            while (skip('+'))
                result = new InputAnd(result, part());
            return result;
        }

        private IAction part() {
            if (!skip('('))
                return input();

            List<IAction> choices = new ArrayList<>();
            do {
                choices.add(entry());
            } while (skip('|'));
            if (!skip(')'))
                throw error("a parenthesis is not closed");
            if (choices.size() == 1)
                throw error("parentheses are around a choice of two inputs at least, separated by |");

            IAction result = choices.get(0);
            for (int i = 1; i < choices.size(); ++i)
                result = new InputOr(result, choices.get(i));
            return result;
        }

        private IAction input() {
            int start = at;
            while (at < text.length() && "+|()".indexOf(text.charAt(at)) < 0)
                ++at;
            String word = text.substring(start, at);
            if (word.isBlank())
                throw error("an input is missing at the character " + (start + 1));

            // The empty words are kept: "key:" has a name, which is empty
            String[] words = word.trim().split(":", -1);
            try {
                return leafOf(words);
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("Cannot read the input ->" + text + "<-: in ->" + word.trim()
                        + "<-, " + e.getMessage(), e);
            }
        }
    }

    private static IAction leafOf(String[] words) {
        String device = words[0].toLowerCase(Locale.ROOT);
        switch (device) {
            case KEY:
                checkWords(words, 2, 2, "key:NAME");
                return new InputSimple(KeyboardManager.parseKey(words[1]), EInputType.Keyboard);
            case MOUSE:
                checkWords(words, 2, 2, "mouse:NAME");
                return new InputSimple(mouseButton(words[1]), EInputType.Mouse);
            case BUTTON:
                checkWords(words, 2, 2, "button:NAME");
                return new InputGamepadButton(Gamepad.parseButton(words[1]));
            case AXIS:
                checkWords(words, 3, 4, "axis:NAME:DIRECTION or axis:NAME:DIRECTION:THRESHOLD");
                return new InputGamepadAxis(Gamepad.parseAxis(words[1]), direction(words[2]),
                        words.length == 3 ? InputGamepadAxis.DEFAULT_THRESHOLD : threshold(words[3]));
            default:
                throw new IllegalArgumentException("unknown device ->" + words[0] + "<-, use key, mouse, button or axis");
        }
    }

    private static void checkWords(String[] words, int min, int max, String form) {
        if (words.length < min || words.length > max)
            throw new IllegalArgumentException("the form is " + form);
    }

    private static int mouseButton(String name) {
        for (int button = 0; button < MOUSE_NAMES.length; ++button) {
            if (MOUSE_NAMES[button].equalsIgnoreCase(name))
                return button;
        }
        for (int button = MOUSE_NAMES.length; button < MouseManager.MOUSE_BUTTONS; ++button) {
            if (mouseName(button).equals(name))
                return button;
        }
        throw new IllegalArgumentException("unknown mouse button ->" + name + "<-, use LEFT, RIGHT, MIDDLE or a number"
                + " from 4 to " + MouseManager.MOUSE_BUTTONS);
    }

    private static int direction(String name) {
        if (POSITIVE.equalsIgnoreCase(name))
            return InputGamepadAxis.POSITIVE;
        if (NEGATIVE.equalsIgnoreCase(name))
            return InputGamepadAxis.NEGATIVE;
        throw new IllegalArgumentException("unknown direction ->" + name + "<-, use POSITIVE or NEGATIVE");
    }

    private static float threshold(String number) {
        try {
            return Float.parseFloat(number);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("the threshold ->" + number + "<- is not a number", e);
        }
    }
}
