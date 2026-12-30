package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.graphics.debug.DebugDraw2D;
import io.github.mightycode.mightylib.main.DisplaySettings;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.IView;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.main.internal.MainAccess;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.random.internal.EngineRandom;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.resources.sound.SoundDescription;
import io.github.mightycode.mightylib.scenes.ISceneManager;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.sounds.internal.SoundAccess;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.math.KeyTreeNode;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.ITarget2D;
import org.joml.Vector2f;
import org.joml.Vector2i;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleSupplier;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * The sounds of an engine on a device ({@link ISoundDevice}): as many sounds as the game wants, the most important ones
 * heard through a fixed number of voices. A sound that lasts and has no voice goes on in silence (virtual) and comes back
 * at its position; a short one is dropped.
 */
public final class SoundService implements ISoundService {
    // How much louder than a sound that has a voice a virtual one must be to take it: two sounds of about the same
    // volume do not exchange a voice at each tick
    static final float RETURN_MARGIN = 1.25f;
    // A voice silent this long before the end of its sound, in seconds, was cut (the output lost), it did not end
    private static final double CUT_MARGIN = 0.25;
    // The slowest speed of the time heard in the pitch
    private static final float MIN_GAME_SPEED = 0.05f;
    private static final double NANOSECONDS = 1e9;
    // The nodes whose fades wait while the game runs
    private static final Predicate<String> NO_NODE = node -> false;
    // More sounds followed at once: probably looping ones launched again and again
    static final int MANY_SOUNDS = 1000;

    private static final Color4f LISTENER_COLOR = new Color4f(1f, 1f, 1f, 1f);
    private static final Color4f HEARD_COLOR = new Color4f(0.3f, 0.95f, 0.4f, 1f);
    private static final Color4f SILENT_COLOR = new Color4f(0.6f, 0.6f, 0.6f, 1f);
    // The cross of the listener and the point of a sound, in parts of the width of the view
    private static final float LISTENER_SIZE = 1f / 40;
    private static final float SOUND_RADIUS = 1f / 200;
    // The segments of a rounded corner around the box of a sound
    private static final int CORNER_SEGMENTS = 6;

    static {
        SoundAccess.setPlayed(new PlayedAccess());
    }

    private static final class PlayedAccess implements SoundAccess.IPlayedAccess {
        @Override
        public float drawnVolume(ISound sound) {
            return sound instanceof PlayedSound ? ((PlayedSound) sound).drawnVolume() : 1;
        }

        @Override
        public float drawnPitch(ISound sound) {
            return sound instanceof PlayedSound ? ((PlayedSound) sound).drawnPitch() : 1;
        }

        @Override
        public SoundData source(ISound sound) {
            return sound instanceof PlayedSound && ((PlayedSound) sound).buffer != 0 ? ((PlayedSound) sound).source : null;
        }

        @Override
        public void leaveAlone(ISound sound) {
            if (sound instanceof PlayedSound)
                ((PlayedSound) sound).leftAlone = true;
        }
    }

    private final Resources resources;
    private final GainTree gainTree;
    private final ISoundDevice device;
    // Whom a sound launched now stops with
    private final Supplier<Object> currentOwner;
    // The time of the game is paused now, before the tick that follows the pause
    private final BooleanSupplier gamePausedNow;
    // A window of the engine has the focus now
    private final BooleanSupplier focusedNow;
    // The 2D camera of an owner of sounds, null while it has none
    private final Function<Object, Camera2D> cameraOf;
    // The width of the view, in units, for a listener that had no camera yet
    private final DoubleSupplier defaultViewWidth;

    // The sound of each voice, null for a free one
    private PlayedSound[] holders;

    // The sounds given to the game, those played once and forgotten, and the ended ones of these, to use again
    private final List<PlayedSound> sounds = new ArrayList<>();
    private final List<PlayedSound> onces = new ArrayList<>();
    // Read by the tests
    final List<PlayedSound> spares = new ArrayList<>();
    private final List<ISound> soundsView = Collections.unmodifiableList(sounds);

    // The sounds that play as one, and the voices they have: those are not in the holders
    private final List<PlayedGroup> groups = new ArrayList<>();
    private final List<ISoundGroup> groupsView = Collections.unmodifiableList(groups);
    private boolean[] reserved;

    // One per owner of placed sounds, or asked for by the game; forgotten with its owner
    private final List<SoundListener> listeners = new ArrayList<>();
    private float panStrength = DEFAULT_PAN_STRENGTH;
    private boolean mono;
    private float masterVolume = 1;
    private boolean mutedWithoutFocus;
    // Read once by tick
    private boolean focused = true;
    // What a target gives
    private final Vector2f read = new Vector2f();
    private boolean debugDrawEnabled;

    // The nodes whose sounds follow the pause of the time of the game
    private final Set<String> gameNodes = new HashSet<>();
    private boolean gamePaused;
    // The nodes whose sounds are lower in a slow motion, and the speed of the time of the game at this tick, 0 or more
    private final Set<String> pitchNodes = new HashSet<>();
    private float gameSpeed = 1;
    // The nodes whose fades wait during the pause of the game
    private final Predicate<String> followsGame = this::nodeFollowsGameTime;

    // Of each described sound played since the start, by its name
    private final Map<String, SoundHistory> histories = new HashMap<>();
    private final SoundDraw draw;
    // The described sounds that start with this tick; the seconds of real time since the first tick
    private final List<PlayedSound> starts = new ArrayList<>();
    private double clock;

    // The names of the sounds waited for that nothing loads, and of those whose description names an unknown node, each
    // reported once
    private final Set<String> reportedUnwanted = new HashSet<>();
    private final Set<String> reportedNodes = new HashSet<>();
    private long lastTick;
    // Since the last tick: the time given, or the real one if it is longer (a loading within this tick)
    private double elapsed;
    private long launches;
    private long dropped;
    // By the limits of their descriptions
    private long limitedSounds;
    private long ticks;
    // At the end of the last tick (statistics)
    private int virtualSounds;
    private boolean manySoundsReported;
    private boolean alwaysReported;
    private boolean fewVoicesReported;

    /**
     * A service that draws the variants of the sounds from the stream {@code sounds()} of the current engine
     * ({@code Engine.random()}).
     * @param gainTree the content of the gain tree file, {@code null} for none (every sound keeps a gain of 1)
     * @param device   without voices yet; the service closes it ({@link #terminate}), or this constructor if it fails
     * @param voices   the sounds heard at once at most, 1 at least
     */
    public SoundService(Resources resources, JSONObject gainTree, ISoundDevice device, int voices) {
        this(resources, gainTree, device, voices, SoundService::CurrentOwner, SoundService::GamePaused,
                SoundService::Focused, SoundService::CameraOf, SoundService::DefaultViewWidth, EngineRandom.Sounds());
    }

    // Tests: the owner of the sounds, the pause of the game, the focus, the cameras, the view and the draws are those they give
    SoundService(Resources resources, JSONObject gainTree, ISoundDevice device, int voices,
                 Supplier<Object> currentOwner, BooleanSupplier gamePausedNow, BooleanSupplier focusedNow,
                 Function<Object, Camera2D> cameraOf, DoubleSupplier defaultViewWidth, Random random) {
        draw = new SoundDraw(random);
        this.resources = resources;
        this.device = device;
        this.currentOwner = currentOwner;
        this.gamePausedNow = gamePausedNow;
        this.focusedNow = focusedNow;
        this.cameraOf = cameraOf;
        this.defaultViewWidth = defaultViewWidth;

        int made;
        try {
            if (voices < 1)
                throw new IllegalArgumentException("One voice at least, not " + voices);
            this.gainTree = new GainTree(gainTree);
            made = device.openVoices(voices);
        } catch (RuntimeException e) {
            // Nothing stays open: another service may take over
            device.terminate();
            throw e;
        }
        if (made < voices)
            WarnFewerVoices(made, voices);
        holders = new PlayedSound[made];
        reserved = new boolean[made];
    }

    private static void WarnFewerVoices(int made, int wanted) {
        Logger.Warn(Logger.CATEGORY_SOUND, "The sound device gives " + made + " voices instead of " + wanted);
    }

    // The output came after the start with fewer voices than wanted: none was given yet
    private void keepVoices(int made) {
        if (made >= holders.length)
            return;
        WarnFewerVoices(made, holders.length);
        holders = new PlayedSound[made];
        reserved = new boolean[made];
    }

    // The current scene of the context of the view that runs (whichever of its windows it is), else the engine
    private static Object CurrentOwner() {
        IView view = Views.currentOrNull();
        if (view == null)
            return Engine.currentOrNull();
        WindowContext window = view.context();
        ISceneManager scenes = window == null || window.getContext() == null ? null
                : window.getContext().getSceneManager();
        Object scene = scenes == null ? null : scenes.getCurrentScene();
        return scene != null ? scene : view.engine();
    }

    private static boolean GamePaused() {
        Engine engine = Engine.currentOrNull();
        return engine != null && engine.time().game().isPaused();
    }

    private static float GameSpeed() {
        Engine engine = Engine.currentOrNull();
        return engine == null ? 1 : engine.time().game().scale();
    }

    // Without window, nothing takes the focus
    private static boolean Focused() {
        Engine engine = Engine.currentOrNull();
        return engine == null || engine.isHeadless() || MainAccess.engine().hasFocusedWindow(engine);
    }

    private static Camera2D CameraOf(Object owner) {
        return owner instanceof Scene && ((Scene) owner).isLaunched() ? ((Scene) owner).camera2D() : null;
    }

    // The virtual size of the main window, or the one of the configuration without window
    private static double DefaultViewWidth() {
        Engine engine = Engine.currentOrNull();
        if (engine == null)
            return DisplaySettings.DEFAULT_WIDTH;
        WindowContext window = engine.context();
        Vector2i size = window != null ? window.getWindow().getInfo().getVirtualSizeRef()
                : engine.config().getVirtualSize();
        return (size != null ? size.x : DisplaySettings.DEFAULT_WIDTH) / engine.config().getPixelsPerUnit();
    }

    // ---- Launches ----

    @Override
    public ISound play(SoundSettings settings) {
        PlayedSound sound = new PlayedSound(this);
        sound.set(settings);
        float delay = sound.delay;
        launch(sound);
        sound.relaunched = false;
        sound.delay = delay;
        seek(sound, settings.startAt());
        return sound;
    }

    @Override
    public void playOnce(SoundData sound, String gainNode, float volume, float pitch) {
        if (canPlayOnce(sound, gainNode, volume, pitch))
            begin(once(sound, gainNode, volume, pitch), onces);
    }

    @Override
    public void playOnce(SoundData sound, String gainNode, float volume, float pitch, float x, float y) {
        SoundSettings.CheckPosition(x, y);
        if (!canPlayOnce(sound, gainNode, volume, pitch))
            return;
        SoundListener listener = listenerOf(currentOwner.get());
        listen(listener);
        float distance = SoundPlacement.Distance(listener.gapToX(x), listener.gapToY(y));
        SoundDescription description = DescriptionOf(sound);
        if (SoundPlacement.Volume(distance, FullVolumeRadiusOf(description), RangeOf(description, listener.viewWidth),
                ISoundFalloff.LINEAR) == 0)
            return;
        PlayedSound once = once(sound, gainNode, volume, pitch);
        once.placed = true;
        once.x = x;
        once.y = y;
        begin(once, onces);
    }

    @Override
    public void playOnce(SoundData sound, String gainNode, float volume, float pitch, float pan) {
        SoundSettings.CheckPan(pan);
        if (!canPlayOnce(sound, gainNode, volume, pitch))
            return;
        PlayedSound once = once(sound, gainNode, volume, pitch);
        once.panned = true;
        once.givenPan = pan;
        begin(once, onces);
    }

    private boolean canPlayOnce(SoundData sound, String gainNode, float volume, float pitch) {
        SoundSettings.CheckVolume(volume);
        SoundSettings.CheckPitch(pitch);
        // A file that failed plays the fallback, as in play
        if (!sound.isLoaded() && !sound.hasFailed()) {
            if (Logger.isEnabled(ELogLevel.DEBUG, Logger.CATEGORY_SOUND))
                Logger.Debug(Logger.CATEGORY_SOUND, "Sound " + sound.getDataName() + " not loaded: not played");
            return false;
        }
        String node = nodeOr(gainNode, DescriptionOf(sound));
        return volume != 0 && output() != 0 && (node == null || !gainTree.isSilent(node));
    }

    // ---- The values a launch does not give: those of the description of the sound, null for none, else the default ----

    private static SoundDescription DescriptionOf(SoundData sound) {
        return sound.isLoaded() ? sound.description() : null;
    }

    // Null without gain tree
    String nodeOr(String given, SoundDescription description) {
        if (given != null)
            return given;
        return description != null && description.node() != null ? description.node() : gainTree.defaultNode();
    }

    static float RangeOf(SoundDescription description, float viewWidth) {
        return description != null && description.range() > 0 ? description.range() : viewWidth;
    }

    static float FullVolumeRadiusOf(SoundDescription description) {
        return description == null ? 0 : description.fullVolumeRadius();
    }

    // True if its description was loaded, or loaded again, since it was read
    private boolean describe(PlayedSound sound) {
        SoundData data = sound.data;
        if (data == null || !data.isLoaded() || data.description() == sound.description())
            return false;
        SoundDescription description = data.description();
        // An audio file has none, and stays one: its values are the default ones already
        if (description == null)
            return false;
        // The voice of its fallback was not counted for this sound: it asks for one again
        if (sound.history == null)
            takeVoice(sound);
        sound.describe(description, historyOf(sound.name));
        sound.findVariantAgain();
        // Without gain tree, no node is known
        if (description.node() != null && gainTree.defaultNode() != null
                && !gainTree.has(description.node()) && reportedNodes.add(sound.name))
            Logger.Warn(Logger.CATEGORY_SOUND, "The description of the sound " + sound.name + " names the node "
                    + description.node() + ", that the gain tree does not have: its gain is 1");
        return true;
    }

    private SoundHistory historyOf(String name) {
        SoundHistory history = histories.get(name);
        if (history == null) {
            history = new SoundHistory();
            histories.put(name, history);
        }
        return history;
    }

    // ---- The life of the sounds ----

    private PlayedSound once(SoundData sound, String gainNode, float volume, float pitch) {
        PlayedSound once = spares.isEmpty() ? new PlayedSound(this) : spares.remove(spares.size() - 1);
        once.setOnce(sound, gainNode, volume, pitch);
        return once;
    }

    // From the start, without delay
    void launch(PlayedSound sound) {
        takeVoice(sound);
        // The fallback is only for an unknown name here: a WARNING, a failure in strict mode
        SoundData found = resources.getResourceOrFallback(SoundData.class, sound.name);
        sound.data = resources.isFallback(found) ? null : found;
        sound.relaunched = true;
        begin(sound, sounds);
        if (sound.acrossScenes && sound.data != null && sound.holder == null) {
            sound.holder = "sound " + sound.order;
            resources.reference(SoundData.class, sound.name, sound.holder);
        }
        if (sounds.size() > MANY_SOUNDS && !manySoundsReported) {
            manySoundsReported = true;
            Logger.Warn(Logger.CATEGORY_SOUND, "More than " + MANY_SOUNDS + " sounds are followed at once, the last one: "
                    + sound.name + " (a looping sound launched again and again and never stopped?)");
        }
    }

    private void begin(PlayedSound sound, List<PlayedSound> list) {
        sound.ended = false;
        sound.started = false;
        sound.paused = false;
        sound.gamePaused = false;
        sound.launchedInPause = sound.clock != null ? sound.clock.isPaused() : gamePausedNow.getAsBoolean();
        sound.resumed = false;
        sound.dropped = false;
        sound.leftAlone = false;
        sound.delay = 0;
        sound.played = 0;
        sound.sought = -1;
        KeepVolume(sound);
        sound.forgetDraw();
        sound.describe(null, null);
        describe(sound);
        sound.source = null;
        sound.buffer = 0;
        sound.order = ++launches;
        sound.owner = currentOwner.get();
        sound.listener = null;
        sound.side = 0;
        sound.distance = 0;
        sound.distanceVolume = 1;
        sound.pan = 0;
        if (sound.placed)
            place(sound);
        else if (sound.panned)
            hearPlace(sound);
        if (!sound.listed) {
            sound.listed = true;
            list.add(sound);
        }
    }

    void play(PlayedSound sound) {
        if (sound.ended) {
            launch(sound);
            return;
        }
        KeepVolume(sound);
        if (sound.paused) {
            sound.paused = false;
            Resume(sound);
        }
    }

    // No fade out, or no longer
    private static void KeepVolume(PlayedSound sound) {
        sound.fading = false;
        sound.fade = 1;
    }

    private static void Resume(PlayedSound sound) {
        sound.resumed = true;
        sound.fresh = true;
    }

    void pause(PlayedSound sound) {
        if (sound.ended)
            return;
        // It was ending: nothing of it is left for its next play
        if (sound.fading) {
            end(sound);
            return;
        }
        sound.paused = true;
        takeVoice(sound);
    }

    void seek(PlayedSound sound, float seconds) {
        if (sound.ended)
            return;
        sound.played = seconds;
        if (sound.buffer == 0) {
            sound.sought = seconds;
            return;
        }
        stayInside(sound);
        if (sound.ended || sound.voice == PlayedSound.NO_VOICE)
            return;
        // Its voice starts again there, as it was
        sound.sentLoop = sound.loop;
        if (!device.play(sound.voice, sound.buffer, (float) sound.played, sound.loop, sound.sentVolume,
                sound.sentPitch))
            end(sound);
    }

    // Nothing to fade while its time does not run: it ends at once
    void fadeOut(PlayedSound sound, float seconds) {
        if (seconds == 0 || !sound.runs()) {
            end(sound);
        } else if (!sound.fading || seconds < sound.fadeLeft) {
            sound.fading = true;
            sound.fadeLeft = seconds;
        }
    }

    // One tick of the fade out, from its present volume to 0 in the seconds left; at its end, so does the sound
    private void fade(PlayedSound sound, float seconds) {
        float left = sound.fadeLeft - seconds;
        if (left <= 0) {
            end(sound);
            return;
        }
        sound.fade *= left / sound.fadeLeft;
        sound.fadeLeft = left;
    }

    // Out of its list at the next tick
    void end(PlayedSound sound) {
        if (sound.ended)
            return;
        takeVoice(sound);
        sound.ended = true;
        sound.owner = null;
        sound.listener = null;
        if (sound.holder != null) {
            // Its data may be unloaded at once: no more played, nothing is detached from it
            resources.release(SoundData.class, sound.name, sound.holder);
            sound.holder = null;
        }
    }

    @Override
    public void stopSoundsOf(Object owner) {
        Objects.requireNonNull(owner, "The owner of the sounds to stop");
        endOf(sounds, owner);
        endOf(onces, owner);
        endOfGroups(owner);
        forgetListener(owner);
    }

    private void endOf(List<PlayedSound> list, Object owner) {
        for (int i = 0; i < list.size(); ++i) {
            PlayedSound sound = list.get(i);
            if (sound.ended || sound.owner != owner)
                continue;
            if (sound.acrossScenes) {
                leaveScene(sound);
            } else {
                end(sound);
                // Played again by another scene, it does not follow an object of this one
                sound.target = null;
            }
        }
    }

    // It goes on without its scene, heard as at its last tick until it is placed again
    private static void leaveScene(PlayedSound sound) {
        sound.owner = null;
        sound.target = null;
        sound.listener = null;
    }

    // ---- The place of the sounds ----

    @Override
    public ISoundListener getListener() {
        return listenerOf(currentOwner.get());
    }

    private SoundListener knownListener(Object owner) {
        for (int i = 0; i < listeners.size(); ++i) {
            if (listeners.get(i).owner == owner)
                return listeners.get(i);
        }
        return null;
    }

    private SoundListener listenerOf(Object owner) {
        SoundListener known = knownListener(owner);
        if (known != null)
            return known;
        SoundListener listener = new SoundListener(owner, (float) defaultViewWidth.getAsDouble());
        listen(listener);
        listeners.add(listener);
        return listener;
    }

    private void listen(SoundListener listener) {
        listener.update(cameraOf.apply(listener.owner));
    }

    private void forgetListener(Object owner) {
        SoundListener listener = knownListener(owner);
        if (listener != null) {
            listeners.remove(listener);
            listener.forget();
        }
    }

    // It has a place from now on: heard by the listener of its scene, the current one if its own ended
    void place(PlayedSound sound) {
        if (sound.ended || sound.listener != null)
            return;
        if (sound.owner == null)
            sound.owner = currentOwner.get();
        sound.listener = listenerOf(sound.owner);
        // The camera may have moved since the last tick
        listen(sound.listener);
        hearPlace(sound);
    }

    // The listeners, then what each one hears of its sounds, paused and waiting ones included
    private void hearPlaces() {
        for (int i = 0; i < listeners.size(); ++i)
            listen(listeners.get(i));
        hearPlaces(sounds);
        hearPlaces(onces);
    }

    private void hearPlaces(List<PlayedSound> list) {
        for (int i = 0; i < list.size(); ++i) {
            PlayedSound sound = list.get(i);
            if (sound.isPoint() && !sound.ended)
                hearPlace(sound);
        }
    }

    private void hearPlace(PlayedSound sound) {
        SoundListener listener = sound.listener;
        // A sound that fades out keeps the place it was heard at: the listener may be elsewhere at once (another room)
        if (sound.panned && !sound.fading) {
            sound.side = sound.givenPan;
            sound.distance = 0;
            sound.distanceVolume = 1;
        } else if (listener != null && !sound.fading) {
            if (sound.target != null)
                followTarget(sound, sound.target);
            sound.viewWidth = listener.viewWidth;
            float gapX = SoundPlacement.Gap(listener.gapToX(sound.x), sound.width);
            float gapY = SoundPlacement.Gap(listener.gapToY(sound.y), sound.height);
            sound.side = SoundPlacement.Side(listener.across(gapX, gapY), sound.panWidth());
            sound.distance = SoundPlacement.Distance(gapX, gapY);
            sound.distanceVolume = SoundPlacement.Volume(sound.distance, sound.fullVolumeRadius(), sound.range(),
                    sound.falloff);
        }
        // The setting of the player also counts for a sound whose scene ended
        sound.pan = sound.side * panStrength;
    }

    private void followTarget(PlayedSound sound, ITarget2D target) {
        target.position(read.set(sound.x, sound.y));
        if (read.isFinite()) {
            sound.x = read.x;
            sound.y = read.y;
        } else if (!sound.targetReported) {
            sound.targetReported = true;
            Logger.Warn(Logger.CATEGORY_SOUND, "The target of the sound " + sound.name + " gives " + read
                    + ": the sound stays at its last position");
        }
    }

    @Override
    public void setPanStrength(float strength) {
        if (!(strength >= 0 && strength <= 1))
            throw new IllegalArgumentException("The strength of the pan is a number from 0 to 1, not " + strength);
        panStrength = strength;
    }

    @Override
    public float getPanStrength() { return panStrength; }

    @Override
    public void setMono(boolean mono) {
        this.mono = mono;
    }

    @Override
    public boolean isMono() { return mono; }

    // What the voices are told: in mono every sound is one point in the middle, a stereo file mixed by the device
    private boolean sentAsPoint(PlayedSound sound) {
        return mono || sound.isPoint();
    }

    private float sentPan(PlayedSound sound) {
        return mono ? 0 : sound.pan;
    }

    // ---- Each tick ----

    /** One tick of the engine of the current thread: the pause of its game, the real duration of its last tick. */
    @Override
    public void lateUpdate() {
        long start = System.nanoTime();
        setGameSpeed(GameSpeed());
        tick(GamePaused(), GameTime.RealDeltaTime());
        Engine engine = Engine.currentOrNull();
        if (engine != null)
            engine.stats().countSoundTick(System.nanoTime() - start, sounds.size() + onces.size(), virtualSounds,
                    getUsedVoices());
    }

    // Before a tick: the scale of the time of the game
    void setGameSpeed(float scale) {
        gameSpeed = scale;
    }

    // What a speed of the time does to the pitch: one of 0 does not exist
    private float timePitch(String node, float speed) {
        return nodePitchFollowsGameTime(node) ? Math.max(speed, MIN_GAME_SPEED) : 1;
    }

    private float speedOf(PlayedSound sound) {
        return (sound.clock != null ? sound.clock.speed() : gameSpeed) * sound.timeScale();
    }

    /**
     * @param gamePaused the time of the game is paused
     * @param seconds    the real duration of the last tick
     */
    void tick(boolean gamePaused, float seconds) {
        long now = System.nanoTime();
        elapsed = lastTick == 0 ? seconds : Math.max(seconds, (now - lastTick) / NANOSECONDS);
        lastTick = now;
        ++ticks;
        clock += seconds;
        focused = !mutedWithoutFocus || focusedNow.getAsBoolean();

        gainTree.advance(seconds, gamePaused ? followsGame : NO_NODE);
        device.update(seconds);
        if (device instanceof LateSoundDevice)
            keepVoices(((LateSoundDevice) device).voices());
        // Without output, every sound goes on in silence
        if (!device.isConnected())
            takeVoices();
        followGame(gamePaused);
        advance(sounds, seconds);
        advance(onces, seconds);
        advanceGroups(seconds);
        hearPlaces();
        hear(sounds);
        hear(onces);
        spaceStarts();
        shareVoices();
        sendChanges();
        forgetEnded();
    }

    // Indexed loops: the end of a sound may launch or stop others
    private void advance(List<PlayedSound> list, float seconds) {
        for (int i = 0; i < list.size(); ++i) {
            PlayedSound sound = list.get(i);
            // The next pause holds it as the others
            if (!isTimePaused(sound))
                sound.launchedInPause = false;
            if (sound.ended)
                continue;
            // Its node may no longer be the one it had when the time of the game paused; a time of its own may stop or
            // start again at any tick
            if ((describe(sound) && gamePaused) || sound.ownTime)
                followGame(sound);
            sound.timePitch = timePitch(sound.node, speedOf(sound));
            if (sound.ended || sound.isHeld())
                continue;
            if (!sound.started && sound.delay > 0) {
                sound.delay -= seconds;
                if (sound.delay > 0)
                    continue;
            }
            // Its time starts, or starts again, with this tick when it has something new to play
            boolean resumed = sound.resumed;
            sound.resumed = false;
            if (sound.fading && !resumed) {
                fade(sound, seconds);
                if (sound.ended)
                    continue;
            }
            if (!findSource(sound) && !resumed)
                move(sound, seconds);
        }
    }

    // What the sound plays now: its data or the variant drawn from it, or the fallback once it failed. True if it is not
    // what it played; without buffer, it waits in silence for the loading (or the end of a reload)
    private boolean findSource(PlayedSound sound) {
        SoundData source = sound.data;
        if (source != null && source.isLoaded() && sound.description() != null)
            source = sound.variant(draw);
        if (source == null || (!source.isLoaded() && source.hasFailed()))
            source = resources.getFallback(SoundData.class);
        if (source == null) {
            Logger.Warn(Logger.CATEGORY_SOUND, "Sound not played, no data for it: " + sound.name);
            end(sound);
            return true;
        }
        if (!source.isLoaded()) {
            leaveBuffer(sound);
            // Unloaded since its launch: played once, ending, or left alone with a file nothing loads, it is not waited
            // for
            if (sound.once || sound.fading || (sound.leftAlone && !source.isReferenced())) {
                end(sound);
                return true;
            }
            if (!source.isReferenced() && reportedUnwanted.add(sound.name))
                Logger.Warn(Logger.CATEGORY_SOUND, "The sound " + sound.name + " waits for its file, that nothing loads "
                        + "(a batch of the scene, Resources.reference, or a sound across scenes)");
            return true;
        }
        if (source == sound.source && source.getBufferId() == sound.buffer)
            return false;

        leaveBuffer(sound);
        // The position is kept from one version of the same file to the next
        if (source != sound.source)
            sound.played = 0;
        // The beep of a sound that failed is heard, whatever the position asked
        if (sound.sought >= 0 && !resources.isFallback(source))
            sound.played = sound.sought;
        sound.sought = -1;
        sound.source = source;
        sound.buffer = source.getBufferId();
        sound.duration = source.duration();
        sound.loopStart = source.loopStart();
        sound.loopEnd = source.loopEnd();
        if (!sound.started && sound.history != null)
            starts.add(sound);
        sound.started = true;
        sound.fresh = true;
        stayInside(sound);
        return true;
    }

    private void leaveBuffer(PlayedSound sound) {
        takeVoice(sound);
        sound.buffer = 0;
    }

    // Past the end of its loop: goes back to its start; past the end of the sound: ends
    private void stayInside(PlayedSound sound) {
        if (sound.loop && sound.duration > 0) {
            sound.played = SoundLoop.Inside(sound.played, sound.loopStart, sound.loopEnd);
        } else if (sound.played > 0 && sound.played >= sound.duration) {
            // Its voice, if it has one, knows its former position
            end(sound);
            sound.played = sound.duration;
        }
    }

    // The position: read on the voice, else moved by the time
    private void move(PlayedSound sound, float seconds) {
        if (sound.voice == PlayedSound.NO_VOICE) {
            sound.played += (double) seconds * sound.playedPitch();
        } else if (device.isPlaying(sound.voice)) {
            sound.played = device.playedSeconds(sound.voice);
            return;
        } else if (sound.duration == 0) {
            end(sound);
            return;
        } else {
            boolean cut = sound.sentLoop
                    || sound.played + elapsed * sound.sentPitch + CUT_MARGIN < sound.duration;
            takeVoice(sound);
            // Cut: it takes a voice again, further by this tick. Ended: it may have been made a loop meanwhile
            sound.played = cut ? sound.played + (double) seconds * sound.playedPitch() : sound.duration;
            sound.fresh = true;
        }
        stayInside(sound);
    }

    // ---- The time of the game ----

    @Override
    public boolean setNodeFollowsGameTime(String name, boolean follows) {
        if (!gainTree.has(name))
            return false;
        if (follows)
            gameNodes.add(name);
        else
            gameNodes.remove(name);
        return true;
    }

    @Override
    public boolean nodeFollowsGameTime(String name) {
        return !gameNodes.isEmpty() && gainTree.isUnder(name, gameNodes);
    }

    @Override
    public boolean setNodePitchFollowsGameTime(String name, boolean follows) {
        if (!gainTree.has(name))
            return false;
        if (follows)
            pitchNodes.add(name);
        else
            pitchNodes.remove(name);
        return true;
    }

    @Override
    public boolean nodePitchFollowsGameTime(String name) {
        return !pitchNodes.isEmpty() && gainTree.isUnder(name, pitchNodes);
    }

    // At the start of the pause, the sounds under the nodes stop at their position, those that wait keep the rest of
    // their delay; at its end, these ones go on. A sound launched meanwhile plays, even before this tick saw the pause
    private void followGame(boolean paused) {
        if (paused == gamePaused)
            return;
        gamePaused = paused;
        followGame(sounds);
        followGame(onces);
        for (PlayedGroup group : groups) {
            if (!group.ended)
                followGame(group);
        }
    }

    private void followGame(List<PlayedSound> list) {
        for (PlayedSound sound : list) {
            if (!sound.ended)
                followGame(sound);
        }
    }

    private boolean isTimePaused(PlayedSound sound) {
        return sound.clock != null ? sound.clock.isPaused() : gamePaused;
    }

    private void followGame(PlayedSound sound) {
        boolean stops = (isTimePaused(sound) && !sound.launchedInPause) || sound.timeScale() == 0;
        if (stops && nodeFollowsGameTime(sound.node)) {
            if (sound.gamePaused)
                return;
            // It was ending: nothing of it is left for the end of the pause
            if (sound.fading) {
                end(sound);
                return;
            }
            sound.gamePaused = true;
            takeVoice(sound);
        } else if (sound.gamePaused) {
            sound.gamePaused = false;
            Resume(sound);
        }
    }

    // What the listener hears of the sound: computed here only, and just below for a sound of a group
    float volumeOf(PlayedSound sound) {
        return output() * sound.playedVolume() * sound.nodeGain(gainTree) * sound.distanceVolume * sound.fade;
    }

    float volumeOf(PlayedGroup group, int index) {
        return output() * group.volume(index) * group.nodeGain(gainTree);
    }

    // At the last tick; true while the focus changes nothing. Read by the tests
    boolean isFocused() { return focused; }

    // The volume of the whole engine
    private float output() {
        return mutedWithoutFocus && !focused ? 0 : masterVolume;
    }

    // ---- The time between two starts of a sound ----

    // The described sounds that start with this tick: a new launch that comes too soon after the last start of its name
    // ends at once, and only the loudest of those of this tick goes on. One that is not heard is neither held back nor
    // counted. A loop is never held back: ended at its start, it would be missing for good
    private void spaceStarts() {
        if (starts.isEmpty())
            return;
        // What always starts first: it counts for the others
        for (int i = 0; i < starts.size(); ++i) {
            if (starts.get(i).alwaysStarts() && IsHeard(starts.get(i)))
                starts.get(i).history.lastStart = clock;
        }
        for (int i = 0; i < starts.size(); ++i) {
            PlayedSound sound = starts.get(i);
            if (!sound.alwaysStarts() && IsHeard(sound))
                space(sound, sound.history);
        }
        for (int i = 0; i < starts.size(); ++i) {
            PlayedSound sound = starts.get(i);
            // Without history: launched again meanwhile (by its target), its description unloaded
            if (sound.history != null && sound.history.starter == sound) {
                sound.history.starter = null;
                sound.history.lastStart = clock;
                sound.history.heard(sound.variant(), sound.drawnRun);
            }
        }
        starts.clear();
    }

    private void space(PlayedSound sound, SoundHistory history) {
        float interval = sound.description().minInterval();
        if (interval == 0) {
            history.lastStart = clock;
            return;
        }
        PlayedSound starter = history.starter;
        if (clock - history.lastStart < interval) {
            holdBack(sound);
        } else if (starter == null) {
            history.starter = sound;
        } else if (sound.heard > starter.heard || (sound.heard == starter.heard && sound.order < starter.order)) {
            holdBack(starter);
            history.starter = sound;
        } else {
            holdBack(sound);
        }
    }

    private void holdBack(PlayedSound sound) {
        ++limitedSounds;
        end(sound);
    }

    private static boolean IsHeard(PlayedSound sound) {
        return sound.runs() && sound.heard > 0;
    }

    // ---- The voices ----

    // The sounds that need a voice take the free ones, then those of less important sounds; a sound whose description
    // allows no more of them, those of less important ones of the same name only
    private void shareVoices() {
        if (!device.isConnected())
            return;

        // Before the sounds: they take the voices left
        for (int i = 0; i < groups.size(); ++i) {
            if (groups.get(i).isVirtual())
                giveVoices(groups.get(i));
        }

        boolean refused = keepLimits();
        PlayedSound best = bestWaiting();
        while (best != null) {
            boolean limited = best.isAtLimit();
            int voice = limited ? PlayedSound.NO_VOICE : freeVoice();
            if (voice == PlayedSound.NO_VOICE) {
                PlayedSound weakest = weakestHolder(limited ? best.history : null);
                if (weakest == null || !Beats(best, weakest)) {
                    if (!limited)
                        break;
                    // The others of its name come after it: none of them would take a voice either
                    best.history.refusedTick = ticks;
                    refused = true;
                    best = bestWaiting();
                    continue;
                }
                voice = weakest.voice;
                takeVoice(weakest);
                weakest.fresh = false;
            }
            giveVoice(best, voice);
            best = bestWaiting();
        }

        if (best != null || refused) {
            leaveWithoutVoice(sounds);
            leaveWithoutVoice(onces);
        }
    }

    // A limit lowered by a reload: the weakest ones give their voices. True if there was one
    private boolean keepLimits() {
        boolean taken = false;
        for (PlayedSound holder : holders) {
            // Its own voice may be one of those taken
            while (holder != null && holder.history != null && holder.description().maxVoices() > 0
                    && holder.history.voices > holder.description().maxVoices()) {
                PlayedSound weakest = weakestHolder(holder.history);
                if (weakest == null)
                    break;
                takeVoice(weakest);
                weakest.fresh = false;
                taken = true;
            }
        }
        return taken;
    }

    private boolean isRefused(PlayedSound sound) {
        return sound.history != null && sound.history.refusedTick == ticks;
    }

    // The volumes of this tick; a sound at zero needs no voice
    private void hear(List<PlayedSound> list) {
        for (int i = 0; i < list.size(); ++i) {
            PlayedSound sound = list.get(i);
            if (!sound.runs())
                continue;
            sound.heard = volumeOf(sound);
            if (sound.heard == 0)
                takeVoice(sound);
        }
    }

    private static boolean WantsVoice(PlayedSound sound) {
        return sound.runs() && sound.voice == PlayedSound.NO_VOICE && sound.heard > 0
                && (!sound.dropped || sound.comesBack());
    }

    private PlayedSound bestWaiting() {
        return bestWaiting(onces, bestWaiting(sounds, null));
    }

    private PlayedSound bestWaiting(List<PlayedSound> list, PlayedSound best) {
        for (int i = 0; i < list.size(); ++i) {
            PlayedSound sound = list.get(i);
            if (WantsVoice(sound) && !isRefused(sound) && (best == null || IsBefore(sound, best)))
                best = sound;
        }
        return best;
    }

    // Its volume against the sounds that have a voice: the margin of a virtual sound taken off
    private static float Claim(PlayedSound sound) {
        return sound.fresh ? sound.heard : sound.heard / RETURN_MARGIN;
    }

    // Among the sounds without voice: the priority, the loudest, the newest
    private static boolean IsBefore(PlayedSound sound, PlayedSound other) {
        if (sound.priority != other.priority)
            return sound.priority.compareTo(other.priority) > 0;
        float claim = Claim(sound);
        float otherClaim = Claim(other);
        if (claim != otherClaim)
            return claim > otherClaim;
        if (sound.fresh != other.fresh)
            return sound.fresh;
        return sound.order > other.order;
    }

    // A sound without voice takes the one of this sound
    private static boolean Beats(PlayedSound sound, PlayedSound holder) {
        if (holder.priority == ESoundPriority.ALWAYS)
            return false;
        if (sound.priority != holder.priority)
            return sound.priority.compareTo(holder.priority) > 0;
        float claim = Claim(sound);
        return claim > holder.heard || (claim == holder.heard && sound.fresh && sound.order > holder.order);
    }

    // The first to give its voice: the lowest priority, the least loud, the oldest; among the sounds of this history,
    // or all of them when it is null
    private PlayedSound weakestHolder(SoundHistory history) {
        PlayedSound weakest = null;
        for (PlayedSound holder : holders) {
            if (holder == null || (history != null && holder.history != history))
                continue;
            if (weakest == null) {
                weakest = holder;
                continue;
            }
            int priority = holder.priority.compareTo(weakest.priority);
            if (priority < 0 || (priority == 0 && (holder.heard < weakest.heard
                    || (holder.heard == weakest.heard && holder.order < weakest.order))))
                weakest = holder;
        }
        return weakest;
    }

    private int freeVoice() {
        for (int voice = 0; voice < holders.length; ++voice) {
            if (holders[voice] == null && !reserved[voice])
                return voice;
        }
        return PlayedSound.NO_VOICE;
    }

    private void giveVoice(PlayedSound sound, int voice) {
        boolean asPoint = sentAsPoint(sound);
        float pan = sentPan(sound);
        device.setPan(voice, asPoint, pan);
        float pitch = sound.playedPitch();
        if (!device.play(voice, sound.buffer, (float) sound.played, sound.loop, sound.heard, pitch)) {
            end(sound);
            return;
        }
        holders[voice] = sound;
        if (sound.history != null)
            ++sound.history.voices;
        sound.voice = voice;
        sound.fresh = false;
        sound.dropped = false;
        sound.sentVolume = sound.heard;
        sound.sentPitch = pitch;
        sound.sentLoop = sound.loop;
        sound.sentAsPoint = asPoint;
        sound.sentPan = pan;
    }

    // Its voice is free at once; the sound keeps its position
    private void takeVoice(PlayedSound sound) {
        int voice = sound.voice;
        if (voice == PlayedSound.NO_VOICE)
            return;
        // Ended since the last tick: its last known position, a moment before its end
        if (device.isPlaying(voice))
            sound.played = device.playedSeconds(voice);
        device.stop(voice);
        if (sound.history != null)
            --sound.history.voices;
        holders[voice] = null;
        sound.voice = PlayedSound.NO_VOICE;
    }

    private void takeVoices() {
        for (PlayedSound sound : holders) {
            if (sound == null)
                continue;
            takeVoice(sound);
            sound.fresh = true;
        }
        for (int i = 0; i < groups.size(); ++i)
            takeVoices(groups.get(i));
    }

    // Every voice, or every one its description allows, has a more important sound
    private void leaveWithoutVoice(List<PlayedSound> list) {
        for (int i = 0; i < list.size(); ++i) {
            PlayedSound sound = list.get(i);
            if (!WantsVoice(sound))
                continue;
            boolean limited = isRefused(sound) || sound.isAtLimit();
            sound.fresh = false;
            if (sound.priority == ESoundPriority.ALWAYS && !limited && !alwaysReported) {
                alwaysReported = true;
                Logger.Warn(Logger.CATEGORY_SOUND, "The " + holders.length + " voices play sounds of priority ALWAYS or groups: "
                        + sound.name + ", of this priority too, is not heard");
            }
            if (sound.comesBack())
                continue;
            sound.dropped = true;
            if (limited)
                ++limitedSounds;
            else
                ++dropped;
            if (sound.once)
                end(sound);
        }
    }

    // The values changed since the voices have them
    private void sendChanges() {
        for (int i = 0; i < groups.size(); ++i) {
            if (groups.get(i).hasVoices)
                sendChanges(groups.get(i));
        }
        for (PlayedSound sound : holders) {
            if (sound == null)
                continue;
            if (sound.heard != sound.sentVolume) {
                device.setVolume(sound.voice, sound.heard);
                sound.sentVolume = sound.heard;
            }
            float pitch = sound.playedPitch();
            if (pitch != sound.sentPitch) {
                device.setPitch(sound.voice, pitch);
                sound.sentPitch = pitch;
            }
            if (sound.loop != sound.sentLoop) {
                device.setLoop(sound.voice, sound.loop);
                sound.sentLoop = sound.loop;
            }
            boolean asPoint = sentAsPoint(sound);
            float pan = sentPan(sound);
            if (pan != sound.sentPan || asPoint != sound.sentAsPoint) {
                device.setPan(sound.voice, asPoint, pan);
                sound.sentPan = pan;
                sound.sentAsPoint = asPoint;
            }
        }
    }

    // Each list closed up in one pass, in its order
    private void forgetEnded() {
        virtualSounds = closeUp(sounds, false) + closeUp(onces, true);
        for (int i = groups.size() - 1; i >= 0; --i) {
            if (groups.get(i).ended)
                groups.remove(i).listed = false;
        }
    }

    // Returns those kept that have no voice
    private int closeUp(List<PlayedSound> list, boolean usedAgain) {
        int kept = 0;
        int virtual = 0;
        for (int i = 0; i < list.size(); ++i) {
            PlayedSound sound = list.get(i);
            if (sound.ended) {
                sound.listed = false;
                if (usedAgain) {
                    sound.forgetData();
                    spares.add(sound);
                }
            } else {
                list.set(kept++, sound);
                if (sound.isVirtual())
                    ++virtual;
            }
        }
        for (int i = list.size() - 1; i >= kept; --i)
            list.remove(i);
        return virtual;
    }

    // ---- The groups: sounds that play as one ----

    @Override
    public ISoundGroup playTogether(SoundGroupSettings settings) {
        String problem = Problem(settings.sounds());
        if (problem != null)
            throw new IllegalArgumentException(problem);
        PlayedGroup group = new PlayedGroup(this, settings, nodeOr(settings.node(), null));
        launch(group);
        group.played = settings.startAt();
        return group;
    }

    // Why these sounds can't play as one, null if they can
    private static String Problem(List<SoundData> sounds) {
        if (sounds.isEmpty())
            return "A group plays one sound at least";
        SoundData first = sounds.get(0);
        for (SoundData sound : sounds) {
            String name = "The sound " + sound.getDataName();
            if (!sound.isLoaded())
                return name + " of a group is not loaded";
            if (!sound.isStreamed())
                return name + " of a group is not decoded while it plays (SoundData.isStreamed)";
            if (sound.sampleRate() != first.sampleRate())
                return name + " has a sample rate of " + sound.sampleRate() + ", " + first.getDataName()
                        + ", the first one of its group, " + first.sampleRate();
            if (Float.isInfinite(sound.duration()) != Float.isInfinite(first.duration()))
                return "Only one of the sounds " + sound.getDataName() + " and " + first.getDataName()
                        + " has an end: they can't be in the same group";
        }
        return null;
    }

    @Override
    public List<ISoundGroup> getGroups() { return groupsView; }

    // From the start
    private void launch(PlayedGroup group) {
        group.ended = false;
        group.started = false;
        group.paused = false;
        group.gamePaused = false;
        group.launchedInPause = group.clock != null ? group.clock.isPaused() : gamePausedNow.getAsBoolean();
        group.resumed = false;
        group.played = 0;
        group.forgetBuffers();
        group.owner = currentOwner.get();
        if (!group.listed) {
            group.listed = true;
            groups.add(group);
        }
        if (group.acrossScenes) {
            group.holder = "group " + ++launches;
            for (SoundData sound : group.sounds)
                resources.reference(SoundData.class, sound.getDataName(), group.holder);
        }
    }

    void play(PlayedGroup group) {
        if (group.ended) {
            launch(group);
        } else if (group.paused) {
            group.paused = false;
            group.resumed = true;
        }
    }

    void pause(PlayedGroup group) {
        if (group.ended)
            return;
        group.paused = true;
        takeVoices(group);
    }

    void seek(PlayedGroup group, float seconds) {
        if (group.ended)
            return;
        group.played = seconds;
        // Otherwise once its files are there
        if (group.isReady())
            stayInside(group);
        if (group.hasVoices && !startVoices(group))
            end(group);
    }

    // Out of its list at the next tick
    void end(PlayedGroup group) {
        if (group.ended)
            return;
        takeVoices(group);
        group.ended = true;
        group.owner = null;
        if (group.holder != null) {
            for (SoundData sound : group.sounds)
                resources.release(SoundData.class, sound.getDataName(), group.holder);
            group.holder = null;
        }
    }

    private void endOfGroups(Object owner) {
        for (int i = 0; i < groups.size(); ++i) {
            PlayedGroup group = groups.get(i);
            if (group.ended || group.owner != owner)
                continue;
            if (group.acrossScenes)
                group.owner = null;
            else
                end(group);
        }
    }

    private boolean isTimePaused(PlayedGroup group) {
        return group.clock != null ? group.clock.isPaused() : gamePaused;
    }

    private void followGame(PlayedGroup group) {
        if (isTimePaused(group) && !group.launchedInPause && nodeFollowsGameTime(group.node)) {
            if (group.gamePaused)
                return;
            group.gamePaused = true;
            takeVoices(group);
        } else if (group.gamePaused) {
            group.gamePaused = false;
            group.resumed = true;
        }
    }

    private void advanceGroups(float seconds) {
        for (int i = 0; i < groups.size(); ++i) {
            PlayedGroup group = groups.get(i);
            // The next pause holds it as the others
            if (!isTimePaused(group))
                group.launchedInPause = false;
            if (group.ownTime && !group.ended)
                followGame(group);
            group.timePitch = timePitch(group.node, group.clock != null ? group.clock.speed() : gameSpeed);
            if (group.ended || group.isHeld())
                continue;
            boolean resumed = group.resumed;
            group.resumed = false;
            if (!findBuffers(group) && group.isReady() && !resumed)
                move(group, seconds);
            for (int index = 0; index < group.heard.length; ++index)
                group.heard[index] = volumeOf(group, index);
        }
    }

    // True if its buffers are not those it played: its time starts, or starts again, with this tick
    private boolean findBuffers(PlayedGroup group) {
        boolean same = true;
        for (int i = 0; i < group.buffers.length; ++i) {
            SoundData sound = group.sounds.get(i);
            if (!sound.isLoaded()) {
                leaveBuffers(group);
                waitFor(group, sound);
                return false;
            }
            same &= sound.getBufferId() == group.buffers[i];
        }
        if (same)
            return false;

        leaveBuffers(group);
        // A file read again may no longer go with the others
        String problem = Problem(group.sounds);
        if (problem != null) {
            Logger.Error(Logger.CATEGORY_SOUND, problem + ": the group ends");
            end(group);
            return true;
        }
        for (int i = 0; i < group.buffers.length; ++i)
            group.buffers[i] = group.sounds.get(i).getBufferId();
        SoundData first = group.sounds.get(0);
        group.duration = first.duration();
        group.loopStart = first.loopStart();
        group.loopEnd = first.loopEnd();
        group.started = true;
        stayInside(group);
        return true;
    }

    private void waitFor(PlayedGroup group, SoundData sound) {
        if (sound.hasFailed()) {
            Logger.Error(Logger.CATEGORY_SOUND, "The sound " + sound.getDataName() + " failed: its group ends");
            end(group);
        } else if (!sound.isReferenced() && reportedUnwanted.add(sound.getDataName())) {
            Logger.Warn(Logger.CATEGORY_SOUND, "A group waits for the file of the sound " + sound.getDataName()
                    + ", that nothing loads");
        }
    }

    private void leaveBuffers(PlayedGroup group) {
        takeVoices(group);
        group.forgetBuffers();
    }

    // As for a sound: past the end of its loop, goes back to its start; past its end, ends
    private void stayInside(PlayedGroup group) {
        if (group.loop) {
            group.played = SoundLoop.Inside(group.played, group.loopStart, group.loopEnd);
        } else if (group.played >= group.duration) {
            end(group);
            group.played = group.duration;
        }
    }

    // As for a sound: the position of its voices, else moved by the time
    private void move(PlayedGroup group, float seconds) {
        if (group.hasVoices) {
            if (device.isPlaying(group.voices[0])) {
                group.played = device.playedSeconds(group.voices[0]);
                return;
            }
            boolean cut = group.loop || group.played + elapsed * group.sentPitch + CUT_MARGIN < group.duration;
            takeVoices(group);
            if (!cut)
                group.played = group.duration;
        }
        group.played += (double) seconds * group.timePitch;
        stayInside(group);
    }

    // A voice for each of its sounds: the free ones, then those of the least important sounds; or none
    private void giveVoices(PlayedGroup group) {
        int count = group.voices.length;
        int possible = 0;
        for (int voice = 0; voice < holders.length; ++voice) {
            if (!reserved[voice] && (holders[voice] == null || holders[voice].priority != ESoundPriority.ALWAYS))
                ++possible;
        }
        if (possible < count) {
            if (!fewVoicesReported) {
                fewVoicesReported = true;
                Logger.Warn(Logger.CATEGORY_SOUND, "The " + count + " sounds of a group ("
                        + group.sounds.get(0).getDataName() + "...) are not heard: " + possible + " of the "
                        + holders.length + " voices can be taken");
            }
            return;
        }
        for (int i = 0; i < count; ++i) {
            int voice = freeVoice();
            if (voice == PlayedSound.NO_VOICE) {
                // The lowest priority first: never one ALWAYS while enough others were counted
                PlayedSound weakest = weakestHolder(null);
                voice = weakest.voice;
                takeVoice(weakest);
                weakest.fresh = false;
            }
            reserved[voice] = true;
            group.voices[i] = voice;
        }
        group.hasVoices = true;
        if (!startVoices(group))
            end(group);
    }

    private boolean startVoices(PlayedGroup group) {
        System.arraycopy(group.heard, 0, group.sent, 0, group.heard.length);
        sendMono(group);
        if (!device.playTogether(group.voices, group.buffers, (float) group.played, group.loop, group.sent))
            return false;
        group.sentPitch = 1;
        sendPitch(group);
        return true;
    }

    private void sendPitch(PlayedGroup group) {
        if (group.timePitch == group.sentPitch)
            return;
        device.setPitchTogether(group.voices, group.timePitch);
        group.sentPitch = group.timePitch;
    }

    // Free at once; the group keeps its position
    private void takeVoices(PlayedGroup group) {
        if (!group.hasVoices)
            return;
        if (device.isPlaying(group.voices[0]))
            group.played = device.playedSeconds(group.voices[0]);
        for (int voice : group.voices) {
            device.stop(voice);
            reserved[voice] = false;
        }
        group.hasVoices = false;
    }

    // As recorded, or each sound in the middle in mono
    private void sendMono(PlayedGroup group) {
        for (int voice : group.voices)
            device.setPan(voice, mono, 0);
        group.sentMono = mono;
    }

    private void sendChanges(PlayedGroup group) {
        if (group.sentMono != mono)
            sendMono(group);
        sendPitch(group);
        for (int i = 0; i < group.voices.length; ++i) {
            if (group.heard[i] != group.sent[i]) {
                device.setVolume(group.voices[i], group.heard[i]);
                group.sent[i] = group.heard[i];
            }
        }
    }

    // ---- Debug drawing ----

    @Override
    public boolean isDebugDrawEnabled() { return debugDrawEnabled; }

    @Override
    public void setDebugDrawEnabled(boolean enabled) {
        debugDrawEnabled = enabled;
    }

    @Override
    public void debugDraw(DebugDraw2D draw) {
        if (!debugDrawEnabled || draw == null || !draw.isEnabled())
            return;
        SoundListener listener = knownListener(currentOwner.get());
        if (listener == null)
            return;
        Vector2f point = listener.position(new Vector2f());
        draw.cross(point.x, point.y, listener.viewWidth * LISTENER_SIZE, LISTENER_COLOR);
        debugDraw(sounds, listener, draw);
        debugDraw(onces, listener, draw);
    }

    private static void debugDraw(List<PlayedSound> list, SoundListener listener, DebugDraw2D draw) {
        for (PlayedSound sound : list) {
            if (sound.listener != listener)
                continue;
            Color4f color = sound.voice == PlayedSound.NO_VOICE ? SILENT_COLOR : HEARD_COLOR;
            draw.circle(sound.x, sound.y, listener.viewWidth * SOUND_RADIUS, color);
            if (sound.width > 0 || sound.height > 0)
                draw.rect(sound.x - sound.width / 2, sound.y - sound.height / 2, sound.width, sound.height, color);
            debugDrawAround(sound, sound.range(), draw, color);
            if (sound.fullVolumeRadius() > 0)
                debugDrawAround(sound, sound.fullVolumeRadius(), draw, color);
            String variant = sound.variant();
            draw.text(sound.x, sound.y, variant == null ? sound.name : sound.name + " (" + variant + ")", color);
        }
    }

    // The points at this distance of the sound: a circle, or a rounded box around the one of the sound
    private static void debugDrawAround(PlayedSound sound, float distance, DebugDraw2D draw, Color4f color) {
        if (sound.width == 0 && sound.height == 0) {
            draw.circle(sound.x, sound.y, distance, color);
            return;
        }
        List<Vector2f> points = new ArrayList<>();
        for (int corner = 0; corner < 4; ++corner) {
            float x = sound.x + (corner == 0 || corner == 3 ? 1 : -1) * sound.width / 2;
            float y = sound.y + (corner < 2 ? 1 : -1) * sound.height / 2;
            for (int i = 0; i <= CORNER_SEGMENTS; ++i) {
                double angle = Math.PI / 2 * (corner + (double) i / CORNER_SEGMENTS);
                points.add(new Vector2f(x + distance * (float) Math.cos(angle),
                        y + distance * (float) Math.sin(angle)));
            }
        }
        draw.polyline(points, true, color);
    }

    // ---- Inspection ----

    public ISoundDevice getDevice() {
        return device;
    }

    @Override
    public boolean isSilent() {
        return device.isSilent();
    }

    @Override
    public List<ISound> getSounds() {
        return soundsView;
    }

    @Override
    public int getVoices() {
        return holders.length;
    }

    @Override
    public int getUsedVoices() {
        int used = 0;
        for (int voice = 0; voice < holders.length; ++voice) {
            if (holders[voice] != null || reserved[voice])
                ++used;
        }
        return used;
    }

    @Override
    public int getVirtualSounds() {
        return Virtual(sounds) + Virtual(onces);
    }

    private static int Virtual(List<PlayedSound> list) {
        int count = 0;
        for (PlayedSound sound : list) {
            if (sound.isVirtual())
                ++count;
        }
        return count;
    }

    @Override
    public long getDroppedSounds() {
        return dropped;
    }

    @Override
    public long getLimitedSounds() {
        return limitedSounds;
    }

    @Override
    public int getKeptStreams() {
        return device.keptStreams();
    }

    @Override
    public int getOpenStreams() {
        return device.openStreams();
    }

    @Override
    public long getStreamUnderruns() {
        return device.streamUnderruns();
    }

    // ---- Gain tree ----

    @Override
    public List<KeyTreeNode<String, Float>> getGainNodes() {
        return gainTree.nodes();
    }

    @Override
    public float getNodeGain(String name) {
        return gainTree.gain(name);
    }

    @Override
    public void printGainTree() {
        gainTree.print();
    }

    @Override
    public boolean changeGain(String name, float value, float seconds) {
        return gainTree.change(name, value, seconds);
    }

    @Override
    public boolean setNodeVolume(String name, float volume) { return gainTree.setVolume(name, volume); }

    @Override
    public float getNodeVolume(String name) { return gainTree.volume(name); }

    @Override
    public void setMasterVolume(float volume) {
        if (Float.isNaN(volume))
            throw new IllegalArgumentException("The master volume is not a number");
        masterVolume = Math.min(1, Math.max(0, volume));
    }

    @Override
    public float getMasterVolume() { return masterVolume; }

    // The focus is read at the next tick
    @Override
    public void setMutedWithoutFocus(boolean muted) { mutedWithoutFocus = muted; }

    @Override
    public boolean isMutedWithoutFocus() { return mutedWithoutFocus; }

    // ---- Buffers of the sounds ----

    // On any thread: the workers load the sounds
    @Override
    public int createBuffer(SoundLoadInfo info) {
        return device.createBuffer(info);
    }

    @Override
    public int createStream(ISoundStreamSource source) {
        return device.createStream(source);
    }

    // Reloaded or unloaded sound: the followed sounds wait for its next version, those played once end
    @Override
    public void deleteBuffer(int bufferId) {
        for (int i = 0; i < sounds.size(); ++i) {
            if (sounds.get(i).buffer == bufferId)
                leaveBuffer(sounds.get(i));
        }
        for (int i = 0; i < onces.size(); ++i) {
            PlayedSound once = onces.get(i);
            if (once.buffer == bufferId) {
                leaveBuffer(once);
                end(once);
            }
        }
        for (int i = 0; i < groups.size(); ++i) {
            for (int buffer : groups.get(i).buffers) {
                if (buffer == bufferId) {
                    leaveBuffers(groups.get(i));
                    break;
                }
            }
        }
        device.deleteBuffer(bufferId);
    }

    // ---- End of the engine ----

    // After the scenes, before the resources: the voices let their buffers go
    @Override
    public void unload() {
        for (int i = 0; i < sounds.size(); ++i)
            end(sounds.get(i));
        for (int i = 0; i < onces.size(); ++i)
            end(onces.get(i));
        for (int i = 0; i < groups.size(); ++i)
            end(groups.get(i));
        forgetEnded();
        listeners.clear();
        device.closeVoices();
    }

    @Override
    public void terminate() {
        device.terminate();
    }
}
