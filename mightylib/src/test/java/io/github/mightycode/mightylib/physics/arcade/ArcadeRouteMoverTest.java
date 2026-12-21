package io.github.mightycode.mightylib.physics.arcade;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.utils.ManualClock;
import io.github.mightycode.mightylib.physics.route.Route;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.ArrayList;
import java.util.List;

import static io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2DTest.TICK;
import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(BareEngineExtension.class)
class ArcadeRouteMoverTest {
    // A platform of 32 x 8 pixels whose top left corner follows the route, at 60 pixels per second: 1 pixel a step
    private static ArcadeRouteMover platform(ArcadeWorld2D world, Route route) {
        ArcadeBody body = world.createKinematic(0, 0, 32, 8);
        ArcadeRouteMover mover = new ArcadeRouteMover(body, route).setAnchor(0, 0);
        mover.follower().setSpeed(1 / TICK);
        assertTrue(mover.attach());
        mover.follower().start();
        return mover;
    }

    @Test
    void attachPutsTheBodyOnTheStart() {
        ArcadeWorld2D world = new ArcadeWorld2D();
        ArcadeBody body = world.createKinematic(300, 300, 32, 8);
        ArcadeRouteMover mover = new ArcadeRouteMover(body, Route.of(0, 0, 100, 0, 100, 100));
        mover.follower().setStartPoint(1);
        mover.attach();
        assertEquals(100 - 16, body.pixelX(), "the center is put on the start point");
        assertEquals(-4, body.pixelY());
        mover.setAnchor(0.5f, 0);
        mover.place();
        assertEquals(0, body.pixelY(), "the middle of the top");
        assertTrue(mover.isAttached());
    }

    @Test
    void eachStepMovesTheBody() {
        ArcadeWorld2D world = new ArcadeWorld2D();
        ArcadeRouteMover mover = platform(world, Route.of(0, 0, 100, 0));
        world.step(TICK);
        assertEquals(1, mover.body().pixelX());
        world.step(TICK);
        world.step(TICK);
        assertEquals(3, mover.body().pixelX(), "two steps in one tick: two moves");
    }

    @Test
    void detachedByAnEarlierListenerOfTheStepItStaysStill() {
        ArcadeWorld2D world = new ArcadeWorld2D();
        List<ArcadeRouteMover> movers = new ArrayList<>();
        world.addStepListener((stepped, seconds) -> movers.get(0).detach());
        movers.add(platform(world, Route.of(0, 0, 100, 0)));
        world.step(TICK);
        assertEquals(0, movers.get(0).body().pixelX(), "called at this step, but no longer attached");
    }

    @Test
    void ridersCarriedAlongTheRouteAndInTheCorners() {
        ArcadeWorld2D world = new ArcadeWorld2D().setGravity(0, 1500);
        ArcadeRouteMover mover = platform(world, Route.of(20, 100, 60, 100, 60, 60, 20, 60));
        mover.follower().setSpeed(2 / TICK);
        ArcadeBody body = mover.body();
        ArcadeBody rider = world.createActor(30, 88, 8, 12);
        for (int i = 0; i < 80; ++i) {
            world.step(TICK);
            assertEquals(body.pixelY(), rider.pixelY() + rider.pixelHeight(), "no gap under the rider at " + i);
            assertEquals(10, rider.pixelX() - body.pixelX(), "carried horizontally at " + i);
        }
    }

    @Test
    void noMoveWhileTheClockOfTheWorldIsPaused() {
        float fixed = Engine.current().time().fixedDeltaTime();
        ManualClock clock = new ManualClock();
        ArcadeWorld2D world = new ArcadeWorld2D().setClock(clock);
        ArcadeRouteMover mover = platform(world, Route.of(0, 0, 100, 0));
        mover.follower().setSpeed(1 / fixed);
        clock.tick(fixed);
        world.step();
        assertEquals(1, mover.body().pixelX());
        clock.setPaused(true);
        for (int i = 0; i < 10; ++i) {
            clock.tick(fixed);
            world.step();
        }
        assertEquals(1, mover.body().pixelX(), "stopped with the physics");
        assertEquals(1, mover.follower().progress(), 1e-3, "the route waits too");
        clock.setPaused(false);
        clock.tick(fixed);
        world.step();
        assertEquals(2, mover.body().pixelX());
    }

    @Test
    void bodyOutOfTheWorldWaits() {
        ArcadeWorld2D world = new ArcadeWorld2D();
        ArcadeRouteMover mover = platform(world, Route.of(0, 0, 100, 0));
        world.step(TICK);
        world.remove(mover.body());
        world.step(TICK);
        world.step(TICK);
        assertEquals(1, mover.follower().progress(), 1e-3);
        world.add(mover.body());
        world.step(TICK);
        assertEquals(2, mover.body().pixelX());
    }

    @Test
    void detachLeavesTheBody() {
        ArcadeWorld2D world = new ArcadeWorld2D();
        ArcadeRouteMover mover = platform(world, Route.of(0, 0, 100, 0));
        world.step(TICK);
        mover.detach();
        assertFalse(mover.isAttached());
        world.step(TICK);
        assertEquals(1, mover.body().pixelX());
    }

    @Test
    void pointsReachedKeptOverTheSteps() {
        ArcadeWorld2D world = new ArcadeWorld2D();
        ArcadeRouteMover mover = platform(world, Route.of(0, 0, 1, 0, 2, 0, 3, 0));
        mover.follower().setSpeed(1.2f / TICK);
        world.step(TICK);
        world.step(TICK);
        assertEquals(2, mover.reachedCount());
        assertEquals(1, mover.reached(0));
        assertEquals(2, mover.reached(1));
        mover.clearReached();
        assertEquals(0, mover.reachedCount());
        assertThrows(IndexOutOfBoundsException.class, () -> mover.reached(0));
    }

    @Test
    void anActorIsRefused() {
        ArcadeWorld2D world = new ArcadeWorld2D();
        ArcadeRouteMover mover = new ArcadeRouteMover(world.createActor(0, 0, 8, 8), Route.of(0, 0, 10, 0));
        assertFalse(mover.attach());
        assertFalse(mover.isAttached());
    }

    @Test
    void stepListenersInTheOrderAddedChangesAtTheNextStep() {
        ArcadeWorld2D world = new ArcadeWorld2D();
        List<String> calls = new ArrayList<>();
        IArcadeStepListener second = (w, seconds) -> calls.add("second");
        IArcadeStepListener third = (w, seconds) -> calls.add("third");
        IArcadeStepListener first = (w, seconds) -> {
            calls.add("first " + seconds);
            w.addStepListener(third);
            w.removeStepListener(second);
        };
        world.addStepListener(first).addStepListener(second).addStepListener(first);
        world.step(0.5f);
        assertEquals(List.of("first 0.5", "second"), calls, "taken at the next step");
        calls.clear();
        world.step(0.5f);
        assertEquals(List.of("first 0.5", "third"), calls);
        assertTrue(world.removeStepListener(first));
        assertFalse(world.removeStepListener(first));
    }

    @Test
    void aStepListenerCannotStepTheWorld() {
        ArcadeWorld2D world = new ArcadeWorld2D();
        world.addStepListener((w, seconds) -> w.step(seconds));
        assertThrows(IllegalStateException.class, () -> world.step(TICK));
    }
}
