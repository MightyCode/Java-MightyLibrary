package io.github.mightycode.mightylib.physics.arcade;

import io.github.mightycode.mightylib.graphics.debug.DebugDraw2D;
import io.github.mightycode.mightylib.graphics.debug.DebugDraws;
import io.github.mightycode.mightylib.graphics.debug.internal.DebugAccess;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.IView;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.physics.cutout.CutoutSet2D;
import io.github.mightycode.mightylib.physics.cutout.CutoutShapes;
import io.github.mightycode.mightylib.physics.cutout.CutoutZone2D;
import io.github.mightycode.mightylib.physics.cutout.ECutoutSide;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.Camera3D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.*;

// The debug drawing of a world, counted without GL
class ArcadeDebugDrawTest {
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

    @Test
    void bodiesContactsAndCellsAroundThem() {
        // A solid cell under the body, a one-way cell on its right, an empty one elsewhere
        ArrayArcadeGrid grid = new ArrayArcadeGrid(5, 5, 16).set(1, 2, EArcadeCell.SOLID)
                .set(2, 1, EArcadeCell.ONE_WAY).set(4, 4, EArcadeCell.SOLID);
        ArcadeWorld2D world = new ArcadeWorld2D().setPixelsPerUnit(16).setGrid(grid);
        ArcadeBody body = world.createActor(1, 1, 1, 1);
        world.step(1 / 60f);
        assertTrue(body.isOnGround());

        DebugDraw2D draw = draw(true);
        world.debugDraw(draw);
        assertEquals(0, draw.size(), "off by default");

        world.setDebugDrawEnabled(true);
        assertTrue(world.isDebugDrawEnabled());
        world.debugDraw(draw);
        // The box, its bottom in contact, the solid cell and the one-way cell (the cell (4, 4) is too far)
        assertEquals(4, draw.size());

        DebugDraw2D off = draw(false);
        world.debugDraw(off);
        assertEquals(0, off.size(), "nothing when the debug drawings of the engine are off");
        world.debugDraw(null);
    }

    // The zones enabled, in another color while a body is in them
    @Test
    void zones() {
        ArcadeWorld2D world = new ArcadeWorld2D().setDebugDrawEnabled(true);
        ArcadeZone zone = world.createZone(0, 0, 20, 20);
        Color4f empty = ArcadeWorld2D.debugColor(zone);
        DebugDraw2D draw = draw(true);
        world.debugDraw(draw);
        assertEquals(1, draw.size());

        zone.attachTo(world.createActor(5, 5, 8, 8), -2, 0);
        world.step(1 / 60f);
        assertNotEquals(empty, ArcadeWorld2D.debugColor(zone));
        DebugDraw2D attached = draw(true);
        world.debugDraw(attached);
        assertEquals(2, attached.size(), "the zone and the body");
        Vector2f corner = new Vector2f();
        zone.drawPosition(corner);
        assertEquals(new Vector2f(3, 5), corner);

        zone.setEnabled(false);
        DebugDraw2D disabled = draw(true);
        world.debugDraw(disabled);
        assertEquals(1, disabled.size(), "the body alone");
    }

    // A cell of two boxes: one drawing per box
    @Test
    void boxesOfACell() {
        ArrayArcadeGrid grid = new ArrayArcadeGrid(5, 5, 16).setBoxes(1, 2, EArcadeCell.SOLID, 0, 8, 8, 8, 8, 12, 8, 4)
                .setBoxes(2, 1, EArcadeCell.ONE_WAY, 0, 0, 16, 4);
        ArcadeWorld2D world = new ArcadeWorld2D().setPixelsPerUnit(16).setGrid(grid);
        world.createActor(1, 1, 1, 1);
        DebugDraw2D draw = draw(true);
        world.setDebugDrawEnabled(true).debugDraw(draw);
        // The body, two solid boxes, the top of the one-way box
        assertEquals(4, draw.size());
    }

    // A cell of both kinds: the solid box as a rectangle, the one-way one by its top, each in the color of its kind
    @Test
    void boxesOfBothKindsInACell() throws ReflectiveOperationException {
        ArcadeWorld2D world = new ArcadeWorld2D().setPixelsPerUnit(16).setGrid(new StackedArcadeGrid(
                new ArrayArcadeGrid(5, 5, 16).setBoxes(1, 2, EArcadeCell.SOLID, 0, 0, 8, 16),
                new ArrayArcadeGrid(5, 5, 16).set(1, 2, EArcadeCell.ONE_WAY).set(2, 2, EArcadeCell.ONE_WAY)
                        .set(0, 2, EArcadeCell.SOLID)));
        world.createActor(1, 1, 1, 1);
        DebugDraw2D draw = draw(true);
        world.setDebugDrawEnabled(true).debugDraw(draw);
        // The cells of the row under the body, in their order, then the body
        assertEquals(5, draw.size());
        int solidCell = color(draw, 0);
        int oneWayCell = color(draw, 3);
        assertNotEquals(solidCell, oneWayCell);
        assertEquals(solidCell, color(draw, 1), "the solid box");
        assertEquals(oneWayCell, color(draw, 2), "the plank of the same cell");
    }

    private static int color(DebugDraw2D draw, int index) throws ReflectiveOperationException {
        Field field = DebugDraw2D.class.getDeclaredField("queue");
        field.setAccessible(true);
        Object queue = field.get(draw);
        Method color = queue.getClass().getDeclaredMethod("color", int.class);
        color.setAccessible(true);
        return (Integer) color.invoke(queue, index);
    }

    @Test
    void embeddedActorHasItsOwnColor() {
        ArrayArcadeGrid grid = new ArrayArcadeGrid(5, 5, 16);
        ArcadeWorld2D world = new ArcadeWorld2D().setGrid(grid);
        ArcadeBody actor = world.createActor(20, 20, 8, 8);
        ArcadeBody crate = world.createActor(36, 20, 8, 8).setPushable(true);
        world.step(1 / 60f);
        Color4f free = ArcadeWorld2D.debugColor(actor);
        Color4f freeCrate = ArcadeWorld2D.debugColor(crate);
        assertNotSame(free, freeCrate);

        grid.fill(1, 1, 2, 1, EArcadeCell.SOLID);
        world.step(1 / 60f);
        assertTrue(actor.isEmbedded() && crate.isEmbedded());
        Color4f embedded = ArcadeWorld2D.debugColor(actor);
        assertNotSame(free, embedded);
        assertNotSame(freeCrate, embedded);
        assertSame(embedded, ArcadeWorld2D.debugColor(crate), "whatever the kind of the actor");
    }

    @Test
    void oneWayTopAndArrowToTheGround() {
        ArcadeWorld2D world = new ArcadeWorld2D().setPixelsPerUnit(16).setGravity(0, 60);
        world.createKinematic(0, 2, 3, 0.5f).setOneWay(true);
        ArcadeBody body = world.createActor(1, 1, 1, 1);
        world.step(1 / 60f);
        assertNotNull(body.ground());

        DebugDraw2D draw = draw(true);
        world.setDebugDrawEnabled(true).debugDraw(draw);
        // The solid: box and top; the actor: box, arrow to its ground, bottom in contact
        assertEquals(5, draw.size());
    }

    @Test
    void zonesOfTheCutGridsDrawnByTheirBox() {
        CutoutSet2D set = new CutoutSet2D(16);
        set.add(new CutoutZone2D(CutoutShapes.circle(4)).setPosition(200, 200));
        set.add(new CutoutZone2D(CutoutShapes.circle(4)).setPosition(300, 200).setEnabled(false));
        ArrayArcadeGrid empty = new ArrayArcadeGrid(5, 5, 16);
        ArcadeWorld2D world = new ArcadeWorld2D().setPixelsPerUnit(16).setGrid(new StackedArcadeGrid(empty,
                new CutoutArcadeGrid(empty, set, ECutoutSide.OUTSIDE)));
        world.setDebugDrawEnabled(true);
        DebugDraw2D draw = draw(true);
        world.debugDraw(draw);
        assertEquals(1, draw.size(), "the box of the enabled zone, without body");
    }

    @Test
    void setSharedByTwoLayersDrawnOnce() {
        // A hollow wall and a bridge cut by the same set: its zone drawn once
        CutoutSet2D set = new CutoutSet2D(16);
        set.add(new CutoutZone2D(CutoutShapes.circle(4)).setPosition(200, 200));
        ArrayArcadeGrid empty = new ArrayArcadeGrid(5, 5, 16);
        ArcadeWorld2D world = new ArcadeWorld2D().setPixelsPerUnit(16).setGrid(new StackedArcadeGrid(empty,
                new CutoutArcadeGrid(empty, set, ECutoutSide.OUTSIDE),
                new CutoutArcadeGrid(empty, set, ECutoutSide.INSIDE)));
        world.setDebugDrawEnabled(true);
        DebugDraw2D draw = draw(true);
        world.debugDraw(draw);
        assertEquals(1, draw.size());
        world.debugDraw(draw);
        assertEquals(2, draw.size(), "again at the next drawing");
    }
}
