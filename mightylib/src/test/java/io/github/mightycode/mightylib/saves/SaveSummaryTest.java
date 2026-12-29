package io.github.mightycode.mightylib.saves;

import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

// The summary of a save: its JSON, and what is left out of a file changed by hand without losing the save
class SaveSummaryTest {
    private static final Instant DATE = Instant.parse("2026-12-29T15:04:05Z");

    private static SaveSummary reread(SaveSummary summary) {
        return SaveSummary.FromJson(new JSONObject(summary.toJson().toString()));
    }

    // As a file that holds only this field has it
    private static SaveSummary with(String field) {
        return SaveSummary.FromJson(new JSONObject("{" + field + "}"));
    }

    @Test
    void roundTrip() {
        SaveSummary summary = new GameSave().summary().setDate(DATE).setGameVersion("1.2.0").setPlayTime(1234.56789012);
        summary.setSlot("slot1");
        summary.values("mygame").setString("room", "Cave").setInt("hearts", 3);
        summary.values("old.mod").setBool("hard", true);

        SaveSummary read = reread(summary);
        assertEquals(summary.id(), read.id());
        assertEquals("slot1", read.slot());
        assertEquals(DATE, read.date());
        assertEquals("1.2.0", read.gameVersion());
        assertEquals(1234.56789012, read.playTime());
        assertEquals("Cave", read.values("mygame").getString("room", ""));
        assertEquals(3, read.values("mygame").getInt("hearts", 0));
        assertTrue(read.values("old.mod").getBool("hard", false));
        assertNull(read.problem());
        assertTrue(summary.toJson().similar(read.toJson()));
    }

    @Test
    void whatIsNotKnownIsNotWritten() {
        SaveSummary summary = new GameSave().summary();
        assertNull(summary.slot());
        assertNull(summary.date());
        assertNull(summary.gameVersion());
        assertEquals(0, summary.playTime());
        // Asked, never filled
        summary.values("mygame");
        assertEquals(Set.of("id", "playTime"), summary.toJson().keySet());
        assertEquals(Set.of("id", "playTime"), summary.setDate(DATE).setGameVersion("1").setDate(null)
                .setGameVersion(null).toJson().keySet());
    }

    // The first saves of the engine: a new identifier each time, two of them are never the same game
    @Test
    void anEmptySummaryIsRead() {
        SaveSummary read = with("");
        assertNull(read.problem());
        assertNull(read.date());
        assertNotNull(read.id());
        assertNotEquals(read.id(), with("").id());
    }

    @Test
    void whatIsWrongIsLeftOutAndNamed() {
        String[][] cases = {
                { "'id': 1", "id" }, { "'id': 'mine'", "id" }, { "'id': null", "id" },
                { "'slot': []", "slot" }, { "'slot': '../a'", "slot" }, { "'slot': 'con'", "slot" },
                { "'date': 12", "date" }, { "'date': 'yesterday'", "date" }, { "'date': '2026-12-29'", "date" },
                { "'version': 1.2", "version" },
                { "'playTime': '12'", "playTime" }, { "'playTime': -1", "playTime" }, { "'playTime': 1e999", "playTime" },
                { "'values': []", "values" }, { "'values': {'A b': {}}", "values.A b" },
                { "'values': {'mygame': 3}", "values.mygame" },
                { "'values': {'mygame': {'list': []}}", "values.mygame.list" },
                { "'values': {'mygame': {'a': null}}", "values.mygame.a" },
        };
        for (String[] each : cases) {
            SaveSummary read = with(each[0].replace('\'', '"'));
            assertEquals(each[1], read.problem(), each[0]);
            assertNull(read.slot());
            assertNull(read.date());
            assertNull(read.gameVersion());
            assertEquals(0, read.playTime());
            assertEquals(Set.of("id", "playTime"), read.toJson().keySet(), each[0]);
        }
    }

    @Test
    void theRestIsReadWithoutWhatIsWrong() {
        SaveSummary read = with("\"date\": 3, \"version\": \"1.2.0\", \"values\": {\"mygame\": {\"a\": [], \"b\": 2}}");
        assertEquals("1.2.0", read.gameVersion());
        assertEquals(2, read.values("mygame").getInt("b", 0));
        assertEquals("date, values.mygame.a", read.problem());
    }

    @Test
    void theMistakesOfTheGameAreRefused() {
        SaveSummary summary = new GameSave().summary().setPlayTime(5);
        for (double time : new double[]{ -0.001, Double.NaN, Double.POSITIVE_INFINITY })
            assertThrows(IllegalArgumentException.class, () -> summary.setPlayTime(time));
        assertEquals(5, summary.playTime());
        for (String name : new String[]{ null, "", "My", "a b" })
            assertThrows(IllegalArgumentException.class, () -> summary.values(name));
        assertSame(summary.values("mygame"), summary.values("mygame"));
    }
}
