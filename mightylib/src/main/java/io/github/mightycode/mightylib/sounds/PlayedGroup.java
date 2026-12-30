package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.main.utils.IClock;
import io.github.mightycode.mightylib.resources.sound.SoundData;

import java.util.Arrays;
import java.util.List;

/** Sounds of a SoundService played as one: where they are in their life, and their voices, all or none. */
final class PlayedGroup implements ISoundGroup {
    private final SoundService service;

    final List<SoundData> sounds;
    final String node;
    final boolean loop;
    final boolean acrossScenes;
    // Those of the voices, while it has them
    final int[] voices;
    // Of the sounds; the first one is 0 while one of them is not loaded
    final int[] buffers;
    private final float[] volumes;
    // What is heard of each sound at this tick, and what its voice was told
    final float[] heard;
    final float[] sent;
    boolean sentMono;
    // Whose pause and speed it follows, null for the time of the game
    IClock clock;
    // It has or had a clock: its pause is looked at at each tick
    boolean ownTime;
    // The speed of that time heard now, and what the voices were told
    float timePitch = 1;
    float sentPitch;

    // Of the first sound
    float duration;
    float loopStart;
    float loopEnd;

    boolean listed;
    boolean started;
    boolean ended = true;
    boolean paused;
    boolean gamePaused;
    // Launched while the time of the game was paused: this pause does not hold it
    boolean launchedInPause;
    // A pause ended since the last tick: its time goes on from the next one
    boolean resumed;
    double played;
    boolean hasVoices;
    // The scene it stops with, or the engine
    Object owner;
    // It holds its data under this name, from its launch to its end; null for a group of a scene
    String holder;

    // The gain of its node, read again when the tree changes
    private float nodeGain;
    private int gainVersion = -1;

    PlayedGroup(SoundService service, SoundGroupSettings settings, String node) {
        this.service = service;
        this.node = node;
        sounds = List.copyOf(settings.sounds());
        loop = settings.isLooping();
        acrossScenes = settings.isAcrossScenes();
        clock = settings.clock();
        ownTime = clock != null;
        int count = sounds.size();
        voices = new int[count];
        buffers = new int[count];
        volumes = new float[count];
        heard = new float[count];
        sent = new float[count];
        for (int i = 0; i < count; ++i)
            volumes[i] = settings.volume(i);
    }

    boolean isReady() {
        return buffers[0] != 0;
    }

    void forgetBuffers() {
        Arrays.fill(buffers, 0);
    }

    boolean isHeld() {
        return paused || gamePaused;
    }

    // Its time runs
    boolean runs() {
        return started && !ended && !isHeld() && isReady();
    }

    float nodeGain(GainTree tree) {
        if (gainVersion != tree.version()) {
            gainVersion = tree.version();
            nodeGain = node == null ? 1 : tree.gain(node);
        }
        return nodeGain;
    }

    @Override
    public List<SoundData> sounds() { return sounds; }

    @Override
    public ESoundState state() {
        if (ended)
            return ESoundState.ENDED;
        if (paused)
            return ESoundState.PAUSED;
        if (!started || !isReady())
            return ESoundState.WAITING;
        return gamePaused ? ESoundState.PAUSED : ESoundState.PLAYING;
    }

    @Override
    public boolean isVirtual() {
        return runs() && !hasVoices;
    }

    @Override
    public float playedSeconds() { return (float) played; }

    @Override
    public float pitch() { return timePitch; }

    @Override
    public void setClock(IClock clock) {
        this.clock = clock;
        ownTime |= clock != null;
    }

    @Override
    public PlayedGroup setVolume(int index, float volume) {
        volumes[index] = SoundSettings.CheckVolume(volume);
        return this;
    }

    @Override
    public float volume(int index) { return volumes[index]; }

    @Override
    public float finalVolume(int index) {
        return service.volumeOf(this, index);
    }

    @Override
    public String node() { return node; }

    @Override
    public boolean isLooping() { return loop; }

    @Override
    public boolean isAcrossScenes() { return acrossScenes; }

    @Override
    public void pause() {
        service.pause(this);
    }

    @Override
    public void play() {
        service.play(this);
    }

    @Override
    public PlayedGroup seek(float seconds) {
        service.seek(this, SoundSettings.CheckPlayedSeconds(seconds));
        return this;
    }

    @Override
    public void stop() {
        service.end(this);
    }
}
