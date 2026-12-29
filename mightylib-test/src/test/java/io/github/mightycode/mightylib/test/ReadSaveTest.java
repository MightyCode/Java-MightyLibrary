package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.saves.ESaveState;
import io.github.mightycode.mightylib.saves.GameSave;
import io.github.mightycode.mightylib.saves.SaveResult;
import io.github.mightycode.mightylib.saves.SavedObject;
import io.github.mightycode.mightylib.utils.ELogLevel;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

// The files of the published versions of a game, read by its plugins without a slot
@MightyEngineTest(config = ReadSaveTest.Config.class)
class ReadSaveTest {
    // Version 1: the gems are a value; version 2: an object
    private static final SavedObject<int[]> PURSE = SavedObject.of("kitsaves:purse", () -> new int[1],
            json -> new int[]{json.getInt("gems")}, purse -> new JSONObject().put("gems", purse[0]));

    static final class Game implements IPlugin {
        @Override
        public String namespace() {
            return "kitsaves";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.saves().version(2).object(PURSE).upgrade(1, save -> {
                save.setObject("purse", new JSONObject().put("gems", save.values().getInt("gems", 0)));
                save.values().remove("gems");
            });
        }
    }

    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return new EngineConfig().setResourcesFolder(Paths.get("target", "no-game-folder").toString())
                    .addPlugin(new Game());
        }
    }

    // As the version 1 of the game wrote it
    private static JSONObject versionOne() {
        GameSave save = new GameSave();
        save.section("kitsaves").values().setInt("gems", 7);
        return save.toJson();
    }

    @Test
    void aSaveOfEachVersionIsRead(TestEngine engine) {
        SaveResult first = engine.readSave(versionOne().toString());
        assertEquals(ESaveState.VALID, first.state());
        assertEquals(7, first.save().get(PURSE)[0]);
        assertEquals(2, first.save().section("kitsaves").version());

        SaveResult second = engine.readSave(first.save().toJson().toString());
        assertEquals(7, second.save().get(PURSE)[0]);
        assertFalse(engine.engine().saves().hasCurrent(), "nothing played");
        assertFalse(Files.exists(engine.playerDataFolder().resolve("saves")), "nothing written");
    }

    @Test
    void whatRefusesASave(TestEngine engine) {
        assertEquals(ESaveState.DAMAGED, engine.readSave("{").state());
        JSONObject later = versionOne();
        later.getJSONObject("sections").getJSONObject("kitsaves").put("version", 3);
        assertEquals(ESaveState.TOO_RECENT, engine.readSave(later.toString()).state());

        JSONObject broken = versionOne();
        broken.getJSONObject("sections").getJSONObject("kitsaves").put("version", 2)
                .put("objects", new JSONObject().put("purse", new JSONObject()));
        engine.expectProblem(ELogLevel.ERROR, "(?s).*kitsaves:purse.*");
        SaveResult failed = engine.readSave(broken.toString());
        assertEquals(ESaveState.FAILED, failed.state());
        assertEquals("kitsaves", failed.namespace());
    }
}
