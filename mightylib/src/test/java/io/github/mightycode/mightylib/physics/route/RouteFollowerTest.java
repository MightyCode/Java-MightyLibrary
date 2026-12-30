package io.github.mightycode.mightylib.physics.route;

import io.github.mightycode.mightylib.Allocations;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RouteFollowerTest {
    private static final float EPSILON = 1e-3f;

    private static RouteFollower running(Route route, float speed) {
        RouteFollower follower = new RouteFollower(route).setSpeed(speed);
        follower.start();
        return follower;
    }

    private static void assertAt(RouteFollower follower, float x, float y, String when) {
        assertEquals(x, follower.x(), EPSILON, "x " + when);
        assertEquals(y, follower.y(), EPSILON, "y " + when);
    }

    private static List<Integer> reached(RouteFollower follower) {
        List<Integer> points = new ArrayList<>();
        for (int i = 0; i < follower.reachedCount(); ++i)
            points.add(follower.reached(i));
        return points;
    }

    @Test
    void stoppedOnTheFirstPointAtFirst() {
        RouteFollower follower = new RouteFollower(Route.of(2, 3, 10, 3));
        assertFalse(follower.isRunning());
        assertAt(follower, 2, 3, "at first");
        follower.advance(1);
        assertAt(follower, 2, 3, "not started");
        assertEquals(1, follower.directionX(), EPSILON, "the way out is known before moving");
    }

    @Test
    void restCarriedOverTheCorners() {
        RouteFollower whole = running(Route.of(0, 0, 10, 0, 10, 10), 4);
        whole.advance(3);
        assertAt(whole, 10, 2, "in one advance");
        RouteFollower steps = running(Route.of(0, 0, 10, 0, 10, 10), 4);
        for (int i = 0; i < 30; ++i)
            steps.advance(0.1f);
        assertAt(steps, 10, 2, "in 30 advances");
        assertEquals(0, steps.directionX(), EPSILON);
        assertEquals(1, steps.directionY(), EPSILON);
    }

    @Test
    void pingPongGoesBack() {
        RouteFollower follower = running(Route.of(0, 0, 10, 0), 10);
        follower.advance(1.5f);
        assertAt(follower, 5, 0, "on the way back");
        assertEquals(-1, follower.direction());
        assertEquals(-1, follower.directionX(), EPSILON);
        assertEquals(List.of(1), reached(follower));
        assertEquals(ERouteMode.PING_PONG, follower.mode());
    }

    @Test
    void timeLongerThanTheRoute() {
        RouteFollower follower = running(Route.of(0, 0, 10, 0), 10);
        follower.advance(2.5f);
        assertAt(follower, 5, 0, "after a whole way and back");
        assertEquals(1, follower.direction());
        assertEquals(List.of(1, 0), reached(follower));
    }

    @Test
    void loopOfAnOpenRouteGoesBackByOneMoreSegment() {
        RouteFollower follower = running(Route.of(0, 0, 10, 0, 10, 10), 1).setMode(ERouteMode.LOOP);
        float length = 20 + (float) Math.hypot(10, 10);
        follower.advance(length + 1);
        assertAt(follower, 1, 0, "around once");
        assertEquals(List.of(1, 2, 0), reached(follower));
        assertEquals(1, follower.direction());
        follower.advance(19 + (float) Math.hypot(10, 10) / 2);
        assertAt(follower, 5, 5, "on the closing segment");
    }

    @Test
    void closedRouteLoopsByDefault() {
        Route square = Route.builder().point(0, 0).point(10, 0).point(10, 10).point(0, 10).closed(true).build();
        RouteFollower follower = running(square, 10);
        assertEquals(ERouteMode.LOOP, follower.mode());
        follower.advance(4.5f);
        assertAt(follower, 5, 0, "around once and a half segment");
        assertEquals(List.of(1, 2, 3, 0), reached(follower));
    }

    @Test
    void loopBackward() {
        RouteFollower follower = running(Route.of(0, 0, 10, 0, 10, 10), 10).setMode(ERouteMode.LOOP);
        follower.setDirection(-1);
        follower.advance(0.5f);
        float diagonal = (float) Math.hypot(10, 10);
        assertAt(follower, 5 * 10 / diagonal, 5 * 10 / diagonal, "back on the closing segment");
        follower.advance(diagonal / 10 - 0.5f + 0.5f);
        assertAt(follower, 10, 5, "back towards the point 1");
        assertEquals(List.of(2), reached(follower));
    }

    @Test
    void onceStopsThenGoesBack() {
        RouteFollower follower = running(Route.of(0, 0, 10, 0), 10).setMode(ERouteMode.ONCE);
        follower.advance(2);
        assertAt(follower, 10, 0, "at the end");
        assertFalse(follower.isRunning());
        assertEquals(-1, follower.direction());
        assertEquals(1, follower.lastPoint());
        assertEquals(1, follower.directionX(), EPSILON, "the last move is kept");
        follower.start();
        follower.advance(0.5f);
        assertAt(follower, 5, 0, "on the way back");
        follower.advance(5);
        assertAt(follower, 0, 0, "back at the start");
        assertFalse(follower.isRunning());
    }

    @Test
    void pausesAtEachPoint() {
        RouteFollower follower = running(Route.of(0, 0, 10, 0, 20, 0), 10).setWait(1);
        follower.advance(1);
        assertAt(follower, 10, 0, "at the point");
        assertTrue(follower.isWaiting());
        assertEquals(0, follower.currentSpeed());
        follower.advance(0.5f);
        assertAt(follower, 10, 0, "in the pause");
        follower.advance(1);
        assertAt(follower, 15, 0, "after the pause");
    }

    @Test
    void valuesOfAPointReplaceTheFollower() {
        Route route = Route.builder().point(0, 0).point(10, 0, 2, 5).point(20, 0).build();
        RouteFollower follower = running(route, 10);
        follower.advance(1);
        assertTrue(follower.isWaiting());
        follower.advance(2);
        assertAt(follower, 10, 0, "after the pause of the point");
        follower.advance(1);
        assertAt(follower, 15, 0, "at the speed of the point");
        follower.advance(1);
        assertAt(follower, 20, 0, "at the end");
        follower.advance(0.5f);
        assertAt(follower, 15, 0, "back at the speed of the follower");
    }

    @Test
    void trapezoidOnAWholeWay() {
        RouteFollower follower = new RouteFollower(Route.of(0, 0, 100, 0)).setSpeed(10).setAcceleration(10)
                .setMode(ERouteMode.ONCE);
        follower.start();
        follower.advance(1);
        assertAt(follower, 5, 0, "ramped up");
        assertEquals(10, follower.currentSpeed(), EPSILON);
        follower.advance(9);
        assertAt(follower, 95, 0, "at the point where it brakes");
        follower.advance(0.5f);
        assertAt(follower, 98.75f, 0, "braking");
        assertTrue(follower.currentSpeed() < 10);
        follower.advance(0.5f);
        assertAt(follower, 100, 0, "at rest on the end");
        assertFalse(follower.isRunning());
    }

    @Test
    void stopAskedOnTheWayBrakes() {
        RouteFollower follower = new RouteFollower(Route.of(0, 0, 100, 0)).setSpeed(10).setAcceleration(10);
        follower.start();
        follower.advance(5.5f);
        assertAt(follower, 50, 0, "cruising");
        follower.stop();
        assertTrue(follower.isRunning());
        assertTrue(follower.isStopping());
        follower.advance(2);
        assertAt(follower, 55, 0, "braked to rest");
        assertFalse(follower.isRunning());
        follower.advance(1);
        assertAt(follower, 55, 0, "stopped");
    }

    @Test
    void stopWithoutAccelerationIsAtOnce() {
        RouteFollower follower = running(Route.of(0, 0, 100, 0), 10);
        follower.advance(1);
        follower.stop();
        assertFalse(follower.isRunning());
        follower.advance(1);
        assertAt(follower, 10, 0, "stopped at once");
    }

    @Test
    void startCancelsAStopAsked() {
        RouteFollower follower = new RouteFollower(Route.of(0, 0, 100, 0)).setSpeed(10).setAcceleration(10);
        follower.start();
        follower.advance(5.5f);
        follower.stop();
        follower.start();
        assertFalse(follower.isStopping());
        follower.advance(1);
        assertAt(follower, 60, 0, "on at full speed");
    }

    @Test
    void segmentShorterThanTheBrakingDistance() {
        RouteFollower follower = new RouteFollower(Route.of(0, 0, 4, 0)).setSpeed(10).setAcceleration(10)
                .setMode(ERouteMode.ONCE);
        follower.start();
        float half = (float) Math.sqrt(2 * 2 / 10.0);
        follower.advance(half);
        assertAt(follower, 2, 0, "half way, at the top speed");
        assertEquals(Math.sqrt(40), follower.currentSpeed(), EPSILON);
        follower.advance(half + 0.01f);
        assertAt(follower, 4, 0, "landed on the end");
        assertFalse(follower.isRunning());
    }

    @Test
    void noRampAtAPointCrossed() {
        RouteFollower follower = new RouteFollower(Route.of(0, 0, 50, 0, 100, 0)).setSpeed(10).setAcceleration(10);
        follower.start();
        follower.advance(5.5f);
        assertAt(follower, 50, 0, "on the point crossed");
        assertEquals(10, follower.currentSpeed(), EPSILON, "no braking at a point crossed");
    }

    @Test
    void rampAtAPause() {
        RouteFollower follower = new RouteFollower(Route.of(0, 0, 50, 0, 100, 0)).setSpeed(10).setAcceleration(10)
                .setWait(1);
        follower.start();
        follower.advance(6.2f);
        assertAt(follower, 50, 0, "landed on the point");
        assertTrue(follower.isWaiting());
        follower.advance(1.8f);
        assertAt(follower, 55, 0, "ramped up after the pause");
    }

    @Test
    void durationGivesTheSpeed() {
        RouteFollower follower = new RouteFollower(Route.of(0, 0, 20, 0)).setDuration(4);
        assertEquals(5, follower.speed(), EPSILON);
        follower.setMode(ERouteMode.LOOP);
        assertEquals(10, follower.speed(), EPSILON, "the loop goes back by the closing segment");
        follower.setSpeed(3);
        assertEquals(3, follower.speed());
        assertTrue(Float.isNaN(follower.duration()));
    }

    @Test
    void smoothRouteAtConstantSpeed() {
        Route route = Route.builder().point(0, 0).point(10, 0).point(10, 10).point(20, 10)
                .shape(ERouteShape.SMOOTH).build();
        RouteFollower follower = running(route, 2).setMode(ERouteMode.ONCE);
        float previousX = follower.x();
        float previousY = follower.y();
        int steps = (int) (route.length() / 0.2f) - 1;
        for (int i = 0; i < steps; ++i) {
            follower.advance(0.1f);
            double step = Math.hypot(follower.x() - previousX, follower.y() - previousY);
            assertTrue(step <= 0.2 + EPSILON && step > 0.19, "step " + i + ": " + step);
            previousX = follower.x();
            previousY = follower.y();
        }
    }

    @Test
    void smoothRoutePausesOnItsPoints() {
        Route route = Route.builder().point(0, 0).point(10, 0).point(10, 10).shape(ERouteShape.SMOOTH).build();
        RouteFollower follower = running(route, 3).setWait(1);
        for (int i = 0; i < 100 && !follower.isWaiting(); ++i)
            follower.advance(0.1f);
        assertTrue(follower.isWaiting());
        assertAt(follower, 10, 0, "paused on the point 1");
    }

    @Test
    void routeOfOnePointOrOfNoLength() {
        RouteFollower one = running(Route.of(3, 4), 10);
        one.advance(5);
        assertAt(one, 3, 4, "one point");
        assertEquals(0, one.reachedCount());
        RouteFollower none = running(Route.of(3, 4, 3, 4), 10);
        none.advance(5);
        assertAt(none, 3, 4, "no length");
        assertEquals(0, none.reachedCount());
        RouteFollower loop = running(Route.of(3, 4, 3, 4), 10).setMode(ERouteMode.LOOP);
        loop.advance(5);
        assertAt(loop, 3, 4, "loop of no length");
    }

    @Test
    void startPoint() {
        RouteFollower follower = new RouteFollower(Route.of(0, 0, 10, 0, 20, 0)).setSpeed(10);
        follower.setStartPoint(1);
        assertAt(follower, 10, 0, "placed on the start");
        assertEquals(1, follower.lastPoint());
        follower.setStartPoint(2);
        assertEquals(-1, follower.direction(), "from the last point it goes back");
        follower.start();
        follower.advance(0.5f);
        assertAt(follower, 15, 0, "on the way back");
        assertThrows(IndexOutOfBoundsException.class, () -> follower.setStartPoint(3));
    }

    // The third point is at the square root of 2, that a float does not hold
    @Test
    void aPauseGoingOnIsRestored() {
        for (ERouteMode mode : ERouteMode.values()) {
            RouteFollower follower = new RouteFollower(Route.of(0, 0, 1, 1, 3, 1)).setSpeed(1).setWait(2).setMode(mode);
            assertEquals(0, follower.waitLeft());
            follower.start();
            follower.advance((float) Math.sqrt(2) + 0.5f);
            assertEquals(1.5f, follower.waitLeft(), EPSILON);

            RouteFollower again = new RouteFollower(follower.route()).setSpeed(1).setWait(2).setMode(mode);
            again.restore(true, follower.direction(), follower.progress(), follower.waitLeft());
            assertTrue(again.isWaiting());
            assertEquals(1, again.lastPoint());
            for (int i = 0; i < 40; ++i) {
                follower.advance(0.3f);
                again.advance(0.3f);
                assertEquals(follower.reachedCount(), again.reachedCount(), "no point reached twice");
                assertAt(again, follower.x(), follower.y(), mode + " as if never saved");
                assertEquals(follower.waitLeft(), again.waitLeft(), EPSILON);
            }
        }
    }

    // The lengths of these loops round up or down in a float: the state is the one of the first point all the same
    @Test
    void aPauseAtTheFirstPointOfALoopFollowedBackward() {
        for (int size = 1; size <= 20; ++size) {
            RouteFollower follower = new RouteFollower(Route.of(0, 0, size, 0, size, size)).setSpeed(1).setWait(2)
                    .setMode(ERouteMode.LOOP);
            follower.setDirection(-1);
            follower.start();
            while (!follower.isWaiting() || follower.lastPoint() != 0)
                follower.advance(0.1f);
            RouteFollower again = new RouteFollower(follower.route()).setSpeed(1).setWait(2).setMode(ERouteMode.LOOP);
            again.restore(true, follower.direction(), follower.progress(), follower.waitLeft());
            assertEquals(0, again.lastPoint());
            again.advance(follower.waitLeft() + 0.1f);
            assertEquals(0, again.reachedCount(), "not reached twice, size " + size);
            assertFalse(again.isWaiting());
        }
    }

    @Test
    void aPauseRestoredAtTheEndAndWithoutSense() {
        RouteFollower follower = new RouteFollower(Route.of(0, 0, 10, 0)).setSpeed(10).setWait(1);
        follower.start();
        follower.advance(1.25f);
        assertEquals(-1, follower.direction(), "it goes back after the pause");
        RouteFollower again = new RouteFollower(follower.route()).setSpeed(10).setWait(1);
        again.restore(true, follower.direction(), follower.progress(), follower.waitLeft());
        again.advance(0.75f);
        assertAt(again, 10, 0, "still at the end");
        again.advance(0.5f);
        assertAt(again, 5, 0, "on its way back");

        for (float none : new float[]{0, -1, Float.NaN, Float.POSITIVE_INFINITY}) {
            again.restore(true, 1, 0, none);
            assertFalse(again.isWaiting(), "no pause: " + none);
        }
        again.restore(false, 1, 0, 1);
        assertFalse(again.isWaiting(), "stopped: no pause");
        again.restore(true, 1, 0);
        assertFalse(again.isWaiting());
    }

    @Test
    void restoreWholeOrInPart() {
        RouteFollower follower = new RouteFollower(Route.of(0, 0, 10, 0)).setSpeed(1);
        follower.restore(true, -1, 3);
        assertTrue(follower.isRunning());
        assertEquals(-1, follower.direction());
        assertEquals(3, follower.progress(), EPSILON);
        follower.advance(1);
        assertAt(follower, 2, 0, "on from the state");

        follower.setDirection(1);
        assertEquals(2, follower.progress(), EPSILON, "the direction alone keeps the progress");
        follower.advance(1);
        assertAt(follower, 3, 0, "forward");
        follower.setProgress(8);
        assertTrue(follower.isRunning(), "the progress alone keeps the run");
        follower.setProgress(50);
        assertEquals(10, follower.progress(), EPSILON, "kept on the route");
    }

    @Test
    void progressAroundALoop() {
        RouteFollower follower = new RouteFollower(Route.of(0, 0, 10, 0)).setMode(ERouteMode.LOOP);
        follower.setProgress(25);
        assertEquals(5, follower.progress(), EPSILON);
    }

    @Test
    void pointsReachedInOrder() {
        RouteFollower follower = running(Route.of(0, 0, 1, 0, 2, 0, 3, 0), 1);
        follower.advance(5);
        assertEquals(List.of(1, 2, 3, 2, 1), reached(follower));
        follower.advance(0.5f);
        assertEquals(List.of(), reached(follower), "emptied at each advance");
        assertThrows(IndexOutOfBoundsException.class, () -> follower.reached(0));
    }

    @Test
    void manyPointsReachedInOneAdvance() {
        Route.Builder builder = Route.builder();
        for (int i = 0; i < 40; ++i)
            builder.point(i, 0);
        RouteFollower follower = running(builder.build(), 100);
        follower.advance(0.395f);
        assertEquals(39, follower.reachedCount());
        assertEquals(39, follower.reached(38));
    }

    @Test
    void badSettingsRefused() {
        RouteFollower follower = new RouteFollower(Route.of(0, 0, 1, 0));
        assertThrows(IllegalArgumentException.class, () -> follower.setSpeed(-1));
        assertThrows(IllegalArgumentException.class, () -> follower.setDuration(0));
        assertThrows(IllegalArgumentException.class, () -> follower.setWait(-1));
        assertThrows(IllegalArgumentException.class, () -> follower.setAcceleration(Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> new RouteFollower(null));
    }

    @Test
    void noAllocationOnceRunning() {
        Route route = Route.builder().point(0, 0).point(10, 0, 0.2f, Float.NaN).point(10, 10).point(0, 10)
                .closed(true).shape(ERouteShape.SMOOTH).build();
        RouteFollower follower = new RouteFollower(route).setSpeed(20).setAcceleration(40).setWait(0.1f);
        follower.start();
        follower.advance(10);
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i)
                follower.advance(1 / 60f);
        }, 2000);
    }

    @Test
    void theLastPointFollowsAProgressGiven() {
        RouteFollower follower = new RouteFollower(Route.of(0, 0, 10, 0, 20, 0, 30, 0));
        follower.restore(false, 1, 15);
        assertEquals(1, follower.lastPoint(), "the point behind, forward");
        follower.restore(false, -1, 15);
        assertEquals(2, follower.lastPoint(), "the point behind, backward");
        follower.setProgress(20);
        assertEquals(2, follower.lastPoint(), "on a point");
        follower.setProgress(30);
        assertEquals(3, follower.lastPoint(), "at the end");
        RouteFollower loop = new RouteFollower(Route.of(0, 0, 10, 0, 10, 10)).setMode(ERouteMode.LOOP);
        loop.restore(false, 1, 25);
        assertEquals(2, loop.lastPoint(), "on the closing segment of a loop");
    }

    @Test
    void aModeChangedKeepsThePauseAndTheSpeed() {
        RouteFollower follower = running(Route.of(0, 0, 10, 0, 20, 0), 10).setWait(1);
        follower.advance(1);
        assertTrue(follower.isWaiting());
        follower.setMode(ERouteMode.LOOP);
        assertTrue(follower.isWaiting(), "the pause goes on");
        follower.advance(0.5f);
        assertAt(follower, 10, 0, "still in the pause");
        follower.advance(1);
        assertAt(follower, 15, 0, "off again after the whole pause");
        follower.setMode(ERouteMode.PING_PONG);
        assertEquals(10, follower.currentSpeed(), EPSILON, "its speed kept");
    }
}
