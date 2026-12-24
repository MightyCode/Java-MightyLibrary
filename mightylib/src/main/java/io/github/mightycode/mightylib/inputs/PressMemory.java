package io.github.mightycode.mightylib.inputs;

import java.util.Arrays;

// The last press of each action for one reader (pressedWithin, consumePressed), by InputRegistry.index: its tick, and
// the ticks of the game counted at that press. The ticks are counted by the InputManager, the same for every reader.
final class PressMemory {
    private static final long NO_PRESS = Long.MIN_VALUE;
    // The rounding of a speed that is not a power of 2 (0.8) summed over the ticks
    private static final double COUNT_EPSILON = 1e-4;

    // NO_PRESS: none, or consumed
    private long[] lastPress = new long[0];
    private double[] pressCount = new double[0];

    void remember(int index, long tick, double gameTicks) {
        if (index >= lastPress.length) {
            int length = lastPress.length;
            lastPress = Arrays.copyOf(lastPress, Math.max(index + 1, length * 2));
            Arrays.fill(lastPress, length, lastPress.length, NO_PRESS);
            pressCount = Arrays.copyOf(pressCount, lastPress.length);
        }
        lastPress[index] = tick;
        pressCount[index] = gameTicks;
    }

    boolean isPressedAt(int index, long tick) {
        return index < lastPress.length && lastPress[index] == tick;
    }

    // Pressed in the last ticks of the game, gameTicks being their count now
    boolean isPressedWithin(int index, int ticks, double gameTicks) {
        return index < lastPress.length && lastPress[index] != NO_PRESS
                && gameTicks - pressCount[index] <= ticks + COUNT_EPSILON;
    }

    void forget(int index) {
        if (index < lastPress.length)
            lastPress[index] = NO_PRESS;
    }

    void forgetAll() {
        Arrays.fill(lastPress, NO_PRESS);
    }
}
