package io.github.mightycode.mightylib.integrations.discord;

/** Where the presence on Discord stands. */
public enum EDiscordState {
    /** Off: switched off by the game or the player, run by the test kit, the property {@code mightylib.discord=off},
     * or another engine of the process has the presence. Nothing is sent. */
    DISABLED,
    /** Looking for the Discord client, or waiting for its answer. */
    CONNECTING,
    /** Connected: the activity is shown on the profile of the player. */
    CONNECTED,
    /** Discord is not running (or can't be reached on this system): tried again later, without error. */
    UNAVAILABLE
}
