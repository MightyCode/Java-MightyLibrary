package io.github.mightycode.mightylib.scheduling.internal;

import org.json.JSONObject;

/** The JSON of what waits, by name: the seconds left, and the period of what repeats. */
public final class SavedWaits {
    /** The shortest period: below, added to the time of a long game, it would be rounded to nothing. */
    public static final double MIN_PERIOD = 1e-6;

    private SavedWaits() {}

    /** Receives what is read. */
    public interface IReader {
        /** @param period 0 for what does not repeat */
        void read(String name, double left, double period);
    }

    /** @param period 0 for what does not repeat */
    public static void Put(JSONObject json, String name, double left, double period) {
        JSONObject wait = new JSONObject().put("left", Math.max(0, left));
        if (period > 0)
            wait.put("period", period);
        json.put(name, wait);
    }

    /**
     * @throws org.json.JSONException   for a value missing or of another type
     * @throws IllegalArgumentException for a time that is negative or not finite, or a period too short
     */
    public static void Read(JSONObject json, IReader reader) {
        for (String name : json.keySet()) {
            JSONObject wait = json.getJSONObject(name);
            double left = wait.getDouble("left");
            double period = wait.has("period") ? wait.getDouble("period") : 0;
            if (!(left >= 0) || Double.isInfinite(left) || !(period == 0 || period >= MIN_PERIOD)
                    || Double.isInfinite(period))
                throw new IllegalArgumentException("Not a saved wait: " + name + " has " + left
                        + " seconds left and a period of " + period);
            reader.read(name, left, period);
        }
    }
}
