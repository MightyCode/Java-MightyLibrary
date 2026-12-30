package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.EArcadeRole;
import io.github.mightycode.mightylib.physics.route.ERouteMode;
import io.github.mightycode.mightylib.physics.route.Route;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static io.github.mightycode.mightylib.entities.EntityWorldTest.TICK;
import static org.junit.jupiter.api.Assertions.*;

// An entity on a route: by its kinematic body before each step of the physics, or by itself in its update
@ExtendWith(BareEngineExtension.class)
class RouteComponentTest {
    private static final float EPSILON = 1e-3f;

    // A saw of 2 x 2 units, its center on the route, at 1 unit per tick
    private static Entity saw(RouteComponent route) {
        Entity saw = new Entity("saw").setBox(50, 50, 2, 2);
        saw.add(route.setSpeed(1 / TICK));
        return saw;
    }

    @Test
    void withoutBodyTheEntityMovesInItsUpdate() {
        EntityWorld world = new EntityWorld();
        RouteComponent route = new RouteComponent(Route.of(10, 10, 100, 10));
        Entity saw = saw(route);
        world.add(saw);
        assertEquals(9, saw.x(), EPSILON, "put on the start when it enters its world");
        assertEquals(9, saw.y(), EPSILON);
        assertTrue(route.isRunning(), "started by default");
        assertFalse(route.movesByBody());
        world.update(TICK);
        assertEquals(10, saw.x(), EPSILON);
        world.update(TICK);
        assertEquals(11, saw.x(), EPSILON);
        assertEquals(1, route.direction());
    }

    @Test
    void withAKinematicBodyTheBodyMovesBeforeEachStep() {
        ArcadeWorld2D physics = new ArcadeWorld2D();
        EntityWorld world = new EntityWorld();
        Entity platform = new Entity("platform").setBox(0, 0, 4, 1);
        ArcadeBodyComponent body = platform.add(new ArcadeBodyComponent(physics, EArcadeRole.KINEMATIC));
        RouteComponent route = platform.add(new RouteComponent(Route.of(10, 10, 100, 10)).setAnchor(0.5f, 0)
                .setSpeed(1 / TICK));
        world.add(platform);
        assertTrue(route.movesByBody());
        assertEquals(8, body.body().x(), EPSILON, "the body put on the start");
        assertEquals(8, platform.x(), EPSILON, "the entity with it");
        assertEquals(10, platform.y(), EPSILON);

        ArcadeBody rider = physics.createActor(9, 8, 1, 2);
        physics.setGravity(0, 600);
        for (int tick = 0; tick < 20; ++tick) {
            // Two steps in a tick: two moves
            physics.step(TICK);
            physics.step(TICK);
            world.update(TICK);
            assertEquals(body.body().x(), platform.x(), EPSILON, "the entity follows its body at " + tick);
            assertEquals(1, rider.x() - platform.x(), EPSILON, "the rider is carried at " + tick);
        }
        assertEquals(48, platform.x(), EPSILON);
    }

    @Test
    void theAnchorIsAPointOfTheEntityWhateverTheBoxOfItsBody() {
        ArcadeWorld2D physics = new ArcadeWorld2D().setPixelsPerUnit(16);
        EntityWorld world = new EntityWorld();
        Entity gate = new Entity("gate").setBox(0, 0, 4, 2);
        ArcadeBodyComponent body = gate.add(new ArcadeBodyComponent(physics.createKinematic(3, 0.5f, 1, 1))
                .setOffset(3, 0.5f));
        RouteComponent route = gate.add(new RouteComponent(Route.of(10, 10, 20, 10)).setSpeed(1 / TICK));
        world.add(gate);
        assertEquals(8, gate.x(), EPSILON, "the center of the entity on the route, not of its body");
        assertEquals(9, gate.y(), EPSILON);
        assertEquals(11, body.body().x(), EPSILON);
        physics.step(TICK);
        world.update(TICK);
        assertEquals(9, gate.x(), EPSILON);

        route.setAnchor(0, 1).stop();
        route.restore(false, 1, 0);
        assertEquals(10, gate.x(), EPSILON, "changed in its world");
        assertEquals(8, gate.y(), EPSILON);
    }

    @Test
    void pointsToldInTheUpdateOfTheEntity() {
        ArcadeWorld2D physics = new ArcadeWorld2D();
        EntityWorld world = new EntityWorld();
        Entity platform = new Entity("platform").setBox(0, 0, 2, 1);
        ArcadeBodyComponent body = platform.add(new ArcadeBodyComponent(physics, EArcadeRole.KINEMATIC));
        List<Integer> told = new ArrayList<>();
        List<Float> seenAt = new ArrayList<>();
        RouteComponent route = platform.add(new RouteComponent(Route.of(0, 0, 1.5f, 0, 3, 0)).setSpeed(1.2f / TICK));
        route.setListener((entity, point) -> {
            told.add(point);
            seenAt.add(entity.x());
        });
        world.add(platform);
        physics.step(TICK);
        physics.step(TICK);
        assertTrue(told.isEmpty(), "never during the step of the physics");
        world.update(TICK);
        assertEquals(List.of(1), told);
        assertEquals(body.body().x(), seenAt.get(0), EPSILON, "told once the entity is at its body");
        told.clear();
        physics.step(TICK);
        world.update(TICK);
        assertEquals(List.of(2), told, "the end, kept from the step to the update");
    }

    @Test
    void pointsToldWithoutBody() {
        EntityWorld world = new EntityWorld();
        List<Integer> told = new ArrayList<>();
        RouteComponent route = new RouteComponent(Route.of(0, 0, 0.5f, 0, 1, 0));
        Entity saw = saw(route);
        route.setSpeed(1.3f / TICK).setListener((entity, point) -> told.add(point));
        world.add(saw);
        world.update(TICK);
        assertEquals(List.of(1, 2), told);
        world.update(TICK);
        assertEquals(List.of(1, 2, 1, 0, 1), told);
    }

    @Test
    void theStepListenerLeavesWithTheEntityAndWithTheComponent() {
        ArcadeWorld2D physics = new ArcadeWorld2D();
        EntityWorld world = new EntityWorld();
        Entity platform = new Entity("platform").setBox(0, 0, 4, 1);
        ArcadeBodyComponent body = platform.add(new ArcadeBodyComponent(physics, EArcadeRole.KINEMATIC));
        RouteComponent route = platform.add(new RouteComponent(Route.of(0, 0, 100, 0)).setSpeed(1 / TICK));
        world.add(platform);
        physics.step(TICK);
        world.remove(platform);
        assertFalse(route.movesByBody());
        world.add(platform);
        assertTrue(route.movesByBody(), "attached again when the entity comes back");
        float x = body.body().x();
        platform.remove(route);
        physics.step(TICK);
        assertEquals(x, body.body().x(), EPSILON, "no longer moved once the component is taken out");
    }

    @Test
    void restoreWholeOrInPart() {
        EntityWorld world = new EntityWorld();
        RouteComponent route = new RouteComponent(Route.of(0, 0, 10, 0));
        Entity saw = saw(route);
        route.restore(false, -1, 4);
        world.add(saw);
        assertFalse(route.isRunning(), "a state restored before the world is not started over");
        assertEquals(3, saw.x(), EPSILON, "put on the state restored");
        route.follower().setDirection(1);
        route.start();
        world.update(TICK);
        assertEquals(4, saw.x(), EPSILON, "the direction alone changed");
        route.restore(true, 1, 8);
        assertEquals(7, saw.x(), EPSILON, "put at once");
    }

    @Test
    void aPauseGoingOnIsRestoredBeforeTheWorld() {
        EntityWorld world = new EntityWorld();
        RouteComponent route = new RouteComponent(Route.of(0, 0, 10, 0));
        Entity saw = saw(route);
        route.setSpeed(1).restore(true, 1, 0, 0.5f);
        world.add(saw);
        assertEquals(0.5f, route.waitLeft(), EPSILON, "the start does not end it");
        world.update(0.25f);
        assertEquals(-1, saw.x(), EPSILON, "it waits");
        assertEquals(0.25f, route.waitLeft(), EPSILON);
        world.update(0.25f);
        world.update(0.25f);
        assertEquals(-0.75f, saw.x(), EPSILON, "gone after the rest of the pause");
    }

    @Test
    void autoStartOffWaits() {
        EntityWorld world = new EntityWorld();
        RouteComponent route = new RouteComponent(Route.of(0, 0, 10, 0)).setAutoStart(false);
        Entity saw = saw(route);
        world.add(saw);
        world.update(TICK);
        assertFalse(route.isRunning());
        assertEquals(-1, saw.x(), EPSILON);
        route.setStartPoint(1);
        assertEquals(9, saw.x(), EPSILON, "put on its new start");
    }

    @Test
    void aCarriedEntityIsNotMovedTwice() {
        EntityWorld world = new EntityWorld();
        RouteComponent carrierRoute = new RouteComponent(Route.of(0, 0, 100, 0));
        Entity carrier = saw(carrierRoute);
        Entity passenger = new Entity("passenger").setBox(0, 0, 1, 1);
        RouteComponent passengerRoute = passenger.add(new RouteComponent(Route.of(0, 50, 0, 100)).setSpeed(5));
        world.add(carrier);
        world.add(passenger);
        passenger.attachTo(carrier, 0, -1);
        for (int tick = 0; tick < 10; ++tick) {
            world.update(TICK);
            assertEquals(carrier.x(), passenger.x(), EPSILON, "follows its carrier only at " + tick);
            assertEquals(carrier.y() - 1, passenger.y(), EPSILON);
        }
        assertEquals(0, passengerRoute.progress(), EPSILON, "its own route waits while it is carried");
    }

    @Test
    void anActorBodyIsNotMovedAndSaysSo() {
        List<String> warnings = new CopyOnWriteArrayList<>();
        ILogListener listener = entry -> {
            if (entry.level() == ELogLevel.WARNING)
                warnings.add(entry.message());
        };
        Engine.current().log().addListener(listener);
        try {
            ArcadeWorld2D physics = new ArcadeWorld2D();
            EntityWorld world = new EntityWorld();
            Entity box = new Entity("box").setBox(4, 4, 1, 1);
            box.add(new ArcadeBodyComponent(physics, EArcadeRole.ACTOR));
            RouteComponent route = box.add(new RouteComponent(Route.of(0, 0, 10, 0)).setMode(ERouteMode.ONCE));
            world.add(box);
            assertFalse(route.movesByBody(), "only a kinematic body is moved along a route");
            assertEquals(1, warnings.size(), warnings.toString());
            assertTrue(warnings.get(0).contains("box") && warnings.get(0).contains("ACTOR"), warnings.get(0));
            for (int i = 0; i < 3; ++i)
                world.update(TICK);
            assertEquals(4, box.x(), EPSILON, "still where its body is, not on the route");
            assertEquals(4, box.y(), EPSILON);
            assertEquals(0, route.progress(), EPSILON, "the route waits");
        } finally {
            Engine.current().log().removeListener(listener);
        }
    }

    @Test
    void stateInTheDescription() {
        RouteComponent route = new RouteComponent(Route.of(0, 0, 10, 0));
        assertEquals("RouteComponent(stopped, direction 1, progress 0.00 / 10.00, point 0)", route.toString());
    }
}
