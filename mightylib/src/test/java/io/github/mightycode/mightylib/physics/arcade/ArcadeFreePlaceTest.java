package io.github.mightycode.mightylib.physics.arcade;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.physics.cutout.CutoutSet2D;
import io.github.mightycode.mightylib.physics.cutout.CutoutShapes;
import io.github.mightycode.mightylib.physics.cutout.CutoutZone2D;
import io.github.mightycode.mightylib.physics.cutout.ECutoutSide;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static io.github.mightycode.mightylib.physics.CollisionCategories.ALL_BITS;
import static io.github.mightycode.mightylib.physics.CollisionCategories.SOLID_BIT;
import static org.junit.jupiter.api.Assertions.*;

// ArcadeWorld2D.findFreePlace: the nearest free place, every direction, in a fixed order on ties
class ArcadeFreePlaceTest {
    private final Vector2f out = new Vector2f();

    // A block of solid cells (4 to 6, 4 to 6: pixels 64 to 111) with an actor of 8 x 8 at its middle (84, 84): the
    // nearest free places are 28 pixels away on each side
    private static ArrayArcadeGrid block() {
        return new ArrayArcadeGrid(20, 12, 16).fill(4, 4, 3, 3, EArcadeCell.SOLID);
    }

    @Test
    void alreadyFree() {
        ArcadeWorld2D world = new ArcadeWorld2D().setGrid(block());
        ArcadeBody body = world.createActor(20, 30, 8, 8);
        assertTrue(world.findFreePlace(body, 16, ALL_BITS, out));
        assertEquals(new Vector2f(20, 30), out, "the body itself never counts");
    }

    @Test
    void outInEachDirectionInTheOrderOfTies() {
        ArrayArcadeGrid grid = block();
        ArcadeWorld2D world = new ArcadeWorld2D().setGrid(grid);
        ArcadeBody body = world.createActor(84, 84, 8, 8);
        assertTrue(world.findFreePlace(body, 64, 0, out));
        assertEquals(new Vector2f(84, 56), out, "on a tie, upward first");

        grid.fill(4, 0, 3, 4, EArcadeCell.SOLID);
        assertTrue(world.findFreePlace(body, 64, 0, out));
        assertEquals(new Vector2f(56, 84), out, "then leftward");

        grid.fill(0, 4, 4, 3, EArcadeCell.SOLID);
        assertTrue(world.findFreePlace(body, 64, 0, out));
        assertEquals(new Vector2f(112, 84), out, "then rightward");

        grid.fill(7, 4, 13, 3, EArcadeCell.SOLID);
        assertTrue(world.findFreePlace(body, 64, 0, out));
        assertEquals(new Vector2f(84, 112), out, "then downward");
    }

    @Test
    void nothingWithinTheDistance() {
        ArcadeWorld2D world = new ArcadeWorld2D().setGrid(block());
        ArcadeBody body = world.createActor(84, 84, 8, 8);
        out.set(-1, -2);
        assertFalse(world.findFreePlace(body, 27, 0, out));
        assertEquals(new Vector2f(-1, -2), out, "unchanged");
        assertTrue(world.findFreePlace(body, 28, 0, out), "exactly at the distance");
        assertFalse(world.findFreePlace(body, 27.9f, 0, out), "rounded down to the pixels");
    }

    @Test
    void bodiesOfTheMask() {
        ArcadeWorld2D world = new ArcadeWorld2D().setGrid(block());
        ArcadeBody body = world.createActor(84, 84, 8, 8);
        // A solid in the way up, an actor in the way left (the default mask sees the solids only)
        world.createKinematic(80, 50, 16, 8);
        world.createActor(50, 80, 8, 16);
        assertTrue(world.findFreePlace(body, 64, 0, out));
        assertEquals(new Vector2f(84, 56), out, "mask 0: the grid alone");
        assertTrue(world.findFreePlace(body, 64, body.mask(), out));
        assertEquals(new Vector2f(56, 84), out, "the solid refuses the place up");
        assertTrue(world.findFreePlace(body, 64, ALL_BITS, out));
        assertEquals(new Vector2f(112, 84), out, "the actor refuses the place left");
        assertEquals(SOLID_BIT, body.mask());
    }

    @Test
    void bodyOutOfTheWorld() {
        ArcadeWorld2D world = new ArcadeWorld2D().setGrid(block());
        ArcadeBody body = world.createActor(84, 84, 8, 8);
        world.remove(body);
        assertTrue(world.findFreePlace(body, 64, SOLID_BIT, out));
        assertEquals(new Vector2f(84, 56), out);
        assertEquals(84, body.pixelY(), "nothing moved");
    }

    @Test
    void unitsOfTheWorld() {
        // 16 pixels per unit: the block is at 4 to 7 units, the body at 5.25 units
        ArcadeWorld2D world = new ArcadeWorld2D().setPixelsPerUnit(16).setGrid(block());
        ArcadeBody body = world.createActor(84 / 16f, 84 / 16f, 0.5f, 0.5f);
        assertTrue(world.findFreePlace(body, 2, 0, out));
        assertEquals(new Vector2f(84 / 16f, 56 / 16f), out);
        assertThrows(IllegalArgumentException.class, () -> world.findFreePlace(body, 16.1f, 0, out),
                "beyond MAX_FREE_PLACE_PIXELS in pixels");
        assertTrue(world.findFreePlace(body, 16, 0, out));

        // 10 pixels per unit, not a power of two: the place in units falls on the same pixel
        ArcadeWorld2D tenth = new ArcadeWorld2D().setPixelsPerUnit(10).setGrid(block());
        ArcadeBody small = tenth.createActor(8.4f, 8.4f, 0.8f, 0.8f);
        assertTrue(tenth.findFreePlace(small, 6.4f, 0, out));
        assertEquals(new Vector2f(8.4f, 5.6f), out);
        small.setPosition(out.x, out.y);
        assertEquals(56, small.pixelY());
        assertTrue(tenth.fits(small));
    }

    @Test
    void placeOutOfTheCellsIsNeverFree() {
        // Cells of one pixel from the lowest int: a body far right is beyond the indices of an int, which fits refuses
        ArcadeWorld2D world = new ArcadeWorld2D().setGrid(new ArrayArcadeGrid(4, 4, 1)
                .setOrigin(Integer.MIN_VALUE, 0));
        ArcadeBody body = world.createActor(2_000_000_000f, 0, 8, 8);
        assertThrows(IllegalArgumentException.class, () -> world.fits(body));
        out.set(-1, -2);
        assertFalse(world.findFreePlace(body, 8, 0, out));
        assertEquals(new Vector2f(-1, -2), out, "unchanged");
    }

    @Test
    void refusals() {
        ArcadeWorld2D world = new ArcadeWorld2D().setGrid(block());
        ArcadeBody body = world.createActor(84, 84, 8, 8);
        assertThrows(IllegalArgumentException.class, () -> world.findFreePlace(body, Float.NaN, 0, out));
        assertThrows(IllegalArgumentException.class, () -> world.findFreePlace(body, Float.POSITIVE_INFINITY, 0,
                out));
        assertThrows(IllegalArgumentException.class, () -> world.findFreePlace(body, -1, 0, out));
        assertThrows(IllegalArgumentException.class, () -> world.findFreePlace(body,
                ArcadeWorld2D.MAX_FREE_PLACE_PIXELS + 1, 0, out));
        assertTrue(world.findFreePlace(body, ArcadeWorld2D.MAX_FREE_PLACE_PIXELS, 0, out));

        ArcadeBody other = new ArcadeWorld2D().createActor(0, 0, 8, 8);
        assertThrows(IllegalArgumentException.class, () -> world.findFreePlace(other, 8, 0, out));
        assertThrows(NullPointerException.class, () -> world.findFreePlace(body, 8, 0, null));

        // A cell of one pixel: a box of 1 100 pixels per side covers more than MAX_FIT_CELLS cells
        ArcadeWorld2D fine = new ArcadeWorld2D().setGrid(new ArrayArcadeGrid(4, 4, 1));
        ArcadeBody large = fine.createActor(0, 0, 1100, 1100);
        assertThrows(IllegalArgumentException.class, () -> fine.findFreePlace(large, 8, 0, out),
                "too large, like fits");
    }

    // The nearest free place by every shift of the disk, sorted by the decided order
    private static boolean exhaustive(ArcadeWorld2D world, ArcadeBody body, int radius, int mask, Vector2f result) {
        List<int[]> shifts = new ArrayList<>();
        for (int dy = -radius; dy <= radius; ++dy) {
            for (int dx = -radius; dx <= radius; ++dx) {
                if (dx * dx + dy * dy <= radius * radius)
                    shifts.add(new int[]{dx, dy});
            }
        }
        shifts.sort((a, b) -> {
            int byDistance = Integer.compare(a[0] * a[0] + a[1] * a[1], b[0] * b[0] + b[1] * b[1]);
            if (byDistance != 0)
                return byDistance;
            return a[1] != b[1] ? Integer.compare(a[1], b[1]) : Integer.compare(a[0], b[0]);
        });
        List<ArcadeBody> found = new ArrayList<>();
        for (int[] shift : shifts) {
            float x = body.pixelX() + shift[0];
            float y = body.pixelY() + shift[1];
            if (world.fits(x, y, body.pixelWidth(), body.pixelHeight())
                    && (mask == 0 || world.bodiesIn(x, y, body.pixelWidth(), body.pixelHeight(), mask, body,
                    found) == 0)) {
                result.set(x, y);
                return true;
            }
        }
        return false;
    }

    @Test
    void cutGridGivesTheExhaustiveSearch() {
        Random random = new Random(7);
        int compared = 0;
        int found = 0;
        for (int round = 0; round < 6; ++round) {
            ArrayArcadeGrid base = new ArrayArcadeGrid(12, 10, 16);
            for (int row = 0; row < 10; ++row) {
                for (int column = 0; column < 12; ++column) {
                    int kind = random.nextInt(5);
                    if (kind <= 1)
                        base.set(column, row, EArcadeCell.SOLID);
                    else if (kind == 2)
                        base.setBoxes(column, row, EArcadeCell.SOLID, random.nextInt(8), random.nextInt(8),
                                1 + random.nextInt(8), 1 + random.nextInt(8));
                }
            }
            CutoutSet2D set = new CutoutSet2D(1);
            for (int i = 0; i < 3; ++i)
                set.add(new CutoutZone2D(CutoutShapes.circle(8 + random.nextInt(24)))
                        .setPosition(random.nextInt(192), random.nextInt(160)));
            ArcadeWorld2D world = new ArcadeWorld2D().setGrid(new CutoutArcadeGrid(base, set,
                    round % 2 == 0 ? ECutoutSide.OUTSIDE : ECutoutSide.INSIDE));
            for (int i = 0; i < 4; ++i)
                world.createKinematic(random.nextInt(180), random.nextInt(150), 4 + random.nextInt(20), 4);
            for (int i = 0; i < 12; ++i) {
                ArcadeBody body = world.createActor(random.nextInt(180), random.nextInt(150), 2 + random.nextInt(14),
                        2 + random.nextInt(20));
                int radius = 1 + random.nextInt(24);
                int mask = random.nextBoolean() ? 0 : SOLID_BIT;
                Vector2f expected = new Vector2f(-1, -1);
                boolean expectedFound = exhaustive(world, body, radius, mask, expected);
                out.set(-1, -1);
                assertEquals(expectedFound, world.findFreePlace(body, radius, mask, out), "round " + round);
                assertEquals(expected, out, "round " + round + ", body " + i);
                ++compared;
                if (expectedFound)
                    ++found;
            }
        }
        assertTrue(found > compared / 3 && found < compared, found + " found of " + compared);
    }

    @Test
    void allocatesNothing() {
        ArcadeWorld2D world = new ArcadeWorld2D().setGrid(block());
        ArcadeBody body = world.createActor(84, 84, 8, 8);
        world.createKinematic(80, 50, 16, 8);
        world.step(1 / 60f);
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i)
                world.findFreePlace(body, 40, SOLID_BIT, out);
        }, 200);
    }
}
