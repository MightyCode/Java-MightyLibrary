package io.github.mightycode.mightylib.utils.valueDebug;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TableDebugTest {
    @Test
    void ofListsEveryValueSeparatedByComma() {
        assertEquals("1, 2, 3", TableDebug.Of(new int[]{1, 2, 3}));
        assertEquals("1.5, -2.0", TableDebug.Of(new float[]{1.5f, -2f}));
        assertEquals("0.25, 3.0", TableDebug.Of(new double[]{0.25, 3}));
        assertEquals("true, false", TableDebug.Of(new boolean[]{true, false}));
        assertEquals("4, 5", TableDebug.Of(List.of(4, 5)));
    }

    @Test
    void emptyTableGivesEmptyText() {
        assertEquals("", TableDebug.Of(new int[0]));
        assertEquals("", TableDebug.Of(new float[0]));
        assertEquals("", TableDebug.Of(new double[0]));
        assertEquals("", TableDebug.Of(new boolean[0]));
        assertEquals("", TableDebug.Of(List.of()));
    }

    @Test
    void partKeepsStartAndLeavesOutEnd() {
        assertEquals("2, 3", TableDebug.Part(new int[]{1, 2, 3, 4}, 1, 3));
        assertEquals("2.0", TableDebug.Part(new float[]{1, 2, 3}, 1, 2));
        assertEquals("3.0", TableDebug.Part(new double[]{1, 2, 3}, 2, 3));
        assertEquals("false, true", TableDebug.Part(new boolean[]{true, false, true}, 1, 3));
        assertEquals("", TableDebug.Part(new int[]{1, 2}, 1, 1));
    }

    @Test
    void partOutsideTheTableIsRefused() {
        assertThrows(ArrayIndexOutOfBoundsException.class, () -> TableDebug.Part(new int[]{1}, 0, 2));
    }
}
