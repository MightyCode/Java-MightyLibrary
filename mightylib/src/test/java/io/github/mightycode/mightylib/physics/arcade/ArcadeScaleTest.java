package io.github.mightycode.mightylib.physics.arcade;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.physics.cutout.CutoutSet2D;
import io.github.mightycode.mightylib.physics.cutout.CutoutShapes;
import io.github.mightycode.mightylib.physics.cutout.CutoutZone2D;
import io.github.mightycode.mightylib.physics.cutout.ECutoutSide;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static io.github.mightycode.mightylib.physics.CollisionCategories.ACTOR_BIT;
import static io.github.mightycode.mightylib.physics.CollisionCategories.SOLID_BIT;
import static io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2DTest.TICK;
import static org.junit.jupiter.api.Assertions.*;

class ArcadeScaleTest {
    // A scene of random bodies of every kind in a room of columns x rows cells of 16 pixels, driven by the same
    // random actions at each step: two scenes of the same seed must stay identical
    private static final class Scene {
        final ArcadeWorld2D world;
        final List<ArcadeBody> actors = new ArrayList<>();
        final List<ArcadeBody> solids = new ArrayList<>();
        final List<String> events = new ArrayList<>();
        final ArrayArcadeGrid grid;
        final Random random;
        int steps;

        Scene(long seed, int bodies, int columns, int rows, boolean exhaustive) {
            random = new Random(seed);
            grid = new ArrayArcadeGrid(columns, rows, 16).setOutside(EArcadeCell.SOLID)
                    .fill(0, rows - 1, columns, 1, EArcadeCell.SOLID);
            for (int i = 0; i < columns * rows / 12; ++i) {
                grid.set(1 + random.nextInt(columns - 2), 2 + random.nextInt(rows - 3),
                        random.nextInt(3) == 0 ? EArcadeCell.SOLID : EArcadeCell.ONE_WAY);
            }

            world = new ArcadeWorld2D().setGravity(0, 1500).setGrid(grid);
            world.solver().setExhaustive(exhaustive);
            world.setListener(new IArcadeListener() {
                @Override
                public void onHit(ArcadeBody body, EArcadeSide side, float speed, ArcadeBody other, int column,
                                  int row) {
                    events.add("hit " + body.index + side + Math.round(speed) + (other == null ? "" : other.index)
                            + "," + column + "," + row);
                }

                @Override
                public void onLand(ArcadeBody body) {
                    events.add("land " + body.index);
                }

                @Override
                public void onLeaveGround(ArcadeBody body) {
                    events.add("leave " + body.index);
                }

                @Override
                public void onCrush(ArcadeBody body, ArcadeBody solid) {
                    events.add("crush " + body.index + " " + solid.index);
                }
            });

            int width = columns * 16;
            int height = rows * 16;
            for (int i = 0; i < bodies; ++i) {
                float x = 16 + random.nextInt(width - 64);
                float y = 16 + random.nextInt(height - 64);
                if (random.nextInt(5) == 0) {
                    ArcadeBody solid = world.createKinematic(x, y, 16 + random.nextInt(48), 4 + random.nextInt(12))
                            .setVelocity(random.nextInt(241) - 120, random.nextInt(121) - 60);
                    int kind = random.nextInt(4);
                    if (kind == 0)
                        solid.setOneWay(true);
                    else if (kind == 1)
                        solid.setCategories(0);
                    solids.add(solid);
                } else {
                    ArcadeBody actor = world.createActor(x, y, 4 + random.nextInt(12), 4 + random.nextInt(16))
                            .setVelocity(random.nextInt(481) - 240, 0);
                    int kind = random.nextInt(6);
                    if (kind == 0)
                        actor.setPushable(true);
                    else if (kind == 1)
                        actor.setCategories(ACTOR_BIT | SOLID_BIT);
                    else if (kind == 2)
                        actor.setIncompressible(true);
                    else if (kind == 3)
                        actor.setRestitution(0.5f, 30);
                    actors.add(actor);
                }
            }
        }

        // One step with the random actions of the game before it
        void step() {
            if (steps % 60 == 0) {
                for (ArcadeBody solid : solids)
                    solid.setVelocity(-solid.velocityX(), -solid.velocityY());
            }
            for (int i = 0; i < 3; ++i) {
                ArcadeBody actor = actors.get(random.nextInt(actors.size()));
                switch (random.nextInt(8)) {
                    case 0:
                        actor.setVelocityY(-400);
                        break;
                    case 1:
                        actor.dropThrough();
                        break;
                    case 2:
                        if (actor.isInWorld())
                            world.remove(actor);
                        else
                            world.add(actor);
                        break;
                    case 3:
                        if (!solids.isEmpty() && actor.attachedTo() == null)
                            actor.attachTo(solids.get(random.nextInt(solids.size())));
                        else
                            actor.detach();
                        break;
                    case 4:
                        actor.setPosition(16 + random.nextInt(grid.columns() * 16 - 64), 16);
                        break;
                    default:
                        actor.setVelocityX(random.nextInt(481) - 240);
                        break;
                }
            }
            if (!solids.isEmpty() && random.nextInt(10) == 0) {
                ArcadeBody solid = solids.get(random.nextInt(solids.size()));
                solid.moveBy(random.nextInt(9) - 4, random.nextInt(9) - 4);
            }
            world.step(TICK);
            ++steps;
        }

        String state() {
            StringBuilder state = new StringBuilder();
            for (ArcadeBody body : world.bodies()) {
                state.append(body.index).append(':').append(body.x).append(',').append(body.y).append(',')
                        .append(body.remainderX).append(',').append(body.remainderY).append(',')
                        .append(body.velocityX).append(',').append(body.velocityY).append(',')
                        .append(body.contacts).append(',').append(body.ground == null ? -1 : body.ground.index)
                        .append(',').append(body.carrier == null ? -1 : body.carrier.index).append(',')
                        .append(body.isDroppingThrough()).append(' ');
            }
            return state.append(events).toString();
        }
    }

    @Test
    void hashGivesTheResultsOfTheExhaustiveSearch() {
        for (long seed = 1; seed <= 6; ++seed) {
            Scene hashed = new Scene(seed, 80, 40, 30, false);
            Scene exhaustive = new Scene(seed, 80, 40, 30, true);
            for (int i = 0; i < 600; ++i) {
                hashed.step();
                exhaustive.step();
                assertEquals(exhaustive.state(), hashed.state(), "seed " + seed + ", step " + i);
                hashed.events.clear();
                exhaustive.events.clear();
            }
        }
    }

    @Test
    void sceneOfTheTestMovesAndCollides() {
        Scene scene = new Scene(3, 80, 40, 30, false);
        int events = 0;
        for (int i = 0; i < 300; ++i) {
            scene.step();
            events += scene.events.size();
            scene.events.clear();
        }
        assertTrue(events > 100, "the scene compares something: " + events + " events");
        assertTrue(scene.world.solver().hash().cells() > 10);
    }

    @Test
    void hashFollowsTeleportsAndRemovals() {
        ArcadeWorld2D world = new ArcadeWorld2D();
        ArcadeBody wall = world.createKinematic(1000, 0, 16, 64);
        ArcadeBody body = world.createActor(0, 0, 8, 8).setVelocityX(240);
        world.step(TICK);
        assertEquals(4, body.pixelX());

        // Moved next to the wall by the game: blocked by it at the next step
        body.setPosition(992, 10);
        world.step(TICK);
        assertEquals(992, body.pixelX());
        assertTrue(body.isOnWall(EArcadeSide.RIGHT));

        // The wall removed is no longer found
        world.remove(wall);
        body.setVelocityX(240);
        world.step(TICK);
        assertEquals(996, body.pixelX());
        assertFalse(body.isOnWall(EArcadeSide.RIGHT));

        // Resized by the game
        world.add(wall);
        wall.setPosition(1000, 0).setSize(16, 16);
        body.setPosition(992, 40);
        world.step(TICK);
        assertEquals(996, body.pixelX(), "under the wall now");
    }

    @Test
    void hashOfNegativeAndFarCoordinates() {
        ArcadeWorld2D world = new ArcadeWorld2D();
        ArcadeBody wall = world.createKinematic(-1000, -5000, 16, 300);
        ArcadeBody body = world.createActor(-1100, -4900, 8, 8).setVelocityX(1200);
        for (int i = 0; i < 10; ++i)
            world.step(TICK);
        assertEquals(-1008, body.pixelX());
        assertTrue(body.isOnWall(EArcadeSide.RIGHT));
        assertEquals(EArcadeRole.KINEMATIC, wall.role());
    }

    // ---- Cost ----

    // A closed scene that repeats itself: N actors running back and forth on the floor, crates, platforms going back
    // and forth with riders
    private static ArcadeWorld2D periodicScene(int bodies) {
        return periodicScene(bodies, false);
    }

    // cut: the same scene with walls every 10 columns, each hollowed at the floor by a circle that the actors cross
    private static ArcadeWorld2D periodicScene(int bodies, boolean cut) {
        int columns = Math.max(20, bodies / 2);
        ArrayArcadeGrid grid = new ArrayArcadeGrid(columns, 12, 16).setOutside(EArcadeCell.SOLID)
                .fill(0, 10, columns, 2, EArcadeCell.SOLID);
        IArcadeGrid cells = grid;
        if (cut) {
            ArrayArcadeGrid walls = new ArrayArcadeGrid(columns, 12, 16);
            CutoutSet2D set = new CutoutSet2D(1);
            for (int column = 5; column < columns; column += 10) {
                walls.fill(column, 4, 1, 6, EArcadeCell.SOLID);
                set.add(new CutoutZone2D(CutoutShapes.circle(28)).setPosition(column * 16 + 8, 150));
            }
            cells = new StackedArcadeGrid(grid, new CutoutArcadeGrid(walls, set, ECutoutSide.OUTSIDE));
        }
        ArcadeWorld2D world = new ArcadeWorld2D().setGravity(0, 1500).setGrid(cells);
        for (int i = 0; i < bodies; ++i) {
            float x = 16 + i * 8 % (columns * 16 - 48);
            switch (i % 4) {
                case 0:
                    world.createActor(x, 148, 8, 12).setVelocityX(i % 8 == 0 ? 120 : -120)
                            .setRestitution(1, 1);
                    break;
                case 1:
                    world.createActor(x, 120, 12, 12).setPushable(true);
                    break;
                case 2:
                    world.createKinematic(x, 60, 24, 6).setVelocity(60, 0);
                    break;
                default:
                    world.createActor(x, 40, 8, 12).setVelocityY(30);
                    break;
            }
        }
        return world;
    }

    // Steps of the periodic scene: the platforms turn back every 60 steps
    private static void periodicSteps(ArcadeWorld2D world, int[] steps, int count) {
        List<ArcadeBody> bodies = world.bodies();
        for (int i = 0; i < count; ++i) {
            if (steps[0] % 60 == 0) {
                for (int j = 0; j < bodies.size(); ++j) {
                    ArcadeBody body = bodies.get(j);
                    if (body.role() == EArcadeRole.KINEMATIC)
                        body.setVelocityX(-body.velocityX());
                }
            }
            world.step(TICK);
            ++steps[0];
        }
    }

    @Test
    void stepAllocatesNothing() {
        ArcadeWorld2D world = periodicScene(200);
        int[] steps = new int[1];
        periodicSteps(world, steps, 600);
        Allocations.assertNoAllocationPerOperation(count -> periodicSteps(world, steps, count), 240);
    }

    @Test
    void bodyThatEntersNewCellsAllocatesNothing() {
        // One new cell of the hash at each step: the table drops its empty cells again and again, at the same size
        ArcadeWorld2D world = new ArcadeWorld2D();
        world.createActor(0, 0, 8, 8).setVelocityX(ArcadeSpatialHash.DEFAULT_CELL_SIZE / TICK);
        for (int i = 0; i < 600; ++i)
            world.step(TICK);
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i)
                world.step(TICK);
        }, 240);
    }

    @Test
    void searchWorkPerBodyIndependentOfTheirNumber() {
        double small = visitsPerBodyStep(100);
        double large = visitsPerBodyStep(400);
        assertTrue(large < small * 1.5, "searches per body and step: " + small + " for 100 bodies, " + large
                + " for 400");
    }

    // Bodies read by the searches per body and step, in a scene of this many bodies as dense whatever their number
    private static double visitsPerBodyStep(int bodies) {
        ArcadeWorld2D world = periodicScene(bodies);
        int[] steps = new int[1];
        periodicSteps(world, steps, 120);
        long before = world.solver().hash().visits();
        periodicSteps(world, steps, 120);
        return (world.solver().hash().visits() - before) / (120.0 * bodies);
    }

    @Test
    void cutGridCostsLittleMoreThanThePlainOne() {
        ArcadeWorld2D plainWorld = periodicScene(200, false);
        ArcadeWorld2D cutWorld = periodicScene(200, true);
        int[] plainSteps = new int[1];
        int[] cutSteps = new int[1];
        double plain = Double.MAX_VALUE;
        double cut = Double.MAX_VALUE;
        // About 1.7 times in this scene on the machine of the project, but 5 times until the JVM has compiled the cut
        // grid, which lasts on a slow machine: the least time of each, in turn, until the bound holds. A grid that
        // really costs too much is above it in all the windows
        for (int window = 0; window < 60 && (window < 5 || cut >= plain * 4); ++window) {
            plain = Math.min(plain, nanosPerStep(plainWorld, plainSteps));
            cut = Math.min(cut, nanosPerStep(cutWorld, cutSteps));
        }
        assertTrue(cut < plain * 4, "ns per step: " + plain + " plain, " + cut + " with the cut walls");
    }

    private static double nanosPerStep(ArcadeWorld2D world, int[] steps) {
        long start = System.nanoTime();
        periodicSteps(world, steps, 120);
        return (System.nanoTime() - start) / 120.0;
    }
}
