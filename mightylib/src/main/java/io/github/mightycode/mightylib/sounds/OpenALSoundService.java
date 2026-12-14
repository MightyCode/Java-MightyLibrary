package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.sounds.internal.SoundAccess;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.internal.ThreadValue;
import io.github.mightycode.mightylib.utils.math.KeyTreeNode;
import org.json.JSONObject;
import org.lwjgl.openal.AL;
import org.lwjgl.openal.ALC;
import org.lwjgl.openal.ALCCapabilities;
import org.lwjgl.openal.ALCapabilities;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.lwjgl.openal.AL10.*;
import static org.lwjgl.openal.ALC10.*;
import static org.lwjgl.openal.EXTThreadLocalContext.alcSetThreadContext;

/**
 * The sound with OpenAL: the default device and a context of its own, current on the thread of its engine during each
 * step of the engine (ALC_EXT_thread_local_context, OpenAL Soft): several engines of the process play at once. Without
 * this extension, the context is the one of the process: the first engine has the sound, the next ones fall back to the
 * silent sound.
 */
public final class OpenALSoundService implements ISoundService {
    private static final long NULL = 0L;

    // The service whose context is the one of the thread (ALC_EXT_thread_local_context), none without
    private static final ThreadValue<OpenALSoundService> CURRENT = new ThreadValue<>();
    // A service has the context of the process (no ALC_EXT_thread_local_context): the only one
    private static final AtomicBoolean PROCESS_CONTEXT_USED = new AtomicBoolean();

    private static final Access ACCESS = new Access();

    static {
        SoundAccess.setOpenAL(ACCESS);
    }

    private static final class Access implements SoundAccess.IOpenALAccess {
        @Override
        public OpenALSoundService enter(OpenALSoundService service) {
            OpenALSoundService previous = CURRENT.getOrNull();
            if (service != null && service.capabilities != null && service != previous)
                service.makeThreadCurrent();
            return previous;
        }

        @Override
        public void restore(OpenALSoundService previous) {
            OpenALSoundService wanted = previous != null && !previous.terminated ? previous : null;
            if (CURRENT.getOrNull() == wanted)
                return;
            if (wanted != null)
                wanted.makeThreadCurrent();
            else
                clearThreadContext();
        }
    }

    private final long device;
    private final long context;
    // The capabilities of its thread context; null: the context of the process (no ALC_EXT_thread_local_context)
    private final ALCapabilities capabilities;
    private boolean terminated;

    private final OpenALSoundListener listener;

    private final List<OpenALSoundSource> soundsSource;

    private final GainTree gainTree;
    private final GameTimeSounds gameTime;

    // The sounds are data of this Resources
    private final Resources resources;
    // The sounds played once: their voices, made at the first one
    private int oneShotVoices = DEFAULT_ONE_SHOT_VOICES;
    private OneShotPool oneShots;
    private int[] voiceSources;

    private OpenALSoundService(Resources resources, JSONObject gainTree, long device, long context,
                               ALCapabilities capabilities) {
        this.resources = resources;
        this.device = device;
        this.context = context;
        this.capabilities = capabilities;
        listener = new OpenALSoundListener();

        soundsSource = new ArrayList<>();

        this.gainTree = new GainTree(gainTree);
        gameTime = new GameTimeSounds(this.gainTree);
    }

    /**
     * Opens the default device, with a context current on this thread (with ALC_EXT_thread_local_context) or for the
     * process. Main thread of the engine.
     * @param gainTree content of the gain tree file, null for none
     * @throws IllegalStateException if no device or context can be created, or without ALC_EXT_thread_local_context
     * when another service has the context of the process
     */
    public static OpenALSoundService Open(Resources resources, JSONObject gainTree) {
        return Open(resources, gainTree, true);
    }

    // Tests: without the thread contexts, as on a device without ALC_EXT_thread_local_context
    static OpenALSoundService Open(Resources resources, JSONObject gainTree, boolean threadContexts) {
        long device = alcOpenDevice((ByteBuffer) null);
        if (device == NULL)
            throw new IllegalStateException("No OpenAL device can be opened");

        OpenALSoundService previous = CURRENT.getOrNull();
        long context = NULL;
        boolean threadLocal = false;
        boolean processContext = false;
        try {
            ALCCapabilities deviceCaps = ALC.createCapabilities(device);
            threadLocal = threadContexts && deviceCaps.ALC_EXT_thread_local_context;
            if (!threadLocal) {
                if (!PROCESS_CONTEXT_USED.compareAndSet(false, true))
                    throw new IllegalStateException("OpenAL without ALC_EXT_thread_local_context: the sound of the "
                            + "process belongs to the engine that opened it first");
                processContext = true;
            }

            context = alcCreateContext(device, (IntBuffer) null);
            if (context == NULL)
                throw new IllegalStateException("The OpenAL context can't be created");

            if (threadLocal)
                alcSetThreadContext(context);
            else
                alcMakeContextCurrent(context);
            ALCapabilities capabilities = AL.createCapabilities(deviceCaps);

            OpenALSoundService service = new OpenALSoundService(resources, gainTree, device, context,
                    threadLocal ? capabilities : null);
            if (threadLocal)
                CURRENT.set(service);
            return service;
        } catch (RuntimeException | LinkageError e) {
            // The fallback of the key (silent) takes over: nothing stays open
            if (context != NULL) {
                // The context was made the one of the thread before the service existed (CURRENT unchanged): back to
                // the service of the thread before, or to none
                if (threadLocal && previous != null)
                    previous.makeThreadCurrent();
                else if (threadLocal)
                    clearThreadContext();
                else
                    alcMakeContextCurrent(NULL);
                alcDestroyContext(context);
            }
            if (processContext)
                PROCESS_CONTEXT_USED.set(false);
            alcCloseDevice(device);
            throw e;
        }
    }

    // Its context becomes the one of the current thread
    private void makeThreadCurrent() {
        alcSetThreadContext(context);
        AL.setCurrentThread(capabilities);
        CURRENT.set(this);
    }

    private static void clearThreadContext() {
        alcSetThreadContext(NULL);
        AL.setCurrentThread(null);
        CURRENT.set(null);
    }

    @Override
    public OpenALSoundListener getListener() {
        return listener;
    }

    /**
     * The number of voices of the sounds played once ({@link #playOnce}), before the first one.
     *
     * @throws IllegalStateException once a sound was played once
     */
    public OpenALSoundService setOneShotVoices(int voices) {
        if (oneShots != null)
            throw new IllegalStateException("The voices of the sounds played once are made");
        if (voices < 1)
            throw new IllegalArgumentException("One voice at least, not " + voices);
        oneShotVoices = voices;
        return this;
    }

    @Override
    public void playOnce(SoundData sound, String gainNode, float volume) {
        int buffer = sound.isLoaded() ? sound.getBufferId() : 0;
        if (buffer <= 0) {
            Logger.Debug(Logger.CATEGORY_SOUND, "Sound " + sound.getDataName() + " not loaded: not played");
            return;
        }
        if (oneShots == null) {
            voiceSources = new int[oneShotVoices];
            oneShots = new OneShotPool(new Voices(), oneShotVoices);
        }
        oneShots.play(buffer, gainNode, volume, gainNode == null ? 1 : gainTree.gain(gainNode));
    }

    // The OpenAL sources of the voices, made at their first sound
    private final class Voices implements OneShotPool.IVoices {
        private int source(int voice) {
            if (voiceSources[voice] == 0) {
                int made = alGenSources();
                alSourcei(made, AL_SOURCE_RELATIVE, AL_TRUE);
                alSource3f(made, AL_POSITION, 0, 0, 0);
                voiceSources[voice] = made;
            }
            return voiceSources[voice];
        }

        @Override
        public void play(int voice, int buffer, float gain) {
            int source = source(voice);
            alSourceStop(source);
            alSourcei(source, AL_BUFFER, buffer);
            alSourcef(source, AL_GAIN, gain);
            alSourcePlay(source);
            int error = alGetError();
            if (error != AL_NO_ERROR)
                DisplayError("al play once", error);
        }

        @Override
        public void setGain(int voice, float gain) {
            alSourcef(source(voice), AL_GAIN, gain);
        }

        @Override
        public boolean isPlaying(int voice) {
            return voiceSources[voice] != 0 && alGetSourcei(voiceSources[voice], AL_SOURCE_STATE) == AL_PLAYING;
        }

        @Override
        public void stop(int voice) {
            if (voiceSources[voice] == 0)
                return;
            alSourceStop(voiceSources[voice]);
            alSourcei(voiceSources[voice], AL_BUFFER, 0);
        }
    }

    @Override
    public OpenALSoundSource createSoundSource(SoundSourceCreationInfo creationInfo) {
        SoundSourceCreationInfo safeInfo = creationInfo.copy();
        safeInfo.startTimer();

        OpenALSoundSource source = new OpenALSoundSource(resources, safeInfo);
        soundsSource.add(source);

        return source;
    }

    private void removeAt(int i) {
        soundsSource.remove(i).unload();
    }

    /**
     * The sources of the nodes that follow the time of the game follow its pause, then the waiting sources move by the
     * real duration of the last tick of the engine of the current thread.
     */
    @Override
    public void lateUpdate() {
        followGameTime(Engine.current().time().game().isPaused());
        lateUpdate(GameTime.RealDeltaTime());
    }

    /** The waiting sources move by this time, in seconds: a source starts once its delay is passed. */
    public void lateUpdate(float seconds) {
        if (oneShots != null)
            oneShots.update();
        for (int i = soundsSource.size() - 1; i >= 0; --i) {
            OpenALSoundSource sound = soundsSource.get(i);
            SoundSourceCreationInfo info = sound.waiting;

            // Already started, or released before its delay ended (never created, deleted by the loop below)
            if (info == null || sound.isReleased())
                continue;
            // Waiting under a node that follows the time of the game when it paused: its delay waits for its end
            if (gameTime.holds(sound))
                continue;

            info.updateTimer(seconds);
            if (!info.isTimerFinished())
                continue;

            if (!sound.init()) {
                Logger.Warn(Logger.CATEGORY_SOUND, "Sound source not created, no data for the sound: " + info.name);
                removeAt(i);
                continue;
            }

            sound.setPosition(info.position).setSpeed(info.speed);
            sound.setGain(info.gain, gainTree.gain(info.gainNode)).setLoop(info.loop).setRelative(info.relative);
            sound.play();
        }

        OpenALSoundSource source;

        for (int i = soundsSource.size() - 1; i >= 0; --i) {
            source = soundsSource.get(i);

            // An owned source lives until released; the others until they stop (hadPlayed first: a source still
            // waiting for its delay has no OpenAL name to query)
            if (source.isReleased() || (!source.isOwned() && source.hadPlayed() && source.isStopped()))
                removeAt(i);
            else
                source.resumeIfLoaded();
        }
    }

    @Override
    public List<OpenALSoundSource> getSources() {
        return Collections.unmodifiableList(soundsSource);
    }

    @Override
    public List<KeyTreeNode<String, Float>> getGainNodes() {
        return gainTree.nodes();
    }

    @Override
    public float getNodeGain(String name) {
        return gainTree.gain(name);
    }

    @Override
    public boolean changeGain(String name, float value) {
        if (!gainTree.change(name, value))
            return false;

        for (OpenALSoundSource sound : soundsSource)
            sound.setGain(sound.getSelfGain(), gainTree.gain(sound.getGainNodeName()));
        if (oneShots != null) {
            for (int voice = 0; voice < oneShots.size(); ++voice) {
                String node = oneShots.nodeOf(voice);
                if (node != null)
                    oneShots.setGain(voice, gainTree.gain(node));
            }
        }

        return true;
    }

    // The waiting sources are never created: no OpenAL source to delete
    @Override
    public void clearAwaitedSong() {
        soundsSource.removeIf(source -> source.waiting != null);
    }


    @Override
    public boolean setNodeFollowsGameTime(String name, boolean follows) {
        return gameTime.set(name, follows);
    }

    @Override
    public boolean nodeFollowsGameTime(String name) {
        return gameTime.follows(name);
    }

    // The pause of the time of the game at this tick: the sources of the nodes that follow it pause or play on
    void followGameTime(boolean gamePaused) {
        gameTime.update(gamePaused, soundsSource);
    }

    @Override
    public void printGainTree() {
        gainTree.print();
    }

    @Override
    // On any thread (the loading of the sounds runs on the workers): the context of the service is the one of the
    // calling thread during the call
    public int createBuffer(SoundLoadInfo info) {
        OpenALSoundService previous = ACCESS.enter(this);
        try {
            int bufferId = alGenBuffers();
            alBufferData(bufferId, info.getChannels() == 1 ? AL_FORMAT_MONO16 : AL_FORMAT_STEREO16, info.getBuffer(),
                    info.getSampleRate());

            int error = alGetError();
            if (error == AL_NO_ERROR)
                return bufferId;

            DisplayError("al buffer data", error);
            alDeleteBuffers(bufferId);
            return -1;
        } finally {
            ACCESS.restore(previous);
        }
    }

    // OpenAL refuses to delete a buffer a source holds
    @Override
    public void deleteBuffer(int bufferId) {
        OpenALSoundService previous = ACCESS.enter(this);
        try {
            for (OpenALSoundSource source : soundsSource)
                source.detachBuffer(bufferId);
            if (oneShots != null)
                oneShots.detach(bufferId);

            alDeleteBuffers(bufferId);
            int error = alGetError();
            if (error != AL_NO_ERROR)
                DisplayError("al delete buffers", error);
        } finally {
            ACCESS.restore(previous);
        }
    }

    // After the scenes (their unload can still stop their sources), before the sound buffers
    @Override
    public void unload() {
        for (OpenALSoundSource sound : soundsSource)
            sound.unload();
        if (oneShots != null) {
            oneShots.stopAll();
            for (int voice = 0; voice < voiceSources.length; ++voice) {
                if (voiceSources[voice] != 0)
                    alDeleteSources(voiceSources[voice]);
                voiceSources[voice] = 0;
            }
        }

        // Deleted sources: the buffers deleted afterward must not be detached from them (AL_INVALID_NAME)
        soundsSource.clear();
        gameTime.clear();
    }

    // On the thread of the engine, its context current
    @Override
    public void terminate() {
        if (terminated)
            return;
        terminated = true;

        if (capabilities != null) {
            // The context of the thread only: the other engines keep theirs
            if (CURRENT.getOrNull() == this)
                clearThreadContext();
        } else {
            alcMakeContextCurrent(NULL);
        }
        alcDestroyContext(context);
        alcCloseDevice(device);
        if (capabilities == null)
            PROCESS_CONTEXT_USED.set(false);
    }

    /** An OpenAL error: an {@link io.github.mightycode.mightylib.utils.ELogLevel#ERROR} of the category sound. */
    public static void DisplayError(String action, int error) {
        Logger.Error(Logger.CATEGORY_SOUND, "Error when " + action + ": " + ErrorDescription(error));
    }

    static String ErrorDescription(int error) {
        switch (error) {
            case AL_INVALID_NAME:
                return "A bad name (ID) was passed to an OpenAL function";
            case AL_INVALID_ENUM:
                return "An invalid enum value was passed to an OpenAL function";
            case AL_INVALID_VALUE:
                return "An invalid value was passed to an OpenAL function";
            case AL_INVALID_OPERATION:
                return "The requested operation is not valid";
            case AL_OUT_OF_MEMORY:
                return "The requested operation resulted in OpenAL running out of memory";
            default:
                return "Unknown error " + error;
        }
    }
}
