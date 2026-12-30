package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.*;

// self:setAlwaysActive and self:isAlwaysActive: an entity out of the active area woken by its own onSignal, which
// moves its body to an exact place then sleeps again (active/lift of the declared scripts)
@ExtendWith(BareEngineExtension.class)
class ScriptAlwaysActiveTest {
    private static final float TICK = 1 / 60f;

    private ScriptedWorldFixture fixture;
    private EntityWorld world;
    private final ArcadeWorld2D physics = new ArcadeWorld2D();

    @BeforeEach
    void setUp() throws InterruptedException {
        fixture = new ScriptedWorldFixture("declared", registry -> { });
        world = fixture.world;
        world.setPhysics(physics);
        world.setActiveArea(0, 0, 100, 100);
    }

    @AfterEach
    void tearDown() {
        fixture.close();
    }

    // Far from the active area
    private Entity lift() {
        return fixture.scripted("active/lift", 1000, 1000, 16, 16, MapProperties.EMPTY);
    }

    private void tick() {
        physics.step(TICK);
        world.update(TICK);
    }

    private int updates(Entity lift) {
        IScriptCall call = fixture.call(lift, "count");
        assertTrue(call.invoke(1), fixture.errors());
        return (int) call.number(0);
    }

    private boolean always(Entity lift) {
        IScriptCall call = fixture.call(lift, "always");
        assertTrue(call.invoke(1), fixture.errors());
        return call.bool(0);
    }

    @Test
    void readAsTheCodeOfTheGameSetIt() {
        Entity lift = lift();
        assertFalse(always(lift));
        lift.setAlwaysActive(true);
        assertTrue(always(lift));
    }

    @Test
    void aScriptSetsTheSpeedOfItsTime() {
        Entity lift = lift();
        lift.setAlwaysActive(true);
        IScriptCall slow = fixture.call(lift, "slow").arg(0.5);
        assertTrue(slow.invoke(1), fixture.errors());
        assertEquals(0.5, slow.number(0));
        assertEquals(0.5f, lift.timeScale());
        assertEquals(0.5f, lift.component(ArcadeBodyComponent.class).body().timeScale(), "its body with it");

        IScriptCall stop = fixture.call(lift, "slow").arg(0.0);
        assertTrue(stop.invoke(1), fixture.errors());
        int before = updates(lift);
        tick();
        assertEquals(before, updates(lift), "stopped: no longer updated");
    }

    @Test
    void wokenByItsOwnSignalThenAsleepAgain() {
        Entity lift = lift();
        tick();
        assertEquals(0, updates(lift), "out of the active area");

        world.signals().send(lift, "go", 1300.0, null);
        tick();
        assertTrue(lift.isAlwaysActive(), "the signals reach the inactive entities: " + fixture.errors());
        assertEquals(0, updates(lift), "delivered after the updates of the tick");
        tick();
        assertEquals(1, updates(lift), "the next pass updates it");

        for (int i = 0; i < 600 && lift.isAlwaysActive(); ++i)
            tick();
        assertFalse(lift.isAlwaysActive(), "arrived");
        assertFalse(always(lift));
        int updates = updates(lift);
        tick();
        assertEquals(updates, updates(lift), "asleep");
        assertFalse(lift.isActive());
    }

    @Test
    void itsBodyStopsExactlyAtItsArrivalFarFromTheCamera() {
        Entity lift = lift();
        tick();
        world.signals().send(lift, "go", 1300.25, null);
        for (int i = 0; i < 600; ++i)
            tick();
        assertEquals(1300.25f, lift.y(), "ten seconds later, it did not go on: " + fixture.errors());
        assertEquals(1300.25f, lift.component(ArcadeBodyComponent.class).body().y() / physics.pixelsPerUnit());
        assertEquals(1000, lift.x());
    }
}
