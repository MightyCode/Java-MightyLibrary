package io.github.mightycode.mightylib.graphics.gui;

import java.util.BitSet;

// The entries of a TextMenu by index (visible, enabled) and the selected one, without GL. An entry can be selected when
// it is visible and enabled; as long as there is one, one is selected.
final class TextMenuModel {
    private final BitSet visible = new BitSet();
    private final BitSet enabled = new BitSet();
    private int count;
    private int selected = -1;
    private boolean looping = true;

    // The index of a new entry, visible and enabled: after the others
    int add() {
        int index = count++;
        visible.set(index);
        enabled.set(index);
        repairSelection();
        return index;
    }

    int count() { return count; }

    boolean isVisible(int index) { return visible.get(index); }

    boolean isEnabled(int index) { return enabled.get(index); }

    boolean isSelectable(int index) { return visible.get(index) && enabled.get(index); }

    // -1 when no entry can be selected
    int selected() { return selected; }

    void setVisible(int index, boolean value) {
        visible.set(index, value);
        repairSelection();
    }

    void setEnabled(int index, boolean value) {
        enabled.set(index, value);
        repairSelection();
    }

    void setLooping(boolean looping) { this.looping = looping; }

    boolean isLooping() { return looping; }

    // The row of the entry in the column, which has no hole for the hidden ones; -1 if it is hidden
    int row(int index) {
        if (!visible.get(index))
            return -1;

        // Counted here: BitSet.get(from, to) would allocate for each row, at each update and display
        int row = 0;
        for (int i = visible.nextSetBit(0); i < index; i = visible.nextSetBit(i + 1))
            ++row;
        return row;
    }

    // Selects an entry; false if it is hidden or disabled (the selection stays)
    boolean select(int index) {
        if (!isSelectable(index))
            return false;

        selected = index;
        return true;
    }

    // To the next entry that can be selected, up (-1) or down (1); false if there is none that way
    boolean move(int direction) {
        if (selected < 0)
            return false;

        int target = nearest(selected, direction);
        if (target < 0 && looping)
            target = nearest(direction > 0 ? -1 : count, direction);
        if (target < 0 || target == selected)
            return false;

        selected = target;
        return true;
    }

    // The first entry that can be selected after this index, in this direction, -1 if there is none
    private int nearest(int from, int direction) {
        for (int i = from + direction; i >= 0 && i < count; i += direction) {
            if (isSelectable(i))
                return i;
        }
        return -1;
    }

    // The selected entry was hidden or disabled: the next one, else the previous one. No entry was selected: the first
    // one that can be
    private void repairSelection() {
        if (selected >= 0 && isSelectable(selected))
            return;

        int next = nearest(selected, 1);
        selected = next >= 0 || selected < 0 ? next : nearest(selected, -1);
    }
}
