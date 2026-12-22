package io.github.mightycode.mightylib.physics.arcade;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.physics.CollisionCategories;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2DTest.TICK;
import static io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2DTest.steps;
import static org.junit.jupiter.api.Assertions.*;

// The corner correction of an actor: a jump whose head hits the edge of a tile slides beside it and goes on
class ArcadeCornerCorrectionTest {
    // 30 x 12 cells of 16 pixels at 1 pixel per unit, no gravity: one solid cell (10, 5), x 160 .. 176, y 80 .. 96
    private static ArrayArcadeGrid cell() {
        return new ArrayArcadeGrid(30, 12, 16).set(10, 5, EArcadeCell.SOLID);
    }

    private static final class Events implements IArcadeListener {
        final List<String> list = new ArrayList<>();

        @Override
        public void onHit(ArcadeBody body, EArcadeSide side, float speed, ArcadeBody other, int column, int row) {
            list.add("hit " + side);
        }
    }

    private static ArcadeWorld2D world(IArcadeGrid grid, Events events) {
        return new ArcadeWorld2D().setGravity(0, 0).setGrid(grid).setListener(events);
    }

    // An actor of 8 x 12 pixels under the row of the cell, rising by 5 pixels per step
    private static ArcadeBody rising(ArcadeWorld2D world, float x, float correction) {
        return world.createActor(x, 100, 8, 12).setCornerCorrection(correction).setVelocityY(-300);
    }

    @Test
    void theRiseGoesOnBesideTheCorner() {
        Events events = new Events();
        ArcadeWorld2D world = world(cell(), events);
        // 3 pixels under the left edge, 3 under the right one
        ArcadeBody left = rising(world, 155, 4);
        ArcadeBody right = rising(world, 173, 4);
        steps(world, 10, TICK);
        assertEquals(152, left.pixelX(), "against the left side of the cell, no farther");
        assertEquals(176, right.pixelX());
        assertEquals(50, left.pixelY(), "as high as without a corner");
        assertEquals(50, right.pixelY());
        assertEquals(-300, left.velocityY(), "its speed kept");
        assertEquals(List.of(), events.list, "no hit");
    }

    @Test
    void aCornerFartherThanTheDistanceBlocks() {
        Events events = new Events();
        ArcadeWorld2D world = world(cell(), events);
        ArcadeBody tooFar = rising(world, 157, 4);
        ArcadeBody without = rising(world, 175, 0);
        steps(world, 10, TICK);
        assertEquals(157, tooFar.pixelX(), "5 pixels for a correction of 4: not moved at all");
        assertEquals(96, tooFar.pixelY());
        assertEquals(0, tooFar.velocityY());
        assertEquals(175, without.pixelX());
        assertEquals(96, without.pixelY());
        assertEquals(List.of("hit TOP", "hit TOP"), events.list);
    }

    @Test
    void neverAgainstItsSpeed() {
        ArcadeWorld2D world = world(cell(), new Events());
        // Under the left edge and going right: it would have to go back; under the right one: it goes on
        ArcadeBody back = rising(world, 155, 4).setVelocityX(1);
        ArcadeBody on = rising(world, 173, 4).setVelocityX(1);
        steps(world, 10, TICK);
        assertEquals(96, back.pixelY(), "blocked");
        assertEquals(155, back.pixelX());
        assertEquals(50, on.pixelY());
        assertEquals(176, on.pixelX());
    }

    @Test
    void theShortestWayThenTheLeft() {
        // A box 4 pixels wide, x 164 .. 168
        ArrayArcadeGrid grid = new ArrayArcadeGrid(30, 12, 16).setBoxes(10, 5, EArcadeCell.SOLID, 4, 0, 4, 16);
        ArcadeWorld2D world = world(grid, new Events());
        ArcadeBody nearRight = rising(world, 163, 8);
        steps(world, 10, TICK);
        assertEquals(168, nearRight.pixelX(), "5 pixels to the right rather than 7 to the left");

        ArcadeBody middle = rising(world, 162, 8);
        steps(world, 10, TICK);
        assertEquals(156, middle.pixelX(), "6 pixels on both sides: the left");
    }

    @Test
    void aWallOnTheWayBlocks() {
        // A wall on the left of the actor: no room to slide, though the place above it further left is free
        ArrayArcadeGrid grid = cell().set(8, 6, EArcadeCell.SOLID).set(8, 7, EArcadeCell.SOLID);
        ArcadeWorld2D world = world(grid, new Events());
        ArcadeBody body = world.createActor(144, 100, 18, 12).setCornerCorrection(4).setVelocityY(-300);
        steps(world, 10, TICK);
        assertEquals(144, body.pixelX());
        assertEquals(96, body.pixelY());
    }

    @Test
    void aGapAsWideAsTheActorEntered() {
        // The gap of the column 10 in a ceiling
        ArrayArcadeGrid grid = new ArrayArcadeGrid(30, 12, 16).fill(0, 5, 30, 1, EArcadeCell.SOLID)
                .set(10, 5, EArcadeCell.EMPTY);
        ArcadeWorld2D world = world(grid, new Events());
        ArcadeBody body = world.createActor(157, 100, 16, 12).setCornerCorrection(4).setVelocityY(-300);
        steps(world, 10, TICK);
        assertEquals(160, body.pixelX());
        assertEquals(50, body.pixelY());
    }

    @Test
    void aSolidAsACellAndACrateNotPushed() {
        ArcadeWorld2D world = world(null, new Events());
        world.createKinematic(160, 80, 16, 16);
        ArcadeBody body = rising(world, 155, 4);
        steps(world, 10, TICK);
        assertEquals(152, body.pixelX());
        assertEquals(50, body.pixelY());

        // A crate against its left side: the way is taken
        ArcadeBody crate = world.createActor(147, 100, 8, 8).setPushable(true);
        ArcadeBody beside = rising(world, 155, 4);
        steps(world, 10, TICK);
        assertEquals(155, beside.pixelX());
        assertEquals(96, beside.pixelY());
        assertEquals(147, crate.pixelX(), "not pushed");
    }

    @Test
    void stoppedByWhatItCarriesItStays() {
        // The rider under the cell, its carrier beside it: no place of the carrier would free the rider
        ArcadeWorld2D world = world(cell(), new Events()).setGravity(0, 600);
        ArcadeBody floor = world.createKinematic(100, 120, 100, 4);
        ArcadeBody carrier = world.createActor(150, 112, 12, 8).setCornerCorrection(6)
                .setCategories(CollisionCategories.SOLID_BIT);
        ArcadeBody rider = world.createActor(158, 100, 8, 12);
        steps(world, 3, TICK);
        assertSame(floor, carrier.ground());
        assertSame(carrier, rider.ground());
        carrier.setVelocityY(-300);
        world.step(TICK);
        assertEquals(150, carrier.pixelX());
        assertEquals(96, rider.pixelY(), "the rider against the cell");
        assertEquals(158, rider.pixelX());
    }

    @Test
    void itsRidersCarriedAlong() {
        carriedAlong(CollisionCategories.ACTOR_BIT);
        // A rider that would block its carrier is no obstacle above it
        carriedAlong(CollisionCategories.SOLID_BIT);
    }

    private static void carriedAlong(int riderCategories) {
        ArcadeWorld2D world = world(cell(), new Events()).setGravity(0, 600);
        world.createKinematic(100, 120, 100, 4);
        ArcadeBody carrier = world.createActor(143, 112, 20, 8).setCornerCorrection(4)
                .setCategories(CollisionCategories.SOLID_BIT);
        ArcadeBody rider = world.createActor(143, 106, 6, 6).setCategories(riderCategories);
        steps(world, 3, TICK);
        assertSame(carrier, rider.ground());
        carrier.setVelocityY(-300);
        steps(world, 6, TICK);
        assertEquals(140, carrier.pixelX());
        assertTrue(carrier.pixelY() < 96, "past the corner: " + carrier.pixelY());
        assertEquals(140, rider.pixelX());
        assertEquals(carrier.pixelY() - 6, rider.pixelY());
    }

    @Test
    void moveByTheGameSlidesToo() {
        ArcadeWorld2D world = world(cell(), new Events());
        ArcadeBody body = world.createActor(155, 100, 8, 12).setCornerCorrection(4);
        assertFalse(body.move(0, -20));
        assertEquals(152, body.pixelX());
        assertEquals(80, body.pixelY());

        // The direction of the move, not of the velocity
        ArcadeBody right = world.createActor(154, 100, 8, 12).setCornerCorrection(4).setVelocityX(-50);
        assertTrue(right.move(1, -20));
        assertEquals(155, right.pixelX());
        assertEquals(96, right.pixelY());
    }

    @Test
    void aFallOntoAnEdgeDoesNotSlide() {
        ArcadeWorld2D world = world(cell(), new Events());
        ArcadeBody body = world.createActor(153, 50, 8, 12).setCornerCorrection(4).setVelocityY(300);
        steps(world, 10, TICK);
        assertEquals(153, body.pixelX());
        assertEquals(68, body.pixelY(), "lands on the last pixel of the edge");
    }

    @Test
    void settings() {
        ArcadeWorld2D world = new ArcadeWorld2D();
        world.setPixelsPerUnit(16);
        ArcadeBody body = world.createActor(0, 0, 1, 1);
        assertEquals(0, body.cornerCorrection());
        body.setCornerCorrection(0.2f);
        assertEquals(3 / 16f, body.cornerCorrection(), "rounded to the pixels");
        assertThrows(IllegalArgumentException.class, () -> body.setCornerCorrection(-1));
        assertThrows(IllegalArgumentException.class, () -> body.setCornerCorrection(Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> body.setCornerCorrection(Float.MAX_VALUE));
        assertThrows(IllegalStateException.class, () -> world.createKinematic(0, 0, 1, 1).setCornerCorrection(1));
    }

    @Test
    void noAllocation() {
        ArcadeWorld2D world = world(cell(), new Events());
        ArcadeBody body = world.createActor(155, 100, 8, 12).setCornerCorrection(4);
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i) {
                body.setPosition(155, 100);
                body.setVelocityY(-600);
                world.step(TICK);
            }
        }, 2_000);
        assertEquals(152, body.pixelX());
    }
}
