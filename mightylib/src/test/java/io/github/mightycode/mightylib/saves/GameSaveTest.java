package io.github.mightycode.mightylib.saves;

import io.github.mightycode.mightylib.entities.EntityId;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

// The content of a save, its JSON, and what is taken for a damaged file
class GameSaveTest {
    private static final String EMPTY = "{\"format\": 1, \"summary\": {}, "
            + "\"states\": {\"maps\": {}, \"tiles\": {}, \"entities\": {}}, \"sections\": {}}";

    private static final String SECTION = "{\"a\": {\"version\": 1, \"values\": {}, \"objects\": {}}}";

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
                "{\"old.mod\": {\"version\": 4, \"values\": {\"a\": \"b\"}, \"objects\": {\"bag\": {\"items\": [1, null, 2.5]}}}, "
                        + "\"other\": {\"version\": 2, \"values\": {}, \"objects\": {}}}")));
        assertEquals(4, read.section("old.mod").version());
        JSONObject sections = reread(read).toJson().getJSONObject("sections");
        assertEquals("b", sections.getJSONObject("old.mod").getJSONObject("values").getString("a"));
        assertEquals(4, sections.getJSONObject("old.mod").getInt("version"));
        assertTrue(new JSONObject("{\"bag\": {\"items\": [1, null, 2.5]}}")
                .similar(sections.getJSONObject("old.mod").getJSONObject("objects")));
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
                EMPTY.replace("\"summary\"", "\"resume\""),
                EMPTY.replace("\"maps\": {}", "\"maps\": 1"), EMPTY.replace("\"maps\"", "\"map\""),
                EMPTY.replace("\"entities\"", "\"entity\""),
                EMPTY.replace("\"tiles\"", "\"tile\""), EMPTY.replace("\"tiles\": {}", "\"tiles\": {\"room\": {}}"),
                withSection("{\"a\": 1}"), withSection(SECTION.replace("\"a\"", "\"A\"")),
                withSection(SECTION.replace("\"version\": 1, ", "")), withSection(SECTION.replace("1", "0")),
                withSection(SECTION.replace("\"values\": {}, ", "")),
                withSection(SECTION.replace("\"values\": {}", "\"values\": {\"list\": []}")),
                withSection(SECTION.replace(", \"objects\": {}", "")),
                withSection(SECTION.replace("\"objects\": {}", "\"objects\": []")),
                withSection(SECTION.replace("\"objects\": {}", "\"objects\": {\"bag\": [1]}")),
                withSection(SECTION.replace("\"objects\": {}", "\"objects\": {\"Bag\": {}}"))))
            assertTrue(isDamaged(content), content);
        assertFalse(isDamaged(withSection(SECTION)));
    }

    // Its layout is unknown: only its number is looked at
    @Test
    void aSaveOfALaterFormatIsWholeButNotRead() {
        for (String content : List.of("{\"format\": 2}", "{\"format\": 5000000000, \"states\": 1}")) {
            assertFalse(isDamaged(content), content);
            assertThrows(IllegalArgumentException.class, () -> GameSave.FromJson(new JSONObject(content)));
        }
    }

    // ---- Objects ----

    private static final SavedObject<Bag> BAG = SavedObject.of("mygame:bag", Bag::new, Bag::FromJson, Bag::toJson);

    @Test
    void anObjectIsTheSameOneUntilItIsReplaced() {
        GameSave save = new GameSave();
        Bag bag = save.get(BAG);
        assertSame(bag, save.get(BAG));
        bag.items.add("key");
        // Written as it is now, nothing to call
        Bag read = reread(save).get(BAG);
        assertEquals(List.of("key"), read.items);

        Bag other = new Bag();
        assertSame(save, save.set(BAG, other));
        assertSame(other, save.get(BAG));
        assertEquals(List.of(), reread(save).get(BAG).items);
        assertThrows(NullPointerException.class, () -> save.set(BAG, null));
    }

    @Test
    void anObjectOfTheFileIsReplacedBeforeItIsRead() {
        GameSave save = new GameSave();
        save.get(BAG).items.add("key");
        GameSave read = reread(save);
        read.set(BAG, new Bag());
        assertEquals(List.of(), reread(read).get(BAG).items);
    }

    @Test
    void anObjectNothingAsksIsKept() {
        GameSave save = new GameSave();
        save.get(BAG).items.add("key");
        GameSave twice = reread(reread(save));
        assertTrue(save.toJson().similar(twice.toJson()));
        assertEquals(List.of("key"), twice.get(BAG).items);
        assertTrue(reread(save).toString().contains("mygame"), "its sections");
        assertTrue(reread(save).section("mygame").toString().contains("bag"));
    }

    @Test
    void anObjectIsLookedForWithoutBeingMade() {
        GameSave save = new GameSave();
        assertFalse(save.has(BAG));
        assertTrue(save.sections().isEmpty(), "not even its section");
        assertFalse(save.has(BAG), "the question makes nothing");

        save.get(BAG).items.add("key");
        assertTrue(save.has(BAG));
        // In the file, not read yet
        GameSave read = reread(save);
        assertTrue(read.has(BAG));
        assertEquals(List.of("key"), read.get(BAG).items);
        assertTrue(read.has(BAG));
        assertFalse(read.has(SavedObject.of("mygame:map", Bag::new, Bag::FromJson, Bag::toJson)));

        SavedObject<Bag> other = SavedObject.of("mygame:bag", Bag::new, Bag::FromJson, Bag::toJson);
        assertThrows(IllegalStateException.class, () -> read.has(other));
    }

    // The values of the first one may be of another class
    @Test
    void anotherConstantWithTheSameIdentifierIsRefused() {
        SavedObject<StringBuilder> other = SavedObject.of("mygame:bag", StringBuilder::new,
                json -> new StringBuilder(), text -> new JSONObject());
        GameSave save = new GameSave();
        Bag bag = save.get(BAG);
        assertThrows(IllegalStateException.class, () -> save.get(other));
        assertThrows(IllegalStateException.class, () -> save.set(other, new StringBuilder()));
        assertSame(bag, save.get(BAG));
    }

    @Test
    void theMistakesOfAnObjectNameIt() {
        for (String name : new String[]{null, "bag", "My:bag", "mygame:", "mygame:Bag"})
            assertThrows(IllegalArgumentException.class,
                    () -> SavedObject.of(name, Bag::new, Bag::FromJson, Bag::toJson), name);

        SavedObject<Bag> nothing = SavedObject.of("mygame:bag", () -> null, json -> null, bag -> null);
        GameSave empty = new GameSave();
        assertNames(() -> empty.get(nothing));
        GameSave full = new GameSave();
        full.get(BAG);
        assertNames(() -> reread(full).get(nothing));
        assertNames(() -> new GameSave().set(nothing, new Bag()).toJson());

        SavedObject<Bag> broken = SavedObject.of("mygame:bag", () -> {
            throw new IllegalArgumentException("broken on purpose (test)");
        }, json -> {
            throw new StackOverflowError("broken on purpose (test)");
        }, Bag::toJson);
        assertNames(() -> new GameSave().get(broken));
        assertNames(() -> reread(full).get(broken));
    }

    // An inventory that counts its quests, never asked before
    @Test
    void theWritingOfAnObjectMayAskForAnotherOne() {
        GameSave save = new GameSave();
        SavedObject<Bag> first = SavedObject.of("mygame:first", Bag::new, Bag::FromJson, bag -> {
            save.get(BAG);
            return bag.toJson();
        });
        save.get(first).items.add("key");
        save.get(SavedObject.of("mygame:last", Bag::new, Bag::FromJson, Bag::toJson));
        assertEquals(List.of("key"), reread(save).get(first).items);
    }

    private static void assertNames(Executable call) {
        String message = assertThrows(IllegalStateException.class, call).getMessage();
        assertTrue(message.contains("mygame:bag"), message);
    }
}
