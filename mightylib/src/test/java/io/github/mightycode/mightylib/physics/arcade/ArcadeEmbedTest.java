package io.github.mightycode.mightylib.physics.arcade;

import io.github.mightycode.mightylib.physics.cutout.CutoutSet2D;
import io.github.mightycode.mightylib.physics.cutout.CutoutShapes;
import io.github.mightycode.mightylib.physics.cutout.CutoutZone2D;
import io.github.mightycode.mightylib.physics.cutout.ECutoutSide;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2DTest.TICK;
import static io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2DTest.steps;
import static org.junit.jupiter.api.Assertions.*;

// An actor caught in the grid (isEmbedded, onEmbed), whatever changed the grid or placed the actor: read at each step
class ArcadeEmbedTest {
    // The events of the world as "kind name", in the order they came
    private static final class Recorder implements IArcadeListener {
        final List<String> events = new ArrayList<>();

        @Override
        public void onLand(ArcadeBody body) {
            events.add("land " + body.name());
        }

        @Override
        public void onLeaveGround(ArcadeBody body) {
            events.add("leave " + body.name());
        }

        @Override
        public void onEmbed(ArcadeBody body) {
            events.add("embed " + body.name());
        }

        int embeds() {
            int count = 0;
            for (String event : events) {
                if (event.startsWith("embed "))
                    ++count;
            }
            return count;
        }
    }

    // 20 x 12 empty cells of 16 pixels, at 1 pixel per unit, no gravity
    private static ArrayArcadeGrid empty() {
        return new ArrayArcadeGrid(20, 12, 16);
    }

    private static ArcadeWorld2D world(IArcadeGrid grid, Recorder recorder) {
        return new ArcadeWorld2D().setGrid(grid).setListener(recorder);
    }

    @Test
    void cellSetOnAnActorOnceThenAgainAfterLeaving() {
        ArrayArcadeGrid grid = empty();
        Recorder recorder = new Recorder();
        ArcadeWorld2D world = world(grid, recorder);
        ArcadeBody body = world.createActor(36, 36, 8, 8).setName("a");
        world.step(TICK);
        assertFalse(body.isEmbedded());

        grid.set(2, 2, EArcadeCell.SOLID);
        assertFalse(body.isEmbedded(), "the state of the last step");
        world.step(TICK);
        assertTrue(body.isEmbedded());
        assertEquals(List.of("embed a"), recorder.events);

        steps(world, 5, TICK);
        assertTrue(body.isEmbedded());
        assertEquals(1, recorder.embeds(), "once, from free to caught");

        grid.set(2, 2, EArcadeCell.EMPTY);
        world.step(TICK);
        assertFalse(body.isEmbedded());
        grid.set(2, 2, EArcadeCell.SOLID);
        world.step(TICK);
        assertTrue(body.isEmbedded());
        assertEquals(2, recorder.embeds(), "caught again");
    }

    // A wall on the column 10 (x 160 to 175, rows 0 to 9), the floor on the row 10 (top at 160)
    private static ArrayArcadeGrid wall() {
        return new ArrayArcadeGrid(20, 12, 16).fill(10, 0, 1, 10, EArcadeCell.SOLID);
    }

    private static ArrayArcadeGrid floor() {
        return new ArrayArcadeGrid(20, 12, 16).fill(0, 10, 20, 2, EArcadeCell.SOLID);
    }

    // An actor in the hole of the wall (the circle of 20 pixels at (168, 152) clears x 160 to 175, y 144 to 159)
    private static ArcadeBody inTheHole(ArcadeWorld2D world) {
        return world.createActor(164, 144, 8, 16).setName("a");
    }

    private static ArcadeWorld2D hollowRoom(CutoutSet2D set, Recorder recorder) {
        IArcadeGrid grid = new StackedArcadeGrid(floor(), new CutoutArcadeGrid(wall(), set, ECutoutSide.OUTSIDE));
        return world(grid, recorder).setGravity(0, 1500);
    }

    @Test
    void outsideZoneMovedAwaySwitchedOffOrShrunk() {
        for (int change = 0; change < 3; ++change) {
            CutoutSet2D set = new CutoutSet2D(1);
            CutoutZone2D zone = new CutoutZone2D(CutoutShapes.circle(20)).setPosition(168, 152);
            set.add(zone);
            Recorder recorder = new Recorder();
            ArcadeWorld2D world = hollowRoom(set, recorder);
            ArcadeBody body = inTheHole(world);
            steps(world, 10, TICK);
            assertFalse(body.isEmbedded(), "free in the hole");
            recorder.events.clear();

            if (change == 0)
                zone.setPosition(400, 152);
            else if (change == 1)
                zone.setEnabled(false);
            else
                zone.setShape(CutoutShapes.circle(4));
            world.step(TICK);
            assertTrue(body.isEmbedded(), "change " + change);
            assertEquals(List.of("embed a"), recorder.events, "change " + change);
        }
    }

    @Test
    void insideZoneArrivesOnTheActor() {
        // A solid bridge on the row 5 (y 80 to 95) that exists only in the zone
        ArrayArcadeGrid bridge = new ArrayArcadeGrid(20, 12, 16).fill(0, 5, 20, 1, EArcadeCell.SOLID);
        CutoutSet2D set = new CutoutSet2D(1);
        CutoutZone2D zone = new CutoutZone2D(CutoutShapes.circle(24)).setPosition(300, 88);
        set.add(zone);
        Recorder recorder = new Recorder();
        ArcadeWorld2D world = world(new CutoutArcadeGrid(bridge, set, ECutoutSide.INSIDE), recorder);
        ArcadeBody body = world.createActor(96, 84, 8, 8).setName("a");
        world.step(TICK);
        assertFalse(body.isEmbedded());

        zone.setPosition(100, 88);
        world.step(TICK);
        assertTrue(body.isEmbedded());
        assertEquals(List.of("embed a"), recorder.events);
    }

    @Test
    void stackedGridAndSetGrid() {
        ArrayArcadeGrid top = empty();
        Recorder recorder = new Recorder();
        ArcadeWorld2D world = world(new StackedArcadeGrid(empty(), top), recorder);
        ArcadeBody body = world.createActor(36, 36, 8, 8).setName("a");
        world.step(TICK);
        top.set(2, 2, EArcadeCell.SOLID);
        world.step(TICK);
        assertTrue(body.isEmbedded(), "a layer of a stacked grid");

        Recorder other = new Recorder();
        ArcadeWorld2D noGrid = new ArcadeWorld2D().setListener(other);
        ArcadeBody free = noGrid.createActor(36, 36, 8, 8).setName("b");
        noGrid.step(TICK);
        assertFalse(free.isEmbedded(), "no grid");
        noGrid.setGrid(empty().set(2, 2, EArcadeCell.SOLID));
        noGrid.step(TICK);
        assertTrue(free.isEmbedded());
        assertEquals(List.of("embed b"), other.events);
        noGrid.setGrid(null);
        noGrid.step(TICK);
        assertFalse(free.isEmbedded(), "the grid taken away");
    }

    @Test
    void placedOrCreatedInAWallByTheGame() {
        ArrayArcadeGrid grid = empty().fill(5, 0, 1, 12, EArcadeCell.SOLID);
        Recorder recorder = new Recorder();
        ArcadeWorld2D world = world(grid, recorder);
        ArcadeBody moved = world.createActor(20, 20, 8, 8).setName("moved");
        world.step(TICK);
        moved.setPosition(84, 20);
        assertFalse(moved.isEmbedded(), "not updated between two steps");
        assertFalse(world.fits(moved), "the query sees it at once");

        ArcadeBody created = world.createActor(84, 60, 8, 8).setName("created");
        world.step(TICK);
        assertTrue(moved.isEmbedded());
        assertTrue(created.isEmbedded());
        assertEquals(List.of("embed moved", "embed created"), recorder.events, "the cause is not known");

        ArcadeBody grown = world.createActor(60, 100, 8, 8).setName("grown");
        world.step(TICK);
        assertFalse(grown.isEmbedded());
        grown.setSize(24, 8);
        world.step(TICK);
        assertTrue(grown.isEmbedded(), "resized into the wall");
    }

    @Test
    void partOfACellAtThePixel() {
        // The cell (2, 2) blocks by its top left quarter only: pixels 32 to 39 of x and y
        ArrayArcadeGrid grid = empty().setBoxes(2, 2, EArcadeCell.SOLID, 0, 0, 8, 8);
        Recorder recorder = new Recorder();
        ArcadeWorld2D world = world(grid, recorder);
        ArcadeBody beside = world.createActor(40, 32, 4, 4).setName("beside");
        ArcadeBody under = world.createActor(32, 40, 4, 4).setName("under");
        ArcadeBody corner = world.createActor(39, 39, 4, 4).setName("corner");
        world.step(TICK);
        assertFalse(beside.isEmbedded(), "touching the box is not overlapping it");
        assertFalse(under.isEmbedded());
        assertTrue(corner.isEmbedded(), "one pixel in the box");
        assertEquals(List.of("embed corner"), recorder.events);
    }

    @Test
    void oneWayCellsDoNotCatch() {
        ArrayArcadeGrid grid = empty().set(2, 2, EArcadeCell.ONE_WAY);
        Recorder recorder = new Recorder();
        ArcadeWorld2D world = world(grid, recorder);
        ArcadeBody body = world.createActor(36, 36, 8, 8).setName("a");
        steps(world, 3, TICK);
        assertFalse(body.isEmbedded());
        assertTrue(recorder.events.isEmpty());
    }

    @Test
    void kinematicNeverAndPushableCrateToo() {
        ArrayArcadeGrid grid = empty().fill(2, 2, 3, 3, EArcadeCell.SOLID);
        Recorder recorder = new Recorder();
        ArcadeWorld2D world = world(grid, recorder);
        ArcadeBody solid = world.createKinematic(36, 36, 8, 8).setName("solid");
        ArcadeBody crate = world.createActor(52, 52, 8, 8).setPushable(true).setName("crate");
        world.step(TICK);
        assertFalse(solid.isEmbedded(), "a kinematic solid crosses the grid");
        assertTrue(crate.isEmbedded(), "a pushable crate is an actor");
        assertEquals(List.of("embed crate"), recorder.events);
    }

    @Test
    void removedThenAddedAgain() {
        ArrayArcadeGrid grid = empty().set(2, 2, EArcadeCell.SOLID);
        Recorder recorder = new Recorder();
        ArcadeWorld2D world = world(grid, recorder);
        ArcadeBody body = world.createActor(36, 36, 8, 8).setName("a");
        world.step(TICK);
        assertTrue(body.isEmbedded());

        world.remove(body);
        assertFalse(body.isEmbedded(), "out of the world");
        world.step(TICK);
        assertFalse(body.isEmbedded());
        world.add(body);
        world.step(TICK);
        assertTrue(body.isEmbedded());
        assertEquals(List.of("embed a", "embed a"), recorder.events, "put back in the wall: the event again");
    }

    @Test
    void afterTheOtherEventsOfTheBody() {
        // Both stand on the floor (top at 160) at their first step; the cell (2, 9) is solid over the first one
        ArrayArcadeGrid grid = empty().fill(0, 10, 20, 2, EArcadeCell.SOLID).set(2, 9, EArcadeCell.SOLID);
        Recorder recorder = new Recorder();
        ArcadeWorld2D world = world(grid, recorder).setGravity(0, 1500);
        world.createActor(36, 152, 8, 8).setName("a");
        world.createActor(100, 152, 8, 8).setName("b");
        world.step(TICK);
        assertEquals(List.of("land a", "embed a", "land b"), recorder.events);
    }

    @Test
    void movedOutByTheListener() {
        ArrayArcadeGrid grid = empty();
        List<String> events = new ArrayList<>();
        ArcadeWorld2D world = new ArcadeWorld2D().setGrid(grid);
        world.setListener(new IArcadeListener() {
            @Override
            public void onEmbed(ArcadeBody body) {
                events.add("embed " + body.name());
                body.setPosition(100, 100);
            }
        });
        ArcadeBody body = world.createActor(36, 36, 8, 8).setName("a");
        world.step(TICK);
        grid.set(2, 2, EArcadeCell.SOLID);
        world.step(TICK);
        assertEquals(List.of("embed a"), events);
        assertTrue(body.isEmbedded(), "the state of the step, before the listener moved it");
        assertTrue(world.fits(body));

        world.step(TICK);
        assertFalse(body.isEmbedded());
        assertEquals(1, events.size());
    }

    // A room of random solid cells and boxes crossed by actors, a cutout zone moving over it and some cells changed
    private static List<String> randomRun(long seed, boolean checkFits) {
        Random random = new Random(seed);
        ArrayArcadeGrid base = new ArrayArcadeGrid(16, 12, 16).fill(0, 11, 16, 1, EArcadeCell.SOLID)
                .fill(0, 0, 1, 12, EArcadeCell.SOLID).fill(15, 0, 1, 12, EArcadeCell.SOLID);
        for (int i = 0; i < 30; ++i) {
            int column = 1 + random.nextInt(14);
            int row = random.nextInt(11);
            if (random.nextBoolean())
                base.set(column, row, EArcadeCell.SOLID);
            else
                base.setBoxes(column, row, EArcadeCell.SOLID, random.nextInt(8), random.nextInt(8),
                        1 + random.nextInt(8), 1 + random.nextInt(8));
        }
        CutoutSet2D set = new CutoutSet2D(1);
        CutoutZone2D zone = new CutoutZone2D(CutoutShapes.circle(30)).setPosition(128, 96);
        set.add(zone);
        Recorder recorder = new Recorder();
        ArcadeWorld2D world = world(new CutoutArcadeGrid(base, set, ECutoutSide.OUTSIDE), recorder)
                .setGravity(0, 900);
        for (int i = 0; i < 20; ++i) {
            world.createActor(16 + random.nextInt(200), random.nextInt(160), 4 + random.nextInt(12),
                    4 + random.nextInt(20)).setVelocityX(random.nextInt(200) - 100).setName("a" + i);
        }
        world.createKinematic(40, 40, 30, 8).setVelocityX(30).setName("k");

        for (int step = 0; step < 400; ++step) {
            zone.setPosition(128 + (int) (80 * Math.sin(step * 0.05)), 96 + (int) (40 * Math.cos(step * 0.07)));
            zone.setShape(CutoutShapes.circle(10 + step % 30));
            if (step % 37 == 0)
                base.set(1 + random.nextInt(14), random.nextInt(11), random.nextBoolean() ? EArcadeCell.SOLID
                        : EArcadeCell.EMPTY);
            if (step % 50 == 0) {
                for (ArcadeBody body : world.bodies()) {
                    if (body.role() == EArcadeRole.ACTOR)
                        body.setVelocity(random.nextInt(300) - 150, -random.nextInt(400));
                }
            }
            world.step(TICK);

            for (ArcadeBody body : world.bodies()) {
                boolean expected = body.role() == EArcadeRole.ACTOR && !world.fits(body);
                if (checkFits)
                    assertEquals(expected, body.isEmbedded(), body.name() + " at the step " + step);
                recorder.events.add(body.name() + " " + body.pixelX() + "," + body.pixelY());
            }
        }
        assertTrue(recorder.embeds() >= 3, "the run catches actors: " + recorder.embeds());
        return recorder.events;
    }

    @Test
    void theStateIsTheRuleOfFitsAfterEachStep() {
        randomRun(11, true);
        randomRun(12, true);
    }

    @Test
    void sameStepsSameEvents() {
        assertEquals(randomRun(21, false), randomRun(21, false));
    }
}
