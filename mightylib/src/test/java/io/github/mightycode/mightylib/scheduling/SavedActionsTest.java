package io.github.mightycode.mightylib.scheduling;

import io.github.mightycode.mightylib.scheduling.internal.SchedulingAccess;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

// The actions of a scheduler kept with their time left, in the save of a game
class SavedActionsTest {
    private final List<String> calls = new ArrayList<>();
    private SavedActions store = new SavedActions();
    private Scheduler scheduler = new Scheduler().keepIn(store);

    private SavedAction declare(String name) {
        return scheduler.saved(name, () -> calls.add(name));
    }

    // The game written then read, its owner made again
    private void saveAndLoad() {
        store = SavedActions.FromJson(new JSONObject(store.toJson().toString()));
        scheduler = new Scheduler().keepIn(store);
    }

    @Test
    void aWaitGoesOnOnceLoaded() {
        SavedAction shut = declare("shut");
        assertFalse(shut.isPending());
        assertEquals(0, shut.remaining());
        assertTrue(store.isEmpty());
        shut.after(3);
        scheduler.update(1);
        assertEquals(Set.of("shut"), store.names());

        saveAndLoad();
        shut = declare("shut");
        assertTrue(shut.isPending(), "right after its declaration");
        assertEquals(2, shut.remaining());
        scheduler.update(1.5f);
        assertEquals(List.of(), calls);
        scheduler.update(0.5f);
        assertEquals(List.of("shut"), calls);
        assertFalse(shut.isPending());
        assertTrue(store.isEmpty(), "done: nothing left to save");
    }

    @Test
    void aPeriodGoesOnFromWhereItWas() {
        declare("rain").every(2);
        scheduler.update(3);
        assertEquals(1, calls.size());
        saveAndLoad();
        declare("rain");
        scheduler.update(1);
        assertEquals(2, calls.size(), "half of its period was passed");
        scheduler.update(4);
        assertEquals(4, calls.size());
    }

    @Test
    void aNewWaitReplacesTheOldAndCancelLeavesTheSave() {
        SavedAction shut = declare("shut");
        shut.every(1);
        shut.after(2);
        scheduler.update(1);
        assertEquals(List.of(), calls, "the period is over");
        assertThrows(IllegalArgumentException.class, () -> shut.after(-1));
        assertThrows(IllegalArgumentException.class, () -> shut.every(0));
        assertTrue(shut.isPending(), "a refused one changes nothing");
        assertTrue(shut.cancel());
        assertFalse(shut.cancel());
        assertTrue(store.toJson().isEmpty());

        shut.after(2);
        scheduler.cancelAll();
        assertTrue(store.isEmpty(), "asked by the game: not saved either");
    }

    // The owner of the scheduler stops, and starts again in the same game
    @Test
    void whatIsSavedWaitsForItsOwner() {
        declare("shut").after(3);
        scheduler.after(1, () -> calls.add("not saved"));
        scheduler.update(0.5f);
        SchedulingAccess.owned().leave(scheduler);
        assertEquals(0, scheduler.size());
        scheduler.update(10);
        assertEquals(List.of(), calls);
        assertEquals(2.5, store.toJson().getJSONObject("shut").getDouble("left"));
        SavedAction shut = declare("shut");
        assertEquals(2.5, shut.remaining());
        assertEquals(1, scheduler.size());
    }

    // In the hooks of its owner that leaves, the wait is no longer in its scheduler
    @Test
    void cancelledWhileItsOwnerLeaves() {
        SavedAction shut = declare("shut");
        shut.after(3);
        scheduler.update(1);
        SchedulingAccess.owned().leave(scheduler);
        assertTrue(shut.isPending(), "still in the save");
        assertEquals(2, shut.remaining());
        assertTrue(shut.cancel());
        assertFalse(shut.isPending());
        assertTrue(store.isEmpty());

        // The old one is nothing for the new one
        shut.after(3);
        SchedulingAccess.owned().leave(scheduler);
        SavedAction again = declare("shut");
        assertFalse(shut.cancel());
        assertTrue(again.isPending());
    }

    @Test
    void twoOfTheSameNameAreOne() {
        SavedAction first = declare("shut"), second = declare("shut");
        first.after(1);
        second.after(2);
        assertFalse(first.isPending());
        scheduler.update(2);
        assertEquals(1, calls.size());
    }

    // The save written by an action: what is due after it only
    @Test
    void writtenDuringACall() {
        List<JSONObject> written = new ArrayList<>();
        SavedAction once = scheduler.saved("once", () -> written.add(store.toJson()));
        SavedAction again = scheduler.saved("again", () -> written.add(store.toJson()));
        once.after(1);
        again.every(2);
        scheduler.update(1);
        scheduler.update(1);
        assertEquals(Set.of("again"), written.get(0).keySet());
        assertEquals(1, written.get(0).getJSONObject("again").getDouble("left"));
        assertEquals(2, written.get(1).getJSONObject("again").getDouble("left"));
        assertEquals(2, written.get(1).getJSONObject("again").getDouble("period"));
    }

    @Test
    void declaredAgainItIsCalledOnce() {
        declare("shut").after(1);
        SavedAction shut = declare("shut");
        assertEquals(1, shut.remaining());
        scheduler.update(1);
        assertEquals(1, calls.size());

        shut.after(1);
        store.clear();
        assertTrue(store.isEmpty());
        scheduler.update(1);
        assertEquals(2, calls.size(), "forgotten by the save only");
    }

    @Test
    void withoutPlaceToKeepThemRefused() {
        assertThrows(IllegalStateException.class, () -> new Scheduler().saved("shut", () -> {}));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"a\": 1}", "{\"a\": {}}", "{\"a\": {\"left\": -1}}",
            "{\"a\": {\"left\": 1, \"period\": -2}}", "{\"a\": {\"left\": 1, \"period\": 1e-9}}"})
    void notSavedActionsRefused(String json) {
        assertThrows(IllegalArgumentException.class, () -> SavedActions.FromJson(new JSONObject(json)));
    }
}
