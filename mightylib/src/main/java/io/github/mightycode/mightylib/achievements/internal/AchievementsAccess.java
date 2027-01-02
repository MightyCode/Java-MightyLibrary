package io.github.mightycode.mightylib.achievements.internal;

import io.github.mightycode.mightylib.achievements.Achievement;
import io.github.mightycode.mightylib.achievements.AchievementDeclaration;
import io.github.mightycode.mightylib.achievements.EngineAchievements;
import io.github.mightycode.mightylib.achievements.PlayerCounter;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.utils.internal.AccessSlot;
import org.json.JSONObject;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** The access of the engine to the package-private members of the achievements (AccessSlot). Main thread. */
public final class AchievementsAccess {
    private AchievementsAccess() {}

    public interface IAchievementsAccess {
        // The achievements of an engine with what the player has, read at once from the files of its folder; strict: a
        // condition or a listener that fails stops the engine
        EngineAchievements create(Engine engine, List<AchievementDeclaration> declarations,
                                  List<PlayerCounter> counters,
                                  Map<String, List<Consumer<? super Achievement>>> listeners, PlayerData playerData,
                                  boolean strict);

        // The goals already reached: those of an achievement added by an update of the game. Once the services exist
        void start(EngineAchievements achievements);

        // The real time of a tick: the counters are written from time to time
        void tick(EngineAchievements achievements, float realSeconds);

        // The counters changed since the last write, asked to the disk at once
        void writeCounters(EngineAchievements achievements);

        // ---- For a replay ----

        // What the player has and the suspension
        JSONObject state(EngineAchievements achievements);

        // The state of a replay instead of the one of the player (null: nothing unlocked nor counted), which is given
        // back. Until restore, nothing is told nor written
        JSONObject replace(EngineAchievements achievements, JSONObject recorded);

        void restore(EngineAchievements achievements, JSONObject real);

        // ---- For the command and the scripts ----

        List<PlayerCounter> counters(EngineAchievements achievements);

        // The namespace of the plugin that registered it
        String plugin(EngineAchievements achievements, Achievement achievement);

        // As if the player never had it, written at once
        void reset(EngineAchievements achievements, Achievement achievement);

        void reset(EngineAchievements achievements, PlayerCounter counter);
    }

    private static final AccessSlot<IAchievementsAccess> ACHIEVEMENTS = new AccessSlot<>(EngineAchievements.class);

    public static IAchievementsAccess achievements() { return ACHIEVEMENTS.get(); }

    public static void setAchievements(IAchievementsAccess access) { ACHIEVEMENTS.set(access); }
}
