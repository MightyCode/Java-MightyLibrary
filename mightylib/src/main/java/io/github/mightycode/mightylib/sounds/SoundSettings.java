package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.main.utils.IClock;
import io.github.mightycode.mightylib.utils.math.geometry.ITarget2D;

import java.util.Objects;

/**
 * How a sound is played ({@link ISoundService#play(SoundSettings)}): its name, its node of the gain tree, its volume,
 * its pitch, its place... Each setter returns the settings. They are copied at each launch: the same object serves for
 * any number of sounds, and changing it changes none of the sounds already launched.
 */
public final class SoundSettings {
    private final String name;
    // Null: not given
    private String node;
    private float volume = 1;
    private float pitch = 1;
    // Null: the time of the game
    private IClock clock;
    private boolean loop;
    // Null: not given
    private ESoundPriority priority;
    private boolean resumable;
    // Otherwise a looping sound only
    private boolean resumableChosen;
    private boolean acrossScenes;
    private float delay;
    private float startAt;
    private boolean placed;
    private float x;
    private float y;
    private float width;
    private float height;
    // Null: the position
    private ITarget2D target;
    // A given side instead of a place: never both
    private boolean panned;
    private float pan;
    // 0 for these two: from the width of the view
    private float range;
    private float panWidth;
    private float fullVolumeRadius;
    // Otherwise the one of the description of the sound: 0 given is not the same
    private boolean fullVolumeRadiusChosen;
    // Null: not given
    private ISoundFalloff falloff;

    /** @param name the name of the sound in the resources */
    public SoundSettings(String name) {
        this.name = Objects.requireNonNull(name, "The name of the sound");
    }

    public SoundSettings copy() {
        SoundSettings copy = new SoundSettings(name);
        copy.node = node;
        copy.volume = volume;
        copy.pitch = pitch;
        copy.clock = clock;
        copy.loop = loop;
        copy.priority = priority;
        copy.resumable = resumable;
        copy.resumableChosen = resumableChosen;
        copy.acrossScenes = acrossScenes;
        copy.delay = delay;
        copy.startAt = startAt;
        copy.placed = placed;
        copy.x = x;
        copy.y = y;
        copy.width = width;
        copy.height = height;
        copy.target = target;
        copy.panned = panned;
        copy.pan = pan;
        copy.range = range;
        copy.panWidth = panWidth;
        copy.fullVolumeRadius = fullVolumeRadius;
        copy.fullVolumeRadiusChosen = fullVolumeRadiusChosen;
        copy.falloff = falloff;
        return copy;
    }

    public String name() { return name; }

    /**
     * The node of the gain tree whose gain multiplies the volume; not given or {@code null}, the one of the description
     * of the sound, else the node {@code sfx} if the project has it, otherwise the root of its tree.
     */
    public SoundSettings node(String node) {
        this.node = node;
        return this;
    }

    /** {@code null} when it is not given. */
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

    /**
     * The clock whose pause and speed the sound follows, under a node that follows those of the game
     * ({@link ISoundService#setNodeFollowsGameTime}, {@link ISoundService#setNodePitchFollowsGameTime}): the one of a
     * world paused or slowed down alone. {@code null}, the default: the time of the game.
     */
    public SoundSettings clock(IClock clock) {
        this.clock = clock;
        return this;
    }

    /** {@code null} for the time of the game. */
    public IClock clock() { return clock; }

    /** The sound starts again at its end, until it is stopped. */
    public SoundSettings loop() {
        return loop(true);
    }

    public SoundSettings loop(boolean loop) {
        this.loop = loop;
        return this;
    }

    public boolean isLooping() { return loop; }

    /**
     * Which sounds are heard when there are too many; not given or {@code null}, the priority of the description of the
     * sound, else {@link ESoundPriority#NORMAL}.
     */
    public SoundSettings priority(ESoundPriority priority) {
        this.priority = priority;
        return this;
    }

    /** {@code null} when it is not given. */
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
     * file loaded until its end; otherwise it stops with its scene. A looping one plays until it is stopped. A placed
     * one lets its target go with its scene and keeps the volume and the side it had, until it is placed again.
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

    /**
     * Where the sound starts, in seconds of its file; 0 by default. The first time only, as the delay: played again, it
     * starts from 0. Past its end, a loop starts in its loop, another sound ends at once.
     */
    public SoundSettings startAt(float seconds) {
        startAt = CheckPlayedSeconds(seconds);
        return this;
    }

    public float startAt() { return startAt; }

    /**
     * Places the sound in the world, in units: its volume and its side come from the listener of its scene
     * ({@link ISoundService#getListener}). Without position, it is heard everywhere, at its volume. Replaces a target
     * and a {@link #pan}.
     */
    public SoundSettings position(float x, float y) {
        CheckPosition(x, y);
        placed = true;
        this.x = x;
        this.y = y;
        target = null;
        forgetPan();
        return this;
    }

    /**
     * Places the sound on a target instead of a {@link #position}: read at the launch then at each tick, even while the
     * time of the game is paused, until the sound is placed elsewhere or its scene ends ({@link ISound#follow}).
     */
    public SoundSettings follow(ITarget2D target) {
        this.target = Objects.requireNonNull(target, "The target of the sound " + name);
        placed = true;
        x = 0;
        y = 0;
        forgetPan();
        return this;
    }

    /**
     * Gives the sound its side, from -1 (left) to 1 (right), instead of a place in the world: heard at its volume,
     * whatever the listener. Replaces a {@link #position} or a target. The player still brings it to the middle
     * ({@link ISoundService#setPanStrength}).
     */
    public SoundSettings pan(float pan) {
        this.pan = CheckPan(pan);
        panned = true;
        placed = false;
        x = 0;
        y = 0;
        target = null;
        return this;
    }

    /** From -1 (left) to 1 (right); 0 when it is not given. */
    public float pan() { return pan; }

    /** Its side was given ({@link #pan(float)}): 0 given, a stereo file is mixed into one point, in the middle. */
    public boolean isPanned() { return panned; }

    private void forgetPan() {
        panned = false;
        pan = 0;
    }

    /** What the sound follows, {@code null} for none. */
    public ITarget2D target() { return target; }

    public boolean isPlaced() { return placed; }

    /** In units of the world; 0 until the sound has a {@link #position}. */
    public float x() { return x; }

    /** In units of the world, downwards; 0 until the sound has a {@link #position}. */
    public float y() { return y; }

    /**
     * Gives a placed sound an extent (a river, a crowd), a box centered on its position, in units from 0; a point by
     * default. Its distance and its side are those of the point of the box nearest to the listener: inside, the sound
     * has its whole volume, in the middle.
     */
    public SoundSettings size(float width, float height) {
        CheckSize(width, height);
        this.width = width;
        this.height = height;
        return this;
    }

    /** Of the box of the source, in units; 0 for a point. */
    public float width() { return width; }

    /** Of the box of the source, in units; 0 for a point. */
    public float height() { return height; }

    /**
     * The distance to the listener, in units and above 0, from which a placed sound is no longer heard; by default, the
     * one of the description of the sound, else the width of the view of its scene (without the zoom of its camera).
     */
    public SoundSettings range(float distance) {
        range = CheckRange(distance);
        return this;
    }

    /** 0 when it is not given. */
    public float range() { return range; }

    /**
     * The distance to the listener, in units, up to which a placed sound keeps its whole volume; by default, the one of
     * the description of the sound, else 0.
     */
    public SoundSettings fullVolumeRadius(float distance) {
        fullVolumeRadius = CheckFullVolumeRadius(distance);
        fullVolumeRadiusChosen = true;
        return this;
    }

    /** 0 when it is not given. */
    public float fullVolumeRadius() { return fullVolumeRadius; }

    boolean isFullVolumeRadiusChosen() { return fullVolumeRadiusChosen; }

    /**
     * The horizontal gap to the listener, in units and above 0, from which a placed sound is the most on its side
     * ({@link ISoundService#setPanStrength}); by default, the one of the description of the sound, else half the width
     * of the view of its scene (without the zoom of its camera).
     */
    public SoundSettings panWidth(float distance) {
        panWidth = CheckPanWidth(distance);
        return this;
    }

    /** 0 when it is not given. */
    public float panWidth() { return panWidth; }

    /**
     * How the volume of a placed sound falls from its full volume radius to its range; by default, the one of the
     * description of the sound, else {@link ISoundFalloff#LINEAR}.
     */
    public SoundSettings falloff(ISoundFalloff falloff) {
        this.falloff = Objects.requireNonNull(falloff, "The falloff of the sound " + name);
        return this;
    }

    /** {@code null} when it is not given. */
    public ISoundFalloff falloff() { return falloff; }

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

    static float CheckPan(float pan) {
        if (!(pan >= -1 && pan <= 1))
            throw new IllegalArgumentException("The pan of a sound is a number from -1 (left) to 1 (right), not " + pan);
        return pan;
    }

    static void CheckPosition(float x, float y) {
        if (!Float.isFinite(x) || !Float.isFinite(y))
            throw new IllegalArgumentException("A position is made of two finite numbers, not (" + x + ", " + y + ")");
    }

    static void CheckSize(float width, float height) {
        if (!(width >= 0 && height >= 0) || Float.isInfinite(width) || Float.isInfinite(height))
            throw new IllegalArgumentException("The size of a sound is made of two numbers from 0, not (" + width + ", "
                    + height + ")");
    }

    static float CheckFadeOut(float seconds) {
        if (!(seconds >= 0) || Float.isInfinite(seconds))
            throw new IllegalArgumentException("The fade out of a sound is a number of seconds from 0, not " + seconds);
        return seconds;
    }

    static float CheckPlayedSeconds(float seconds) {
        if (!(seconds >= 0) || Float.isInfinite(seconds))
            throw new IllegalArgumentException("A position in a sound is a number of seconds from 0, not " + seconds);
        return seconds;
    }

    static float CheckRange(float distance) {
        return CheckAboveZero(distance, "range");
    }

    static float CheckPanWidth(float distance) {
        return CheckAboveZero(distance, "pan width");
    }

    private static float CheckAboveZero(float distance, String what) {
        if (!(distance > 0) || Float.isInfinite(distance))
            throw new IllegalArgumentException("The " + what + " of a sound is a number above 0, not " + distance);
        return distance;
    }

    static float CheckFullVolumeRadius(float distance) {
        if (!(distance >= 0) || Float.isInfinite(distance))
            throw new IllegalArgumentException("The full volume radius of a sound is a number from 0, not "
                    + distance);
        return distance;
    }
}
