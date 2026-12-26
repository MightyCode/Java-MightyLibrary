package io.github.mightycode.mightylib.graphics.gui;

/*
 * The part of an element the click held began on (an arrow, a place beside the rows; 0: none in particular), kept
 * until the tick of the release included: the element can be validated by the press or by the release.
 */
final class ClickTarget {
    private int target;
    private boolean held;

    /** Once a tick; under: the part under the mouse now. True at the tick of a click on the element. */
    boolean update(GUITick tick, int under) {
        boolean clicked = tick.isClicked();
        boolean heldNow = tick.isClickHeld();
        if (clicked)
            target = under;
        else if (!heldNow && !held)
            target = 0;
        held = heldNow;
        return clicked;
    }

    int target() {
        return target;
    }

    void clear() {
        target = 0;
        held = false;
    }
}
