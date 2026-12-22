package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.IView;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.scenes.ISceneManager;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.math.KeyTreeNode;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.BooleanSupplier;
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
    private static final double NANOSECONDS = 1e9;
    // More sounds followed at once: probably looping ones launched again and again
    static final int MANY_SOUNDS = 1000;

    private final Resources resources;
    private final GainTree gainTree;
    private final ISoundDevice device;
    // Whom a sound launched now stops with
    private final Supplier<Object> currentOwner;
    // The time of the game is paused now, before the tick that follows the pause
    private final BooleanSupplier gamePausedNow;

    // The sound of each voice, null for a free one
    private final PlayedSound[] holders;

    // The sounds given to the game, those played once and forgotten, and the ended ones of these, to use again
    private final List<PlayedSound> sounds = new ArrayList<>();
    private final List<PlayedSound> onces = new ArrayList<>();
    private final List<PlayedSound> spares = new ArrayList<>();
    private final List<ISound> soundsView = Collections.unmodifiableList(sounds);

    // The nodes whose sounds follow the pause of the time of the game
    private final Set<String> gameNodes = new HashSet<>();
    private boolean gamePaused;

    // The names of the sounds waited for that nothing loads, each reported once
    private final Set<String> reportedUnwanted = new HashSet<>();
    private long lastTick;
    // Since the last tick: the time given, or the real one if it is longer (a loading within this tick)
    private double elapsed;
    private long launches;
    private long dropped;
    private boolean manySoundsReported;
    private boolean alwaysReported;

    /**
     * @param gainTree the content of the gain tree file, {@code null} for none (every sound keeps a gain of 1)
     * @param device   without voices yet; the service closes it ({@link #terminate}), or this constructor if it fails
     * @param voices   the sounds heard at once at most, 1 at least
     */
    public SoundService(Resources resources, JSONObject gainTree, ISoundDevice device, int voices) {
        this(resources, gainTree, device, voices, SoundService::CurrentOwner, SoundService::GamePaused);
    }

    // Tests: the owner of the sounds and the pause of the game are those they give
    SoundService(Resources resources, JSONObject gainTree, ISoundDevice device, int voices,
                 Supplier<Object> currentOwner, BooleanSupplier gamePausedNow) {
        this.resources = resources;
        this.device = device;
        this.currentOwner = currentOwner;
        this.gamePausedNow = gamePausedNow;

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
            Logger.Warn(Logger.CATEGORY_SOUND, "The sound device gives " + made + " voices instead of " + voices);
        holders = new PlayedSound[made];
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

    // ---- Launches ----

    @Override
    public ISound play(SoundSettings settings) {
        PlayedSound sound = new PlayedSound(this);
        sound.set(settings);
        float delay = sound.delay;
        launch(sound);
        sound.delay = delay;
        return sound;
    }

    @Override
    public void playOnce(SoundData sound, String gainNode, float volume) {
        SoundSettings.CheckVolume(volume);
        // A file that failed plays the fallback, as in play
        if (!sound.isLoaded() && !sound.hasFailed()) {
            if (Logger.isEnabled(ELogLevel.DEBUG, Logger.CATEGORY_SOUND))
                Logger.Debug(Logger.CATEGORY_SOUND, "Sound " + sound.getDataName() + " not loaded: not played");
            return;
        }
        if (volume * (gainNode == null ? 1 : gainTree.gain(gainNode)) == 0)
            return;

        PlayedSound once = spares.isEmpty() ? new PlayedSound(this) : spares.remove(spares.size() - 1);
        once.setOnce(sound, gainNode, volume);
        begin(once, onces);
    }

    // From the start, without delay
    void launch(PlayedSound sound) {
        takeVoice(sound);
        // The fallback is only for an unknown name here: a WARNING, a failure in strict mode
        SoundData found = resources.getResourceOrFallback(SoundData.class, sound.name);
        sound.data = resources.isFallback(found) ? null : found;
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
        sound.launchedInPause = gamePausedNow.getAsBoolean();
        sound.resumed = false;
        sound.dropped = false;
        sound.delay = 0;
        sound.played = 0;
        sound.source = null;
        sound.buffer = 0;
        sound.order = ++launches;
        sound.owner = currentOwner.get();
        if (!sound.listed) {
            sound.listed = true;
            list.add(sound);
        }
    }

    void play(PlayedSound sound) {
        if (sound.ended) {
            launch(sound);
        } else if (sound.paused) {
            sound.paused = false;
            Resume(sound);
        }
    }

    private static void Resume(PlayedSound sound) {
        sound.resumed = true;
        sound.fresh = true;
    }

    void pause(PlayedSound sound) {
        if (sound.ended)
            return;
        sound.paused = true;
        takeVoice(sound);
    }

    // Out of its list at the next tick
    void end(PlayedSound sound) {
        if (sound.ended)
            return;
        takeVoice(sound);
        sound.ended = true;
        sound.owner = null;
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
    }

    private void endOf(List<PlayedSound> list, Object owner) {
        for (int i = 0; i < list.size(); ++i) {
            PlayedSound sound = list.get(i);
            if (!sound.ended && !sound.acrossScenes && sound.owner == owner)
                end(sound);
        }
    }

    // ---- Each tick ----

    /** One tick of the engine of the current thread: the pause of its game, the real duration of its last tick. */
    @Override
    public void lateUpdate() {
        tick(GamePaused(), GameTime.RealDeltaTime());
    }

    /**
     * @param gamePaused the time of the game is paused
     * @param seconds    the real duration of the last tick
     */
    void tick(boolean gamePaused, float seconds) {
        long now = System.nanoTime();
        elapsed = lastTick == 0 ? seconds : Math.max(seconds, (now - lastTick) / NANOSECONDS);
        lastTick = now;

        device.update(seconds);
        // Without output, every sound goes on in silence
        if (!device.isConnected())
            takeVoices();
        followGame(gamePaused);
        advance(sounds, seconds);
        advance(onces, seconds);
        shareVoices();
        sendChanges();
        forgetEnded();
    }

    // Indexed loops: the end of a sound may launch or stop others
    private void advance(List<PlayedSound> list, float seconds) {
        for (int i = 0; i < list.size(); ++i) {
            PlayedSound sound = list.get(i);
            // The next pause holds it as the others
            if (!gamePaused)
                sound.launchedInPause = false;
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
            if (!findSource(sound) && !resumed)
                move(sound, seconds);
        }
    }

    // What the sound plays now: its data, or the fallback once it failed. True if it is not what it played; without
    // buffer, it waits in silence for the loading (or the end of a reload)
    private boolean findSource(PlayedSound sound) {
        SoundData source = sound.data;
        if (source == null || (!source.isLoaded() && source.hasFailed()))
            source = resources.getFallback(SoundData.class);
        if (source == null) {
            Logger.Warn(Logger.CATEGORY_SOUND, "Sound not played, no data for it: " + sound.name);
            end(sound);
            return true;
        }
        if (!source.isLoaded()) {
            leaveBuffer(sound);
            // Unloaded since its launch: played once, it is not waited for
            if (sound.once) {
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
        sound.source = source;
        sound.buffer = source.getBufferId();
        sound.duration = source.duration();
        sound.started = true;
        sound.fresh = true;
        stayInside(sound);
        return true;
    }

    private void leaveBuffer(PlayedSound sound) {
        takeVoice(sound);
        sound.buffer = 0;
    }

    // Past its end: starts again or ends
    private void stayInside(PlayedSound sound) {
        if (sound.played == 0 || sound.played < sound.duration)
            return;
        if (sound.loop && sound.duration > 0) {
            sound.played %= sound.duration;
        } else {
            sound.played = sound.duration;
            end(sound);
        }
    }

    // The position: read on the voice, else moved by the time
    private void move(PlayedSound sound, float seconds) {
        if (sound.voice == PlayedSound.NO_VOICE) {
            sound.played += (double) seconds * sound.pitch;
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
            sound.played = cut ? sound.played + (double) seconds * sound.pitch : sound.duration;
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

    // At the start of the pause, the sounds under the nodes stop at their position, those that wait keep the rest of
    // their delay; at its end, these ones go on. A sound launched meanwhile plays, even before this tick saw the pause
    private void followGame(boolean paused) {
        if (paused == gamePaused)
            return;
        gamePaused = paused;
        followGame(sounds);
        followGame(onces);
    }

    private void followGame(List<PlayedSound> list) {
        for (PlayedSound sound : list) {
            if (sound.ended)
                continue;
            if (gamePaused && !sound.launchedInPause && nodeFollowsGameTime(sound.node)) {
                sound.gamePaused = true;
                takeVoice(sound);
            } else if (!gamePaused && sound.gamePaused) {
                sound.gamePaused = false;
                Resume(sound);
            }
        }
    }

    // What the listener hears of the sound: the only place where it is computed
    float volumeOf(PlayedSound sound) {
        return sound.volume * sound.nodeGain(gainTree);
    }

    // ---- The voices ----

    // The sounds that need a voice take the free ones, then those of less important sounds
    private void shareVoices() {
        hear(sounds);
        hear(onces);
        if (!device.isConnected())
            return;

        PlayedSound best = bestWaiting();
        while (best != null) {
            int voice = freeVoice();
            if (voice == PlayedSound.NO_VOICE) {
                PlayedSound weakest = weakestHolder();
                if (weakest == null || !Beats(best, weakest))
                    break;
                voice = weakest.voice;
                takeVoice(weakest);
                weakest.fresh = false;
            }
            giveVoice(best, voice);
            best = bestWaiting();
        }

        if (best != null) {
            leaveWithoutVoice(sounds);
            leaveWithoutVoice(onces);
        }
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

    private static PlayedSound bestWaiting(List<PlayedSound> list, PlayedSound best) {
        for (int i = 0; i < list.size(); ++i) {
            PlayedSound sound = list.get(i);
            if (WantsVoice(sound) && (best == null || IsBefore(sound, best)))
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

    // The first to give its voice: the lowest priority, the least loud, the oldest
    private PlayedSound weakestHolder() {
        PlayedSound weakest = null;
        for (PlayedSound holder : holders) {
            if (holder == null)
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
            if (holders[voice] == null)
                return voice;
        }
        return PlayedSound.NO_VOICE;
    }

    private void giveVoice(PlayedSound sound, int voice) {
        device.setSpace(voice, sound.relative, sound.position, sound.speed, sound.referenceDistance);
        if (!device.play(voice, sound.buffer, (float) sound.played, sound.loop, sound.heard, sound.pitch)) {
            end(sound);
            return;
        }
        holders[voice] = sound;
        sound.voice = voice;
        sound.fresh = false;
        sound.dropped = false;
        sound.sentVolume = sound.heard;
        sound.sentPitch = sound.pitch;
        sound.sentLoop = sound.loop;
        sound.spaceChanged = false;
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
    }

    // Every voice has a more important sound
    private void leaveWithoutVoice(List<PlayedSound> list) {
        for (int i = 0; i < list.size(); ++i) {
            PlayedSound sound = list.get(i);
            if (!WantsVoice(sound))
                continue;
            sound.fresh = false;
            if (sound.priority == ESoundPriority.ALWAYS && !alwaysReported) {
                alwaysReported = true;
                Logger.Warn(Logger.CATEGORY_SOUND, "The " + holders.length + " voices play sounds of priority ALWAYS: "
                        + sound.name + ", of this priority too, is not heard");
            }
            if (sound.comesBack())
                continue;
            sound.dropped = true;
            ++dropped;
            if (sound.once)
                end(sound);
        }
    }

    // The values changed since the voices have them
    private void sendChanges() {
        for (PlayedSound sound : holders) {
            if (sound == null)
                continue;
            if (sound.heard != sound.sentVolume) {
                device.setVolume(sound.voice, sound.heard);
                sound.sentVolume = sound.heard;
            }
            if (sound.pitch != sound.sentPitch) {
                device.setPitch(sound.voice, sound.pitch);
                sound.sentPitch = sound.pitch;
            }
            if (sound.loop != sound.sentLoop) {
                device.setLoop(sound.voice, sound.loop);
                sound.sentLoop = sound.loop;
            }
            if (sound.spaceChanged) {
                device.setSpace(sound.voice, sound.relative, sound.position, sound.speed, sound.referenceDistance);
                sound.spaceChanged = false;
            }
        }
    }

    // Each list closed up in one pass, in its order
    private void forgetEnded() {
        closeUp(sounds, false);
        closeUp(onces, true);
    }

    private void closeUp(List<PlayedSound> list, boolean usedAgain) {
        int kept = 0;
        for (int i = 0; i < list.size(); ++i) {
            PlayedSound sound = list.get(i);
            if (sound.ended) {
                sound.listed = false;
                if (usedAgain) {
                    sound.data = null;
                    sound.source = null;
                    spares.add(sound);
                }
            } else {
                list.set(kept++, sound);
            }
        }
        for (int i = list.size() - 1; i >= kept; --i)
            list.remove(i);
    }

    // ---- Inspection ----

    public ISoundDevice getDevice() {
        return device;
    }

    @Override
    public ISoundListener getListener() {
        return device.getListener();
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
        for (PlayedSound holder : holders) {
            if (holder != null)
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
    public boolean changeGain(String name, float value) {
        return gainTree.change(name, value);
    }

    // ---- Buffers of the sounds ----

    // On any thread: the workers load the sounds
    @Override
    public int createBuffer(SoundLoadInfo info) {
        return device.createBuffer(info);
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
        forgetEnded();
        device.closeVoices();
    }

    @Override
    public void terminate() {
        device.terminate();
    }
}
