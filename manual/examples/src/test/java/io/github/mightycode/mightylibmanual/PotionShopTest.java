package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.saves.ESaveState;
import io.github.mightycode.mightylib.saves.GameSave;
import io.github.mightycode.mightylib.saves.GameSaves;
import io.github.mightycode.mightylib.saves.SaveResult;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import io.github.mightycode.mightylib.utils.ELogLevel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Paths;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

// The shop of the page about the saves: its shelf kept, converted, and with the potions of a mod taken out
class PotionShopTest {
    private static final Identifier HEALING = Identifier.parse("potionshop:healing");
    private static final Identifier FROST = Identifier.parse("winter_mod:frost");
    // @start region=published
    // The file of a player of the version 1, as the game wrote it: never changed
    private static final String VERSION_1 = "{\"format\": 1, \"summary\": {\"id\": \"0b0f2c1e-6d0c-4a57-9a43-8a2f7f1f3f10\"},"
            + " \"states\": {\"maps\": {}, \"tiles\": {}, \"entities\": {}},"
            + " \"sections\": {\"potionshop\": {\"version\": 1, \"values\": {\"brewed\": 5},"
            + " \"objects\": {\"shelf\": {\"Healing potion\": 3, \"Night potion\": 1}}}}}";

    @Test
    void theSavesOfTheVersion1AreStillRead() {
        SaveResult result = engine.readSave(VERSION_1);
        assertEquals(ESaveState.VALID, result.state(), result::toString);
        assertEquals(3, result.save().get(PotionShop.Shelf.SAVED).count(HEALING));
    }
    // @end

    private TestEngine engine;
    private GameSaves saves;

    @BeforeEach
    void setUp() {
        engine = MightyTest.headless(PotionShop.config()
                .setResourcesFolder(Paths.get("target", "no-game-folder").toString())).start();
        saves = engine.engine().saves();
    }

    @AfterEach
    void tearDown() {
        engine.close();
    }

    private boolean open() {
        return engine.supply(() -> {
            try {
                return PotionShop.open(saves, "slot1");
            } catch (IOException e) {
                throw new AssertionError(e);
            }
        });
    }

    @Test
    void whatWasBrewedIsKept() {
        assertTrue(open());
        engine.supply(() -> {
            PotionShop.brew(saves.current(), HEALING);
            PotionShop.brew(saves.current(), FROST);
            return saves.write();
        }).join();
        engine.run(saves::close);

        assertTrue(open());
        GameSave save = saves.current();
        assertEquals(2, save.section(PotionShop.SHOP).values().getInt("brewed", 0));
        PotionShop.Shelf shelf = save.get(PotionShop.Shelf.SAVED);
        assertEquals(1, shelf.countForSale(Set.of(HEALING)), "the mod taken out");
        assertEquals(1, shelf.count(FROST), "kept");
        assertEquals(2, shelf.countForSale(Set.of(HEALING, FROST)));
    }

    @Test
    void aPotionNeverMadeRefusesTheSaveAndKeepsItsFile() {
        engine.expectProblem(ELogLevel.ERROR, "The conversion of the section potionshop from the version 1");
        String unknown = VERSION_1.replace("Night potion", "Day potion");
        engine.engine().playerData().write("saves/slot1.json", unknown).join();
        assertFalse(open());
        assertFalse(saves.hasCurrent());
        assertEquals(unknown, engine.supply(() -> {
            try {
                return engine.engine().playerData().readString("saves/slot1.json").orElseThrow();
            } catch (IOException e) {
                throw new AssertionError(e);
            }
        }));
    }
}
