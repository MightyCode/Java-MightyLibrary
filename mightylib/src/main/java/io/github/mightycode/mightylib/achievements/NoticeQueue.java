package io.github.mightycode.mightylib.achievements;

import java.util.ArrayDeque;
import java.util.Deque;

// The achievements to announce, one at a time, each for the same time
final class NoticeQueue {
    // Real seconds. What a tick counts at most: a notice is seen though a loading stops the game for longer than it
    static final float LONGEST_TICK = 0.25f;

    private final Deque<Achievement> waiting = new ArrayDeque<>();
    private float seconds;
    // Null when nothing is announced
    private Achievement current;
    private float left;

    NoticeQueue(float seconds) { this.seconds = seconds; }

    // From the next notice on
    void setSeconds(float seconds) { this.seconds = seconds; }

    void add(Achievement achievement) { waiting.add(achievement); }

    void clear() {
        waiting.clear();
        current = null;
    }

    Achievement current() { return current; }

    // True when another notice begins, or when the last one ends
    boolean tick(float realSeconds) {
        if (current != null) {
            left -= Math.min(realSeconds, LONGEST_TICK);
            if (left > 0)
                return false;
        } else if (waiting.isEmpty()) {
            return false;
        }
        current = waiting.poll();
        left = seconds;
        return true;
    }
}
