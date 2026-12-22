package io.github.mightycode.mightylib.sounds;

import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.Arrays;

// The device without output, that keeps what it is told, gives fewer voices than wanted and refuses to play when the
// test says so
final class RecordingSoundDevice implements ISoundDevice {
    final SilentSoundDevice silent = new SilentSoundDevice();
    int maxVoices = Integer.MAX_VALUE;
    boolean refusesToPlay;
    boolean connected = true;
    boolean terminated;
    // By voice
    float[] volumes;
    float[] pitches;
    Vector3f[] positions;
    // The calls of play, and the calls that change a voice (volume, pitch, loop, space)
    int plays;
    int changes;

    @Override
    public int openVoices(int wanted) {
        int made = silent.openVoices(Math.min(wanted, maxVoices));
        volumes = new float[made];
        pitches = new float[made];
        positions = new Vector3f[made];
        Arrays.setAll(positions, voice -> new Vector3f());
        return made;
    }

    // The loss of the output: OpenAL stops every voice
    void cut() {
        for (int voice = 0; voice < volumes.length; ++voice)
            silent.stop(voice);
    }

    @Override
    public boolean isConnected() {
        return connected;
    }

    @Override
    public void update(float seconds) {
        silent.update(seconds);
    }

    @Override
    public void setSpace(int voice, boolean relative, Vector3fc position, Vector3fc speed, float referenceDistance) {
        positions[voice].set(position);
        ++changes;
    }

    @Override
    public boolean play(int voice, int buffer, float seconds, boolean loop, float volume, float pitch) {
        if (refusesToPlay)
            return false;
        volumes[voice] = volume;
        pitches[voice] = pitch;
        ++plays;
        return silent.play(voice, buffer, seconds, loop, volume, pitch);
    }

    @Override
    public void setVolume(int voice, float volume) {
        volumes[voice] = volume;
        ++changes;
    }

    @Override
    public void setPitch(int voice, float pitch) {
        pitches[voice] = pitch;
        ++changes;
        silent.setPitch(voice, pitch);
    }

    @Override
    public void setLoop(int voice, boolean loop) {
        ++changes;
        silent.setLoop(voice, loop);
    }

    @Override
    public void stop(int voice) {
        silent.stop(voice);
    }

    @Override
    public boolean isPlaying(int voice) {
        return silent.isPlaying(voice);
    }

    @Override
    public float playedSeconds(int voice) {
        return silent.playedSeconds(voice);
    }

    @Override
    public ISoundListener getListener() {
        return silent.getListener();
    }

    @Override
    public boolean isSilent() {
        return true;
    }

    @Override
    public int createBuffer(SoundLoadInfo info) {
        return silent.createBuffer(info);
    }

    @Override
    public void deleteBuffer(int bufferId) {
        silent.deleteBuffer(bufferId);
    }

    @Override
    public void closeVoices() {
        silent.closeVoices();
    }

    @Override
    public void terminate() {
        terminated = true;
        silent.terminate();
    }
}
