package io.github.mightycode.mightylibdemo.scenes.luascripts;

import io.github.mightycode.mightylib.test.Allocations;
import io.github.mightycode.mightylib.test.MightyEngineTest;
import io.github.mightycode.mightylib.test.TestEngine;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylibdemo.main.BounceCounterService;
import io.github.mightycode.mightylibdemo.main.DemoTestConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The scripts of LuaScripts2D run without GL by the Lua service of an engine of the demo: the positions the script
// returns, the function of Java it calls, its mistakes reported without stopping anything, no allocation per tick
@MightyEngineTest(config = DemoTestConfig.class)
class LuaScripts2DTest {
    private static final float TICK = 1f / 60f;
    private static final double FULL_TURN = 2 * Math.PI;

    private LuaOrbits orbits;

    @BeforeEach
    void loadTheScripts(TestEngine engine) {
        engine.run(() -> engine.resources().loadBatch(LuaOrbits.BATCH));
        engine.loadUntilDone();
        orbits = engine.supply(() -> new LuaOrbits(engine.engine()));
    }

    @AfterEach
    void unloadTheScripts(TestEngine engine) {
        engine.run(() -> {
            orbits.close();
            engine.resources().unloadBatch(LuaOrbits.BATCH);
        });
        engine.loadUntilDone();
    }

    // The angle of the square `index` (from 1) at this time, as scripts/demo/shapes.lua and orbits.lua compute it
    private static double angle(int index, double time) {
        return time * (2.2 - 0.25 * index) + index * 0.9;
    }

    @Test
    void theScriptGivesThePositionOfEachSquare(TestEngine engine) {
        engine.run(() -> {
            orbits.tick(TICK);
            orbits.tick(TICK);
        });

        assertTrue(orbits.isRunning());
        double time = (double) TICK + TICK;
        for (int index = 1; index <= LuaOrbits.COUNT; ++index) {
            double radius = 70 + 45 * index;
            assertEquals(Math.cos(angle(index, time)) * radius, orbits.x(index - 1), 1e-3, "x of " + index);
            assertEquals(Math.sin(angle(index, time)) * radius * 0.6, orbits.y(index - 1), 1e-3, "y of " + index);
        }
        assertEquals(0, orbits.errors());
    }

    @Test
    void theScriptCallsTheFunctionOfJavaAtEachNewTurn(TestEngine engine) {
        BounceCounterService bounces = engine.engine().service(BounceCounterService.KEY);
        long before = bounces.total();
        int ticks = 600;

        engine.run(() -> {
            for (int tick = 0; tick < ticks; ++tick)
                orbits.tick(TICK);
        });

        // The same turns, counted here
        long expected = 0;
        for (int index = 1; index <= LuaOrbits.COUNT; ++index) {
            double time = 0;
            double turn = Double.NaN;
            for (int tick = 0; tick < ticks; ++tick) {
                time += TICK;
                double current = Math.floor(angle(index, time) / FULL_TURN);
                if (tick > 0 && current != turn)
                    ++expected;
                turn = current;
            }
        }
        assertTrue(expected >= LuaOrbits.COUNT, "each square turns at least once: " + expected);
        assertEquals(expected, bounces.total() - before);
        assertTrue(bounces.lastIndex() >= 1 && bounces.lastIndex() <= LuaOrbits.COUNT);
    }

    @Test
    void aScriptThatFailsIsReportedAndTheOthersGoOn(TestEngine engine) {
        engine.expectProblem(ELogLevel.ERROR, "scripts/demo/faulty\\.lua:7: attempt to index a nil value");
        engine.run(() -> {
            orbits.tick(TICK);
            assertFalse(orbits.runFaulty());
        });
        assertEquals(1, orbits.errors());
        assertTrue(orbits.lastError().startsWith("scripts/demo/faulty.lua:7: attempt to index a nil value"),
                orbits.lastError());
        assertFalse(orbits.lastError().contains("\n"));

        // A script that never ends is stopped by the budget of a call, small here: a second with the default one
        engine.expectProblem(ELogLevel.ERROR, "scripts/demo/faulty\\.lua:1[34]: script ran too long");
        assertTrue(engine.execute("tweak set scripting.budget 100000").isSuccess());
        try {
            engine.run(() -> assertFalse(orbits.runForever()));
        } finally {
            assertTrue(engine.execute("tweak reset scripting.budget").isSuccess());
        }
        assertEquals(2, orbits.errors());
        assertTrue(orbits.lastError().contains("script ran too long"), orbits.lastError());

        // The scene goes on
        float x = orbits.x(0);
        engine.run(() -> orbits.tick(TICK));
        assertTrue(orbits.isRunning());
        assertTrue(orbits.x(0) != x);
    }

    @Test
    void aTickAllocatesNothing(TestEngine engine) {
        engine.run(() -> Allocations.assertNoAllocationPerOperation(count -> {
            for (int tick = 0; tick < count; ++tick)
                orbits.tick(TICK);
        }, 2400));
        assertTrue(orbits.isRunning());
    }
}
