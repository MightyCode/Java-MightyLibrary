package io.github.mightycode.mightylib.integrations.discord;

import io.github.mightycode.mightylib.services.IEngineService;

/**
 * The presence of the player on Discord (service {@link DiscordServices#PRESENCE}, added by {@link DiscordPlugin}).
 * Every method may be called from any thread and never blocks: the value is kept, a thread of the engine sends it to
 * Discord (at most one change every few seconds, the last one wins).
 */
public interface IDiscordService extends IEngineService {
    /** The activity shown on the profile of the player; null clears it. */
    void setActivity(DiscordActivity activity);

    /** Clears the activity shown: Discord shows nothing for the game. */
    default void clearActivity() {
        setActivity(null);
    }

    /** The last activity set (sent or not yet), null when cleared. */
    DiscordActivity activity();

    /**
     * The option of the player: false clears the activity shown and disconnects from Discord, true connects again and
     * sends the activity set. True at the start.
     */
    void setEnabled(boolean enabled);

    boolean isEnabled();

    /** Where the presence stands: connected, Discord absent, disabled... */
    EDiscordState state();
}
