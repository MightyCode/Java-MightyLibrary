package io.github.mightycode.mightylib.sounds;

/**
 * Where a sound is in its life ({@link ISound#state}).
 */
public enum ESoundState {
    /** Not heard yet: its delay is not over, its file is not loaded, or it starts at the end of this tick. */
    WAITING,
    /** Its time runs, heard or not ({@link ISound#isVirtual}). */
    PLAYING,
    /** Stopped at its position, by the game or with the time of the game. */
    PAUSED,
    /** Played to its end or stopped; {@link ISound#play} starts it again. */
    ENDED
}
