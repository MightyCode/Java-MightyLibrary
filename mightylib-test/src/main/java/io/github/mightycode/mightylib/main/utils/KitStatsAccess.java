package io.github.mightycode.mightylib.main.utils;

import org.apiguardian.api.API;
import org.json.JSONObject;

import static org.apiguardian.api.API.Status.INTERNAL;

/** Bridge of the test kit to the package-private end of a second of the counters of an engine. Not for the games. */
@API(status = INTERNAL)
public final class KitStatsAccess {
    private KitStatsAccess() {}

    // The counters of the action alone, as if it were the only frame of a second: what was counted before is dropped
    public static JSONObject countersOf(EngineStats stats, Runnable action) {
        stats.endSecond(1, 1, 0, 0);
        action.run();
        stats.endSecond(1, 1, 0, 0);
        return stats.toJson();
    }
}
