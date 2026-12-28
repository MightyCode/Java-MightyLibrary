package io.github.mightycode.mightylib.inputs;

import java.util.Arrays;

// Since when each action is held for one reader (heldTime), by InputRegistry.index, in real seconds
final class HoldTimes {
    private static final double NOT_HELD = -1;

    private double[] seconds = new double[0];

    // At the start of each tick: the action then, and the real duration of the tick
    void update(int index, boolean held, float realSeconds) {
        if (index >= seconds.length) {
            // Nothing to keep for an action never held
            if (!held)
                return;
            int length = seconds.length;
            seconds = Arrays.copyOf(seconds, Math.max(index + 1, length * 2));
            Arrays.fill(seconds, length, seconds.length, NOT_HELD);
        }

        if (!held)
            seconds[index] = NOT_HELD;
        else if (seconds[index] < 0)
            seconds[index] = 0;
        else
            seconds[index] += realSeconds;
    }

    // 0 for an action not held
    float get(int index) {
        return index < seconds.length ? (float) Math.max(0, seconds[index]) : 0;
    }

    void forget(int index) {
        if (index < seconds.length)
            seconds[index] = NOT_HELD;
    }

    void forgetAll() {
        Arrays.fill(seconds, NOT_HELD);
    }
}
