package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.utils.ELogLevel;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/*
 * The waits of a script by the name of a method (declared/scripts/wait/waiter.lua): due in the time of the world, run
 * before the update of the entity, one per method (a new one replaces the old), cancelled, at least one tick, lost
 * when the entity leaves its world unless saved with its state, a method not defined refused at the line, no allocation
 * per tick.
 */
@ExtendWith(BareEngineExtension.class)
class ScriptWaitsTest {
    // Exact in binary: the sums of the ticks are exact
    private static final float TICK = 0.25f;

    private ScriptedWorldFixture fixture;
    private EntityWorld world;

    @BeforeEach
    void setUp() throws InterruptedException {
        fixture = new ScriptedWorldFixture("declared", registry -> { });
        world = fixture.world;
    }

    @AfterEach
    void tearDown() {
        fixture.close();
    }

    private Entity waiter() {
        return fixture.scripted("wait/waiter", 0, 0, 8, 8, MapProperties.EMPTY);
    }

    private void call(Entity entity, String function, Object... arguments) {
        IScriptCall call = fixture.call(entity, function);
        for (Object argument : arguments) {
            if (argument instanceof Double)
                call.arg((Double) argument);
            else
                call.arg((String) argument);
        }
        assertTrue(call.invoke(), fixture.errors());
    }

    private long count(Entity entity) {
        IScriptCall call = fixture.call(entity, "count");
        assertTrue(call.invoke(1), fixture.errors());
        return call.integer(0);
    }

    private String history(Entity entity) {
        IScriptCall call = fixture.call(entity, "history");
        assertTrue(call.invoke(1), fixture.errors());
        return call.string(0);
    }

    @Test
    void dueInTheTimeOfTheWorldBeforeTheUpdate() {
        Entity waiter = waiter();
        call(waiter, "wait", 0.5);
        world.update(TICK);
        assertEquals(0, count(waiter));
        world.update(TICK);
        assertEquals(1, count(waiter));
        assertEquals("uru", history(waiter), "before the update of its tick");
        world.update(TICK);
        assertEquals(1, count(waiter), "once");
    }

    @Test
    void everyCallsAtASteadyRhythmUntilItIsCancelled() {
        Entity waiter = waiter();
        call(waiter, "repeatEvery", 0.375);
        for (int i = 0; i < 6; ++i)
            world.update(TICK);
        assertEquals("ururuururu", history(waiter), "due at 0.375, 0.75, 1.125 and 1.5 s: no drift");
        world.update(1);
        assertEquals(6, count(waiter), "a long tick: once per period passed (1.875 and 2.25 s)");

        call(waiter, "cancelRing");
        world.update(1);
        assertEquals(6, count(waiter));

        // A wait of the same method replaces the period
        call(waiter, "repeatEvery", 0.25);
        call(waiter, "wait", 0.25);
        world.update(1);
        world.update(1);
        assertEquals(7, count(waiter));

        ScriptComponent script = waiter.component(ScriptComponent.class);
        assertThrows(IllegalArgumentException.class, () -> script.every(0, "ring"));
        assertThrows(IllegalArgumentException.class, () -> script.every(1, "nothing"));
    }

    private double left(Entity entity, String method) {
        IScriptCall call = fixture.call(entity, "left").arg(method);
        assertTrue(call.invoke(1), fixture.errors());
        return call.number(0);
    }

    private static Entity ofTheMap() {
        Entity entity = new Entity("waiter").setBox(0, 0, 8, 8);
        entity.setId(new EntityId("room", 1), null);
        entity.add(new ScriptComponent("wait/waiter", MapProperties.EMPTY));
        return entity;
    }

    // Written then read, as a game saved then loaded
    private void saveAndLoad() {
        world.setStates(EntityStates.FromJson(new JSONObject(world.states().toJson().toString())));
    }

    @Test
    void aSavedWaitGoesOnInTheNextVisitAndInTheGameLoaded() {
        Entity waiter = ofTheMap();
        world.add(waiter);
        call(waiter, "waitSaved", 1.0);
        world.update(TICK);
        assertEquals(0.75, left(waiter, "ring"));
        assertTrue(world.states().has(waiter.id()));

        // Its room left, the time stops; visited again, it goes on
        world.remove(waiter);
        world.update(5);
        waiter = ofTheMap();
        world.add(waiter);
        assertEquals(0.75, left(waiter, "ring"));
        world.update(TICK);

        world.remove(waiter);
        saveAndLoad();
        waiter = ofTheMap();
        world.add(waiter);
        world.update(TICK);
        assertEquals(0, count(waiter));
        world.update(TICK);
        assertEquals(1, count(waiter), "a second in all");
        assertEquals(-1, left(waiter, "ring"));
        assertFalse(world.states().has(waiter.id()), "over: nothing left to save");
    }

    @Test
    void aSavedPeriodGoesOnFromWhereItWas() {
        Entity waiter = ofTheMap();
        world.add(waiter);
        ScriptComponent script = waiter.component(ScriptComponent.class);
        script.every(0.5, "ring", true);
        for (int i = 0; i < 3; ++i)
            world.update(TICK);
        assertEquals(1, count(waiter));
        world.remove(waiter);
        saveAndLoad();
        waiter = ofTheMap();
        world.add(waiter);
        world.update(TICK);
        assertEquals(1, count(waiter), "half of its period was passed");
        world.update(TICK);
        world.update(TICK);
        assertEquals(2, count(waiter));
    }

    @Test
    void aWaitNoLongerSavedLeavesTheStore() {
        Entity waiter = ofTheMap();
        world.add(waiter);
        call(waiter, "waitSaved", 1.0);
        call(waiter, "wait", 1.0);
        assertFalse(world.states().has(waiter.id()), "replaced by a wait that is not saved");
        call(waiter, "waitSaved", 1.0);
        call(waiter, "cancelRing");
        assertFalse(world.states().has(waiter.id()), "cancelled");

        call(waiter, "waitSaved", 1.0);
        EntityId other = new EntityId("other", 1);
        world.states().renameMap("room", "other");
        assertTrue(world.states().has(other));
        world.states().move(other, waiter.id());
        assertTrue(world.states().has(waiter.id()));
        world.states().resetMap("room");
        assertFalse(world.states().has(waiter.id()));
        call(waiter, "waitSaved", 1.0);
        world.states().setRemovedForGood(waiter.id(), true);
        assertFalse(world.states().toJson().toString().contains("ring"));
    }

    // Asked before it is awake: the one its last visit left does not come back later
    @Test
    void aWaitNotSavedReplacesTheOneOfTheLastVisit() {
        Entity waiter = ofTheMap();
        world.add(waiter);
        call(waiter, "waitSaved", 3.0);
        world.remove(waiter);
        waiter = ofTheMap();
        waiter.add(new EntityComponent() {
            @Override
            protected void onAdded(Entity entity) {
                entity.component(ScriptComponent.class).after(1, "ring");
            }
        });
        world.add(waiter);
        assertEquals(1, left(waiter, "ring"));
        assertFalse(world.states().has(waiter.id()));
    }

    @Test
    void aWaitAskedWhileLeavingForGoodIsNotKept() {
        Entity waiter = ofTheMap();
        world.add(waiter);
        world.states().setRemovedForGood(waiter.id(), true);
        call(waiter, "waitSaved", 1.0);
        assertFalse(world.states().toJson().toString().contains("ring"));
    }

    // A game saved before its script changed; an entity made by the code, whose state nothing keeps
    @Test
    void aFunctionGoneIsForgottenAndAnEntityWithoutIdentifierIsRefused() {
        world.setStates(EntityStates.FromJson(new JSONObject("{\"maps\": {}, \"tiles\": {}, \"entities\": "
                + "{\"room#1\": {\"values\": {}, \"waits\": {\"gone\": {\"left\": 1}}}}}")));
        Entity waiter = ofTheMap();
        world.add(waiter);
        assertTrue(fixture.messages(ELogLevel.WARNING).stream().anyMatch(line -> line.contains("'gone'")));
        assertFalse(world.states().has(waiter.id()));

        ScriptComponent script = waiter().component(ScriptComponent.class);
        assertThrows(IllegalStateException.class, () -> script.after(1, "ring", true));
        assertEquals(-1, script.waitLeft("ring"));
    }

    @Test
    void aNewWaitReplacesTheOldAndCancelStopsIt() {
        Entity waiter = waiter();
        call(waiter, "wait", 0.25);
        call(waiter, "wait", 0.75);
        world.update(TICK);
        world.update(TICK);
        assertEquals(0, count(waiter), "the first one replaced");
        world.update(TICK);
        assertEquals(1, count(waiter));

        call(waiter, "wait", 0.25);
        IScriptCall stop = fixture.call(waiter, "stop");
        assertTrue(stop.invoke(1), fixture.errors());
        assertTrue(stop.bool(0));
        IScriptCall again = fixture.call(waiter, "stop");
        assertTrue(again.invoke(1));
        assertFalse(again.bool(0), "nothing waits");
        world.update(TICK);
        assertEquals(1, count(waiter));
    }

    @Test
    void atLeastOneTickEvenForAMethodThatWaitsAgain() {
        Entity waiter = waiter();
        call(waiter, "wait", 0.0);
        assertEquals(0, count(waiter), "not at once");
        world.update(TICK);
        assertEquals(1, count(waiter));

        call(waiter, "wait", 0.0, "again");
        world.update(TICK);
        world.update(TICK);
        assertEquals(3, count(waiter), "once per tick");
    }

    @Test
    void lostWhenTheEntityLeavesItsWorld() {
        Entity waiter = waiter();
        call(waiter, "wait", 0.25);
        world.remove(waiter);
        world.add(waiter);
        world.update(TICK);
        world.update(TICK);
        assertEquals(0, count(waiter));
    }

    // A wait asked in onRemoved is lost with the others
    @Test
    void aWaitAskedWhileLeavingIsLost() {
        Entity waiter = waiter();
        call(waiter, "armWhenRemoved");
        world.remove(waiter);
        world.add(waiter);
        world.update(TICK);
        world.update(TICK);
        assertEquals(0, count(waiter), fixture.errors());
    }

    // A method that cancels a wait before it in the table: the wait after it, due too, still runs in this update
    @Test
    void aCancelDuringTheWaitsSkipsNone() {
        Entity waiter = waiter();
        call(waiter, "wait", 10.0);
        call(waiter, "wait", 0.0, "cancelRing");
        call(waiter, "wait", 0.0, "mark");
        world.update(TICK);
        IScriptCall marked = fixture.call(waiter, "isMarked");
        assertTrue(marked.invoke(1), fixture.errors());
        assertTrue(marked.bool(0), "run in the same update");
        world.update(10);
        assertEquals(0, count(waiter), "cancelled");
    }

    @Test
    void refusedAtTheLine() {
        Entity waiter = waiter();
        assertFalse(fixture.call(waiter, "waitUnknown").invoke());
        assertFalse(fixture.call(waiter, "waitNegative").invoke());
        List<String> errors = fixture.messages(ELogLevel.ERROR);
        assertTrue(errors.stream().anyMatch(line -> line.contains("waiter.lua:44: self:after: the script defines "
                + "no function 'nothing'")), errors.toString());
        assertTrue(errors.stream().anyMatch(line -> line.contains("waiter.lua:48: self:after: 0 seconds or more")),
                errors.toString());
        assertFalse(waiter.component(ScriptComponent.class).isDisabled(), "an error of a function of the game");
    }

    @Test
    void noAllocationPerTick() {
        for (int i = 0; i < 20; ++i)
            call(waiter(), "wait", 0.0, "again");
        for (int i = 0; i < 100; ++i)
            world.update(TICK);
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i)
                world.update(TICK);
        }, 500);
    }

    // 50 ticks of 0.02f are 0.99999998 seconds
    @Test
    void aRoundTimeEndsAtItsLastTick() {
        Entity waiter = waiter();
        call(waiter, "wait", 1.0);
        for (int i = 0; i < 49; ++i)
            world.update(0.02f);
        assertEquals(0, count(waiter));
        world.update(0.02f);
        assertEquals(1, count(waiter));
    }
}
