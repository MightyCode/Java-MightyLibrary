package io.github.mightycode.mightylibdemo.scenes.greenhouse;

import io.github.mightycode.mightylib.random.SeededRandom;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.saves.GameSave;
import io.github.mightycode.mightylib.saves.SavedValues;

/**
 * A greenhouse of the player in a save: its name, its season and its stock. What the scene and the menu of the games
 * share, without GL.
 */
public final class GreenhouseGame {
    /** The namespace of the section and of the values of the summary, the one of the plugin. */
    public static final String NAMESPACE = "greenhouse";
    /** The values of the summary. */
    public static final String TITLE = "title", SEASON = "season", COINS = "coins";
    /** The version of the section. */
    public static final int VERSION = 1;

    private GreenhouseGame() {}

    /** From the plugin. */
    public static void Register(EngineRegistry registry) {
        registry.saves().version(VERSION).object(GreenhouseState.SAVED).object(GreenhouseStock.SAVED);
    }

    /** Makes a new save the one of a greenhouse, whose first season is to start. */
    public static void Name(GameSave save, String title) { values(save).setString(TITLE, title); }

    /** Whether the save is the one of a greenhouse: the scenes of the demo share the save played. */
    public static boolean IsOne(GameSave save) { return values(save).has(TITLE); }

    /** The name given by the player. */
    public static String Title(GameSave save) { return values(save).getString(TITLE, ""); }

    private static SavedValues values(GameSave save) { return save.section(NAMESPACE).values(); }

    /**
     * The rules as the save left them, or without season yet for a new game. They have draws of their own: the same
     * orders come after each reading.
     *
     * @param draws gives those of a new game
     */
    public static GreenhouseLevel Open(GameSave save, SeededRandom draws) {
        GreenhouseState state = save.get(GreenhouseState.SAVED);
        GreenhouseLevel level = new GreenhouseLevel(state.isStarted() ? new SeededRandom(0) : draws.fork(),
                save.get(GreenhouseStock.SAVED));
        if (state.isStarted())
            level.restore(state);
        return level;
    }

    /** Before each write: the season, and what a menu shows of the game. The stock is in the save already. */
    public static void Keep(GameSave save, GreenhouseLevel level) {
        save.set(GreenhouseState.SAVED, level.state());
        save.summary().values(NAMESPACE).setString(TITLE, Title(save)).setInt(SEASON, level.season())
                .setInt(COINS, level.coins());
    }
}
