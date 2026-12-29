package io.github.mightycode.mightylibdemo.scenes.greenhouse;

import io.github.mightycode.mightylib.saves.GameSave;
import org.json.JSONObject;

/** The file of a greenhouse made by a test out of an engine: at the version of the demo, which only an engine gives. */
public final class WrittenGame {
    public static JSONObject Json(GameSave save) {
        JSONObject json = save.toJson();
        json.getJSONObject("sections").getJSONObject(GreenhouseGame.NAMESPACE).put("version", GreenhouseGame.VERSION);
        return json;
    }

    private WrittenGame() { }
}
