package io.github.mightycode.mightylib.physics.arcade;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// ArcadeWorld2D.fits: whether a box is free in the grid (solid cells and their boxes only)
class ArcadeFitsTest {
    // 10 x 6 cells of 16 pixels, a solid cell at (2, 1): from 32 to 48 across, from 16 to 32 down
    private static ArcadeWorld2D world() {
        return new ArcadeWorld2D().setGrid(new ArrayArcadeGrid(10, 6, 16).set(2, 1, EArcadeCell.SOLID));
    }

    @Test
    void freeWithoutAGrid() {
        assertTrue(new ArcadeWorld2D().fits(-1000, 3.5f, 8, 8));
    }

    @Test
    void touchingIsNotOverlapping() {
        ArcadeWorld2D world = world();
        // Against each side of the cell
        assertTrue(world.fits(24, 16, 8, 16));
        assertTrue(world.fits(48, 16, 8, 16));
        assertTrue(world.fits(32, 8, 16, 8));
        assertTrue(world.fits(32, 32, 16, 8));
        // One pixel in
        assertFalse(world.fits(25, 16, 8, 16));
        assertFalse(world.fits(47, 16, 8, 16));
        assertFalse(world.fits(32, 9, 16, 8));
        assertFalse(world.fits(32, 31, 16, 8));
        // Around the whole cell, and inside it
        assertFalse(world.fits(0, 0, 100, 60));
        assertFalse(world.fits(36, 20, 2, 2));
    }

    @Test
    void oneWayAndEmptyCellsAreFree() {
        ArcadeWorld2D world = new ArcadeWorld2D().setGrid(new ArrayArcadeGrid(4, 4, 16)
                .set(1, 1, EArcadeCell.ONE_WAY));
        assertTrue(world.fits(0, 0, 64, 64));
    }

    @Test
    void outsideOfTheGridAsItsCellsSay() {
        ArrayArcadeGrid grid = new ArrayArcadeGrid(4, 4, 16);
        ArcadeWorld2D world = new ArcadeWorld2D().setGrid(grid);
        assertTrue(world.fits(-40, -40, 8, 8));
        grid.setOutside(EArcadeCell.SOLID);
        assertFalse(world.fits(-40, -40, 8, 8));
        assertFalse(world.fits(60, 0, 8, 8));
        assertTrue(world.fits(56, 0, 8, 8));
    }

    @Test
    void onlyTheBoxesOfACellBlock() {
        // The bottom half of the cell (2, 1): from 24 to 32 down
        ArcadeWorld2D world = new ArcadeWorld2D().setGrid(new ArrayArcadeGrid(10, 6, 16)
                .setBoxes(2, 1, EArcadeCell.SOLID, 0, 8, 16, 8));
        assertTrue(world.fits(32, 16, 16, 8));
        assertFalse(world.fits(32, 17, 16, 8));
        assertTrue(world.fits(48, 24, 8, 8));
        // A one-way box does not block
        ArcadeWorld2D oneWay = new ArcadeWorld2D().setGrid(new ArrayArcadeGrid(10, 6, 16)
                .setBoxes(2, 1, EArcadeCell.ONE_WAY, 0, 8, 16, 8));
        assertTrue(oneWay.fits(32, 16, 16, 16));
    }

    @Test
    void originOfTheGrid() {
        // The solid cell (2, 1) moved by (-5, 3): from 27 to 43 across, from 19 to 35 down
        ArcadeWorld2D world = new ArcadeWorld2D().setGrid(new ArrayArcadeGrid(10, 6, 16)
                .setOrigin(-5, 3).set(2, 1, EArcadeCell.SOLID));
        assertTrue(world.fits(19, 19, 8, 8));
        assertFalse(world.fits(20, 19, 8, 8));
        assertTrue(world.fits(27, 35, 16, 8));
        assertFalse(world.fits(27, 34, 16, 8));
    }

    @Test
    void unitsRoundedLikeABody() {
        // 16 pixels per unit: the cell from 2 to 3 units across, from 1 to 2 down
        ArcadeWorld2D world = world().setPixelsPerUnit(16);
        assertTrue(world.fits(1.5f, 1, 0.5f, 1));
        assertFalse(world.fits(1.6f, 1, 0.5f, 1));
        // 1.53 units: 24.48 pixels, rounded to 24 like ArcadeBody.setPosition
        assertTrue(world.fits(1.53f, 1, 0.5f, 1));
        ArcadeBody body = world.createActor(1.53f, 1, 0.5f, 1);
        assertEquals(24, body.pixelX());
    }

    @Test
    void invalidBoxRefused() {
        ArcadeWorld2D world = world();
        assertThrows(IllegalArgumentException.class, () -> world.fits(Float.NaN, 0, 8, 8));
        assertThrows(IllegalArgumentException.class, () -> world.fits(0, Float.POSITIVE_INFINITY, 8, 8));
        assertThrows(IllegalArgumentException.class, () -> world.fits(0, 0, 0.4f, 8));
        assertThrows(IllegalArgumentException.class, () -> world.fits(0, 0, 8, -1));
        assertThrows(IllegalArgumentException.class, () -> world.fits(0, 0, Float.NaN, 8));
    }

    @Test
    void boxOutOfThePixelsOfABodyRefused() {
        // Math.round would clamp these to Integer.MAX_VALUE: refused, with or without a grid
        for (ArcadeWorld2D world : new ArcadeWorld2D[]{world(), new ArcadeWorld2D()}) {
            assertThrows(IllegalArgumentException.class, () -> world.fits(1e10f, 0, 8, 8));
            assertThrows(IllegalArgumentException.class, () -> world.fits(0, -1e10f, 8, 8));
            assertThrows(IllegalArgumentException.class, () -> world.fits(0, 0, 1e30f, 8));
            assertThrows(IllegalArgumentException.class, () -> world.fits(2147483520f, 0, 256, 8));
        }
        // Its right side at Integer.MAX_VALUE: still a box of a body
        assertTrue(new ArcadeWorld2D().fits(2147483520f, 0, 127, 8));
        // A box of a body, but its column out of the ints from a far origin
        ArcadeWorld2D far = new ArcadeWorld2D().setGrid(new ArrayArcadeGrid(4, 4, 1)
                .setOrigin(Integer.MAX_VALUE, 0));
        assertThrows(IllegalArgumentException.class, () -> far.fits(-2147483648f, 0, 8, 8));
    }

    @Test
    void tooManyCellsRefused() {
        // 16 pixels a cell: 1 024 x 1 024 cells at most
        ArcadeWorld2D world = world();
        assertFalse(world.fits(0, 0, 1024 * 16, 1024 * 16));
        assertThrows(IllegalArgumentException.class, () -> world.fits(0, 0, 1024 * 16 + 1, 1024 * 16));
        assertThrows(IllegalArgumentException.class, () -> world.fits(0, 0, 1e9f, 1e9f));
        // Without a grid, no cell is read
        assertTrue(new ArcadeWorld2D().fits(0, 0, 1e9f, 1e9f));
    }

    // ---- fits(ArcadeBody): the box of the body in pixels, where it is ----

    @Test
    void bodyAgainstAFreeCellFits() {
        ArcadeWorld2D world = world();
        // Against the left side of the solid cell, then one pixel in
        ArcadeBody body = world.createActor(24, 16, 8, 16);
        assertTrue(world.fits(body));
        body.setPosition(25, 16);
        assertFalse(world.fits(body));
        // Moved by setSize too
        body.setPosition(16, 16).setSize(16, 16);
        assertTrue(world.fits(body));
        body.setSize(17, 16);
        assertFalse(world.fits(body));
    }

    @Test
    void bodyInABoxOfACell() {
        // The bottom half of the cell (2, 1): from 24 to 32 down
        ArcadeWorld2D world = new ArcadeWorld2D().setGrid(new ArrayArcadeGrid(10, 6, 16)
                .setBoxes(2, 1, EArcadeCell.SOLID, 0, 8, 16, 8));
        ArcadeBody body = world.createActor(32, 16, 16, 8);
        assertTrue(world.fits(body));
        body.setPosition(32, 17);
        assertFalse(world.fits(body));
    }

    @Test
    void bodyOnAOneWayCellFits() {
        ArcadeWorld2D world = new ArcadeWorld2D().setGrid(new ArrayArcadeGrid(4, 4, 16)
                .set(1, 1, EArcadeCell.ONE_WAY));
        assertTrue(world.fits(world.createActor(16, 16, 16, 16)));
    }

    @Test
    void bodyOutOfTheWorldAndWithoutAGrid() {
        ArcadeWorld2D world = world();
        ArcadeBody body = world.createActor(36, 20, 4, 4);
        world.remove(body);
        assertFalse(body.isInWorld());
        assertFalse(world.fits(body));
        body.setPosition(0, 0);
        assertTrue(world.fits(body));

        ArcadeWorld2D empty = new ArcadeWorld2D();
        assertTrue(empty.fits(empty.createActor(-1000, 3, 8, 8)));
    }

    @Test
    void bodyOfAnotherWorldRefused() {
        ArcadeWorld2D world = world();
        ArcadeBody other = new ArcadeWorld2D().createActor(0, 0, 8, 8);
        assertThrows(IllegalArgumentException.class, () -> world.fits(other));
        assertThrows(NullPointerException.class, () -> world.fits((ArcadeBody) null));
    }

    @Test
    void bodySameAnswerAsItsUnits() {
        // 16 pixels per unit, bodies placed at units rounded to the pixels: fits(body) = fits(its units)
        ArcadeWorld2D world = world().setPixelsPerUnit(16);
        java.util.Random random = new java.util.Random(7);
        for (int i = 0; i < 500; ++i) {
            float x = random.nextFloat() * 8 - 1;
            float y = random.nextFloat() * 5 - 1;
            float width = 0.1f + random.nextFloat() * 2;
            float height = 0.1f + random.nextFloat() * 2;
            ArcadeBody body = world.createActor(x, y, width, height);
            assertEquals(world.fits(x, y, width, height), world.fits(body), "box " + x + ", " + y + ", " + width
                    + " x " + height);
            world.remove(body);
        }
    }

    @Test
    void bodyAtTheEndOfTheIntegers() {
        // Its right side at Integer.MAX_VALUE: read in long
        ArcadeWorld2D world = new ArcadeWorld2D().setGrid(new ArrayArcadeGrid(4, 4, 1).setOrigin(-1, -1)
                .setOutside(EArcadeCell.SOLID));
        ArcadeBody body = world.createActor(2147483520f, 0, 127, 2);
        assertEquals(Integer.MAX_VALUE, (long) body.pixelX() + body.pixelWidth());
        assertTimeoutPreemptively(java.time.Duration.ofSeconds(5), () -> assertFalse(world.fits(body)));
    }

    @Test
    void lastCellAtTheEndOfTheIntegers() {
        // Cells of one pixel moved by -1: the last column is Integer.MAX_VALUE, an int counter would never stop
        ArcadeWorld2D world = new ArcadeWorld2D().setGrid(new ArrayArcadeGrid(4, 4, 1).setOrigin(-1, -1));
        assertTimeoutPreemptively(java.time.Duration.ofSeconds(5),
                () -> assertTrue(world.fits(2147483520f, 0, 127, 2)));
        ArcadeWorld2D walled = new ArcadeWorld2D().setGrid(new ArrayArcadeGrid(4, 4, 1).setOrigin(-1, -1)
                .setOutside(EArcadeCell.SOLID));
        assertTimeoutPreemptively(java.time.Duration.ofSeconds(5),
                () -> assertFalse(walled.fits(2147483520f, 0, 127, 2)));
    }
}
