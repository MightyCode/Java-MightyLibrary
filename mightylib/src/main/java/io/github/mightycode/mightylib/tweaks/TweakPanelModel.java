package io.github.mightycode.mightylib.tweaks;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

// What the debug window of the tweaks shows, without GL: the tweaks kept by the filter, sorted by identifier, the
// first one shown, and the values its controls give (a slider at a place of its bar, the next choice of an enum, the
// words of several fields). Every value is written as text, the path of the command tweak set.
final class TweakPanelModel {
    // The control of a row
    enum EControl {
        CHECKBOX, SLIDER, CHOICE, FIELDS
    }

    private static final Pattern WORDS = Pattern.compile("[\\s,]+");
    // A slider without step gives this many significant digits over its range
    private static final int SLIDER_DIGITS = 3;

    private String filter = "";
    private List<Tweak<?>> rows = Collections.emptyList();
    private int first;

    String filter() {
        return filter;
    }

    void setFilter(String filter) {
        this.filter = filter.trim().toLowerCase(Locale.ROOT);
    }

    List<Tweak<?>> rows() {
        return rows;
    }

    int first() {
        return first;
    }

    /**
     * Keeps the tweaks of {@code all} the filter lets through, sorted by identifier; the first row shown stays in the
     * list. True when the rows changed (other tweaks, or another order).
     */
    boolean refresh(List<Tweak<?>> all, int visibleRows) {
        List<Tweak<?>> kept = new ArrayList<>();
        for (Tweak<?> tweak : all) {
            if (Matches(tweak, filter))
                kept.add(tweak);
        }
        kept.sort(Comparator.comparing(Tweak::id));

        boolean changed = !SameTweaks(kept, rows);
        if (changed)
            rows = Collections.unmodifiableList(kept);
        int clamped = ClampFirst(first, rows.size(), visibleRows);
        changed |= clamped != first;
        first = clamped;
        return changed;
    }

    /** Moves the first row shown by {@code delta} rows, kept so that the last rows fill the window; true if moved. */
    boolean scroll(int delta, int visibleRows) {
        int moved = ClampFirst(first + delta, rows.size(), visibleRows);
        if (moved == first)
            return false;
        first = moved;
        return true;
    }

    static int ClampFirst(int first, int rows, int visibleRows) {
        return Math.max(0, Math.min(first, rows - Math.max(1, visibleRows)));
    }

    // An empty filter keeps everything; otherwise a part of the identifier or of the description
    static boolean Matches(Tweak<?> tweak, String filter) {
        if (filter.isEmpty())
            return true;
        return tweak.id().toLowerCase(Locale.ROOT).contains(filter)
                || tweak.description().toLowerCase(Locale.ROOT).contains(filter);
    }

    private static boolean SameTweaks(List<Tweak<?>> a, List<Tweak<?>> b) {
        if (a.size() != b.size())
            return false;
        for (int i = 0; i < a.size(); ++i) {
            if (a.get(i) != b.get(i))
                return false;
        }
        return true;
    }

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
