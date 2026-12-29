package io.github.mightycode.mightylibdemo.scenes.greenhouse;

import io.github.mightycode.mightylib.saves.SavedObject;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Arrays;

/**
 * What was harvested, neither delivered nor sold. The save holds this very object, that the rules change: each write
 * finds it as it is, without a word from the scene. {@link GreenhouseState} is kept the other way.
 */
public final class GreenhouseStock {
    public static final SavedObject<GreenhouseStock> SAVED = SavedObject.of("greenhouse:stock", GreenhouseStock::new,
            GreenhouseStock::FromJson, GreenhouseStock::toJson);

    private final int[] counts = new int[ESeed.values().length];

    public int count(ESeed seed) { return counts[seed.ordinal()]; }

    void add(ESeed seed, int count) { counts[seed.ordinal()] += count; }

    void clear() { Arrays.fill(counts, 0); }

    // ---- JSON: {"LETTUCE": 3} ----

    private static GreenhouseStock FromJson(JSONObject json) {
        GreenhouseStock stock = new GreenhouseStock();
        for (String name : json.keySet()) {
            int count = SavedNumbers.Int(json, name);
            if (count <= 0)
                throw new JSONException("Not a stock of " + name + ": " + count);
            stock.add(ESeed.valueOf(name), count);
        }
        return stock;
    }

    private JSONObject toJson() {
        JSONObject json = new JSONObject();
        for (ESeed seed : ESeed.values()) {
            if (count(seed) > 0)
                json.put(seed.name(), count(seed));
        }
        return json;
    }

    @Override
    public String toString() { return Arrays.toString(counts); }
}
