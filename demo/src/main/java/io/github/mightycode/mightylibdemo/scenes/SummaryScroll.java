package io.github.mightycode.mightylibdemo.scenes;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * The summary of a scene in the panel of the menu, without GL: its description, then one line per zone, and the
 * lines of it the panel shows when it is too long (a scene with many zones, a scene of a plugin with a long
 * description). Like ScrollList, only the lines that fit are given to the text, and the wheel moves them.
 */
final class SummaryScroll {
    private static final String ZONE_PREFIX = "- ";

    private final int visible;
    private String text = "";
    private List<String> lines = Collections.emptyList();
    private int first;

    /** @param visible the lines the panel has room for, at least 1 */
    SummaryScroll(int visible) {
        this.visible = Math.max(1, visible);
    }

    /** The description of a scene, then a blank line and one line per zone when it declares some. */
    static String Summary(String description, List<DemoScenes.Zone> zones) {
        StringBuilder summary = new StringBuilder(description);
        if (!zones.isEmpty())
            summary.append('\n');
        for (DemoScenes.Zone zone : zones)
            summary.append('\n').append(ZONE_PREFIX).append(zone.line());

        return summary.toString();
    }

    /**
     * The text to show, already wrapped (a line feed at each break). Another text starts at its first line; the
     * same one keeps its place.
     */
    void setText(String wrapped) {
        if (wrapped.equals(text))
            return;

        text = wrapped;
        lines = wrapped.isEmpty() ? Collections.emptyList() : Arrays.asList(wrapped.split("\n", -1));
        first = 0;
    }

    /** Moves by this many lines, down when positive, within the text; false if it was at its end already. */
    boolean scroll(int delta) {
        int wanted = Math.max(0, Math.min(first + delta, lines.size() - visible));
        if (wanted == first)
            return false;

        first = wanted;
        return true;
    }

    /** The first line shown, from 0. */
    int first() {
        return first;
    }

    /** True when the text has more lines than the panel shows. */
    boolean overflows() {
        return lines.size() > visible;
    }

    /** The lines shown, a line feed between them. */
    String visibleText() {
        if (!overflows())
            return text;

        return String.join("\n", lines.subList(first, first + visible));
    }

    /** "Lines 3-14 of 20 (wheel)" when the text does not fit, empty otherwise. */
    String position() {
        if (!overflows())
            return "";

        return "Lines " + (first + 1) + "-" + (first + visible) + " of " + lines.size() + " (wheel)";
    }
}
