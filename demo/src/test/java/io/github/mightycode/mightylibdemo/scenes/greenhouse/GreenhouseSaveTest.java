package io.github.mightycode.mightylibdemo.scenes.greenhouse;

import io.github.mightycode.mightylib.random.SeededRandom;
import io.github.mightycode.mightylib.saves.ESaveState;
import io.github.mightycode.mightylib.saves.GameSave;
import io.github.mightycode.mightylib.saves.GameSaves;
import io.github.mightycode.mightylib.saves.SaveResult;
import io.github.mightycode.mightylib.saves.SavedValues;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylibdemo.main.DemoTestConfig;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

// A greenhouse kept by its save, with the plugins of the demo and without window: cut and gone on with, refused, and the
// files of the versions before
class GreenhouseSaveTest {
    private static final float TICK = 1 / 70f;
    private static final String SLOT = "greenhouse-1";
    private static final List<Seed> SEEDS = SeedCatalog.OfTheGame().seeds();

    private TestEngine engine;
    private GameSaves saves;

    @BeforeEach
    void setUp() {
        engine = MightyTest.headless(new DemoTestConfig().get()).start();
        saves = engine.engine().saves();
    }

    @AfterEach
    void tearDown() { engine.close(); }

    private static SeedCatalog catalog() { return SeedCatalog.OfTheGame(); }

    private static GameSave newGame(String title) {
        GameSave save = new GameSave();
        GreenhouseGame.Name(save, title);
        return save;
    }

    // What a player does in a second, always the same: harvests, delivers, sells at times, plants a seed after the other
    private static void play(GreenhouseLevel level, int second) {
        for (int bed = 0; bed < 80; ++bed) {
            if (level.state(bed) == EBedState.RIPE || (level.state(bed) == EBedState.WITHERED && bed % 3 == 0))
                level.act(bed);
        }
        for (Order order : List.copyOf(level.orders()))
            level.deliver(order);
        if (second % 30 == 29)
            level.sellStock();
        // Those of the game, whatever the mods add
        level.hold(SEEDS.get(second % SEEDS.size()));
        int free = 0;
        while (free < 80 && level.state(free) != EBedState.EMPTY)
            ++free;
        level.act(free);
        for (int tick = 0; tick < 70; ++tick)
            level.update(TICK);
    }

    private static String written(GreenhouseLevel level, GameSave save) {
        GreenhouseGame.Keep(save, level);
        return WrittenGame.Json(save).toString(2);
    }

    private GameSave read(String text) {
        SaveResult result = engine.readSave(text);
        assertEquals(ESaveState.VALID, result.state(), result::toString);
        return result.save();
    }

    private SaveResult load() {
        return engine.supply(() -> {
            try {
                return saves.load(SLOT);
            } catch (IOException e) {
                throw new AssertionError(e);
            }
        });
    }

    // ---- Cut and gone on with ----

    @Test
    void aSeasonCutByAReadingIsTheSame() {
        GameSave whole = newGame("Whole"), cut = newGame("Cut");
        GreenhouseLevel one = GreenhouseGame.Open(whole, catalog(), new SeededRandom(5));
        GreenhouseLevel other = GreenhouseGame.Open(cut, catalog(), new SeededRandom(5));
        assertEquals(0, one.season());
        for (int season = 1; season <= 2; ++season) {
            one.start(90);
            other.start(90);
            for (int second = 0; second < 90; ++second) {
                play(one, second);
                play(other, second);
                if (second % 13 == 12) {
                    cut = read(written(other, cut));
                    // The draws given are for a new game only
                    other = GreenhouseGame.Open(cut, catalog(), new SeededRandom(99));
                }
                assertEquals(one.trace(), other.trace(), "second " + second);
            }
            assertEquals(EGreenhousePhase.RESULT, other.phase());
            assertEquals(season, other.season());
            assertEquals(one.arrived(), other.arrived());
            assertEquals(one.delivered(), other.delivered());
        }
        assertTrue(one.delivered() > 0, "the test itself");
        assertEquals("Cut", GreenhouseGame.Title(cut));
    }

    @Test
    void twoGamesHaveTheirOwnDraws() {
        SeededRandom draws = new SeededRandom(5);
        GreenhouseLevel one = GreenhouseGame.Open(newGame("One"), catalog(), draws);
        GreenhouseLevel other = GreenhouseGame.Open(newGame("Other"), catalog(), draws);
        for (GreenhouseLevel level : List.of(one, other)) {
            level.start(60);
            level.update(20);
        }
        assertNotEquals(one.orders().toString(), other.orders().toString());
    }

    // The stock is the object of the save, changed by the rules; the season is given to it
    @Test
    void theStockIsWrittenAsItIs() {
        GameSave save = newGame("Stock");
        GreenhouseLevel level = GreenhouseGame.Open(save, catalog(), new SeededRandom(5));
        level.start(60);
        level.act(0);
        level.update(Seed.LETTUCE.growth());
        level.act(0);
        assertEquals(1, read(WrittenGame.Json(save).toString()).get(GreenhouseStock.SAVED).count(Seed.LETTUCE));
        assertFalse(read(WrittenGame.Json(save).toString()).get(GreenhouseState.SAVED).isStarted(), "not kept yet");
    }

    // ---- What a menu sees ----

    @Test
    void theSummaryTellsTheGame() throws IOException {
        engine.supply(() -> {
            GameSave save = saves.create(SLOT);
            assertFalse(GreenhouseGame.IsOne(save), "nothing says so yet");
            GreenhouseGame.Name(save, "My greenhouse");
            GreenhouseLevel level = GreenhouseGame.Open(save, catalog(), new SeededRandom(5));
            level.start(60);
            GreenhouseGame.Keep(save, level);
            return saves.write();
        }).join();
        assertTrue(GreenhouseGame.IsOne(saves.read(SLOT).save()));
        SavedValues shown = saves.readSummary(SLOT).summary().values(GreenhouseGame.NAMESPACE);
        assertEquals("My greenhouse", shown.getString(GreenhouseGame.TITLE, ""));
        assertEquals(1, shown.getInt(GreenhouseGame.SEASON, 0));
        assertEquals(GreenhouseLevel.START_COINS, shown.getInt(GreenhouseGame.COINS, 0));
    }

    @Test
    void theSaveOfAnotherGameIsNotAGreenhouse() {
        GameSave other = engine.supply(() -> saves.create("java-platformer"));
        assertFalse(GreenhouseGame.IsOne(other));
    }

    // ---- Refused ----

    // A season with a plant, an order and a stock
    private static JSONObject valid() {
        GameSave save = newGame("Valid");
        GreenhouseLevel level = GreenhouseGame.Open(save, catalog(), new SeededRandom(5));
        level.start(60);
        level.act(0);
        level.update(9);
        level.act(0);
        level.act(1);
        GreenhouseGame.Keep(save, level);
        return WrittenGame.Json(save);
    }

    private void refused(String why, Consumer<JSONObject> change) throws IOException {
        JSONObject json = new JSONObject(valid().toString());
        change.accept(json.getJSONObject("sections").getJSONObject(GreenhouseGame.NAMESPACE).getJSONObject("objects"));
        String text = json.toString();
        engine.engine().playerData().write("saves/" + SLOT + ".json", text).join();
        SaveResult result = load();
        assertEquals(ESaveState.FAILED, result.state(), why);
        assertEquals(GreenhouseGame.NAMESPACE, result.namespace(), why);
        assertFalse(saves.hasCurrent());
        assertEquals(text, engine.engine().playerData().readString("saves/" + SLOT + ".json").orElseThrow(), why);
    }

    private void refusedSeason(String why, Consumer<JSONObject> change) throws IOException {
        refused(why, objects -> change.accept(objects.getJSONObject("season")));
    }

    @Test
    void aSeasonTheRulesCannotHaveMadeIsRefused() throws IOException {
        assertTrue(engine.readSave(valid().toString()).hasSave(), "the test itself");
        engine.expectProblem(ELogLevel.ERROR, "can't be read, its file stays as it is");
        refusedSeason("out of the grid", json -> plant(json).put("bed", GreenhouseLevel.BEDS));
        refusedSeason("below the grid", json -> plant(json).put("bed", -1));
        refusedSeason("half a bed", json -> plant(json).put("bed", 1.5));
        refusedSeason("a text for a number", json -> plant(json).put("bed", "1"));
        refusedSeason("two plants", json -> json.getJSONArray("beds").put(new JSONObject(plant(json).toString())));
        refusedSeason("planted later", json -> plant(json).put("at", 50));
        refusedSeason("not finite", json -> json.put("time", new BigDecimal("1e999")));
        refusedSeason("after the end", json -> json.put("time", 61));
        refusedSeason("an order for ever late", json -> json.put("nextOrder", -1e300));
        refusedSeason("not an identifier", json -> plant(json).put("seed", "LETTUCE"));
        refusedSeason("a hand that is none", json -> json.put("hand", 3));
        refusedSeason("nothing ordered", json -> json.getJSONArray("orders").getJSONObject(0).put("count", 0));
        refusedSeason("too many orders", json -> {
            JSONArray orders = json.getJSONArray("orders");
            while (orders.length() <= GreenhouseLevel.MAX_ORDERS)
                orders.put(new JSONObject(orders.getJSONObject(0).toString()));
        });
        refusedSeason("a debt", json -> json.put("coins", -1));
        refusedSeason("without draws", json -> json.remove("random"));
        refused("a stock below zero", objects -> objects.getJSONObject("stock").put("greenhouse:lettuce", -1));
        refused("a stock of nothing", objects -> objects.getJSONObject("stock").put("BASIL", 1));
    }

    private static JSONObject plant(JSONObject season) { return season.getJSONArray("beds").getJSONObject(0); }

    // ---- Files of the versions before ----

    // Written by the version 1 of the plugin, never changed since: the names of an enum for the seeds
    private static String version1() throws IOException {
        return Files.readString(Paths.get("src/test/resources/saves/greenhouse-v1.json"));
    }

    private void assertReadBack(SaveResult result) {
        assertEquals(ESaveState.VALID, result.state(), result::toString);
        assertEquals(GreenhouseGame.VERSION, result.save().section(GreenhouseGame.NAMESPACE).version());
    }

    // The first write over it keeps the file as it was
    @Test
    void theOriginalOfTheVersion1IsKept() throws IOException {
        engine.engine().playerData().write("saves/" + SLOT + ".json", version1()).join();
        assertReadBack(load());
        assertFalse(saves.hasOriginal(SLOT));
        engine.supply(saves::write).join();
        assertTrue(saves.hasOriginal(SLOT));
        assertEquals(version1(), engine.engine().playerData().readString("saves/" + SLOT + ".before-update.json")
                .orElseThrow());
        assertReadBack(saves.read(SLOT));
        assertEquals(List.of(), saves.read(SLOT).missingPlugins());
    }

    @Test
    void aSeedTheVersion1NeverHadIsRefused() throws IOException {
        engine.expectProblem(ELogLevel.ERROR, "The conversion of the section greenhouse from the version 1");
        SaveResult result = engine.readSave(version1().replace("\"PUMPKIN\"", "\"BASIL\""));
        assertEquals(ESaveState.FAILED, result.state());
        assertEquals(GreenhouseGame.NAMESPACE, result.namespace());
    }

    // In the middle of its second season: every seed planted, one withered, two orders, three kinds in stock
    @Test
    void theFileOfTheVersion1IsRead() throws IOException {
        GameSave save = read(version1());
        assertEquals("Glass house", GreenhouseGame.Title(save));
        GreenhouseLevel level = GreenhouseGame.Open(save, catalog(), new SeededRandom(1));
        assertEquals(2, level.season());
        assertEquals(EGreenhousePhase.SEASON, level.phase());
        assertEquals(49, level.secondsLeft(), 0.001f);
        assertEquals(138, level.coins());
        assertEquals(9, level.arrived());
        assertEquals(4, level.delivered());
        assertEquals(Seed.CARROT, level.hand());
        assertEquals("{greenhouse:carrot=2, greenhouse:lettuce=3, greenhouse:tomato=2}", level.stock().toString());
        assertEquals("[4 greenhouse:pumpkin +113@150.3, 3 greenhouse:pumpkin +32@183.0]", level.orders().toString());
        assertEquals(17, GreenhouseLevel.BEDS - level.count(EBedState.EMPTY));
        assertEquals(Seed.LETTUCE, level.planted(0));
        assertEquals(Seed.TOMATO, level.planted(2));
        assertEquals(Seed.PUMPKIN, level.planted(3));
        assertEquals(Seed.CARROT, level.planted(5));
        assertEquals(5, level.secondsLeft(0), 0.001f);

        // Its draws go on as they would have
        for (int second = 131; second < 180; ++second)
            play(level, second);
        assertEquals("RESULT 180.0/180.0 coins 619 hand greenhouse:pumpkin stock {} orders [] next 183.3089361190"
                + "796 beds 0L176.00000098347664 1L172.0000009611249 2P143.00000079907477 3C169.0000009443611"
                + " 4C177.00000098906457 5P163.00000091083348 6C173.00000096671283 7P135.00000075437129 8C165"
                + ".00000092200935 9P147.0000008214265 10P167.00000093318522 11T170.00000094994903 12P151.000"
                + "00084377825 13T174.00000097230077 14P171.00000095553696 15T166.00000092759728 16P155.00000"
                + "086613 17T178.0000009946525 18P175.0000009778887 19P159.00000088848174 20P139.000000776723"
                + "03 21P179.00000100024045 22T158.0000008828938 23T162.00000090524554", level.trace());
    }
}
