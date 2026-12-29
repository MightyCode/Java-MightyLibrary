package io.github.mightycode.mightylib.graphics.renderer._2D.shape;

import io.github.mightycode.mightylib.resources.animation.AnimationClip;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// A pattern of tiles made from the clips of a set, and what it refuses
class TilePatternTest {
    // Three tiles of 16 x 16 on a row, the last one of two frames, then one of 8 x 16 and one without width
    private static final AnimationSetData SET = new AnimationSetData("tiles", null).setContent("sheet", List.of(
            AnimationClip.builder("tile0").frame(0, 0, 16, 16, 1).build(),
            AnimationClip.builder("tile1").frame(16, 0, 16, 16, 1).build(),
            AnimationClip.builder("tile2").frame(32, 0, 16, 16, 1).frame(0, 16, 16, 16, 1).build(),
            AnimationClip.builder("half").frame(48, 0, 8, 16, 1).build(),
            AnimationClip.builder("flat").frame(56, 0, 0, 16, 1).build()));

    private static void refused(String message, Runnable action) {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, action::run);
        assertTrue(e.getMessage().contains(message), e.getMessage());
    }

    @Test
    void theTilesRowAfterRow() {
        TilePattern pattern = TilePattern.of(SET, 2, 2, 0, TilePattern.EMPTY, 1);
        assertEquals(2, pattern.columns());
        assertEquals(2, pattern.rows());
        assertEquals(16, pattern.tileWidth());
        assertEquals(16, pattern.tileHeight());
        assertEquals(32, pattern.tileX(0, 0), "the first frame of a clip of several");
        assertEquals(0, pattern.tileY(0, 0));
        assertEquals(0, pattern.tileX(1, 0));
        assertTrue(pattern.isEmpty(0, 1));
        assertFalse(pattern.isEmpty(1, 1));
        assertEquals(0, pattern.leftBorder() + pattern.topBorder() + pattern.rightBorder() + pattern.bottomBorder());
        assertThrows(IndexOutOfBoundsException.class, () -> pattern.tileX(2, 0), "not the next row");
    }

    @Test
    void theBordersInANewPattern() {
        TilePattern plain = TilePattern.of(SET, 3, 0, 1, 2);
        TilePattern bordered = plain.withBorders(1, 0, 1, 0);
        assertEquals(1, bordered.leftBorder());
        assertEquals(0, bordered.topBorder());
        assertEquals(1, bordered.rightBorder());
        assertEquals(0, bordered.bottomBorder());
        assertEquals(16, bordered.tileX(1, 0));
        assertEquals(0, plain.leftBorder(), "not modified");
    }

    @Test
    void whatItRefuses() {
        refused("at least one tile", () -> TilePattern.of(SET, 1));
        refused("at least one tile", () -> TilePattern.of(SET, 2, TilePattern.EMPTY, TilePattern.EMPTY));
        refused("at least 1 column", () -> TilePattern.of(SET, 0, 1));
        refused("3 tiles do not fill rows of 2", () -> TilePattern.of(SET, 2, 0, 1, 2));
        refused("no tile 5 in the set tiles, of 5 tiles", () -> TilePattern.of(SET, 1, 5));
        refused("no tile -2", () -> TilePattern.of(SET, 1, -2));
        refused("same size: half is 8 x 16, the first one 16 x 16", () -> TilePattern.of(SET, 2, 0, 3));
        refused("a tile has a size: flat is 0 x 16", () -> TilePattern.of(SET, 2, 4, 0));

        TilePattern square = TilePattern.of(SET, 2, 0, 1, 1, 0);
        refused("at least 0", () -> square.withBorders(0, -1, 0, 0));
        refused("columns leave no tile", () -> square.withBorders(1, 0, 1, 0));
        refused("rows leave no tile", () -> square.withBorders(0, 2, 0, 0));
        refused("columns leave no tile", () -> square.withBorders(Integer.MAX_VALUE, 0, Integer.MAX_VALUE, 0));
    }
}
