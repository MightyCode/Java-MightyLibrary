package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.main.utils.IClock;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.resources.sound.SoundDescription;
import io.github.mightycode.mightylib.utils.math.geometry.ITarget2D;
import org.joml.Vector2f;

import java.util.Objects;

/**
 * A sound of a SoundService: what it plays, where it is in its life, and the voice it has now, if any. The one of a
 * sound played once and forgotten is never given to the game: the service uses it again for another sound.
 */
final class PlayedSound implements ISound {
    static final int NO_VOICE = -1;

    private final SoundService service;

    // What it plays: set at its launch
    String name;
    // Null: an unknown name
    SoundData data;
    // The last one read of the data, null for an audio file: its values are those the settings do not give
    private SoundDescription description;
    // Of its name, null without description
    SoundHistory history;
    // Drawn from the description, once per launch; null before, and for an audio file
    private SoundData variant;
    private int variantIndex;
    // The run of the generator it was drawn in (SoundDraw.run)
    private int drawnRun;
    // Where the volume and the pitch drawn are in their ranges, from 0 to 1, then what they multiply
    private float volumePart;
    private float pitchPart;
    private float drawnVolume = 1;
    private float drawnPitch = 1;
    // What is played: the data, its variant, or the fallback (failed, unknown); null until it is loaded once
    SoundData source;
    // The buffer of the source and its duration; 0 while there is nothing to play (loading, unloaded, reloading)
    int buffer;
    float duration;
    // Of the source: where a loop goes back, and from where
    float loopStart;
    float loopEnd;

    // Its settings; those the voice has are compared to them at the end of each tick
    private float volume;
    private float pitch;
    // The speed of the time of the game when its node follows it, set at each tick of the service
    float timePitch = 1;
    boolean loop;
    // Those its launch gives, null for none, then those it has: of its description, or the default ones
    private String givenNode;
    private ESoundPriority givenPriority;
    String node;
    ESoundPriority priority;
    boolean resumable;
    boolean resumableChosen;

    // Its place in the world, in units; 0 for the range and the pan width: not given
    boolean placed;
    float x;
    float y;
    // Its box, centered on this place; 0 for a point
    float width;
    float height;
    // Null: it stays at its position
    ITarget2D target;
    boolean targetReported;
    // The time it follows under a node that follows one, null for the time of the game, and its speed over it. Watched
    // at each tick once it has a time of its own
    IClock clock;
    private float timeScale = 1;
    boolean ownTime;
    // Its side given by the game instead of a place: never both
    boolean panned;
    float givenPan;
    private float range;
    private float panWidth;
    private float fullVolumeRadius;
    private boolean fullVolumeRadiusChosen;
    // Null: not given
    private ISoundFalloff falloff;
    // Placed: who hears it, null once its scene ended (it stays as its last tick heard it)
    SoundListener listener;
    // At the last tick, from the listener to the nearest point of the sound; the side is before the strength of the pan
    float viewWidth;
    float side;
    float distance;
    float distanceVolume = 1;
    float pan;

    // Its life: in a list of the service until the end of the tick where it ended
    boolean once;
    boolean listed;
    boolean started;
    // Played again by the game that holds it: the time since the last start does not hold it back
    boolean relaunched;
    boolean ended = true;
    // By the game, and with the time of the game: each ends on its own
    boolean paused;
    boolean gamePaused;
    // Launched while the time of the game was paused: this pause does not hold it
    boolean launchedInPause;
    // A pause ended since the last tick: its time goes on from the next one
    boolean resumed;
    float delay;
    double played;
    // Asked while there was nothing to play: where it starts, or goes on, once there is; -1 for none
    float sought = -1;
    // Stopped, it goes down to silence before its end: what is left of its volume and of the seconds
    boolean fading;
    float fade = 1;
    float fadeLeft;
    // Left by who followed it (its entity gone): it ends with its file instead of waiting for it
    boolean leftAlone;
    // The order of the launches: the lowest is the oldest
    long order;
    // The scene it stops with, or the engine
    Object owner;
    // Goes on after its scene: it holds its data under this name, from its launch to its end
    boolean acrossScenes;
    String holder;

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
    boolean sentAsPoint;
    float sentPan;

    // The gain of its node, read again when the tree changes
    private float nodeGain;
    private int gainVersion = -1;

    PlayedSound(SoundService service) {
        this.service = service;
    }

    void set(SoundSettings settings) {
        name = settings.name();
        resumable = settings.isResumable();
        resumableChosen = settings.isResumableChosen();
        clock = settings.clock();
        ownTime = clock != null;
        delay = settings.delay();
        set(settings.node(), settings.priority(), settings.volume(), settings.pitch(), settings.isLooping());
        placed = settings.isPlaced();
        x = settings.x();
        y = settings.y();
        width = settings.width();
        height = settings.height();
        target = settings.target();
        panned = settings.isPanned();
        givenPan = settings.pan();
        range = settings.range();
        panWidth = settings.panWidth();
        fullVolumeRadius = settings.fullVolumeRadius();
        fullVolumeRadiusChosen = settings.isFullVolumeRadiusChosen();
        falloff = settings.falloff();
        acrossScenes = settings.isAcrossScenes();
    }

    // Heard everywhere until it is placed or given a side
    void setOnce(SoundData sound, String node, float volume, float pitch) {
        once = true;
        name = sound.getDataName();
        data = sound;
        clock = null;
        ownTime = false;
        timeScale = 1;
        relaunched = false;
        resumableChosen = false;
        delay = 0;
        set(node, null, volume, pitch, false);
        placed = false;
        panned = false;
        range = 0;
        panWidth = 0;
        fullVolumeRadius = 0;
        fullVolumeRadiusChosen = false;
        falloff = null;
    }

    private void set(String node, ESoundPriority priority, float volume, float pitch, boolean loop) {
        givenNode = node;
        givenPriority = priority;
        this.volume = volume;
        this.pitch = pitch;
        timePitch = 1;
        this.loop = loop;
    }

    // ---- Its description ----

    SoundDescription description() { return description; }

    // At its launch, then for each new version of its description: null for an audio file, or one not loaded yet
    void describe(SoundDescription description, SoundHistory history) {
        this.description = description;
        this.history = history;
        node = service.nodeOr(givenNode, description);
        gainVersion = -1;
        priority = givenPriority;
        if (priority == null && description != null)
            priority = description.priority();
        if (priority == null)
            priority = ESoundPriority.NORMAL;
    }

    void forgetDraw() {
        variant = null;
        drawnVolume = 1;
        drawnPitch = 1;
    }

    // Never held back by the time between two starts of its description: played again by the game, or a loop
    boolean alwaysStarts() { return relaunched || loop; }

    // The variant of its description, drawn if it is not yet
    SoundData variant(SoundDraw draw) {
        if (variant == null) {
            drawnRun = draw.run();
            int index = draw.variant(description, history);
            // A launch that may be held back is not heard yet: it counts once it is accepted
            if (alwaysStarts() || started || description.minInterval() == 0)
                history.heard(description, index, drawnRun);
            volumePart = draw.part();
            pitchPart = draw.part();
            keepVariant(index);
        }
        return variant;
    }

    // Its launch, that could be held back, is accepted
    void countVariant() {
        if (variant != null)
            history.heard(description, variantIndex, drawnRun);
    }

    // The same draw in a new version of its description; its variant may be there no more: another one is drawn
    void findVariantAgain() {
        if (variant == null)
            return;
        int index = data.variants().indexOf(variant);
        if (index == -1) {
            forgetDraw();
            source = null;
        } else {
            keepVariant(index);
        }
    }

    private void keepVariant(int index) {
        SoundDescription.Variant drawn = description.variants().get(index);
        variant = data.variants().get(index);
        variantIndex = index;
        drawnVolume = drawn.volume()
                * SoundDraw.Between(description.minVolume(), description.maxVolume(), volumePart);
        drawnPitch = drawn.pitch() * SoundDraw.Between(description.minPitch(), description.maxPitch(), pitchPart);
    }

    // Used again for another sound: it holds nothing of this one
    void forgetData() {
        data = null;
        source = null;
        description = null;
        history = null;
        forgetDraw();
    }

    // As many of this sound as its description allows have a voice
    boolean isAtLimit() {
        return history != null && description.maxVoices() > 0 && history.voices >= description.maxVoices();
    }

    float drawnVolume() { return drawnVolume; }

    float drawnPitch() { return drawnPitch; }

    // Before its place and its node: its own volume, with the one drawn
    float playedVolume() {
        return volume * drawnVolume;
    }

    float playedPitch() {
        return pitch * drawnPitch * timePitch;
    }

    boolean isHeld() {
        return paused || gamePaused;
    }

    // Its time runs
    boolean runs() {
        return started && !ended && !isHeld() && buffer != 0;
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

    // Heard as one point, on a side; otherwise as recorded
    boolean isPoint() {
        return placed || panned;
    }

    // From the listener to the sound, along x, at which it is the most on its side
    float panWidth() {
        if (panWidth > 0)
            return panWidth;
        return description != null && description.panWidth() > 0 ? description.panWidth() : viewWidth / 2;
    }

    ISoundFalloff falloff() {
        if (falloff != null)
            return falloff;
        return description != null && description.falloff() != null ? description.falloff() : ISoundFalloff.LINEAR;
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
        if (!started || buffer == 0)
            return ESoundState.WAITING;
        return gamePaused ? ESoundState.PAUSED : ESoundState.PLAYING;
    }

    @Override
    public boolean isVirtual() {
        return runs() && voice == NO_VOICE;
    }

    @Override
    public float playedSeconds() { return (float) played; }

    @Override
    public PlayedSound seek(float seconds) {
        service.seek(this, SoundSettings.CheckPlayedSeconds(seconds));
        return this;
    }

    @Override
    public boolean playsFallback() {
        return source != null && source != (variant != null ? variant : data);
    }

    @Override
    public String variant() {
        return variant == null ? null : variant.getDataName();
    }

    @Override
    public boolean isAcrossScenes() { return acrossScenes; }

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
    public void stop(float seconds) {
        service.fadeOut(this, SoundSettings.CheckFadeOut(seconds));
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
    public PlayedSound setTimeScale(float scale) {
        if (!(scale >= 0) || Float.isInfinite(scale))
            throw new IllegalArgumentException("The time scale of a sound is a number from 0, not " + scale);
        timeScale = scale;
        ownTime = clock != null || ownTime || scale != 1;
        return this;
    }

    @Override
    public float timeScale() { return timeScale; }

    @Override
    public PlayedSound setLoop(boolean loop) {
        this.loop = loop;
        return this;
    }

    @Override
    public boolean isLooping() { return loop; }

    @Override
    public PlayedSound setPosition(float x, float y) {
        SoundSettings.CheckPosition(x, y);
        this.x = x;
        this.y = y;
        target = null;
        placed = true;
        panned = false;
        service.place(this);
        return this;
    }

    @Override
    public PlayedSound follow(ITarget2D target) {
        this.target = Objects.requireNonNull(target, "The target of the sound");
        targetReported = false;
        placed = true;
        panned = false;
        service.place(this);
        return this;
    }

    @Override
    public PlayedSound setPan(float pan) {
        givenPan = SoundSettings.CheckPan(pan);
        panned = true;
        placed = false;
        x = 0;
        y = 0;
        target = null;
        // Placed again later, it finds the one of its scene
        listener = null;
        return this;
    }

    @Override
    public ITarget2D target() { return target; }

    @Override
    public boolean isPlaced() { return placed; }

    @Override
    public Vector2f position(Vector2f out) {
        return out.set(x, y);
    }

    @Override
    public PlayedSound setSize(float width, float height) {
        SoundSettings.CheckSize(width, height);
        this.width = width;
        this.height = height;
        return this;
    }

    @Override
    public float width() { return width; }

    @Override
    public float height() { return height; }

    @Override
    public PlayedSound setRange(float distance) {
        range = SoundSettings.CheckRange(distance);
        return this;
    }

    @Override
    public float range() {
        if (range > 0)
            return range;
        return SoundService.RangeOf(description, viewWidth);
    }

    @Override
    public PlayedSound setFullVolumeRadius(float distance) {
        fullVolumeRadius = SoundSettings.CheckFullVolumeRadius(distance);
        fullVolumeRadiusChosen = true;
        return this;
    }

    @Override
    public float fullVolumeRadius() {
        return fullVolumeRadiusChosen ? fullVolumeRadius : SoundService.FullVolumeRadiusOf(description);
    }

    @Override
    public PlayedSound setPanWidth(float distance) {
        panWidth = SoundSettings.CheckPanWidth(distance);
        return this;
    }

    @Override
    public PlayedSound setFalloff(ISoundFalloff falloff) {
        this.falloff = Objects.requireNonNull(falloff, "The falloff of the sound");
        return this;
    }

    @Override
    public float distance() { return distance; }

    @Override
    public float distanceVolume() { return distanceVolume; }

    @Override
    public float pan() { return pan; }

    @Override
    public ESoundPriority priority() { return priority; }

    @Override
    public String toString() {
        return name + " " + state();
    }
}
