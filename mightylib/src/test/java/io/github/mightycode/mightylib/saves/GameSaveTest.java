package io.github.mightycode.mightylib.saves;

import io.github.mightycode.mightylib.entities.EntityId;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

// The content of a save, its JSON, and what is taken for a damaged file
class GameSaveTest {
    private static final String EMPTY = "{\"format\": 1, \"summary\": {}, "
            + "\"states\": {\"maps\": {}, \"entities\": {}}, \"sections\": {}}";

    private static GameSave reread(GameSave save) {
        return GameSave.FromJson(new JSONObject(save.toJson().toString()));
    }

    private static boolean isDamaged(String content) {
        try {
            SaveFormat.CHECK.check(content.getBytes(StandardCharsets.UTF_8));
            return false;
        } catch (RuntimeException e) {
            assertNotNull(e.getMessage(), content);
            return true;
        }
    }

    private static String withSection(String section) {
        return EMPTY.replace("\"sections\": {}", "\"sections\": " + section);
    }

    @Test
    void roundTrip() {
        GameSave save = new GameSave();
        save.states().of(new EntityId("room", 1)).setBool("on", true);
        save.states().setRemovedForGood(new EntityId("room", 2), true);
        save.section("mygame").values().setInt("coins", 12).setLong("seed", 5_000_000_000L).setFloat("x", 2f);

        GameSave read = reread(save);
        assertTrue(read.states().of(new EntityId("room", 1)).getBool("on", false));
        assertTrue(read.states().isRemovedForGood(new EntityId("room", 2)));
        SaveSection section = read.section("mygame");
        assertEquals(1, section.version());
        assertEquals(12, section.values().getInt("coins", 0));
        assertEquals(5_000_000_000L, section.values().getLong("seed", 0));
        assertEquals(2f, section.values().getFloat("x", 0));
        assertTrue(save.toJson().similar(read.toJson()));
        assertFalse(isDamaged(save.toJson().toString(2)));
    }

    @Test
    void aNewGameIsEmpty() {
        GameSave read = reread(new GameSave());
        assertTrue(read.sections().isEmpty());
        assertTrue(read.states().entities().isEmpty());
        assertEquals(Set.of("format", "summary", "states", "sections"), new GameSave().toJson().keySet());
    }

    @Test
    void theSectionOfAModThatIsGoneIsKeptWithItsVersion() {
        GameSave read = GameSave.FromJson(new JSONObject(withSection(
                "{\"old.mod\": {\"version\": 4, \"values\": {\"a\": \"b\"}}, \"other\": {\"version\": 2, \"values\": {}}}")));
        assertEquals(4, read.section("old.mod").version());
        JSONObject sections = reread(read).toJson().getJSONObject("sections");
        assertEquals("b", sections.getJSONObject("old.mod").getJSONObject("values").getString("a"));
        assertEquals(4, sections.getJSONObject("old.mod").getInt("version"));
        assertEquals(2, sections.getJSONObject("other").getInt("version"));
    }

    @Test
    void theNameOfASectionIsANamespace() {
        GameSave save = new GameSave();
        assertSame(save.section("my_game-2.x"), save.section("my_game-2.x"));
        for (String name : new String[]{null, "", "My", "a b", "a/b", "a:b"})
            assertThrows(IllegalArgumentException.class, () -> save.section(name));
        assertEquals(Set.of("my_game-2.x"), save.sections().keySet());
    }

    @Test
    void whatIsNotASaveIsDamaged() {
        assertFalse(isDamaged(EMPTY));
        for (String content : List.of("", "{", "[]", "{}", EMPTY + " x", EMPTY.replace("1", "0"), EMPTY.replace("1", "-1"),
                EMPTY.replace("1", "\"1\""), EMPTY.replace("1", "1.5"), EMPTY.replace("1", "null"),
                EMPTY.replace("\"states\"", "\"state\""), EMPTY.replace("\"sections\"", "\"section\""),
                EMPTY.replace("\"summary\": {}", "\"summary\": 1"),
                EMPTY.replace("\"maps\": {}", "\"maps\": 1"), EMPTY.replace("\"maps\"", "\"map\""),
                EMPTY.replace("\"entities\"", "\"entity\""),
                withSection("{\"a\": 1}"), withSection("{\"A\": {\"version\": 1, \"values\": {}}}"),
                withSection("{\"a\": {\"values\": {}}}"), withSection("{\"a\": {\"version\": 0, \"values\": {}}}"),
                withSection("{\"a\": {\"version\": 1}}"),
                withSection("{\"a\": {\"version\": 1, \"values\": {\"list\": []}}}")))
            assertTrue(isDamaged(content), content);
    }

    // Its layout is unknown: only its number is looked at
    @Test
    void aSaveOfALaterFormatIsWholeButNotRead() {
        for (String content : List.of("{\"format\": 2}", "{\"format\": 5000000000, \"states\": 1}")) {
            assertFalse(isDamaged(content), content);
            assertThrows(IllegalArgumentException.class, () -> GameSave.FromJson(new JSONObject(content)));
        }
    }
}
