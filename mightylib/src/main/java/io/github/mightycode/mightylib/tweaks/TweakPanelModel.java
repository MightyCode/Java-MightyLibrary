package io.github.mightycode.mightylib.tweaks;

import java.util.List;
import java.util.regex.Pattern;

// The controls of a value in the debug window of the tweaks, without GL: the control of each type and the values it
// gives (a slider at a place of its bar, the next choice of an enum, the words of several fields). Every value is
// written as text, the path of the command tweak set. The rows of the window: TweakInspectorModel
final class TweakPanelModel {
    // The control of a row
    enum EControl {
        CHECKBOX, SLIDER, CHOICE, FIELDS
    }

    private static final Pattern WORDS = Pattern.compile("[\\s,]+");
    // A slider without step gives this many significant digits over its range
    private static final int SLIDER_DIGITS = 3;

    static EControl ControlOf(Tweak<?> tweak) {
        switch (tweak.type()) {
            case BOOL:
                return EControl.CHECKBOX;
            case ENUM:
                return EControl.CHOICE;
            case INT:
                return ((IntTweak) tweak).hasRange() ? EControl.SLIDER : EControl.FIELDS;
            case FLOAT:
                return ((FloatTweak) tweak).hasRange() ? EControl.SLIDER : EControl.FIELDS;
            default:
                return EControl.FIELDS;
        }
    }

    // The fields of a tweak edited as text: one by number of a vector or a color, one for the others
    static int FieldCount(Tweak<?> tweak) {
        switch (tweak.type()) {
            case VECTOR2:
                return 2;
            case COLOR:
                return 4;
            default:
                return 1;
        }
    }

    // The text of each field: the words of the value for a vector or a color, the whole text otherwise
    static String[] FieldTexts(Tweak<?> tweak) {
        int count = FieldCount(tweak);
        String text = tweak.text();
        if (count == 1)
            return new String[]{ text };

        String[] words = WORDS.split(text.trim());
        String[] fields = new String[count];
        for (int i = 0; i < count; ++i)
            fields[i] = i < words.length ? words[i] : "";
        return fields;
    }

    // The value of the fields as the text of the tweak: the words joined by a space
    static String JoinFields(String[] fields) {
        StringBuilder text = new StringBuilder();
        for (String field : fields) {
            if (text.length() > 0)
                text.append(' ');
            text.append(field.trim());
        }
        return text.toString();
    }

    // Where the value is on the bar of a slider, from 0 (minimum) to 1 (maximum)
    static float SliderFraction(Tweak<?> tweak) {
        float min, max, value;
        if (tweak instanceof IntTweak) {
            IntTweak ints = (IntTweak) tweak;
            min = ints.min();
            max = ints.max();
            value = ints.get();
        } else {
            FloatTweak floats = (FloatTweak) tweak;
            min = floats.min();
            max = floats.max();
            value = floats.get();
        }
        if (!(max > min))
            return 0f;
        return Math.max(0f, Math.min(1f, (value - min) / (max - min)));
    }

    /**
     * The text of the value at this place of the bar (0 to 1, kept between them): the nearest step from the minimum
     * (1 for an integer without step), a few digits over the range for a float without step.
     */
    static String SliderText(Tweak<?> tweak, float fraction) {
        float place = Math.max(0f, Math.min(1f, fraction));
        if (tweak instanceof IntTweak) {
            IntTweak ints = (IntTweak) tweak;
            long range = (long) ints.max() - ints.min();
            long steps = Math.round(place * range / ints.step());
            long value = Math.min(ints.max(), ints.min() + steps * ints.step());
            return Long.toString(value);
        }

        FloatTweak floats = (FloatTweak) tweak;
        float min = floats.min();
        float max = floats.max();
        float value;
        if (floats.step() > 0) {
            value = min + Math.round(place * (max - min) / floats.step()) * floats.step();
        } else {
            double unit = Math.pow(10, Math.floor(Math.log10(max - min)) - SLIDER_DIGITS + 1);
            value = (float) (Math.round((min + place * (max - min)) / unit) * unit);
        }
        return TweakFormat.Float(Math.max(min, Math.min(max, value)));
    }

    // The constant after (delta 1) or before (-1) the current one, looping
    static String NextChoice(Tweak<?> tweak, int delta) {
        List<String> names = tweak.suggestions();
        if (names.isEmpty())
            return tweak.text();
        int index = names.indexOf(tweak.text());
        int next = Math.floorMod(index + delta, names.size());
        return names.get(next);
    }
}
