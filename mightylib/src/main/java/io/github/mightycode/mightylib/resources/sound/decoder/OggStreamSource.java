package io.github.mightycode.mightylib.resources.sound.decoder;

import io.github.mightycode.mightylib.sounds.ISoundStream;
import io.github.mightycode.mightylib.sounds.ISoundStreamSource;
import io.github.mightycode.mightylib.utils.Logger;
import org.lwjgl.PointerBuffer;
import org.lwjgl.stb.STBVorbisComment;
import org.lwjgl.stb.STBVorbisInfo;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.ShortBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.lwjgl.stb.STBVorbis.*;
import static org.lwjgl.system.MemoryUtil.NULL;

/** An Ogg Vorbis file in native memory; each reading is a decoder of its own on it. */
final class OggStreamSource implements ISoundStreamSource {
    private final ByteBuffer vorbis;
    private final String path;
    private final int channels;
    private final int sampleRate;
    private final long frames;
    private final long loopStart;
    private final long loopEnd;

    /** @param vorbis native memory, freed by release; still the caller's if this constructor fails */
    OggStreamSource(ByteBuffer vorbis, String path) {
        this.vorbis = vorbis;
        this.path = path;
        long decoder = open(vorbis);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            STBVorbisInfo info = STBVorbisInfo.malloc(stack);
            stb_vorbis_get_info(decoder, info);
            channels = info.channels();
            sampleRate = info.sample_rate();
            frames = Integer.toUnsignedLong(stb_vorbis_stream_length_in_samples(decoder));

            STBVorbisComment comment = STBVorbisComment.malloc(stack);
            stb_vorbis_get_comment(decoder, comment);
            long[] loop = Loop(Tags(comment), frames, path);
            loopStart = loop[0];
            loopEnd = loop[1];
        } finally {
            stb_vorbis_close(decoder);
        }
    }

    private static long open(ByteBuffer vorbis) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer error = stack.mallocInt(1);
            long decoder = stb_vorbis_open_memory(vorbis, error, null);
            if (decoder == NULL)
                throw new IllegalStateException("Failed to open Ogg Vorbis file. Error: " + error.get(0));
            return decoder;
        }
    }

    // Each one is NAME=value
    private static List<String> Tags(STBVorbisComment comment) {
        List<String> tags = new ArrayList<>();
        // Null without tag
        PointerBuffer list = comment.comment_list_length() == 0 ? null : comment.comment_list();
        for (int i = 0; list != null && i < list.remaining(); ++i)
            tags.add(MemoryUtil.memUTF8(list.get(i)));
        return tags;
    }

    /**
     * The start and the end of the loop, in samples: those of the tags, or the whole file without them, or if they are
     * wrong (a WARNING). LOOPLENGTH is read before LOOPEND.
     */
    static long[] Loop(List<String> tags, long frames, String path) {
        long[] whole = {0, frames};
        String start = Value(tags, "LOOPSTART");
        String length = Value(tags, "LOOPLENGTH");
        String end = Value(tags, "LOOPEND");
        if (start == null && length == null && end == null)
            return whole;

        String problem;
        if (start == null || (length == null && end == null)) {
            problem = "LOOPSTART with LOOPLENGTH or LOOPEND are expected";
        } else {
            try {
                long first = Long.parseLong(start);
                long last = length != null ? Math.addExact(first, Long.parseLong(length)) : Long.parseLong(end);
                if (first >= 0 && first < last && last <= frames)
                    return new long[]{first, last};
                problem = "from " + first + " to " + last + " in a file of " + frames + " samples";
            } catch (NumberFormatException | ArithmeticException e) {
                problem = "not a number of samples: " + start + ", " + (length != null ? length : end);
            }
        }
        Logger.Warn(Logger.CATEGORY_RESOURCES, "The loop points of the sound " + path + " are wrong, the whole file "
                + "loops: " + problem);
        return whole;
    }

    private static String Value(List<String> tags, String name) {
        for (String tag : tags) {
            int equals = tag.indexOf('=');
            if (equals != -1 && tag.substring(0, equals).toUpperCase(Locale.ROOT).equals(name))
                return tag.substring(equals + 1).trim();
        }
        return null;
    }

    @Override
    public int channels() { return channels; }

    @Override
    public int sampleRate() { return sampleRate; }

    @Override
    public long frames() { return frames; }

    @Override
    public long loopStart() { return loopStart; }

    @Override
    public long loopEnd() { return loopEnd; }

    @Override
    public long bytes() { return vorbis.capacity(); }

    @Override
    public ISoundStream open() {
        return new Reading(open(vorbis), channels, frames);
    }

    @Override
    public void release() {
        MemoryUtil.memFree(vorbis);
    }

    @Override
    public String toString() { return path; }

    private static final class Reading implements ISoundStream {
        private final int channels;
        private final long frames;
        private long decoder;
        private long position;

        Reading(long decoder, int channels, long frames) {
            this.decoder = decoder;
            this.channels = channels;
            this.frames = frames;
        }

        // Never past the length told: a truncated file may still have a few samples after it
        @Override
        public int read(ShortBuffer samples) {
            int wanted = (int) Math.min(samples.remaining() / channels, frames - position);
            if (wanted == 0)
                return 0;
            int start = samples.position();
            int limit = samples.limit();
            samples.limit(start + wanted * channels);
            int read = stb_vorbis_get_samples_short_interleaved(decoder, channels, samples);
            samples.limit(limit).position(start + read * channels);
            position += read;
            return read;
        }

        @Override
        public void seek(long frame) {
            if (frame < 0 || frame > frames)
                throw new IllegalArgumentException("The position " + frame + " is not in the " + frames + " samples");
            // STB Vorbis refuses the end itself: nothing is read from there
            if (frame < frames && !stb_vorbis_seek(decoder, (int) frame))
                throw new IllegalStateException("The decoder can't go to the sample " + frame);
            position = frame;
        }

        @Override
        public void close() {
            if (decoder != NULL)
                stb_vorbis_close(decoder);
            decoder = NULL;
        }
    }
}
