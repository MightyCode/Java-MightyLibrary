package io.github.mightycode.mightylib.physics.arcade;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.utils.ManualClock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/*
 * step() cuts the time of the clock of the world into fixed steps: one per tick at the normal speed, one out of two at
 * half speed, two at double speed, none in a pause; the same path whatever the scale; at most the cap per tick; a
 * second call in the same tick does nothing.
 */
@ExtendWith(BareEngineExtension.class)
class ArcadeWorldClockTest {
    private float fixed;
    private final ManualClock clock = new ManualClock();
    private ArcadeWorld2D world;

    @BeforeEach
    void setUp() {
        fixed = Engine.current().time().fixedDeltaTime();
        world = new ArcadeWorld2D().setClock(clock);
    }

    // So many ticks of the clock at this scale, a step() at each: the steps run
    private long run(ArcadeWorld2D target, int ticks, float scale) {
        long before = target.stepCount();
        for (int i = 0; i < ticks; ++i) {
            clock.tick(fixed * scale);
            target.step();
        }
        return target.stepCount() - before;
    }

    @Test
    void aWorldFollowsTheTimeOfTheGameOfItsEngineByDefault() {
        assertSame(Engine.current().time().game(), new ArcadeWorld2D("other").clock());
        assertThrows(NullPointerException.class, () -> world.setClock(null));
    }

    @Test
    void oneStepPerTickAtTheNormalSpeed() {
        assertEquals(60, run(world, 60, 1));
    }

    @Test
    void theScaleChangesTheNumberOfSteps() {
        assertEquals(30, run(world, 60, 0.5f));
        assertEquals(120, run(world, 60, 2));
        assertEquals(15, run(world, 60, 0.25f));
    }

    @Test
    void noStepWhileTheClockDoesNotMove() {
        clock.setPaused(true);
        assertEquals(0, run(world, 10, 1));
        assertFalse(world.willStep());
        assertEquals(0, world.stepsDue());
        clock.setPaused(false);
        assertEquals(10, run(world, 10, 1));
    }

    // The ticks of the machine are never exactly equal: a short tick then a long one still give one step each
    @Test
    void theJitterOfTheTicksStillGivesOneStepPerTick() {
        for (int i = 0; i < 60; ++i) {
            clock.tick(fixed * (i % 2 == 0 ? 0.9f : 1.1f));
            assertEquals(1, world.stepsDue(), "tick " + i);
            world.step();
        }
    }

    // After a hitch, the cap of the delta of the game (4 ticks by default)
    @Test
    void atMostTheCapPerTick() {
        int max = Math.round(Engine.current().time().maxGameDelta() / fixed);
        clock.tick(fixed * 10);
        assertEquals(max, world.stepsDue());
        world.step();
        clock.tick(fixed);
        assertEquals(1, world.stepsDue(), "the rest is dropped");
    }

    @Test
    void theStepsDueAreReadAsOftenAsNeededThenRunOnce() {
        clock.tick(fixed * 2);
        assertTrue(world.willStep());
        assertEquals(2, world.stepsDue());
        assertEquals(2, world.stepsDue(), "the same tick");
        world.step();
        assertEquals(2, world.stepCount());
        assertEquals(0, world.stepsDue(), "run");
        // willStep tells the steps not run yet: read before step(), false once they ran
        assertFalse(world.willStep());
        world.step();
        assertEquals(2, world.stepCount(), "once per tick");
    }

    // The steps are the same whatever the scale: only how many per tick changes
    @Test
    void theSamePathAtEveryScale() {
        List<Integer> normal = fall(60, 1);
        assertEquals(normal, fall(120, 0.5f));
        assertEquals(normal, fall(30, 2));
    }

    private List<Integer> fall(int ticks, float scale) {
        ArcadeWorld2D falling = new ArcadeWorld2D("falling").setGravity(0, 600).setGrid(ArcadeWorld2DTest.room());
        ArcadeBody body = falling.createActor(40, 20, 8, 8).setVelocity(90, -120);
        falling.setClock(clock);
        List<Integer> path = new ArrayList<>();
        long recorded = 0;
        for (int i = 0; i < ticks; ++i) {
            clock.tick(fixed * scale);
            falling.step();
            if (falling.stepCount() % 10 == 0 && falling.stepCount() != recorded) {
                recorded = falling.stepCount();
                path.add(body.pixelX());
                path.add(body.pixelY());
            }
        }
        // The last position, whatever the scale
        path.add(body.pixelX());
        path.add(body.pixelY());
        path.add((int) falling.stepCount());
        falling.unregister();
        return path;
    }
}
