package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.utils.Logger;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The device without output: nothing is heard, but the time of its voices runs as with a real one (a sound lasts its
 * duration, at its pitch). For an engine without sound card, and for the tests.
 */
public final class SilentSoundDevice implements ISoundDevice {
    private static final class Voice {
        int buffer;
        boolean playing;
        boolean loop;
        double seconds;
        Content content;
        float pitch;
        // The voice whose time is its own: the first one of those played together, itself alone
        Voice leader = this;
    }

    // What a buffer or a stream plays, in seconds
    private static final class Content {
        final float duration;
        final double loopStart;
        final double loopEnd;
        // Null for a buffer
        final ISoundStreamSource source;

        Content(float duration, double loopStart, double loopEnd, ISoundStreamSource source) {
            this.duration = duration;
            this.loopStart = loopStart;
            this.loopEnd = loopEnd;
            this.source = source;
        }

        void release() {
            if (source != null)
                source.release();
        }
    }

    // By buffer, filled by the workers too; the buffers are names only, never 0 (no buffer)
    private final Map<Integer, Content> contents = new ConcurrentHashMap<>();
    private final AtomicInteger lastBuffer = new AtomicInteger();
    private Voice[] voices = {};

    @Override
    public int openVoices(int wanted) {
        voices = new Voice[wanted];
        for (int voice = 0; voice < wanted; ++voice)
            voices[voice] = new Voice();
        return wanted;
    }

    @Override
    public void update(float seconds) {
        for (Voice voice : voices) {
            if (!voice.playing || voice.leader != voice)
                continue;
            voice.seconds += (double) seconds * voice.pitch;
            Content content = voice.content;
            if (voice.loop && content.duration > 0)
                voice.seconds = SoundLoop.Inside(voice.seconds, content.loopStart, content.loopEnd);
            else if (voice.seconds >= content.duration)
                voice.playing = false;
        }
    }

    @Override
    public boolean isConnected() {
        return true;
    }

    @Override
    public void setPan(int voice, boolean placed, float pan) {
        // Nothing is heard
    }

    @Override
    public boolean play(int voice, int buffer, float seconds, boolean loop, float volume, float pitch) {
        stop(voice);
        Voice played = voices[voice];
        Content content = contents.get(buffer);
        if (content == null) {
            Logger.Error(Logger.CATEGORY_SOUND, "The buffer " + buffer + " does not exist: not played");
            return false;
        }
        played.buffer = buffer;
        played.content = content;
        played.seconds = seconds;
        played.loop = loop;
        played.pitch = pitch;
        played.playing = true;
        return true;
    }

    @Override
    public boolean playTogether(int[] voices, int[] streams, float seconds, boolean loop, float[] volumes) {
        for (int voice : voices)
            stop(voice);
        Content first = contents.get(streams[0]);
        for (int stream : streams) {
            if (!SoundLoop.AcceptTogether(first.source, contents.get(stream).source))
                return false;
        }
        for (int i = 0; i < voices.length; ++i) {
            play(voices[i], streams[i], seconds, loop, volumes[i], 1);
            this.voices[voices[i]].leader = this.voices[voices[0]];
        }
        return true;
    }

    @Override
    public void setVolume(int voice, float volume) {
        // Nothing is heard
    }

    @Override
    public void setPitch(int voice, float pitch) {
        voices[voice].pitch = pitch;
    }

    @Override
    public void setLoop(int voice, boolean loop) {
        voices[voice].loop = loop;
    }

    @Override
    public void stop(int voice) {
        Voice stopped = voices[voice];
        Voice leader = stopped.leader;
        for (Voice other : voices) {
            if (other.leader == leader) {
                other.playing = false;
                other.leader = other;
            }
        }
        stopped.buffer = 0;
    }

    @Override
    public boolean isPlaying(int voice) {
        return voices[voice].leader.playing;
    }

    @Override
    public float playedSeconds(int voice) {
        return (float) voices[voice].leader.seconds;
    }

    @Override
    public boolean isSilent() {
        return true;
    }

    @Override
    public int createBuffer(SoundLoadInfo info) {
        int buffer = lastBuffer.incrementAndGet();
        contents.put(buffer, new Content(info.duration(), 0, info.duration(), null));
        return buffer;
    }

    // Nothing is decoded: its lengths are enough
    @Override
    public int createStream(ISoundStreamSource source) {
        if (!SoundLoop.Accept(source))
            return -1;
        int buffer = lastBuffer.incrementAndGet();
        contents.put(buffer, new Content((float) SoundLoop.Seconds(source.frames(), source),
                SoundLoop.Seconds(source.loopStart(), source), SoundLoop.Seconds(source.loopEnd(), source), source));
        return buffer;
    }

    // As OpenAL, which refuses to delete a buffer that a voice holds
    @Override
    public void deleteBuffer(int bufferId) {
        for (Voice voice : voices) {
            if (voice.buffer == bufferId) {
                Logger.Error(Logger.CATEGORY_SOUND, "The buffer " + bufferId + " is held by a voice: not deleted");
                return;
            }
        }
        Content content = contents.remove(bufferId);
        if (content != null)
            content.release();
    }

    @Override
    public int keptStreams() {
        int kept = 0;
        for (Content content : contents.values()) {
            if (content.source != null)
                ++kept;
        }
        return kept;
    }

    @Override
    public void closeVoices() {
        voices = new Voice[0];
    }

    @Override
    public void terminate() {
        contents.values().forEach(Content::release);
        contents.clear();
    }
}
