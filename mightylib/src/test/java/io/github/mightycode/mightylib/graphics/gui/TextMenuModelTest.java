package io.github.mightycode.mightylib.graphics.gui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// The selection of a TextMenu, without window nor GL
class TextMenuModelTest {
    private static TextMenuModel model(int entries) {
        TextMenuModel model = new TextMenuModel();
        for (int i = 0; i < entries; ++i)
            assertEquals(i, model.add());
        return model;
    }

    @Test
    void theFirstEntryIsSelectedAtOnce() {
        TextMenuModel model = model(0);
        assertEquals(-1, model.selected(), "empty");
        assertFalse(model.move(1));

        model.add();
        assertEquals(0, model.selected());
        model.add();
        assertEquals(0, model.selected());
    }

    @Test
    void theSelectionLoopsOrStopsAtTheEnds() {
        TextMenuModel model = model(3);
        assertTrue(model.move(-1));
        assertEquals(2, model.selected());
        assertTrue(model.move(1));
        assertEquals(0, model.selected());

        model.setLooping(false);
        assertFalse(model.move(-1));
        assertEquals(0, model.selected());
        assertTrue(model.move(1));
        assertTrue(model.move(1));
        assertFalse(model.move(1));
        assertEquals(2, model.selected());
    }

    @Test
    void theHiddenAndDisabledEntriesAreSkipped() {
        TextMenuModel model = model(5);
        model.setEnabled(1, false);
        model.setVisible(2, false);
        model.setVisible(4, false);

        assertTrue(model.move(1));
        assertEquals(3, model.selected());
        assertTrue(model.move(1), "loops over the hidden last one");
        assertEquals(0, model.selected());
        assertTrue(model.move(-1));
        assertEquals(3, model.selected());

        assertFalse(model.select(1), "disabled");
        assertFalse(model.select(2), "hidden");
        assertEquals(3, model.selected());
        assertTrue(model.select(0));
        assertEquals(0, model.selected());
    }

    @Test
    void theOnlyEntryDoesNotMove() {
        TextMenuModel model = model(2);
        model.setEnabled(1, false);
        assertFalse(model.move(1));
        assertFalse(model.move(-1));
        assertEquals(0, model.selected());
    }

    @Test
    void theSelectionLeavesAnEntryHiddenOrDisabled() {
        TextMenuModel model = model(4);
        model.select(1);
        model.setVisible(1, false);
        assertEquals(2, model.selected(), "the next one");
        model.setEnabled(3, false);
        assertEquals(2, model.selected(), "another entry: the selection stays");
        model.setEnabled(2, false);
        assertEquals(0, model.selected(), "none after: the previous one");
        model.setEnabled(0, false);
        assertEquals(-1, model.selected(), "none left");
        assertFalse(model.move(1));
    }

    @Test
    void anEntryBackIsSelectedOnlyWhenThereWasNone() {
        TextMenuModel model = model(2);
        model.setVisible(0, false);
        assertEquals(1, model.selected());
        model.setVisible(0, true);
        assertEquals(1, model.selected(), "the selection stays");

        model.setVisible(0, false);
        model.setEnabled(1, false);
        assertEquals(-1, model.selected());
        // Enabled but still hidden: not yet
        model.setEnabled(0, true);
        assertEquals(-1, model.selected());
        model.setVisible(0, true);
        assertEquals(0, model.selected());
    }

    @Test
    void aDisabledFirstEntryLeavesTheSelectionToTheOneAddedAfter() {
        TextMenuModel model = model(1);
        model.setEnabled(0, false);
        assertEquals(-1, model.selected());
        model.add();
        assertEquals(1, model.selected());
    }

    @Test
    void theRowsHaveNoHoleForTheHiddenEntries() {
        TextMenuModel model = model(4);
        model.setVisible(1, false);
        model.setEnabled(2, false);

        assertEquals(0, model.row(0));
        assertEquals(-1, model.row(1));
        assertEquals(1, model.row(2), "disabled: still shown");
        assertEquals(2, model.row(3));

        model.setVisible(1, true);
        assertEquals(3, model.row(3));
    }
}
