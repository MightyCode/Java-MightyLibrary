package io.github.mightycode.mightylib.sounds;

import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.Objects;

/**
 * How a sound is played ({@link ISoundService#play(SoundSettings)}): its name, its node of the gain tree, its volume, its
 * pitch, its place... Each setter returns the settings. They are copied at each launch: the same object serves for any
 * number of sounds, and changing it changes none of the sounds already launched.
 */
public final class SoundSettings {
    /** The node of the gain tree of a sound whose settings name none. */
    public static final String DEFAULT_NODE = "global";

    private final String name;
    private String node = DEFAULT_NODE;
    private float volume = 1;
    private float pitch = 1;
    private boolean loop;
    private ESoundPriority priority = ESoundPriority.NORMAL;
    private boolean resumable;
    // Otherwise a looping sound only
    private boolean resumableChosen;
    private boolean acrossScenes;
    private float delay;
    private boolean relative;
    private final Vector3f position = new Vector3f();
    private final Vector3f speed = new Vector3f();
    private float referenceDistance = 1;

    /** @param name the name of the sound in the resources */
    public SoundSettings(String name) {
        this.name = Objects.requireNonNull(name, "The name of the sound");
    }

    public SoundSettings copy() {
        SoundSettings copy = new SoundSettings(name);
        copy.node = node;
        copy.volume = volume;
        copy.pitch = pitch;
        copy.loop = loop;
        copy.priority = priority;
        copy.resumable = resumable;
        copy.resumableChosen = resumableChosen;
        copy.acrossScenes = acrossScenes;
        copy.delay = delay;
        copy.relative = relative;
        copy.position.set(position);
        copy.speed.set(speed);
        copy.referenceDistance = referenceDistance;
        return copy;
    }

    public String name() { return name; }

    /**
     * The node of the gain tree whose gain multiplies the volume ({@link #DEFAULT_NODE} by default), {@code null} for
     * none.
     */
    public SoundSettings node(String node) {
        this.node = node;
        return this;
    }

    /** {@code null} for none. */
    public String node() { return node; }

    /** From 0 (1, the default: as recorded). */
    public SoundSettings volume(float volume) {
        this.volume = CheckVolume(volume);
        return this;
    }

    public float volume() { return volume; }

    /** The speed of the sound, above 0: 2 is twice as fast and one octave higher; 1 by default. */
    public SoundSettings pitch(float pitch) {
        this.pitch = CheckPitch(pitch);
        return this;
    }

    public float pitch() { return pitch; }

    /** The sound starts again at its end, until it is stopped. */
    public SoundSettings loop() {
        return loop(true);
    }

    public SoundSettings loop(boolean loop) {
        this.loop = loop;
        return this;
    }

    public boolean isLooping() { return loop; }

    /** {@link ESoundPriority#NORMAL} by default. */
    public SoundSettings priority(ESoundPriority priority) {
        this.priority = Objects.requireNonNull(priority, "The priority of the sound " + name);
        return this;
    }

    public ESoundPriority priority() { return priority; }

    /**
     * Whether the sound is heard again, at its position, when a voice is free after it was left without one; by
     * default, a looping sound only (the end of a short sound heard alone means nothing). To give to a long sound that
     * does not loop: a dialogue, a jingle.
     */
    public SoundSettings resumable(boolean resumable) {
        this.resumable = resumable;
        resumableChosen = true;
        return this;
    }

    public boolean isResumable() { return resumableChosen ? resumable : loop; }

    // False: resumable as long as it loops
    boolean isResumableChosen() { return resumableChosen; }

    /**
     * The sound goes on when the scene that launches it ends (a music, the click that leaves a menu), and keeps its
     * file loaded until its end; otherwise it stops with its scene. A looping one plays until it is stopped.
     */
    public SoundSettings acrossScenes() {
        return acrossScenes(true);
    }

    public SoundSettings acrossScenes(boolean acrossScenes) {
        this.acrossScenes = acrossScenes;
        return this;
    }

    public boolean isAcrossScenes() { return acrossScenes; }

    /** The time before the sound starts, in seconds; 0 by default. */
    public SoundSettings delay(float seconds) {
        if (!(seconds >= 0) || Float.isInfinite(seconds))
            throw new IllegalArgumentException("The delay of a sound is a number of seconds from 0, not " + seconds);
        delay = seconds;
        return this;
    }

    public float delay() { return delay; }

    /** The position is relative to the listener: at the default position, the sound is heard at its full volume. */
    public SoundSettings relative() {
        return relative(true);
    }

    public SoundSettings relative(boolean relative) {
        this.relative = relative;
        return this;
    }

    public boolean isRelative() { return relative; }

    /** In the space of the listener ({@link ISoundService#getListener}); the origin by default. */
    public SoundSettings position(float x, float y, float z) {
        position.set(x, y, z);
        return this;
    }

    public SoundSettings position(Vector3fc position) {
        this.position.set(position);
        return this;
    }

    /** A copy. */
    public Vector3f position() { return new Vector3f(position); }

    /** In units of the space of the listener per second: it changes the pitch heard, not the position. */
    public SoundSettings speed(Vector3fc speed) {
        this.speed.set(speed);
        return this;
    }

    /** A copy. */
    public Vector3f speed() { return new Vector3f(speed); }

    /** The distance to the listener, above 0, up to which the sound keeps its full volume; 1 by default. */
    public SoundSettings referenceDistance(float distance) {
        referenceDistance = CheckReferenceDistance(distance);
        return this;
    }

    public float referenceDistance() { return referenceDistance; }

    static float CheckVolume(float volume) {
        if (!(volume >= 0) || Float.isInfinite(volume))
            throw new IllegalArgumentException("The volume of a sound is a number from 0 (1: as recorded), not "
                    + volume);
        return volume;
    }

    static float CheckPitch(float pitch) {
        if (!(pitch > 0) || Float.isInfinite(pitch))
            throw new IllegalArgumentException("The pitch of a sound is a number above 0 (1: as recorded), not "
                    + pitch);
        return pitch;
    }

    static float CheckReferenceDistance(float distance) {
        if (!(distance > 0) || Float.isInfinite(distance))
            throw new IllegalArgumentException("The reference distance of a sound is a number above 0, not " + distance);
        return distance;
    }
}
