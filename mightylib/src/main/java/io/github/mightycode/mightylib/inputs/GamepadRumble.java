package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.internal.Durations;

/*
 * The rumble effects of one gamepad, combined by the engine: several at once, each motor at the strongest effect.
 * An effect is a constant intensity on the two motors (low frequency on the left, high frequency on the right) or on
 * the two triggers, for a duration in seconds of engine time, with an optional linear fade over its last seconds.
 * Fixed arrays: nothing is allocated per effect nor per tick; a full table replaces the effect that ends the soonest.
 * Main thread only.
 */
final class GamepadRumble {
    static final int MAX_EFFECTS = 16;

    // Indices of the outputs
    static final int LOW = 0;
    static final int HIGH = 1;
    static final int LEFT_TRIGGER = 2;
    static final int RIGHT_TRIGGER = 3;
    static final int OUTPUTS = 4;

    // Handle of each effect, 0 for a free entry
    private final int[] handles = new int[MAX_EFFECTS];
    private final boolean[] onTriggers = new boolean[MAX_EFFECTS];
    // Low motor or left trigger, high motor or right trigger
    private final float[] first = new float[MAX_EFFECTS];
    private final float[] second = new float[MAX_EFFECTS];
    private final float[] durations = new float[MAX_EFFECTS];
    private final float[] fades = new float[MAX_EFFECTS];
    private final double[] elapsed = new double[MAX_EFFECTS];
    // Added since the last advance: its time starts at the next one
    private final boolean[] fresh = new boolean[MAX_EFFECTS];
    private int nextHandle = 1;

    // Checks the values (0 to 1), the duration (above 0) and the fade (0 to the duration)
    static void Check(float first, float second, float seconds, float fade) {
        if (!(first >= 0 && first <= 1) || !(second >= 0 && second <= 1))
            throw new IllegalArgumentException("Rumble intensities must be between 0 and 1 : " + first + ", " + second);
        if (!(seconds > 0) || Float.isInfinite(seconds))
            throw new IllegalArgumentException("Rumble duration must be above 0 seconds : " + seconds);
        if (!(fade >= 0 && fade <= seconds))
            throw new IllegalArgumentException("Rumble fade must be between 0 and the duration : " + fade);
    }

    // Handle of the new effect, never 0
    int add(boolean triggers, float firstValue, float secondValue, float seconds, float fade) {
        int index = freeIndex();
        if (index < 0) {
            index = soonestEnd();
            if (Logger.isEnabled(ELogLevel.DEBUG, Logger.CATEGORY_INPUT))
                Logger.Debug(Logger.CATEGORY_INPUT, MAX_EFFECTS + " rumble effects at once: the one that ends the soonest is replaced");
        }

        int handle = nextHandle;
        nextHandle = nextHandle == Integer.MAX_VALUE ? 1 : nextHandle + 1;
        handles[index] = handle;
        onTriggers[index] = triggers;
        first[index] = firstValue;
        second[index] = secondValue;
        durations[index] = seconds;
        fades[index] = fade;
        elapsed[index] = 0;
        fresh[index] = true;
        return handle;
    }

    // False when the effect already ended or was never given
    boolean stop(int handle) {
        if (handle == 0)
            return false;
        for (int i = 0; i < MAX_EFFECTS; ++i) {
            if (handles[i] == handle) {
                handles[i] = 0;
                return true;
            }
        }
        return false;
    }

    void clear() {
        for (int i = 0; i < MAX_EFFECTS; ++i)
            handles[i] = 0;
    }

    boolean isPlaying(int handle) {
        if (handle == 0)
            return false;
        for (int i = 0; i < MAX_EFFECTS; ++i) {
            if (handles[i] == handle)
                return true;
        }
        return false;
    }

    int count() {
        int count = 0;
        for (int handle : handles) {
            if (handle != 0)
                ++count;
        }
        return count;
    }

    // The time of the effects moves on (0 while paused); an effect ends at its duration
    void advance(float seconds) {
        for (int i = 0; i < MAX_EFFECTS; ++i) {
            if (handles[i] == 0)
                continue;
            if (fresh[i]) {
                fresh[i] = false;
                continue;
            }
            elapsed[i] += seconds;
            if (Durations.IsOver(durations[i] - elapsed[i]))
                handles[i] = 0;
        }
    }

    // The strongest effect of each output (LOW, HIGH, LEFT_TRIGGER, RIGHT_TRIGGER), the fades applied
    void output(float[] result) {
        for (int output = 0; output < OUTPUTS; ++output)
            result[output] = 0;

        for (int i = 0; i < MAX_EFFECTS; ++i) {
            if (handles[i] == 0)
                continue;
            float remaining = (float) (durations[i] - elapsed[i]);
            float factor = fades[i] > 0 && remaining < fades[i] ? remaining / fades[i] : 1;
            int base = onTriggers[i] ? LEFT_TRIGGER : LOW;
            result[base] = Math.max(result[base], first[i] * factor);
            result[base + 1] = Math.max(result[base + 1], second[i] * factor);
        }
    }

    private int freeIndex() {
        for (int i = 0; i < MAX_EFFECTS; ++i) {
            if (handles[i] == 0)
                return i;
        }
        return -1;
    }

    private int soonestEnd() {
        int soonest = 0;
        for (int i = 1; i < MAX_EFFECTS; ++i) {
            if (durations[i] - elapsed[i] < durations[soonest] - elapsed[soonest])
                soonest = i;
        }
        return soonest;
    }
}
