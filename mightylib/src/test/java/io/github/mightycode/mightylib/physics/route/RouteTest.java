package io.github.mightycode.mightylib.physics.route;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RouteTest {
    private static final float EPSILON = 1e-4f;

    @Test
    void linearRouteThroughItsPoints() {
        Route route = Route.of(0, 0, 3, 0, 3, 4);
        assertEquals(3, route.pointCount());
        assertEquals(3, route.vertexCount());
        assertEquals(7, route.length(), EPSILON);
        assertEquals(0, route.pointDistance(0), EPSILON);
        assertEquals(3, route.pointDistance(1), EPSILON);
        assertEquals(7, route.pointDistance(2), EPSILON);
        assertFalse(route.isClosed());
        assertEquals(ERouteShape.LINEAR, route.shape());
        assertTrue(Float.isNaN(route.pointWait(1)));
        assertTrue(Float.isNaN(route.pointSpeed(1)));
    }

    @Test
    void closedRouteGoesBackToItsFirstPoint() {
        Route route = Route.builder().point(0, 0).point(3, 0).point(3, 4).closed(true).build();
        assertTrue(route.isClosed());
        assertEquals(12, route.length(), EPSILON);
        assertEquals(4, route.vertexCount());
        assertEquals(0, route.vertexX(3), EPSILON);
        assertEquals(0, route.vertexY(3), EPSILON);
    }

    @Test
    void valuesOfAPoint() {
        Route route = Route.builder().point(0, 0).point(1, 0, 2, 5).build();
        assertEquals(2, route.pointWait(1));
        assertEquals(5, route.pointSpeed(1));
    }

    @Test
    void badValuesRefused() {
        assertThrows(IllegalArgumentException.class, Route::of);
        assertThrows(IllegalArgumentException.class, () -> Route.of(1, 2, 3));
        assertThrows(IllegalStateException.class, () -> Route.builder().build());
        Route.Builder builder = Route.builder();
        assertThrows(IllegalArgumentException.class, () -> builder.point(Float.NaN, 0));
        assertThrows(IllegalArgumentException.class, () -> builder.point(0, 0, -1, Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> builder.point(0, 0, Float.NaN, 0));
        assertThrows(IllegalArgumentException.class, () -> builder.tolerance(0));
        assertThrows(IllegalArgumentException.class, () -> builder.shape(null));
    }

    @Test
    void routeOfOnePointHasNoLength() {
        Route route = Route.of(2, 3);
        assertEquals(0, route.length());
        assertEquals(1, route.vertexCount());
        Route smooth = Route.builder().point(2, 3).shape(ERouteShape.SMOOTH).build();
        assertEquals(0, smooth.length());
    }

    @Test
    void smoothRoutePassesThroughEachPointAndRoundsTheCorners() {
        Route smooth = Route.builder().point(0, 0).point(10, 0).point(10, 10).point(0, 10)
                .shape(ERouteShape.SMOOTH).build();
        assertTrue(smooth.vertexCount() > 8, "cut into a fine polyline: " + smooth.vertexCount());
        RouteFollower follower = new RouteFollower(smooth);
        for (int i = 0; i < smooth.pointCount(); ++i) {
            follower.setProgress(smooth.pointDistance(i));
            assertEquals(smooth.pointX(i), follower.x(), EPSILON, "x of the point " + i);
            assertEquals(smooth.pointY(i), follower.y(), EPSILON, "y of the point " + i);
        }
        // The corner (10, 0) is rounded: the curve goes out of the square, longer than the straight way
        assertTrue(smooth.length() > 30);
        float farthest = 0;
        for (int i = 0; i < smooth.vertexCount(); ++i)
            farthest = Math.max(farthest, smooth.vertexX(i));
        assertTrue(farthest > 10.1f, "rounded out of the corner: " + farthest);
    }

    @Test
    void smallerToleranceCutsFiner() {
        Route coarse = Route.builder().point(0, 0).point(10, 0).point(10, 10).shape(ERouteShape.SMOOTH)
                .tolerance(1).build();
        Route fine = Route.builder().point(0, 0).point(10, 0).point(10, 10).shape(ERouteShape.SMOOTH)
                .tolerance(0.001f).build();
        assertTrue(fine.vertexCount() > coarse.vertexCount());
    }

    @Test
    void smoothRouteOfTwoPointsIsStraight() {
        Route route = Route.builder().point(0, 0).point(4, 3).shape(ERouteShape.SMOOTH).build();
        assertEquals(2, route.vertexCount());
        assertEquals(5, route.length(), EPSILON);
    }

    @Test
    void smoothClosedRouteKeepsTheIndexOfItsPoints() {
        Route route = Route.builder().point(0, 0).point(10, 0).point(5, 8).closed(true)
                .shape(ERouteShape.SMOOTH).build();
        assertTrue(route.pointDistance(1) > 0);
        assertTrue(route.pointDistance(2) > route.pointDistance(1));
        assertTrue(route.length() > route.pointDistance(2));
        assertEquals(0, route.vertexX(route.vertexCount() - 1), EPSILON);
    }

    @Test
    void smoothRouteWithARepeatedPoint() {
        Route route = Route.builder().point(0, 0).point(5, 0).point(5, 0).point(5, 5)
                .shape(ERouteShape.SMOOTH).build();
        assertTrue(Float.isFinite(route.length()));
        assertEquals(route.pointDistance(1), route.pointDistance(2), EPSILON);
    }
}
