package io.github.mightycode.mightylibdemo.scenes.luascripts;

import io.github.mightycode.mightylib.entities.EntityId;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.ParticleComponent;
import io.github.mightycode.mightylib.entities.TilesComponent;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.test.MightyEngineTest;
import io.github.mightycode.mightylib.test.TestEngine;
import io.github.mightycode.mightylibdemo.main.DemoTestConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/*
 * The acceptance test of the repeated tiles, of the entities always active from a script and of the particles over an
 * area: the workshop of LuaScripts2D played without window. The door opened by a lever while the camera is far arrives
 * at its exact place then sleeps, the steam has the same density in its three rooms whatever their size, and a room
 * found again is full at once. No ERROR nor WARNING (the kit fails on one).
 */
@MightyEngineTest(config = DemoTestConfig.class)
class LuaFactoryTest {
    private static final float X = 1000;
    private static final float Y = 200;
    // Particles per second and square pixel, and the mean life of one: resources/particles/demoSteam.particles
    private static final float DENSITY = 0.004f * 3;
    // The boxes of the steam in the map
    private static final float[] GRATING = {32, 144, 160, 96};
    private static final float[] VENT = {224, 208, 48, 48};
    private static final float[] HALL = {848, 80, 512, 160};
    // More than the longest life of the steam, seconds
    private static final float GONE = 4.2f;
    // Of a leaf of the door, units per second (door.lua)
    private static final float SPEED = 48;

    private FactoryZone zone;

    @BeforeEach
    void enter(TestEngine engine) {
        // The map alone: it loads its scripts, their tiles and the effect of its steam
        engine.run(() -> engine.resources().loadBatch(LuaOrbits.BATCH));
        engine.loadUntilDone();
        zone = engine.supply(() -> new FactoryZone(
                engine.resources().getResource(TileMap.class, FactoryZone.MAP), X, Y));
    }

    @AfterEach
    void leave(TestEngine engine) {
        engine.run(() -> {
            zone.close();
            engine.resources().unloadBatch(LuaOrbits.BATCH);
        });
        engine.loadUntilDone();
    }

    private static float tick(TestEngine engine) {
        return engine.engine().time().fixedDeltaTime();
    }

    private void seconds(TestEngine engine, float seconds) {
        steps(engine, (int) Math.ceil(seconds / tick(engine)));
    }

    private void steps(TestEngine engine, int count) {
        for (int i = 0; i < count; ++i) {
            engine.step();
            engine.run(() -> zone.world().update());
        }
    }

    // Only what is in this box of the map is updated, as when the camera looks at it
    private void look(TestEngine engine, float[] box) {
        engine.run(() -> zone.world().setActiveArea(X + box[0], Y + box[1], box[2], box[3]));
    }

    private int steam(TestEngine engine) {
        return engine.supply(() -> zone.world().particles().aliveCount());
    }

    private static float expected(float[] box) {
        return DENSITY * box[2] * box[3];
    }

    @Test
    void theDoorOpensAndClosesExactlyWhileTheCameraIsFar(TestEngine engine) {
        look(engine, HALL);
        steps(engine, 2);
        assertFalse(zone.leftLeaf().isActive());
        for (boolean open : new boolean[]{true, false}) {
            engine.run(zone::pullLever);
            steps(engine, 30);
            assertTrue(zone.leftLeaf().isAlwaysActive(), "on its way");
            float gone = 30 * tick(engine) * SPEED;
            float way = open ? gone : 64 - gone;
            assertEquals(X + 400 - way, zone.leftLeaf().x(), 1);
            assertEquals(X + 464 + way, zone.rightLeaf().x(), 1);
            seconds(engine, 1.2f);
            assertEquals(X + 400 - (open ? 64 : 0), zone.leftLeaf().x());
            assertEquals(X + 464 + (open ? 64 : 0), zone.rightLeaf().x());
            assertFalse(zone.leftLeaf().isAlwaysActive(), "arrived: it sleeps again");
            assertFalse(zone.leftLeaf().isActive());
        }
    }

    @Test
    void theSteamHasTheSameDensityInEveryRoom(TestEngine engine) {
        for (float[] box : new float[][]{GRATING, HALL, VENT}) {
            look(engine, box);
            // The steam of the room left is gone
            seconds(engine, GONE);
            float expected = expected(box);
            // Three times the spread of a random count
            assertEquals(expected, steam(engine), 3 * Math.sqrt(expected), "room of " + box[2] + " by " + box[3]);
        }
        assertEquals(0, engine.supply(() -> zone.world().particles().refusedCount()),
                "the hall alone has four times the capacity of the effect");
    }

    @Test
    void aRoomFoundAgainIsFullAtOnce(TestEngine engine) {
        look(engine, GRATING);
        steps(engine, 1);
        assertEquals(expected(GRATING), steam(engine), 3 * Math.sqrt(expected(GRATING)), "full when it appears");
        look(engine, HALL);
        seconds(engine, GONE);
        int hall = steam(engine);
        look(engine, GRATING);
        steps(engine, 1);
        assertEquals(hall + expected(GRATING), steam(engine), 4 * Math.sqrt(expected(GRATING)) + hall * 0.05f);
    }

    @Test
    void oneScriptMakesTheBeltsOfEveryLength(TestEngine engine) {
        steps(engine, 1);
        EntityWorld world = zone.world();
        long tiled = world.entities().stream().filter(entity -> entity.component(TilesComponent.class) != null).count();
        long steamy = world.entities().stream()
                .filter(entity -> entity.component(ParticleComponent.class) != null).count();
        assertEquals(2 + 3 + 1 + 3, tiled, "the leaves, the belts, the grating, the floor and the walls");
        assertEquals(3, steamy);
        float[] widths = {48, 120, 224};
        for (int belt = 0; belt < widths.length; ++belt)
            assertEquals(widths[belt], world.find(new EntityId(FactoryZone.MAP,
                    4 + belt)).component(TilesComponent.class).width());
    }
}
