package io.github.mightycode.mightylib.saves;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

// An object of a game kept by a save (tests)
final class Bag {
    final List<String> items = new ArrayList<>();

    static Bag FromJson(JSONObject json) {
        Bag bag = new Bag();
        for (Object item : json.getJSONArray("items"))
            bag.items.add((String) item);
        return bag;
    }

    JSONObject toJson() {
        return new JSONObject().put("items", new JSONArray(items));
    }
}
