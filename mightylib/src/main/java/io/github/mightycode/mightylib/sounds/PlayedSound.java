package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.resources.sound.SoundData;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * A sound of a SoundService: what it plays, where it is in its life, and the voice it has now, if any. The one of a
 * sound played once and forgotten is never given to the game: the service uses it again for another sound.
 */
final class PlayedSound implements ISound {
    static final int NO_VOICE = -1;

    private final SoundService service;

    // What it plays: set at its launch
    String name;
    SoundData data;
    // The buffer of the data and its duration, 0 while there is nothing to play
    int buffer;
    float duration;

    // Its settings; those the voice has are compared to them at the end of each tick
    String node;
    float volume;
    float pitch;
    boolean loop;
    ESoundPriority priority;
    boolean resumable;
    boolean resumableChosen;
    boolean relative;
    final Vector3f position = new Vector3f();
    final Vector3f speed = new Vector3f();
    float referenceDistance;

    // Its life: in a list of the service until the end of the tick where it ended
    boolean once;
    boolean listed;
    boolean started;
    boolean ended = true;
    boolean paused;
    float delay;
    double played;
    // The order of the launches: the lowest is the oldest
    long order;

    // Its voice
    int voice = NO_VOICE;
    // Launched or resumed since the last sharing of the voices: it takes one without the margin of a virtual sound
    boolean fresh;
    // Left without voice: heard again only if it is resumable
    boolean dropped;
    float heard;
    float sentVolume;
    float sentPitch;
    boolean sentLoop;
    boolean spaceChanged;

    // The gain of its node, read again when the tree changes
    private float nodeGain;
    private int gainVersion = -1;

    PlayedSound(SoundService service) {
        this.service = service;
    }

    void set(SoundSettings settings) {
        name = settings.name();
        priority = settings.priority();
        resumable = settings.isResumable();
        resumableChosen = settings.isResumableChosen();
        delay = settings.delay();
        set(settings.node(), settings.volume(), settings.pitch(), settings.isLooping());
        relative = settings.isRelative();
        position.set(settings.position());
        speed.set(settings.speed());
        referenceDistance = settings.referenceDistance();
    }

    // Heard at the listener, at its own pitch
    void setOnce(SoundData sound, String node, float volume) {
        once = true;
        name = sound.getDataName();
        data = sound;
        priority = ESoundPriority.NORMAL;
        resumableChosen = false;
        delay = 0;
        set(node, volume, 1, false);
        relative = true;
        position.zero();
        speed.zero();
        referenceDistance = 1;
    }

    private void set(String node, float volume, float pitch, boolean loop) {
        this.node = node;
        gainVersion = -1;
        this.volume = volume;
        this.pitch = pitch;
        this.loop = loop;
    }

    // Its time runs
    boolean runs() {
        return started && !ended && !paused;
    }

    boolean comesBack() {
        return resumableChosen ? resumable : loop;
    }

    float nodeGain(GainTree tree) {
        if (gainVersion != tree.version()) {
            gainVersion = tree.version();
            nodeGain = node == null ? 1 : tree.gain(node);
        }
        return nodeGain;
    }

    @Override
    public String name() { return name; }

    @Override
    public String node() { return node; }

    @Override
    public ESoundState state() {
        if (ended)
            return ESoundState.ENDED;
        if (paused)
            return ESoundState.PAUSED;
        return started ? ESoundState.PLAYING : ESoundState.WAITING;
    }

    @Override
    public boolean isVirtual() {
        return runs() && voice == NO_VOICE;
    }

    @Override
    public float playedSeconds() { return (float) played; }

    @Override
    public boolean playsFallback() {
        return false;
    }

    @Override
    public void play() {
        service.play(this);
    }

    @Override
    public void restart() {
        service.launch(this);
    }

    @Override
    public void pause() {
        service.pause(this);
    }

    @Override
    public void stop() {
        service.end(this);
    }

    @Override
    public PlayedSound setVolume(float volume) {
        this.volume = SoundSettings.CheckVolume(volume);
        return this;
    }

    @Override
    public float volume() { return volume; }

    @Override
    public float finalVolume() {
        return service.volumeOf(this);
    }

    @Override
    public PlayedSound setPitch(float pitch) {
        this.pitch = SoundSettings.CheckPitch(pitch);
        return this;
    }

    @Override
    public float pitch() { return pitch; }

    @Override
    public PlayedSound setLoop(boolean loop) {
        this.loop = loop;
        return this;
    }

    @Override
    public boolean isLooping() { return loop; }

    @Override
    public PlayedSound setRelative(boolean relative) {
        this.relative = relative;
        spaceChanged = true;
        return this;
    }

    @Override
    public boolean isRelative() { return relative; }

    @Override
    public PlayedSound setPosition(Vector3fc position) {
        this.position.set(position);
        spaceChanged = true;
        return this;
    }

    @Override
    public Vector3f position() { return new Vector3f(position); }

    @Override
    public PlayedSound setSpeed(Vector3fc speed) {
        this.speed.set(speed);
        spaceChanged = true;
        return this;
    }

    @Override
    public PlayedSound setReferenceDistance(float distance) {
        referenceDistance = SoundSettings.CheckReferenceDistance(distance);
        spaceChanged = true;
        return this;
    }

    @Override
    public ESoundPriority priority() { return priority; }

    @Override
    public String toString() {
        return name + " " + state();
    }
}
