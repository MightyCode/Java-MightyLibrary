package io.github.mightycode.mightylibdemo.main;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.saves.GameSave;
import io.github.mightycode.mightylib.saves.GameSaves;
import io.github.mightycode.mightylib.saves.SavedObject;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.GreenhouseGame;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.SavedNumbers;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.Seed;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.SeedCatalog;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Map;
import java.util.TreeMap;

/**
 * A mod of Greenhouse2D: a seed more in its catalog, and an almanac of its own in the saves, that counts the harvests.
 * Taken out (-Ddemo.herbs=off), it leaves the almanac in its section and basil in the objects of the game; put back, it
 * finds both again.
 */
public final class HerbsPlugin implements IPlugin {
    public static final String NAMESPACE = "greenhouse_herbs";
    public static final Seed BASIL = Seed.of("greenhouse_herbs:basil", "Basil", 3, 10, 10, 6, 4);

    /** How many of each seed were harvested in a greenhouse, those of the game too. */
    public static final class Almanac {
        public static final SavedObject<Almanac> SAVED = SavedObject.of("greenhouse_herbs:almanac", Almanac::new,
                Almanac::FromJson, Almanac::toJson);

        private final Map<Identifier, Integer> harvested = new TreeMap<>();

        private void add(Seed seed) { harvested.merge(seed.identifier(), 1, Integer::sum); }

        public int harvested(Seed seed) { return harvested.getOrDefault(seed.identifier(), 0); }

        private static Almanac FromJson(JSONObject json) {
            Almanac almanac = new Almanac();
            for (String name : json.keySet()) {
                int count = SavedNumbers.Int(json, name);
                if (count <= 0)
                    throw new JSONException("Not a count of harvests of " + name + ": " + count);
                almanac.harvested.put(Identifier.parse(name), count);
            }
            return almanac;
        }

        private JSONObject toJson() {
            JSONObject json = new JSONObject();
            for (Map.Entry<Identifier, Integer> entry : harvested.entrySet())
                json.put(entry.getKey().toString(), entry.getValue());
            return json;
        }
    }

    @Override
    public String namespace() { return NAMESPACE; }

    @Override
    public void register(EngineRegistry registry) {
        registry.saves().object(Almanac.SAVED);
        // The same service, completed: the game does not know this plugin
        registry.services().wrap(SeedCatalog.KEY, (engine, catalog) -> catalog.add(BASIL)
                .onHarvest(seed -> harvested(engine, seed))
                .addNote(seed -> note(engine, seed)));
        // Even without any harvest: a menu names the plugins that left something, and basil may be planted
        registry.lifecycle().onSaving(save -> {
            if (GreenhouseGame.IsOne(save))
                save.get(Almanac.SAVED);
        });
    }

    // Null when the greenhouse is not saved, or when another game is
    private static Almanac almanac(Engine engine) {
        GameSaves saves = engine.saves();
        if (!saves.hasCurrent())
            return null;
        GameSave save = saves.current();
        return GreenhouseGame.IsOne(save) ? save.get(Almanac.SAVED) : null;
    }

    private static void harvested(Engine engine, Seed seed) {
        Almanac almanac = almanac(engine);
        if (almanac != null)
            almanac.add(seed);
    }

    private static String note(Engine engine, Seed seed) {
        Almanac almanac = almanac(engine);
        return almanac == null ? "" : "Almanac: " + almanac.harvested(seed) + " harvested";
    }
}
