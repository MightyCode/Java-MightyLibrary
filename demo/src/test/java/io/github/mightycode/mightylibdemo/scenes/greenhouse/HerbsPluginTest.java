package io.github.mightycode.mightylibdemo.scenes.greenhouse;

import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.random.SeededRandom;
import io.github.mightycode.mightylib.saves.ESaveState;
import io.github.mightycode.mightylib.saves.GameSave;
import io.github.mightycode.mightylib.saves.GameSaves;
import io.github.mightycode.mightylib.saves.SaveResult;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylibdemo.main.DemoTestConfig;
import io.github.mightycode.mightylibdemo.main.HerbsPlugin;
import io.github.mightycode.mightylibdemo.main.WithoutHerbsConfig;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

// A greenhouse played with the mod of the basil, then without it, then with it again: what it left is neither lost nor
// played, in the objects of the game and in its own
class HerbsPluginTest {
    private static final String SLOT = "greenhouse-1", FILE = "saves/" + SLOT + ".json";
    private static final Seed BASIL = HerbsPlugin.BASIL;

    private interface ISession {
        void play(GameSave save, GreenhouseLevel level);
    }

    // The file of the save, or null to start a game
    private static String play(Supplier<EngineConfig> config, String file, List<String> missing, ISession session)
            throws IOException {
        try (TestEngine engine = MightyTest.headless(config.get()).start()) {
            GameSaves saves = engine.engine().saves();
            SeedCatalog catalog = engine.engine().service(SeedCatalog.KEY);
            if (file != null)
                engine.engine().playerData().write(FILE, file).join();
            if (file != null)
                assertEquals(missing, saves.readSummary(SLOT).missingPlugins());
            engine.supply(() -> {
                GameSave save;
                if (file == null) {
                    save = saves.create(SLOT);
                    GreenhouseGame.Name(save, "Herbs");
                } else {
                    SaveResult result = assertDoesNotThrow(() -> saves.load(SLOT));
                    assertEquals(missing, result.missingPlugins());
                    save = result.save();
                }
                GreenhouseLevel level = GreenhouseGame.Open(save, catalog, new SeededRandom(4));
                session.play(save, level);
                GreenhouseGame.Keep(save, level);
                return saves.write();
            }).join();
            return engine.engine().playerData().readString(FILE).orElseThrow();
        }
    }

    private static void pass(GreenhouseLevel level, float seconds) {
        for (int i = Math.round(seconds * 70); i > 0; --i)
            level.update(1 / 70f);
    }

    // Two basils in stock, two that grow, one in hand; and a lettuce that grows
    private static String withBasil() throws IOException {
        return play(new DemoTestConfig(), null, List.of(), (save, level) -> {
            assertEquals(5, level.catalog().seeds().size());
            level.start(180);
            level.hold(BASIL);
            level.act(0);
            level.act(1);
            pass(level, BASIL.growth() + 0.1f);
            level.act(0);
            level.act(1);
            assertEquals(2, level.stock(BASIL));
            assertEquals(2, save.get(HerbsPlugin.Almanac.SAVED).harvested(BASIL));
            assertTrue(level.catalog().notes(BASIL).contains("2 harvested"), level.catalog().notes(BASIL));
            level.act(2);
            level.act(3);
            level.hold(Seed.LETTUCE);
            level.act(4);
            level.hold(BASIL);
        });
    }

    @Test
    void whatTheModLeftWaitsForIt() throws IOException {
        String without = play(new WithoutHerbsConfig(), withBasil(), List.of(HerbsPlugin.NAMESPACE), (save, level) -> {
            assertEquals(4, level.catalog().seeds().size());
            assertEquals(Seed.LETTUCE, level.hand(), "the first of the catalog");
            assertEquals(EBedState.UNKNOWN, level.state(2));
            assertEquals("greenhouse_herbs:basil", level.planted(2).toString());
            assertFalse(level.planted(2).isKnown());
            assertEquals(2, level.unknownStock());
            assertEquals(0, level.stockValue());
            assertEquals(0, level.sellStock());

            // The rest goes on: the lettuce is harvested, the basil does not move
            pass(level, 30);
            assertEquals(EBedState.UNKNOWN, level.state(2));
            assertEquals(0, level.secondsLeft(2));
            assertEquals(EBedState.WITHERED, level.state(4));
            level.act(5);
            pass(level, Seed.LETTUCE.growth() + 0.1f);
            assertEquals(EBedAct.HARVESTED, level.act(5));
            assertEquals(Seed.LETTUCE.sale(), level.sellStock());
            assertEquals(2, level.unknownStock());
            assertEquals(EBedAct.CLEARED, level.act(3), "pulled out");
            assertEquals(EBedState.EMPTY, level.state(3));
        });

        play(new DemoTestConfig(), without, List.of(), (save, level) -> {
            assertEquals(2, level.stock(BASIL));
            assertEquals(0, level.unknownStock());
            assertSame(BASIL, level.planted(2));
            assertEquals(EBedState.WITHERED, level.state(2), "its time went by");
            assertEquals(EBedState.EMPTY, level.state(3));
            HerbsPlugin.Almanac almanac = save.get(HerbsPlugin.Almanac.SAVED);
            assertEquals(2, almanac.harvested(BASIL));
            assertEquals(0, almanac.harvested(Seed.LETTUCE), "harvested without it");
            assertEquals(2 * BASIL.sale(), level.sellStock());
        });
    }

    // The rule of the game for any plant; what is in stock is not a plant
    @Test
    void theEndOfASeasonClearsTheBedsAndKeepsTheUnknownStock() throws IOException {
        String next = play(new WithoutHerbsConfig(), withBasil(), List.of(HerbsPlugin.NAMESPACE), (save, level) -> {
            pass(level, 180);
            assertEquals(EGreenhousePhase.RESULT, level.phase());
            assertEquals(2, level.unknownStock());
            level.start(60);
            assertEquals(GreenhouseLevel.BEDS, level.count(EBedState.EMPTY));
            assertEquals(2, level.unknownStock());
        });
        play(new DemoTestConfig(), next, List.of(), (save, level) -> {
            assertEquals(2, level.season());
            assertEquals(2, level.stock(BASIL));
            level.start(60);
            assertEquals(0, level.stock(BASIL), "an ordinary stock again");
        });
    }

    // Left on the result of the season: its stock was sold without the basil, which the next season must not clear
    @Test
    void theModPutBackOnTheResultOfASeasonFindsItsStock() throws IOException {
        String over = play(new WithoutHerbsConfig(), withBasil(), List.of(HerbsPlugin.NAMESPACE), (save, level) -> {
            pass(level, 180);
            assertEquals(EGreenhousePhase.RESULT, level.phase());
        });
        play(new DemoTestConfig(), over, List.of(), (save, level) -> {
            assertEquals(EGreenhousePhase.RESULT, level.phase());
            level.start(60);
            assertEquals(2, level.stock(BASIL));
            assertEquals(2 * BASIL.sale(), level.sellStock());
        });
    }

    // Read as a whole number, 1.5 would be written again as 1
    @Test
    void anAlmanacOfWrongCountsIsRefused() throws IOException {
        String file = withBasil();
        for (Object wrong : new Object[]{1.5, "2", 0, -1}) {
            JSONObject save = new JSONObject(file);
            save.getJSONObject("sections").getJSONObject(HerbsPlugin.NAMESPACE).getJSONObject("objects")
                    .getJSONObject("almanac").put(BASIL.toString(), wrong);
            try (TestEngine engine = MightyTest.headless(new DemoTestConfig().get()).start()) {
                engine.expectProblem(ELogLevel.ERROR, "almanac");
                assertEquals(ESaveState.FAILED, engine.readSave(save.toString()).state(), wrong::toString);
            }
        }
    }

    @Test
    void anOrderNotKnownWaitsUntilItsEnd() throws IOException {
        String ordered = play(new DemoTestConfig(), null, List.of(), (save, level) -> {
            level.start(300);
            for (int second = 0; second < 280 && ofBasil(level) == null; ++second)
                pass(level, 1);
            assertNotNull(ofBasil(level), "the test itself: another seed for the draws");
        });
        play(new WithoutHerbsConfig(), ordered, List.of(HerbsPlugin.NAMESPACE), (save, level) -> {
            Order order = ofBasil(level);
            assertNotNull(order);
            assertFalse(level.canDeliver(order));
            assertFalse(level.deliver(order));
            pass(level, level.secondsLeft(order) + 0.1f);
            assertNotSame(order, ofBasil(level));
        });
    }

    private static Order ofBasil(GreenhouseLevel level) {
        return level.orders().stream().filter(order -> order.seed().identifier().equals(BASIL.identifier())).findFirst()
                .orElse(null);
    }

    // Without a harvest, the plants may be there: the menu must still name the mod
    @Test
    void theModIsNamedEvenWithoutHarvest() throws IOException {
        String planted = play(new DemoTestConfig(), null, List.of(), (save, level) -> {
            level.start(60);
            level.hold(BASIL);
            level.act(0);
        });
        play(new WithoutHerbsConfig(), planted, List.of(HerbsPlugin.NAMESPACE), (save, level) ->
                assertEquals(EBedState.UNKNOWN, level.state(0)));
    }

    @Test
    void twoSeedsOfTheSameNameAreRefused() {
        SeedCatalog catalog = SeedCatalog.OfTheGame().add(BASIL);
        assertThrows(IllegalArgumentException.class, () -> catalog.add(BASIL));
        assertThrows(UnsupportedOperationException.class, () -> catalog.seeds().clear());
    }
}
