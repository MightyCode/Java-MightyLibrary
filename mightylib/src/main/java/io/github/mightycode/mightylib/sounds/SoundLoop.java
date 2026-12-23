package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.utils.Logger;

/** The loop of a sound, in seconds or in samples: from its start to the end of the loop, then again and again in it. */
final class SoundLoop {
    private SoundLoop() {}

    /** The position heard once a loop has played up to this one; a position before the end of the loop is itself. */
    static double Inside(double position, double start, double end) {
        return position < end ? position : start + (position - start) % (end - start);
    }

    /** False for a source impossible to play, reported and released. */
    static boolean Accept(ISoundStreamSource source) {
        String problem = Problem(source);
        if (problem == null)
            return true;
        Logger.Error(Logger.CATEGORY_SOUND, "The sound " + source + " can't be played: " + problem);
        source.release();
        return false;
    }

    private static String Problem(ISoundStreamSource source) {
        if (source.channels() != 1 && source.channels() != 2)
            return source.channels() + " channels (mono or stereo only)";
        if (source.sampleRate() <= 0)
            return "a sample rate of " + source.sampleRate();
        if (source.frames() <= 0)
            return "no sample";
        if (source.loopStart() < 0 || source.loopStart() >= source.loopEnd() || source.loopEnd() > source.frames())
            return "a loop from " + source.loopStart() + " to " + source.loopEnd() + " in " + source.frames() + " samples";
        if (source.frames() == ISoundStreamSource.ENDLESS && source.hasLoopPoints())
            return "loop points in a sound without end";
        return null;
    }

    /** The place in seconds of a sound of this source, infinite for the end of a sound without end. */
    static double Seconds(long frame, ISoundStreamSource source) {
        return frame == ISoundStreamSource.ENDLESS ? Double.POSITIVE_INFINITY : (double) frame / source.sampleRate();
    }

    /** False for streams impossible to play together, reported. */
    static boolean AcceptTogether(ISoundStreamSource first, ISoundStreamSource other) {
        if (first.sampleRate() == other.sampleRate())
            return true;
        Logger.Error(Logger.CATEGORY_SOUND, "The sound " + other + " can't be played with " + first
                + ": a sample rate of " + other.sampleRate() + ", not " + first.sampleRate());
        return false;
    }
}
