package io.github.mightycode.mightylibdemo.main;

import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.saves.SaveUpgrade;
import io.github.mightycode.mightylib.saves.SavedObject;
import org.json.JSONObject;

import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

/**
 * An object of a game kept by its saves (SaveSlots2D, zone slots): how many of each item. The version 1 of the saves of
 * the demo had the items in one text value, "key,lamp,key"; the version 2 has this object.
 */
public final class DemoInventory {
    /** The version of the section of the demo in the saves. */
    public static final int VERSION = 2;
    /** The value of the version 1. */
    public static final String OLD_ITEMS = "items";
    public static final SavedObject<DemoInventory> SAVED = SavedObject.of("demo:inventory", DemoInventory::new,
            DemoInventory::FromJson, DemoInventory::toJson);

    private final Map<String, Integer> counts = new TreeMap<>();

    static void Register(EngineRegistry registry) {
        registry.saves().version(VERSION).object(SAVED).upgrade(1, DemoInventory::FromVersion1);
    }

    // The layout of the object is written here, not taken from toJson: that one will change with the next versions
    private static void FromVersion1(SaveUpgrade save) {
        JSONObject items = new JSONObject();
        for (String item : save.values().getString(OLD_ITEMS, "").split(",")) {
            if (!item.isEmpty())
                items.increment(item);
        }
        save.values().remove(OLD_ITEMS);
        save.setObject("inventory", new JSONObject().put("items", items));
    }

    private static DemoInventory FromJson(JSONObject json) {
        DemoInventory inventory = new DemoInventory();
        JSONObject items = json.getJSONObject("items");
        for (String item : items.keySet())
            inventory.counts.put(item, items.getInt(item));
        return inventory;
    }

    private JSONObject toJson() {
        return new JSONObject().put("items", new JSONObject(counts));
    }

    public void add(String item) {
        counts.merge(item, 1, Integer::sum);
    }

    /** How many of each item, sorted by name, read-only. */
    public Map<String, Integer> counts() {
        return Collections.unmodifiableMap(counts);
    }

    /** How many items in all. */
    public int size() {
        return counts.values().stream().mapToInt(Integer::intValue).sum();
    }

    @Override
    public String toString() {
        StringBuilder text = new StringBuilder();
        for (Map.Entry<String, Integer> entry : counts.entrySet())
            text.append(text.length() == 0 ? "" : ", ").append(entry.getValue()).append(' ').append(entry.getKey());
        return text.length() == 0 ? "empty" : text.toString();
    }
}
