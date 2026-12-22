package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.utils.Logger;
import org.joml.Vector3fc;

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
        float duration;
        float pitch;
    }

    private final SilentSoundListener listener = new SilentSoundListener();
    // The durations by buffer, filled by the workers too; the buffers are names only, never 0 (no buffer)
    private final Map<Integer, Float> durations = new ConcurrentHashMap<>();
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
            if (!voice.playing)
                continue;
            voice.seconds += (double) seconds * voice.pitch;
            if (voice.seconds < voice.duration)
                continue;
            if (voice.loop && voice.duration > 0)
                voice.seconds %= voice.duration;
            else
                voice.playing = false;
        }
    }

    @Override
    public boolean isConnected() {
        return true;
    }

    @Override
    public void setSpace(int voice, boolean relative, Vector3fc position, Vector3fc speed, float referenceDistance) {
        // Nothing is heard from anywhere
    }

    @Override
    public boolean play(int voice, int buffer, float seconds, boolean loop, float volume, float pitch) {
        Voice played = voices[voice];
        Float duration = durations.get(buffer);
        if (duration == null) {
            Logger.Error(Logger.CATEGORY_SOUND, "The buffer " + buffer + " does not exist: not played");
            return false;
        }
        played.buffer = buffer;
        played.duration = duration;
        played.seconds = seconds;
        played.loop = loop;
        played.pitch = pitch;
        played.playing = true;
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
        voices[voice].playing = false;
        voices[voice].buffer = 0;
    }

    @Override
    public boolean isPlaying(int voice) {
        return voices[voice].playing;
    }

    @Override
    public float playedSeconds(int voice) {
        return (float) voices[voice].seconds;
    }

    @Override
    public ISoundListener getListener() {
        return listener;
    }

    @Override
    public boolean isSilent() {
        return true;
    }

    @Override
    public int createBuffer(SoundLoadInfo info) {
        int buffer = lastBuffer.incrementAndGet();
        durations.put(buffer, info.duration());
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
        durations.remove(bufferId);
    }

    @Override
    public void closeVoices() {
        voices = new Voice[0];
    }

    @Override
    public void terminate() {
        durations.clear();
    }
}
