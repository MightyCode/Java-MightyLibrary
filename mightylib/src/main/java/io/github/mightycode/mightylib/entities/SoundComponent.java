package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.entities.internal.SoundNodes;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.utils.IClock;
import io.github.mightycode.mightylib.sounds.ESoundState;
import io.github.mightycode.mightylib.sounds.ISound;
import io.github.mightycode.mightylib.sounds.ISoundService;
import io.github.mightycode.mightylib.sounds.SoundSettings;
import io.github.mightycode.mightylib.sounds.internal.SoundAccess;
import io.github.mightycode.mightylib.utils.math.geometry.ITarget2D;
import org.joml.Vector2f;

/**
 * Carries a sound with its entity: heard from the middle of the entity at each tick (its carrier included, active or
 * not), or from an offset, and stopped when the entity leaves its world or the component leaves the entity. A looping
 * sound starts when the entity is awake; another one waits for {@link #play}. For a short sound that must be heard
 * after the entity is gone, {@link #setFinishesAlone}, or
 * {@link ISoundService#playOnce(io.github.mightycode.mightylib.resources.sound.SoundData, String, float, float, float,
 * float)}. Under a node of the gain tree that follows the time of the game
 * ({@link ISoundService#setNodeFollowsGameTime}, {@link ISoundService#setNodePitchFollowsGameTime}), the sound follows
 * the pause and the speed of the clock of the world, and the speed of the entity ({@link Entity#setTimeScale}).
 * Without a sound service, nothing is played. Main thread.
 */
public final class SoundComponent extends EntityComponent {
    /** The time a sound takes to fade out when it is stopped, in seconds, unless {@link #setFadeOut} changes it. */
    public static final float DEFAULT_FADE_OUT = 0.2f;

    private final SoundSettings settings;
    // The one target of its sounds: nothing is allocated nor done at each tick
    private final ITarget2D place = this::place;
    // From the top left corner of the entity, units; centered: the middle of the entity
    private float offsetX;
    private float offsetY;
    private boolean centered = true;
    private float fadeOut = DEFAULT_FADE_OUT;
    private boolean finishesAlone;
    private boolean autoPlay;

    // Asked before the entity is awake, instead of the automatic start: play or stop
    private boolean startAsked;
    private boolean starts;
    // Asked before the first launch in this world: where it starts; -1 for none
    private float sought = -1;
    // Null before the first launch in this world
    private ISound sound;
    // Stopped by the component: it may still fade out
    private boolean stopped;

    /**
     * @param settings copied; its place is the one of the entity, its size and its range are those given
     * @throws IllegalArgumentException for settings that have a position, a target or a pan, or that go on across the
     *                                  scenes: the sound is where its entity is and ends with it
     */
    public SoundComponent(SoundSettings settings) {
        if (settings.isPlaced() || settings.isPanned())
            throw new IllegalArgumentException("The sound " + settings.name() + " of a component has no place of its "
                    + "own: it is heard from its entity (setOffset)");
        if (settings.isAcrossScenes())
            throw new IllegalArgumentException("The sound " + settings.name() + " of a component ends with its entity: "
                    + "it does not go on across the scenes");
        this.settings = settings.copy().follow(place);
        autoPlay = settings.isLooping();
    }

    /** Places the sound at this offset from the top left corner of the entity, in units, instead of its middle. */
    public SoundComponent setOffset(float offsetX, float offsetY) {
        this.offsetX = offsetX;
        this.offsetY = offsetY;
        centered = false;
        return this;
    }

    /** Places the sound at the middle of the entity again (the default). */
    public SoundComponent centerOnEntity() {
        centered = true;
        return this;
    }

    /** Whether the sound starts once the entity is awake; by default, a looping sound only. */
    public SoundComponent setAutoPlay(boolean autoPlay) {
        this.autoPlay = autoPlay;
        return this;
    }

    public boolean isAutoPlay() {
        return autoPlay;
    }

    /**
     * The time the sound takes to fade out when it is stopped, by {@link #stop()} or with its entity, in seconds of real
     * time; {@link #DEFAULT_FADE_OUT} by default, 0 to cut it.
     */
    public SoundComponent setFadeOut(float seconds) {
        fadeOut = CheckFadeOut(seconds);
        return this;
    }

    public float fadeOut() {
        return fadeOut;
    }

    /**
     * Whether the sound is heard to its end (a looping one to the end of its pass), at its last place, when the entity
     * leaves its world, instead of being stopped; false by default. It is stopped all the same when its whole room
     * leaves ({@link EntityWorld#removeGroup}, {@link EntityWorld#clear}), and ends if its file is unloaded meanwhile.
     */
    public SoundComponent setFinishesAlone(boolean finishesAlone) {
        this.finishesAlone = finishesAlone;
        return this;
    }

    public boolean finishesAlone() {
        return finishesAlone;
    }

    /**
     * Plays the sound: from its start if it is over or was never launched, on from its position if it is paused or
     * fades out; nothing if it plays. Before the entity is awake, the sound starts when it is.
     */
    public void play() {
        if (!isAwoken()) {
            ask(true);
        } else if (sound == null) {
            launch();
        } else {
            stopped = false;
            follow();
            sound.play();
        }
    }

    /** Plays the sound from its start, even if it already plays. */
    public void restart() {
        sought = -1;
        if (!isAwoken()) {
            ask(true);
        } else if (sound == null) {
            launch();
        } else {
            stopped = false;
            follow();
            sound.restart();
        }
    }

    /**
     * Stops the sound with the fade out of the component ({@link #setFadeOut}). Before the entity is awake, the
     * automatic start is cancelled; nothing is heard of a sound stopped in the tick of its start.
     */
    public void stop() {
        stop(fadeOut);
    }

    /** As {@link #stop()}, with a fade out of this time, in seconds of real time (0: at once). */
    public void stop(float seconds) {
        CheckFadeOut(seconds);
        if (!isAwoken()) {
            ask(false);
        } else if (sound != null) {
            stopped = true;
            sound.stop(seconds);
        }
    }

    /**
     * Goes to a position in the sound, in seconds of its file, as {@link ISound#seek}: nothing once it is over. Before
     * its first launch, the sound will start there.
     */
    public SoundComponent seek(float seconds) {
        if (!(seconds >= 0) || Float.isInfinite(seconds))
            throw new IllegalArgumentException("A position in a sound is a number of seconds from 0, not " + seconds);
        if (sound != null)
            sound.seek(seconds);
        else if (!isLeaving())
            sought = seconds;
        return this;
    }

    /** The position in the sound, in seconds of its file ({@link ISound#playedSeconds}). */
    public float playedSeconds() {
        return sound != null ? sound.playedSeconds() : Math.max(sought, 0);
    }

    // Of its settings
    String soundName() {
        return settings.name();
    }

    // Drawn from its description: another launch may play another one
    boolean playsVariant() {
        return sound != null && sound.variant() != null;
    }

    /** The sound was launched and is neither over nor stopped: false while it fades out, true while a pause holds it. */
    public boolean isPlaying() {
        return sound != null && !stopped && sound.state() != ESoundState.ENDED;
    }

    /** From 0 (1: as recorded), for the sound that plays and the next ones. */
    public SoundComponent setVolume(float volume) {
        settings.volume(volume);
        if (sound != null)
            sound.setVolume(volume);
        return this;
    }

    public float volume() {
        return settings.volume();
    }

    /** The speed of the sound, above 0: 2 is twice as fast and one octave higher; for this sound and the next ones. */
    public SoundComponent setPitch(float pitch) {
        settings.pitch(pitch);
        if (sound != null)
            sound.setPitch(pitch);
        return this;
    }

    public float pitch() {
        return settings.pitch();
    }

    /**
     * The sound itself, for the other settings; {@code null} before its first launch and once the entity left its
     * world. The component places it.
     */
    public ISound sound() {
        return sound;
    }

    @Override
    protected void onAwake() {
        boolean plays = startAsked ? starts : autoPlay;
        startAsked = false;
        if (plays)
            launch();
    }

    @Override
    protected void onRemoved() {
        startAsked = false;
        sought = -1;
        ISound leaving = sound;
        sound = null;
        if (leaving == null)
            return;

        Entity entity = entity();
        // A room that leaves takes its sounds: the next one may be at the same coordinates
        boolean finishes = finishesAlone && leaving.state() != ESoundState.PAUSED
                && entity.world().takesCreatedBy(entity);
        if (finishes) {
            Vector2f last = leaving.position(new Vector2f());
            place(last);
            // Its entity no longer slows it down
            leaving.setTimeScale(1).setLoop(false).setPosition(last.x, last.y);
            SoundAccess.played().leaveAlone(leaving);
        } else {
            leaving.stop(fadeOut);
        }
    }

    private void ask(boolean starts) {
        if (isLeaving())
            return;
        startAsked = true;
        this.starts = starts;
    }

    // Asked by a hook of the departure, after the one of this component: not kept for the next entry
    private boolean isLeaving() {
        Entity entity = entity();
        return entity != null && entity.place() == Entity.PENDING_REMOVE;
    }

    private void launch() {
        ISoundService service = SoundNodes.Service();
        if (service == null)
            return;
        stopped = false;
        settings.clock(ownClock());
        sound = service.play(settings);
        scaleTime(entity().totalTimeScale());
        if (sought >= 0)
            sound.seek(sought);
        sought = -1;
    }

    // The clock of the world when it is not the time of the game, which the sound follows by itself
    private IClock ownClock() {
        EntityWorld world = entity().world();
        IClock clock = world == null ? null : world.clock();
        Engine engine = Engine.currentOrNull();
        return engine != null && clock == engine.time().game() ? null : clock;
    }

    // The speed of the entity
    void scaleTime(float scale) {
        if (sound != null)
            sound.setTimeScale(scale);
    }

    // The end of its scene, or the game, may have taken its target from the sound
    private void follow() {
        if (sound.target() != place)
            sound.follow(place);
    }

    // Read by the sound at each tick
    private void place(Vector2f out) {
        Entity entity = entity();
        if (entity == null)
            return;
        if (centered)
            out.set(entity.x() + entity.width() * 0.5f, entity.y() + entity.height() * 0.5f);
        else
            out.set(entity.x() + offsetX, entity.y() + offsetY);
    }

    private static float CheckFadeOut(float seconds) {
        if (!(seconds >= 0) || Float.isInfinite(seconds))
            throw new IllegalArgumentException("The fade out of a sound is a number of seconds from 0, not " + seconds);
        return seconds;
    }
}
