package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.graphics.debug.DebugDraw2D;
import io.github.mightycode.mightylib.graphics.debug.DebugDraws;
import io.github.mightycode.mightylib.graphics.debug.internal.DebugAccess;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.IView;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.physics.route.Route;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.Camera3D;
import io.github.mightycode.mightylib.resources.map.MapLayer;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.map.ObjectLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import org.joml.Vector2i;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The debug drawing of a world, counted without GL: boxes, links, carried entities, active area
class EntityDebugDrawTest {
    private static DebugDraw2D draw(boolean enabled) {
        return DebugAccess.debugDraw2D().create(new DebugDraws(enabled), new IView() {
            @Override
            public Engine engine() {
                return null;
            }

            @Override
            public WindowContext context() {
                return null;
            }

            @Override
            public Camera2D camera2D() {
                return null;
            }

            @Override
            public Camera3D camera3D() {
                return null;
            }
        }, "View");
    }

    private static EntityWorld world() {
        TileMap map = new TileMap("room", "room.tmj");
        map.setLayers(new Vector2i(2, 2), List.of(new ObjectLayer(new MapLayer.Attributes(), List.of(
                MapObject.builder(1).className("Lever").rectangle(0, 0, 16, 16)
                        .properties(MapProperties.builder().object("target", 2).build()).build(),
                MapObject.builder(2).className("Door").rectangle(32, 0, 16, 32).build()))));
        EntityWorld world = new EntityWorld().setFactories(EntityFactories.builder()
                .add("Lever", (object, context) -> context.place(new Entity("lever")))
                .add("Door", (object, context) -> context.place(new Entity("door")))
                .build());
        world.spawnMap(world.instance(map), 0, 0);
        return world;
    }

    @Test
    void boxesLinksCarriedAndArea() {
        EntityWorld world = world();
        Entity crate = new Entity("crate").setSize(8, 8);
        world.add(crate);
        crate.attachTo(world.find("lever"), 0, -8);
        // A point
        world.add(new Entity("spawn"));

        DebugDraw2D draw = draw(true);
        world.debugDraw(draw);
        assertEquals(0, draw.size(), "off by default");

        world.setDebugDrawEnabled(true);
        world.debugDraw(draw);
        // 4 entities, 1 link, 1 carried
        assertEquals(6, draw.size());

        draw.clear();
        world.setActiveArea(0, 0, 100, 100);
        world.debugDraw(draw);
        assertEquals(7, draw.size(), "the active area too");

        DebugDraw2D off = draw(false);
        world.debugDraw(off);
        assertEquals(0, off.size(), "nothing when the debug drawings of the engine are off");
    }

    @Test
    void theSegmentsOfARoute() {
        EntityWorld world = new EntityWorld().setDebugDrawEnabled(true);
        Entity saw = new Entity("saw").setSize(1, 1);
        saw.add(new RouteComponent(Route.of(0, 0, 10, 0, 10, 10)));
        world.add(saw);
        DebugDraw2D draw = draw(true);
        world.debugDraw(draw);
        // Its box and the two segments of its route
        assertEquals(3, draw.size());
    }

    @Test
    void drawingAllocatesNothingOnceGrown() {
        EntityWorld world = world();
        world.setDebugDrawEnabled(true);
        DebugDraw2D draw = draw(true);
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i) {
                world.debugDraw(draw);
                draw.clear();
            }
        }, 1000);
    }
}
