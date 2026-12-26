package io.github.mightycode.mightylib.inputs;

import java.util.Arrays;

// The keys or the buttons of a device that read released until they are: those held to close a screen or to leave a
// scene (InputManager.hideHeld). While notes are taken, the held ones a binding reads are kept, then hidden
final class HeldBack {
    private final boolean[] hidden;
    // The hidden ones: nothing to walk without them, the common case
    private int count;

    private boolean noting;
    private final boolean[] noted;

    HeldBack(int size) {
        hidden = new boolean[size];
        noted = new boolean[size];
    }

    boolean hides(int id) { return count > 0 && hidden[id]; }

    boolean isEmpty() { return count == 0; }

    // ---- Notes ----

    void startNotes() {
        noting = true;
        Arrays.fill(noted, false);
    }

    boolean isNoting() { return noting; }

    // The answer to a reading while notes are taken: held, and not hidden already
    boolean note(int id, boolean held) {
        if (!held || hides(id))
            return false;
        noted[id] = true;
        return true;
    }

    // Returns whether one more is hidden
    boolean endNotes(boolean hide) {
        noting = false;
        if (!hide)
            return false;

        boolean added = false;
        for (int id = 0; id < noted.length; ++id) {
            if (noted[id] && !hidden[id]) {
                hidden[id] = true;
                ++count;
                added = true;
            }
        }
        return added;
    }

    // ---- Seen again ----

    void show(int id) {
        if (hidden[id]) {
            hidden[id] = false;
            --count;
        }
    }

    // Once the state of a tick is known. Released at the previous tick already: its release was hidden too
    void update(boolean[] oldState) {
        if (count == 0)
            return;
        for (int id = 0; id < hidden.length; ++id) {
            if (!oldState[id])
                show(id);
        }
    }
}
