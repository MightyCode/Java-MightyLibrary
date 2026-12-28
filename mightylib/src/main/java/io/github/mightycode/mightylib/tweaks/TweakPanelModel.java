package io.github.mightycode.mightylib.tweaks;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.regex.Pattern;

// The controls of a value in the debug window of the tweaks, without GL: the control of each type and the values it
// gives (a slider at a place of its bar, the next choice of an enum, the words of several fields). Every value is
// written as text, the path of the command tweak set. The rows of the window: TweakInspectorModel.
// Also the thumb of a scroll bar (its height, its place) and the first row shown it gives
final class TweakPanelModel {
    // The control of a row
    enum EControl {
        CHECKBOX, SLIDER, CHOICE, FIELDS
    }

    private static final Pattern WORDS = Pattern.compile("[\\s,]+");
    // A slider without step gives this many significant digits over its range
    private static final int SLIDER_DIGITS = 3;
    // The thumb of a scroll bar stays easy to see and to grab with a very long list
    static final float MIN_THUMB_HEIGHT = 24f;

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

        // Decimal arithmetic on the shortest texts of the floats: no 0.99999999 or 0.70000005 from binary rounding
        FloatTweak floats = (FloatTweak) tweak;
        float min = floats.min();
        float max = floats.max();
        BigDecimal low = new BigDecimal(Float.toString(min));
        BigDecimal value;
        if (floats.step() > 0) {
            BigDecimal step = new BigDecimal(Float.toString(floats.step()));
            long steps = Math.round(place * (double) (max - min) / floats.step());
            value = low.add(step.multiply(BigDecimal.valueOf(steps)));
        } else {
            int scale = SLIDER_DIGITS - 1 - (int) Math.floor(Math.log10((double) max - min));
            BigDecimal raw = low.add(BigDecimal.valueOf((double) place * ((double) max - min)));
            value = raw.setScale(scale, RoundingMode.HALF_UP);
        }
        float result = value.floatValue();
        if (result < min)
            return TweakFormat.Float(min);
        if (result > max)
            return TweakFormat.Float(max);
        return TweakFormat.Float(result);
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

    // The height of the thumb of a scroll bar: the part of the rows its zone holds
    static float ThumbHeight(float trackHeight, int rows, int visibleRows) {
        if (rows <= visibleRows)
            return trackHeight;
        return Math.min(trackHeight, Math.max(MIN_THUMB_HEIGHT, trackHeight * visibleRows / rows));
    }

    // The top of the thumb from the top of its track: at the bottom when the last rows are shown
    static float ThumbTop(float trackHeight, int first, int rows, int visibleRows) {
        if (rows <= visibleRows)
            return 0f;
        return (trackHeight - ThumbHeight(trackHeight, rows, visibleRows)) * first / (rows - visibleRows);
    }

    // The first row shown when the top of the thumb is dragged there, kept in the list
    static int FirstRowAt(float trackHeight, float thumbTop, int rows, int visibleRows) {
        float room = trackHeight - ThumbHeight(trackHeight, rows, visibleRows);
        if (rows <= visibleRows || room <= 0)
            return 0;
        float place = Math.max(0f, Math.min(1f, thumbTop / room));
        return Math.round(place * (rows - visibleRows));
    }
}
