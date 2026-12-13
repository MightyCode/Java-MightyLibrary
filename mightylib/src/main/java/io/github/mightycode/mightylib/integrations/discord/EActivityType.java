package io.github.mightycode.mightylib.integrations.discord;

/**
 * The verb Discord shows before the name of the application on the profile of the player: the types an application
 * may set.
 */
public enum EActivityType {
    /** "Playing ..." (the default of Discord when the activity has no type). */
    PLAYING(0),
    /** "Listening to ...". */
    LISTENING(2),
    /** "Watching ...". */
    WATCHING(3),
    /** "Competing in ...". */
    COMPETING(5);

    private final int code;

    EActivityType(int code) {
        this.code = code;
    }

    /** The number Discord reads in the field {@code type} of the activity. */
    public int code() {
        return code;
    }
}
