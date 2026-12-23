package io.github.mightycode.mightylib.sounds;

// The device without output, that keeps what it is told, gives fewer voices than wanted and refuses to play when the
// test says so
final class RecordingSoundDevice implements ISoundDevice {
    final SilentSoundDevice silent = new SilentSoundDevice();
    int maxVoices = Integer.MAX_VALUE;
    boolean refusesToPlay;
    boolean connected = true;
    boolean terminated;
    // The position moves by steps of this duration, in seconds, as the one of a mixer; 0 for none
    float step;
    // By voice
    int[] buffers;
    float[] volumes;
    float[] pitches;
    boolean[] placed;
    float[] pans;
    // The calls of play, and the calls that change a voice (volume, pitch, loop, pan)
    int plays;
    // Among them, those of playTogether
    int groupPlays;
    int changes;

    @Override
    public int openVoices(int wanted) {
        int made = silent.openVoices(Math.min(wanted, maxVoices));
        buffers = new int[made];
        volumes = new float[made];
        pitches = new float[made];
        placed = new boolean[made];
        pans = new float[made];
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
    public void setPan(int voice, boolean placed, float pan) {
        this.placed[voice] = placed;
        pans[voice] = pan;
        ++changes;
    }

    @Override
    public boolean play(int voice, int buffer, float seconds, boolean loop, float volume, float pitch) {
        if (refusesToPlay)
            return false;
        buffers[voice] = buffer;
        volumes[voice] = volume;
        pitches[voice] = pitch;
        ++plays;
        return silent.play(voice, buffer, seconds, loop, volume, pitch);
    }

    @Override
    public boolean playTogether(int[] voices, int[] streams, float seconds, boolean loop, float[] volumes) {
        if (refusesToPlay)
            return false;
        for (int i = 0; i < voices.length; ++i) {
            buffers[voices[i]] = streams[i];
            this.volumes[voices[i]] = volumes[i];
            pitches[voices[i]] = 1;
        }
        ++plays;
        ++groupPlays;
        return silent.playTogether(voices, streams, seconds, loop, volumes);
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
        float played = silent.playedSeconds(voice);
        return step == 0 ? played : (float) Math.floor(played / step) * step;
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
    public int createStream(ISoundStreamSource source) {
        return silent.createStream(source);
    }

    @Override
    public void deleteBuffer(int bufferId) {
        silent.deleteBuffer(bufferId);
    }

    @Override
    public int keptStreams() {
        return silent.keptStreams();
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
