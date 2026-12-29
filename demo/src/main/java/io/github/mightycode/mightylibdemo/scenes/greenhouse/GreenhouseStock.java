package io.github.mightycode.mightylibdemo.scenes.greenhouse;

import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.saves.SavedObject;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Map;
import java.util.TreeMap;

/**
 * What was harvested, neither delivered nor sold. The save holds this very object, that the rules change: each write
 * finds it as it is, without a word from the scene. {@link GreenhouseState} is kept the other way. By identifier: what
 * comes from a mod taken out stays, counted for nothing.
 */
public final class GreenhouseStock {
    public static final SavedObject<GreenhouseStock> SAVED = SavedObject.of("greenhouse:stock", GreenhouseStock::new,
            GreenhouseStock::FromJson, GreenhouseStock::toJson);

    // Only those above zero
    private final Map<Identifier, Integer> counts = new TreeMap<>();

    public int count(Seed seed) { return counts.getOrDefault(seed.identifier(), 0); }

    void add(Seed seed, int count) {
        counts.merge(seed.identifier(), count, (held, added) -> held + added == 0 ? null : held + added);
    }

    void remove(Seed seed) { counts.remove(seed.identifier()); }

    /** How many come from seeds that the catalog does not know. */
    int unknown(SeedCatalog catalog) {
        int unknown = 0;
        for (Map.Entry<Identifier, Integer> entry : counts.entrySet()) {
            if (!catalog.find(entry.getKey()).isKnown())
                unknown += entry.getValue();
        }
        return unknown;
    }

    // ---- JSON: {"greenhouse:lettuce": 3} ----

    private static GreenhouseStock FromJson(JSONObject json) {
        GreenhouseStock stock = new GreenhouseStock();
        for (String name : json.keySet()) {
            int count = SavedNumbers.Int(json, name);
            if (count <= 0)
                throw new JSONException("Not a stock of " + name + ": " + count);
            stock.counts.put(Identifier.parse(name), count);
        }
        return stock;
    }

    private JSONObject toJson() {
        JSONObject json = new JSONObject();
        for (Map.Entry<Identifier, Integer> entry : counts.entrySet())
            json.put(entry.getKey().toString(), entry.getValue());
        return json;
    }

    @Override
    public String toString() { return counts.toString(); }
}
