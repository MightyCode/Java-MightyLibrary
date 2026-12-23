package io.github.mightycode.mightylib.sounds;

/**
 * A sound decoded chunk after chunk while it plays, such as a music: a compressed file kept in memory, given by the
 * decoder of its format. All its lengths are in samples per channel. Its toString names it in the log.
 */
public interface ISoundStreamSource {
    /**
     * The {@link #frames} of a sound without end, made while it plays: no loop points, its readings always give samples,
     * and {@link ISoundStream#seek} accepts any place.
     */
    long ENDLESS = Long.MAX_VALUE;

    /** 1 (mono) or 2 (stereo). */
    int channels();

    /** In samples per second. */
    int sampleRate();

    /** {@link #ENDLESS} for a sound that never ends. */
    long frames();

    /** Where a loop starts again once at {@link #loopEnd}: the part before is heard once. */
    default long loopStart() { return 0; }

    /** The end of the loop, excluded; what follows is heard only once the sound no longer loops. */
    default long loopEnd() { return frames(); }

    /** False when a loop is the whole sound. */
    default boolean hasLoopPoints() {
        return loopStart() > 0 || loopEnd() < frames();
    }

    /** The memory it keeps, in bytes, without its readings. */
    long bytes();

    /** A new reading, to close; on any thread, several at once. */
    ISoundStream open();

    /** Frees what it keeps: called once, on any thread, after its last reading is closed. */
    void release();
}
