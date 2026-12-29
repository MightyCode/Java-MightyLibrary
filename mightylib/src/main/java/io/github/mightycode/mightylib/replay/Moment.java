package io.github.mightycode.mightylib.replay;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.utils.internal.MainUtilsAccess;
import io.github.mightycode.mightylib.random.RandomStreams;
import io.github.mightycode.mightylib.random.SeededRandom;
import io.github.mightycode.mightylib.registry.Identifier;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// What an engine lends to a scene, at one moment of its start: its random draws and the clock of the game. Given back
// at the same moment of a replay, whatever was drawn meanwhile (a loading screen lasts more or less long)
final class Moment {
    private final long seed;
    private final Map<Identifier, Long> streams;
    private final MainUtilsAccess.GameClockState clock;

    private Moment(long seed, Map<Identifier, Long> streams, MainUtilsAccess.GameClockState clock) {
        this.seed = seed;
        this.streams = streams;
        this.clock = clock;
    }

    static Moment Of(Engine engine) {
        RandomStreams random = engine.random();
        Map<Identifier, Long> streams = new LinkedHashMap<>();
        for (Map.Entry<Identifier, SeededRandom> stream : random.streams().entrySet())
            streams.put(stream.getKey(), stream.getValue().state());
        return new Moment(random.seed(), streams, MainUtilsAccess.time().gameState(engine.time()));
    }

    void restore(Engine engine) {
        // The streams the recording had not made yet: at the start of their draws, as when they are made
        engine.random().setSeed(seed);
        for (Map.Entry<Identifier, Long> stream : streams.entrySet())
            engine.random().stream(stream.getKey()).setState(stream.getValue());
        MainUtilsAccess.time().setGameState(engine.time(), clock);
    }

    // The bits of the numbers: the decimal text of a float is not always the same float
    JSONObject toJson() {
        JSONObject states = new JSONObject();
        for (Map.Entry<Identifier, Long> stream : streams.entrySet())
            states.put(stream.getKey().toString(), stream.getValue());
        JSONArray pauses = new JSONArray();
        for (Identifier pause : clock.pauses())
            pauses.put(pause.toString());
        return new JSONObject().put("seed", seed).put("streams", states).put("clock", new JSONObject()
                .put("now", Double.doubleToLongBits(clock.now)).put("delta", Float.floatToIntBits(clock.delta))
                .put("realDelta", Float.floatToIntBits(clock.realDelta))
                .put("scale", Float.floatToIntBits(clock.scale)).put("freeze", clock.freezeNanos)
                .put("steps", clock.steps).put("pauses", pauses));
    }

    static Moment FromJson(JSONObject json) {
        Map<Identifier, Long> streams = new LinkedHashMap<>();
        JSONObject states = json.getJSONObject("streams");
        for (String name : states.keySet())
            streams.put(Identifier.parse(name), states.getLong(name));
        JSONObject clock = json.getJSONObject("clock");
        List<Identifier> pauses = new ArrayList<>();
        for (Object pause : clock.getJSONArray("pauses"))
            pauses.add(Identifier.parse(String.valueOf(pause)));
        return new Moment(json.getLong("seed"), streams, new MainUtilsAccess.GameClockState(
                Double.longBitsToDouble(clock.getLong("now")), Float.intBitsToFloat(clock.getInt("delta")),
                Float.intBitsToFloat(clock.getInt("realDelta")), Float.intBitsToFloat(clock.getInt("scale")),
                clock.getLong("freeze"), clock.getInt("steps"), pauses));
    }
}
