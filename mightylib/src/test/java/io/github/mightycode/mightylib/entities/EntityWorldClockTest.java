package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.utils.IClock;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.*;

/*
 * A world follows its clock in update(): the time of the game of its engine by default; nothing is called while it
 * does not move (pause, freeze), the scale gives the dt of the scripts, the signals sent meanwhile wait
 * (declared/scripts/time/clocked.lua).
 */
@ExtendWith(BareEngineExtension.class)
class EntityWorldClockTest {
    // Exact in binary: the sums of the ticks are exact
    private static final float TICK = 0.25f;

    // A clock moved by the test, as a game could give one (replay, network)
    private static final class ManualClock implements IClock {
        float delta;
        double now;
        boolean paused;

        void tick(float seconds) {
            delta = paused ? 0 : seconds;
            now += delta;
        }

        @Override
        public float delta() {
            return delta;
        }

        @Override
        public double now() {
            return now;
        }

        @Override
        public float scale() {
            return 1;
        }

        @Override
        public boolean isPaused() {
            return paused;
        }

        @Override
        public boolean isFrozen() {
            return false;
        }
    }

    private static final class Counted extends Entity {
        int updates;

        Counted() {
            super("counted");
        }

        @Override
        protected void update(float seconds) {
            ++updates;
        }
    }

    private ScriptedWorldFixture fixture;
    private EntityWorld world;
    private final ManualClock clock = new ManualClock();

    @BeforeEach
    void setUp() throws InterruptedException {
        fixture = new ScriptedWorldFixture("declared", registry -> { });
        world = fixture.world;
    }

    @AfterEach
    void tearDown() {
        fixture.close();
    }

    private Entity clocked() {
        return fixture.scripted("time/clocked", 0, 0, 8, 8, MapProperties.EMPTY);
    }

    private double read(Entity entity, String function) {
        IScriptCall call = fixture.call(entity, function);
        assertTrue(call.invoke(1), fixture.errors());
        return call.number(0);
    }

    private void tick(float seconds) {
        clock.tick(seconds);
        world.update();
    }

    @Test
    void aWorldFollowsTheTimeOfTheGameOfItsEngineByDefault() {
        assertSame(Engine.current().time().game(), world.clock());
        assertThrows(NullPointerException.class, () -> world.setClock(null));
        assertSame(world, world.setClock(clock));
        assertSame(clock, world.clock());
    }

    @Test
    void aPausedWorldCallsNothing() {
        world.setClock(clock);
        Counted counted = new Counted();
        world.add(counted);
        Entity scripted = clocked();
        tick(TICK);
        assertEquals(1, counted.updates);
        assertEquals(1, read(scripted, "updateCount"));

        clock.paused = true;
        tick(TICK);
        tick(TICK);
        assertEquals(1, counted.updates);
        assertEquals(1, read(scripted, "updateCount"));
        assertEquals(TICK, read(scripted, "dtTotal"));

        clock.paused = false;
        tick(TICK);
        assertEquals(2, counted.updates);
        assertEquals(2 * TICK, read(scripted, "dtTotal"));
    }

    // The time of the script stops with the world: a wait is due after its time of play, not of the pause
    @Test
    void theWaitsOfAScriptStopInAPause() {
        world.setClock(clock);
        Entity scripted = clocked();
        tick(TICK);
        IScriptCall wait = fixture.call(scripted, "wait").arg(0.5);
        assertTrue(wait.invoke(), fixture.errors());

        clock.paused = true;
        for (int i = 0; i < 10; i++)
            tick(TICK);
        assertEquals(0, read(scripted, "ringCount"));

        clock.paused = false;
        tick(TICK);
        assertEquals(0, read(scripted, "ringCount"));
        tick(TICK);
        assertEquals(1, read(scripted, "ringCount"));
    }

    // The dt of a script is the delta of the clock of its world, scaled
    @Test
    void theDtOfTheScriptsIsTheDeltaOfTheClock() {
        world.setClock(clock);
        Entity scripted = clocked();
        tick(TICK * 0.5f);
        tick(TICK * 2);
        assertEquals(2.5 * TICK, read(scripted, "dtTotal"));
    }

    @Test
    void theSignalsSentInAPauseWaitForTheNextUpdate() {
        world.setClock(clock);
        Entity scripted = clocked();
        tick(TICK);

        clock.paused = true;
        world.signals().send(scripted, "hello", null, null);
        tick(TICK);
        assertEquals(0, read(scripted, "signalCount"));
        assertEquals(1, world.signals().pending());

        clock.paused = false;
        tick(TICK);
        assertEquals(1, read(scripted, "signalCount"));
    }

    // Moved by hand, a world always runs: a fixed step of the game, the tests
    @Test
    void anUpdateByHandRunsWhateverTheClock() {
        world.setClock(clock);
        Counted counted = new Counted();
        world.add(counted);
        clock.paused = true;
        world.update(TICK);
        assertEquals(1, counted.updates);
    }
}
