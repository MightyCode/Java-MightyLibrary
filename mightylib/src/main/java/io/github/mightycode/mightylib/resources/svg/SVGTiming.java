package io.github.mightycode.mightylib.resources.svg;

import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Immutable timing of an animation of an SVG file (SMIL): its begin and end times, simple duration, repetitions,
 * restart and fill. Durations are in seconds, {@link Float#POSITIVE_INFINITY} for indefinite.
 */
public final class SVGTiming {
    private final List<SVGTimeCondition> begins;
    private final List<SVGTimeCondition> ends;
    private final float duration;
    private final float repeatCount;
    private final float repeatDuration;
    private final ESVGRestart restart;
    private final boolean freeze;

    SVGTiming(List<SVGTimeCondition> begins, List<SVGTimeCondition> ends, float duration, float repeatCount,
              float repeatDuration, ESVGRestart restart, boolean freeze) {
        this.begins = Collections.unmodifiableList(begins);
        this.ends = Collections.unmodifiableList(ends);
        this.duration = duration;
        this.repeatCount = repeatCount;
        this.repeatDuration = repeatDuration;
        this.restart = restart;
        this.freeze = freeze;
    }

    /** The begin times ({@code begin}, "0s" when not given), unmodifiable, never empty. */
    public List<SVGTimeCondition> begins() {
        return begins;
    }

    /** The end times ({@code end}), unmodifiable, empty when not given. */
    public List<SVGTimeCondition> ends() {
        return ends;
    }

    /** Simple duration ({@code dur}) in seconds, more than 0; infinite when not given or indefinite. */
    public float duration() {
        return duration;
    }

    /** Number of repetitions ({@code repeatCount}, may be fractional), infinite for indefinite, NaN when not given. */
    public float repeatCount() {
        return repeatCount;
    }

    /** Total time of the repetitions ({@code repeatDur}) in seconds, infinite for indefinite, NaN when not given. */
    public float repeatDuration() {
        return repeatDuration;
    }

    public ESVGRestart restart() {
        return restart;
    }

    /** True for {@code fill="freeze"}: the last value is kept after the end; false ({@code remove}) by default. */
    public boolean freeze() {
        return freeze;
    }

    // A duration as written: "1.5s", "indefinite"
    static String seconds(float value) {
        if (Float.isInfinite(value))
            return "indefinite";
        if (value == Math.rint(value) && Math.abs(value) < 1e6f)
            return (int) value + "s";
        return String.format(Locale.ROOT, "%.3fs", value).replaceAll("0+s$", "s");
    }

    /** "begin 0s; dur 2s; repeatCount indefinite; fill freeze", the values that are given. */
    @Override
    public String toString() {
        StringBuilder builder = new StringBuilder("begin ");
        for (int i = 0; i < begins.size(); i++)
            builder.append(i == 0 ? "" : ";").append(begins.get(i));
        if (!ends.isEmpty()) {
            builder.append("; end ");
            for (int i = 0; i < ends.size(); i++)
                builder.append(i == 0 ? "" : ";").append(ends.get(i));
        }
        builder.append("; dur ").append(seconds(duration));
        if (!Float.isNaN(repeatCount))
            builder.append("; repeatCount ").append(Float.isInfinite(repeatCount) ? "indefinite"
                    : String.format(Locale.ROOT, "%s", repeatCount));
        if (!Float.isNaN(repeatDuration))
            builder.append("; repeatDur ").append(seconds(repeatDuration));
        if (restart != ESVGRestart.ALWAYS)
            builder.append("; restart ").append(restart == ESVGRestart.NEVER ? "never" : "whenNotActive");
        if (freeze)
            builder.append("; fill freeze");
        return builder.toString();
    }
}
