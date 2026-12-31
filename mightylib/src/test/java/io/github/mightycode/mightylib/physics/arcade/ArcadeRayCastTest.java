package io.github.mightycode.mightylib.physics.arcade;

import io.github.mightycode.mightylib.Allocations;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static io.github.mightycode.mightylib.physics.CollisionCategories.ACTOR_BIT;
import static io.github.mightycode.mightylib.physics.CollisionCategories.ALL_BITS;
import static io.github.mightycode.mightylib.physics.CollisionCategories.SOLID_BIT;
import static org.junit.jupiter.api.Assertions.*;

// ArcadeWorld2D.rayCast (what a ray meets first and where) and bodiesAt (the bodies of a point)
class ArcadeRayCastTest {
    private static final float EPSILON = 1e-4f;

    private final ArcadeRayHit hit = new ArcadeRayHit();

    // A wall on the column 5 (x from 80 to 96), rows 0 to 9
    private static ArcadeWorld2D walled() {
        ArrayArcadeGrid grid = new ArrayArcadeGrid(20, 10, 16);
        grid.fill(5, 0, 1, 10, EArcadeCell.SOLID);
        return new ArcadeWorld2D().setGrid(grid);
    }

    private void assertHit(ArcadeBody body, EArcadeSide side, float x, float y) {
        assertSame(body, hit.body());
        assertEquals(side, hit.side());
        assertEquals(x, hit.x(), EPSILON);
        assertEquals(y, hit.y(), EPSILON);
    }

    @Test
    void aCellBySidesPointAndDistance() {
        ArcadeWorld2D world = walled();
        assertTrue(world.rayCast(40, 40, 120, 40, 0, null, hit));
        assertHit(null, EArcadeSide.LEFT, 80, 40);
        assertEquals(5, hit.column());
        assertEquals(2, hit.row());
        assertEquals(40, hit.distance(), EPSILON);

        assertTrue(world.rayCast(120, 40, 40, 40, 0, null, hit));
        assertHit(null, EArcadeSide.RIGHT, 96, 40);
        assertEquals(24, hit.distance(), EPSILON);

        // At an angle: the point of the straight ray on the side
        assertTrue(world.rayCast(40, 10, 120, 50, 0, null, hit));
        assertHit(null, EArcadeSide.LEFT, 80, 30);
        assertEquals(Math.hypot(40, 20), hit.distance(), EPSILON);

        // From above and from below
        assertTrue(world.rayCast(88, -30, 88, 20, 0, null, hit));
        assertHit(null, EArcadeSide.TOP, 88, 0);
        assertTrue(world.rayCast(88, 200, 88, 20, 0, null, hit));
        assertHit(null, EArcadeSide.BOTTOM, 88, 160);
        assertEquals(9, hit.row());
    }

    @Test
    void upToThePixelAndUnchangedWithoutHit() {
        ArcadeWorld2D world = walled();
        assertTrue(world.rayCast(40, 40, 80, 40, 0, null, hit), "what it ends in is met");
        assertFalse(world.rayCast(40, 100, 79.9f, 100, 0, null, hit));
        assertHit(null, EArcadeSide.LEFT, 80, 40);
        assertFalse(world.rayCast(40, 40, 40, 40, 0, null, hit), "a point");
        assertFalse(new ArcadeWorld2D().rayCast(0, 0, 100, 100, ALL_BITS, null, hit), "an empty world");
    }

    @Test
    void whatTheRayStartsInIsNotMet() {
        ArcadeWorld2D world = walled();
        assertFalse(world.rayCast(88, 40, 120, 40, 0, null, hit), "out of the wall");
        assertFalse(world.rayCast(88, 40, 88, 90, 0, null, hit), "all in it");
        ((ArrayArcadeGrid) world.grid()).fill(8, 0, 1, 10, EArcadeCell.SOLID);
        assertTrue(world.rayCast(88, 40, 160, 40, 0, null, hit), "the next wall");
        assertHit(null, EArcadeSide.LEFT, 128, 40);

        ArcadeBody shooter = world.createActor(100, 30, 10, 20);
        assertTrue(world.rayCast(105, 40, 160, 40, ALL_BITS, null, hit));
        assertHit(null, EArcadeSide.LEFT, 128, 40);
        assertTrue(world.rayCast(98, 40, 160, 40, ALL_BITS, null, hit));
        assertHit(shooter, EArcadeSide.LEFT, 100, 40);
        assertTrue(world.rayCast(98, 40, 160, 40, ALL_BITS, shooter, hit));
        assertHit(null, EArcadeSide.LEFT, 128, 40);
    }

    @Test
    void theFirstBodyOfTheMask() {
        ArcadeWorld2D world = walled();
        ArcadeBody door = world.createKinematic(60, 0, 4, 100);
        ArcadeBody player = world.createActor(40, 30, 8, 16);
        ArcadeBody behind = world.createActor(110, 30, 8, 16);
        assertTrue(world.rayCast(10, 40, 200, 40, ALL_BITS, null, hit));
        assertHit(player, EArcadeSide.LEFT, 40, 40);
        assertEquals(0, hit.column());
        assertTrue(world.rayCast(10, 40, 200, 40, SOLID_BIT, null, hit));
        assertHit(door, EArcadeSide.LEFT, 60, 40);
        assertTrue(world.rayCast(10, 40, 200, 40, 0, null, hit));
        assertHit(null, EArcadeSide.LEFT, 80, 40);
        assertTrue(world.rayCast(200, 40, 10, 40, ACTOR_BIT, null, hit));
        assertHit(behind, EArcadeSide.RIGHT, 118, 40);

        // Moved since the last step: met where it is now; in a wall, the wall is met
        player.setPosition(40, 60);
        assertTrue(world.rayCast(10, 40, 200, 40, ALL_BITS, null, hit));
        assertHit(door, EArcadeSide.LEFT, 60, 40);
        door.setPosition(80, 0);
        assertTrue(world.rayCast(10, 40, 200, 40, ALL_BITS, null, hit));
        assertHit(null, EArcadeSide.LEFT, 80, 40);
    }

    @Test
    void neverWhatIsOneWay() {
        ArrayArcadeGrid grid = new ArrayArcadeGrid(20, 10, 16);
        grid.fill(0, 5, 20, 1, EArcadeCell.ONE_WAY);
        ArcadeWorld2D world = new ArcadeWorld2D().setGrid(grid);
        ArcadeBody platform = world.createKinematic(0, 20, 100, 4).setOneWay(true);
        assertFalse(world.rayCast(50, 0, 50, 150, ALL_BITS, null, hit));
        platform.setOneWay(false);
        assertTrue(world.rayCast(50, 0, 50, 150, ALL_BITS, null, hit));
        assertHit(platform, EArcadeSide.TOP, 50, 20);
    }

    @Test
    void theSetOfTheExcludedBody() {
        ArcadeWorld2D world = new ArcadeWorld2D();
        ArcadeBody turret = world.createKinematic(0, 0, 10, 10);
        ArcadeBody shield = world.createKinematic(20, 0, 4, 10);
        shield.attachTo(turret);
        ArcadeBody rider = world.createActor(40, 0, 8, 10);
        rider.attachTo(turret);
        assertTrue(world.rayCast(12, 5, 100, 5, ALL_BITS, null, hit));
        assertHit(shield, EArcadeSide.LEFT, 20, 5);
        // An actor carried is not a part
        assertTrue(world.rayCast(12, 5, 100, 5, ALL_BITS, turret, hit));
        assertHit(rider, EArcadeSide.LEFT, 40, 5);
        assertTrue(world.rayCast(-20, 5, 100, 5, ALL_BITS, shield, hit), "from a part, the whole set");
        assertHit(rider, EArcadeSide.LEFT, 40, 5);
    }

    @Test
    void inUnitsAndRefusals() {
        ArcadeWorld2D world = new ArcadeWorld2D().setPixelsPerUnit(16);
        ArcadeBody door = world.createKinematic(3, 0, 0.25f, 2);
        assertTrue(world.rayCast(1, 0.5f, 5, 1.5f, ALL_BITS, null, hit));
        assertHit(door, EArcadeSide.LEFT, 3, 1);
        assertEquals(Math.hypot(2, 0.5), hit.distance(), EPSILON);
        assertThrows(IllegalArgumentException.class, () -> world.rayCast(Float.NaN, 0, 1, 1, 0, null, hit));
        assertThrows(IllegalArgumentException.class, () -> world.rayCast(0, 0, 1, 1e20f, 0, null, hit));
        assertThrows(NullPointerException.class, () -> world.rayCast(0, 0, 1, 1, 0, null, null));
        hit.clear();
        assertNull(hit.body());
    }

    // The same answers as the plain rule asked at each pixel (fits, every body), on drawn worlds: cells of boxes, an
    // origin, bodies beside the ray
    @Test
    void asThePlainRuleOnDrawnWorlds() {
        int met = 0;
        for (int seed = 0; seed < 40; ++seed) {
            Random random = new Random(seed);
            ArrayArcadeGrid grid = new ArrayArcadeGrid(12, 12, 8).setOrigin(-13, 5);
            for (int i = 0; i < 14; ++i) {
                int column = random.nextInt(12);
                int row = random.nextInt(12);
                EArcadeCell kind = random.nextInt(4) == 0 ? EArcadeCell.ONE_WAY : EArcadeCell.SOLID;
                grid.set(column, row, kind);
                if (random.nextBoolean())
                    grid.setBoxes(column, row, kind, random.nextInt(4), random.nextInt(4), 1 + random.nextInt(4),
                            1 + random.nextInt(4));
            }
            ArcadeWorld2D world = new ArcadeWorld2D().setGrid(grid);
            for (int i = 0; i < 12; ++i) {
                float x = random.nextInt(100) - 15f;
                float y = random.nextInt(100);
                if (random.nextBoolean())
                    world.createActor(x, y, 1 + random.nextInt(9), 1 + random.nextInt(9));
                else
                    world.createKinematic(x, y, 1 + random.nextInt(9), 1 + random.nextInt(9))
                            .setOneWay(random.nextInt(4) == 0);
            }

            for (int i = 0; i < 100; ++i) {
                float fromX = random.nextFloat() * 110 - 20;
                float fromY = random.nextFloat() * 110;
                float toX = random.nextInt(5) == 0 ? fromX : random.nextFloat() * 110 - 20;
                float toY = random.nextInt(5) == 0 ? fromY : random.nextFloat() * 110;
                int mask = random.nextInt(4);
                PlainLine plain = new PlainLine(world, fromX, fromY, toX, toY, mask);
                String line = "seed " + seed + ": " + fromX + ", " + fromY + " to " + toX + ", " + toY + ", " + mask;
                assertEquals(plain.crosses, world.crossesSolid(fromX, fromY, toX, toY, mask), line);
                boolean found = world.rayCast(fromX, fromY, toX, toY, mask, null, hit);
                assertEquals(plain.met, found, line);
                if (!found)
                    continue;
                ++met;
                assertSame(plain.body, hit.body(), line);
                // On the side of the pixel met
                assertTrue(hit.x() >= plain.x - EPSILON && hit.x() <= plain.x + 1 + EPSILON
                        && hit.y() >= plain.y - EPSILON && hit.y() <= plain.y + 1 + EPSILON, line + ": " + hit);
                boolean across = hit.side() == EArcadeSide.LEFT || hit.side() == EArcadeSide.RIGHT;
                assertEquals(plain.alongX, across, line);
            }
        }
        assertTrue(met > 1000, "rays that met something: " + met);
    }

    @Test
    void noAllocation() {
        ArcadeWorld2D world = walled();
        world.createKinematic(110, 0, 4, 160);
        List<ArcadeBody> out = new ArrayList<>(4);
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i) {
                world.rayCast(100, 40, 150, 60, ALL_BITS, null, hit);
                world.bodiesAt(111, 40, ALL_BITS, null, out);
            }
        }, 2000);
    }

    @Test
    void theBodiesOfAPoint() {
        ArcadeWorld2D world = new ArcadeWorld2D().setPixelsPerUnit(10);
        ArcadeBody door = world.createKinematic(1, 1, 1, 1);
        ArcadeBody player = world.createActor(1.5f, 1, 1, 1);
        List<ArcadeBody> out = new ArrayList<>();
        assertEquals(2, world.bodiesAt(1.75f, 1.5f, ALL_BITS, null, out));
        assertEquals(List.of(door, player), out);
        assertEquals(1, world.bodiesAt(1.75f, 1.5f, ACTOR_BIT, null, out));
        assertEquals(List.of(player), out);
        world.bodiesAt(1.75f, 1.5f, ALL_BITS, player, out);
        assertEquals(List.of(door), out);
        // The left and top sides are in a body, the right and bottom ones out of it
        assertEquals(1, world.bodiesAt(1, 1, ALL_BITS, null, out));
        assertEquals(0, world.bodiesAt(2.5f, 1.5f, ALL_BITS, null, out));
        assertEquals(0, world.bodiesAt(1.5f, 2, ALL_BITS, null, out));
        assertThrows(IllegalArgumentException.class, () -> world.bodiesAt(Float.NaN, 0, ALL_BITS, null, out));
    }

    // The rule of the lines, a test of the grid and of every body at each pixel
    private static final class PlainLine {
        private boolean crosses;
        private boolean met;
        private ArcadeBody body;
        private int x;
        private int y;
        private boolean alongX;

        PlainLine(ArcadeWorld2D world, float fromX, float fromY, float toX, float toY, int mask) {
            int startX = (int) Math.floor(fromX);
            int startY = (int) Math.floor(fromY);
            int pixelX = startX;
            int pixelY = startY;
            int width = Math.abs((int) Math.floor(toX) - startX);
            int height = Math.abs((int) Math.floor(toY) - startY);
            boolean outOfGrid = false;
            boolean wasFree = false;
            boolean entered = false;
            int movedX = 0;
            int movedY = 0;
            boolean horizontal = false;
            while (true) {
                boolean inGrid = !world.fits(pixelX, pixelY, 1, 1);
                ArcadeBody first = null;
                boolean inSolid = inGrid;
                for (ArcadeBody other : world.bodies()) {
                    if ((other.categories() & mask) == 0 || other.isOneWay() || !holds(other, pixelX, pixelY))
                        continue;
                    if (other.role() == EArcadeRole.KINEMATIC)
                        inSolid = true;
                    if (first == null && !holds(other, startX, startY))
                        first = other;
                }
                if (!inSolid) {
                    crosses |= entered;
                    wasFree = true;
                } else if (wasFree) {
                    entered = true;
                }
                boolean wall = inGrid && outOfGrid;
                if (!met && (wall || first != null)) {
                    met = true;
                    body = wall ? null : first;
                    x = pixelX;
                    y = pixelY;
                    alongX = horizontal;
                }
                outOfGrid |= !inGrid;

                if (movedX == width && movedY == height)
                    return;
                horizontal = movedY == height
                        || (movedX < width && (1 + 2 * movedX) * height < (1 + 2 * movedY) * width);
                if (horizontal) {
                    pixelX += toX > fromX ? 1 : -1;
                    ++movedX;
                } else {
                    pixelY += toY > fromY ? 1 : -1;
                    ++movedY;
                }
            }
        }

        private static boolean holds(ArcadeBody body, int x, int y) {
            return x >= body.pixelX() && x < body.pixelX() + body.pixelWidth() && y >= body.pixelY()
                    && y < body.pixelY() + body.pixelHeight();
        }
    }
}
