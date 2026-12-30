package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.internal.MainAccess;
import io.github.mightycode.mightylib.sounds.internal.SoundAccess;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.internal.ThreadValue;
import org.lwjgl.openal.AL;
import org.lwjgl.openal.ALC;
import org.lwjgl.openal.ALCCapabilities;
import org.lwjgl.openal.ALCapabilities;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.lwjgl.openal.AL10.*;
import static org.lwjgl.openal.AL11.AL_SEC_OFFSET;
import static org.lwjgl.openal.ALC10.*;
import static org.lwjgl.openal.EXTDisconnect.ALC_CONNECTED;
import static org.lwjgl.openal.EXTThreadLocalContext.alcSetThreadContext;
import static org.lwjgl.openal.SOFTDeferredUpdates.alDeferUpdatesSOFT;
import static org.lwjgl.openal.SOFTDeferredUpdates.alProcessUpdatesSOFT;
import static org.lwjgl.openal.SOFTHRTF.ALC_HRTF_SOFT;
import static org.lwjgl.openal.SOFTLoopback.*;
import static org.lwjgl.openal.SOFTReopenDevice.alcReopenDeviceSOFT;
import static org.lwjgl.openal.SOFTSourceSpatialize.AL_AUTO_SOFT;
import static org.lwjgl.openal.SOFTSourceSpatialize.AL_SOURCE_SPATIALIZE_SOFT;

/**
 * The device of the sounds with OpenAL: the default output and a context of its own, current on the thread of its
 * engine (the one of the thread that opens it) during each step of the engine (ALC_EXT_thread_local_context, OpenAL
 * Soft): several engines of the process play at once. An engine that opens several devices keeps the context of the
 * first one still open. Without this extension, the context is the one of the process: the first engine has the sound,
 * the next ones fall back to the silent device. It follows the default output of the system when it changes or is lost
 * (headphones unplugged), with the extensions of OpenAL Soft that allow it.
 */
public final class OpenALSoundDevice implements ISoundDevice {
    private static final long NULL = 0L;
    // On two speakers, OpenAL Soft hears a source further round than it is: this many times its angle, for a mono file
    // and for a stereo one that it mixes. With HRTF (headphones, if the system tells them), at its angle
    private static final double MONO_ANGLE_SCALE = 1.5;
    private static final double STEREO_ANGLE_SCALE = 3;

    // The device whose context is the one of the thread (ALC_EXT_thread_local_context), none without
    private static final ThreadValue<OpenALSoundDevice> CURRENT = new ThreadValue<>();
    // A device has the context of the process (no ALC_EXT_thread_local_context): the only one
    private static final AtomicBoolean PROCESS_CONTEXT_USED = new AtomicBoolean();

    private static final Access ACCESS = new Access();

    static {
        SoundAccess.setOpenAL(ACCESS);
    }

    private static final class Access implements SoundAccess.IOpenALAccess {
        @Override
        public OpenALSoundDevice enter(OpenALSoundDevice device) {
            OpenALSoundDevice previous = CURRENT.getOrNull();
            if (device != null && device.capabilities != null && device != previous)
                device.makeThreadCurrent();
            return previous;
        }

        @Override
        public void restore(OpenALSoundDevice previous) {
            OpenALSoundDevice wanted = previous != null && !previous.terminated ? previous : null;
            if (CURRENT.getOrNull() == wanted)
                return;
            if (wanted != null)
                wanted.makeThreadCurrent();
            else
                clearThreadContext();
        }

        @Override
        public ISoundDevice openOrWait() {
            OpenALSoundDevice opened = OpenIfAny();
            if (opened != null)
                return opened;
            Logger.Warn(Logger.CATEGORY_SOUND, "No sound output: the sounds are heard once there is one");
            return new LateSoundDevice(OpenALSoundDevice::OpenIfAny,
                    alcIsExtensionPresent(NULL, "ALC_SOFT_system_events") ? OutputEvents.PROCESS : null);
        }
    }

    private final long device;
    private final long context;
    // The capabilities of its thread context; null: the context of the process (no ALC_EXT_thread_local_context)
    private final ALCapabilities capabilities;
    private boolean terminated;
    // The engine of the thread that opened it, told of its opening and of its end; null without (tests)
    private Engine engine;

    // The changes of the outputs of the system, null without ALC_SOFT_system_events; raised by the tests too
    final OutputEvents.Flags outputEvents;
    private final OutputFollower output;

    // Several voices can change at the same moment (AL_SOFT_deferred_updates)
    private final boolean defersUpdates;
    // A stereo file can be mixed and placed (AL_SOFT_source_spatialize); changed by the tests
    boolean spatializes;
    private final boolean hasHrtf;
    // OpenAL Soft uses it now: another output may change it
    private boolean hrtf;
    // The stereo buffers placed without this extension, each reported once
    private final Set<Integer> reportedStereo = new HashSet<>();

    // The OpenAL source of each voice, what it plays and how it is placed
    private int[] sources = {};
    private float[] volumes = {};
    private float[] pans = {};
    private boolean[] placed = {};
    private boolean[] stereo = {};
    // The buffer, or the number of the stream, that each voice holds; 0 for none
    private int[] held = {};
    private boolean[] streamed = {};
    // The sounds decoded while they play; read by the tests
    final SoundStreamer streamer;

    private OpenALSoundDevice(long device, long context, ALCapabilities capabilities, ALCCapabilities deviceCaps,
                              boolean spatializes, boolean defersUpdates) {
        this.spatializes = spatializes;
        this.defersUpdates = defersUpdates;
        hasHrtf = deviceCaps.ALC_SOFT_HRTF;
        this.device = device;
        this.context = context;
        this.capabilities = capabilities;
        outputEvents = deviceCaps.ALC_SOFT_system_events ? OutputEvents.PROCESS.follow() : null;
        Output followed = new Output(device, deviceCaps);
        output = new OutputFollower(followed, outputEvents);
        streamer = new SoundStreamer(this, followed::isConnected);
        hrtf = readHrtf();
    }

    private boolean readHrtf() {
        return hasHrtf && alcGetInteger(device, ALC_HRTF_SOFT) == ALC_TRUE;
    }

    private static final class Output implements OutputFollower.IOutput {
        private final long device;
        private final boolean seesLoss;
        private final boolean canReopen;

        Output(long device, ALCCapabilities deviceCaps) {
            this.device = device;
            seesLoss = deviceCaps.ALC_EXT_disconnect;
            canReopen = deviceCaps.ALC_SOFT_reopen_device;
        }

        @Override
        public boolean isConnected() {
            return !seesLoss || alcGetInteger(device, ALC_CONNECTED) != ALC_FALSE;
        }

        @Override
        public boolean canReopen() {
            return canReopen;
        }

        // About 25 ms; the voices that play go on
        @Override
        public boolean reopen() {
            return alcReopenDeviceSOFT(device, (ByteBuffer) null, (IntBuffer) null);
        }
    }

    /**
     * Opens the default device, with a context current on this thread (with ALC_EXT_thread_local_context) or for the
     * process. Main thread of the engine.
     * @throws IllegalStateException if no device or context can be created, or without ALC_EXT_thread_local_context
     * when another device has the context of the process
     */
    public static OpenALSoundDevice Open() {
        return Open(true);
    }

    // Null without any output
    private static OpenALSoundDevice OpenIfAny() {
        long device = alcOpenDevice((ByteBuffer) null);
        return device == NULL ? null : Open(device, null, true);
    }

    // Tests: without the thread contexts, as on a device without ALC_EXT_thread_local_context
    static OpenALSoundDevice Open(boolean threadContexts) {
        long device = alcOpenDevice((ByteBuffer) null);
        if (device == NULL)
            throw new IllegalStateException("No OpenAL device can be opened");
        return Open(device, null, threadContexts);
    }

    // Tests: without output, the samples are asked for (alcRenderSamplesSOFT), stereo floats; null without
    // ALC_SOFT_loopback
    static OpenALSoundDevice OpenLoopback(int rate, boolean hrtf) {
        if (!alcIsExtensionPresent(NULL, "ALC_SOFT_loopback"))
            return null;
        return Open(alcLoopbackOpenDeviceSOFT((ByteBuffer) null), new int[]{ALC_FORMAT_CHANNELS_SOFT, ALC_STEREO_SOFT,
                ALC_FORMAT_TYPE_SOFT, ALC_FLOAT_SOFT, ALC_FREQUENCY, rate, ALC_HRTF_SOFT,
                hrtf ? ALC_TRUE : ALC_FALSE, 0}, true);
    }

    private static OpenALSoundDevice Open(long device, int[] attributes, boolean threadContexts) {
        OpenALSoundDevice previous = CURRENT.getOrNull();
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

            context = alcCreateContext(device, attributes);
            if (context == NULL)
                throw new IllegalStateException("The OpenAL context can't be created");

            if (threadLocal)
                alcSetThreadContext(context);
            else
                alcMakeContextCurrent(context);
            ALCapabilities capabilities = AL.createCapabilities(deviceCaps);
            // The service computes the volume of a placed sound
            alDistanceModel(AL_NONE);

            OpenALSoundDevice opened = new OpenALSoundDevice(device, context, threadLocal ? capabilities : null,
                    deviceCaps, capabilities.AL_SOFT_source_spatialize, capabilities.AL_SOFT_deferred_updates);
            if (threadLocal)
                CURRENT.set(opened);
            opened.announce();
            return opened;
        } catch (RuntimeException | LinkageError e) {
            // The fallback of the key (silent) takes over: nothing stays open
            if (context != NULL) {
                // The context was made the one of the thread before the device existed (CURRENT unchanged): back to
                // the device of the thread before, or to none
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

    // Its engine gives its context to the thread during each of its steps, whatever object of the game wraps it
    private void announce() {
        engine = Engine.currentOrNull();
        if (engine != null)
            MainAccess.engine().soundDeviceOpened(engine, this);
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
    public boolean isSilent() {
        return false;
    }

    // ---- Voices ----

    @Override
    public int openVoices(int wanted) {
        alGetError();
        sources = new int[wanted];
        for (int voice = 0; voice < wanted; ++voice) {
            sources[voice] = alGenSources();
            // The limit of the device (256 by default with OpenAL Soft)
            if (alGetError() != AL_NO_ERROR) {
                sources = Arrays.copyOf(sources, voice);
                break;
            }
            // Around the listener of OpenAL, that never moves
            alSourcei(sources[voice], AL_SOURCE_RELATIVE, AL_TRUE);
        }
        volumes = new float[sources.length];
        pans = new float[sources.length];
        placed = new boolean[sources.length];
        stereo = new boolean[sources.length];
        held = new int[sources.length];
        streamed = new boolean[sources.length];
        streamer.openVoices(sources);
        return sources.length;
    }

    /** Follows the default output of the system, and reports what OpenAL refused since the last tick. */
    @Override
    public void update(float seconds) {
        streamer.followOutput();
        output.update(seconds);
        followHrtf();
        reportError("al sources");
    }

    // True if OpenAL refused something on this thread
    boolean reportError(String action) {
        return reportError(action, null);
    }

    // The subject, null for none, is written only if there is an error
    boolean reportError(String action, Object subject) {
        int error = alGetError();
        if (error == AL_NO_ERROR)
            return false;
        DisplayError(subject == null ? action : action + " of " + subject, error);
        return true;
    }

    // The angle sent for a pan depends on it: the voices that play are placed again
    private void followHrtf() {
        boolean now = readHrtf();
        if (now == hrtf)
            return;
        hrtf = now;
        for (int voice = 0; voice < sources.length; ++voice) {
            if (placed[voice])
                sendPlace(voice);
        }
    }

    @Override
    public boolean isConnected() {
        return output.isConnected();
    }

    @Override
    public void setPan(int voice, boolean placed, float pan) {
        this.placed[voice] = placed;
        pans[voice] = pan;
        // Otherwise at its play, which tells a mono file from a stereo one
        if (held[voice] != 0) {
            sendPlace(voice);
            sendVolume(voice);
            reportStereo(voice);
        }
    }

    // On an arc in front of the listener; at the listener for a sound that is not placed. The sine of the angle heard
    // is the pan: the gap between the two sides grows as it, and one side alone is heard at 1
    private void sendPlace(int voice) {
        int source = sources[voice];
        if (spatializes)
            alSourcei(source, AL_SOURCE_SPATIALIZE_SOFT, placed[voice] ? AL_TRUE : AL_AUTO_SOFT);
        if (!placed[voice]) {
            alSource3f(source, AL_POSITION, 0, 0, 0);
            return;
        }
        // With HRTF, the sides differ the most at 60 degrees, whatever the file
        double angle = Math.asin(pans[voice]) / (stereo[voice] && !hrtf ? STEREO_ANGLE_SCALE : MONO_ANGLE_SCALE);
        alSource3f(source, AL_POSITION, (float) Math.sin(angle), 0, (float) -Math.cos(angle));
    }

    // Without the extension, OpenAL plays a stereo file as recorded, wherever its source is
    private void reportStereo(int voice) {
        if (placed[voice] && stereo[voice] && !spatializes && reportedStereo.add(held[voice]))
            Logger.Warn(Logger.CATEGORY_SOUND, "The stereo sound of the buffer " + held[voice] + " is placed, or heard "
                    + "in mono: its volume follows the distance, its two sides stay as recorded without "
                    + "AL_SOFT_source_spatialize (use a mono file)");
    }

    // OpenAL adds the two sides of a stereo file it places: half of each, as loud as the same sound in mono
    private void sendVolume(int voice) {
        boolean mixed = placed[voice] && stereo[voice] && spatializes;
        alSourcef(sources[voice], AL_GAIN, mixed ? volumes[voice] / 2 : volumes[voice]);
    }

    @Override
    public boolean play(int voice, int buffer, float seconds, boolean loop, float volume, float pitch) {
        int source = sources[voice];
        ISoundStreamSource stream = streamer.source(buffer);
        stop(voice);
        alSourcei(source, AL_BUFFER, stream == null ? buffer : 0);
        // The queue of a stream makes its loop
        alSourcei(source, AL_LOOPING, loop && stream == null ? AL_TRUE : AL_FALSE);
        stereo[voice] = (stream == null ? alGetBufferi(buffer, AL_CHANNELS) : stream.channels()) == 2;
        held[voice] = buffer;
        streamed[voice] = stream != null;
        volumes[voice] = volume;
        sendPlace(voice);
        sendVolume(voice);
        alSourcef(source, AL_PITCH, pitch);
        boolean accepted = true;
        if (stream != null) {
            accepted = streamer.play(voice, buffer, seconds, loop);
        } else {
            if (seconds > 0)
                alSourcef(source, AL_SEC_OFFSET, Math.min(seconds, LastSample(buffer)));
            alSourcePlay(source);
        }

        if (!reportError("al source play") && accepted) {
            reportStereo(voice);
            return true;
        }
        stop(voice);
        return false;
    }

    @Override
    public boolean playTogether(int[] voices, int[] streams, float seconds, boolean loop, float[] volumes) {
        for (int voice : voices)
            stop(voice);
        ISoundStreamSource first = streamer.source(streams[0]);
        for (int stream : streams) {
            if (!SoundLoop.AcceptTogether(first, streamer.source(stream)))
                return false;
        }
        for (int i = 0; i < voices.length; ++i) {
            int voice = voices[i];
            int source = sources[voice];
            alSourcei(source, AL_BUFFER, 0);
            alSourcei(source, AL_LOOPING, AL_FALSE);
            stereo[voice] = streamer.source(streams[i]).channels() == 2;
            held[voice] = streams[i];
            streamed[voice] = true;
            this.volumes[voice] = volumes[i];
            sendPlace(voice);
            sendVolume(voice);
            alSourcef(source, AL_PITCH, 1);
        }
        boolean accepted = streamer.playTogether(voices, streams, seconds, loop);
        if (!reportError("al sources play") && accepted)
            return true;
        for (int voice : voices)
            stop(voice);
        return false;
    }

    // The position of the last sample, in seconds: OpenAL refuses the duration itself, that a rounding may reach
    private static float LastSample(int buffer) {
        int sampleBytes = alGetBufferi(buffer, AL_CHANNELS) * alGetBufferi(buffer, AL_BITS) / Byte.SIZE;
        int rate = alGetBufferi(buffer, AL_FREQUENCY);
        if (sampleBytes == 0 || rate == 0)
            return 0;
        return Math.max(0, alGetBufferi(buffer, AL_SIZE) / sampleBytes - 1) / (float) rate;
    }

    @Override
    public void setVolume(int voice, float volume) {
        volumes[voice] = volume;
        sendVolume(voice);
    }

    @Override
    public void setPitch(int voice, float pitch) {
        alSourcef(sources[voice], AL_PITCH, pitch);
    }

    // Held back, then applied by the mixer in one go: one at a time, a mixing between two of them would shift them for
    // good
    @Override
    public void setPitchTogether(int[] voices, float pitch) {
        if (defersUpdates)
            alDeferUpdatesSOFT();
        for (int voice : voices)
            setPitch(voice, pitch);
        if (defersUpdates)
            alProcessUpdatesSOFT();
    }

    @Override
    public void setLoop(int voice, boolean loop) {
        if (streamed[voice])
            streamer.setLoop(voice, loop);
        else
            alSourcei(sources[voice], AL_LOOPING, loop ? AL_TRUE : AL_FALSE);
    }

    @Override
    public void stop(int voice) {
        streamer.stop(voice);
        alSourceStop(sources[voice]);
        alSourcei(sources[voice], AL_BUFFER, 0);
        held[voice] = 0;
        streamed[voice] = false;
    }

    @Override
    public boolean isPlaying(int voice) {
        if (streamed[voice])
            return output.isConnected() && streamer.isPlaying(voice);
        return alGetSourcei(sources[voice], AL_SOURCE_STATE) == AL_PLAYING;
    }

    @Override
    public float playedSeconds(int voice) {
        return streamed[voice] ? streamer.playedSeconds(voice) : alGetSourcef(sources[voice], AL_SEC_OFFSET);
    }

    @Override
    public int keptStreams() {
        return streamer.keptSources();
    }

    @Override
    public int openStreams() {
        return streamer.openReadings();
    }

    @Override
    public long streamUnderruns() {
        return streamer.underruns();
    }

    @Override
    public void closeVoices() {
        for (int voice = 0; voice < sources.length; ++voice)
            stop(voice);
        streamer.closeVoices();
        for (int source : sources)
            alDeleteSources(source);
        sources = new int[0];
    }

    // ---- Buffers ----

    // On any thread (the loading of the sounds runs on the workers): the context of the device is the one of the
    // calling thread during the call
    @Override
    public int createBuffer(SoundLoadInfo info) {
        OpenALSoundDevice previous = ACCESS.enter(this);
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

    // Its number is the name of an empty buffer: never the one of another sound
    @Override
    public int createStream(ISoundStreamSource source) {
        if (!SoundLoop.Accept(source))
            return -1;
        OpenALSoundDevice previous = ACCESS.enter(this);
        try {
            int number = alGenBuffers();
            if (reportError("al gen buffers")) {
                source.release();
                return -1;
            }
            streamer.add(number, source);
            return number;
        } finally {
            ACCESS.restore(previous);
        }
    }

    // The thread that decodes: the context of the device is its own meanwhile
    void runWithContext(Runnable task) {
        OpenALSoundDevice previous = ACCESS.enter(this);
        try {
            task.run();
        } finally {
            ACCESS.restore(previous);
        }
    }

    // OpenAL refuses to delete a buffer a source holds: the service stopped the voices that play it
    @Override
    public void deleteBuffer(int bufferId) {
        OpenALSoundDevice previous = ACCESS.enter(this);
        try {
            if (streamer.source(bufferId) != null && !streamer.delete(bufferId)) {
                Logger.Error(Logger.CATEGORY_SOUND, "The stream " + bufferId + " is held by a voice: not deleted");
                return;
            }
            alDeleteBuffers(bufferId);
            reportedStereo.remove(bufferId);
            reportError("al delete buffers");
        } finally {
            ACCESS.restore(previous);
        }
    }

    // On the thread of the engine, its context current
    @Override
    public void terminate() {
        if (terminated)
            return;
        terminated = true;
        if (engine != null)
            MainAccess.engine().soundDeviceClosed(engine, this);
        // Its thread uses the context
        streamer.terminate();
        if (outputEvents != null)
            OutputEvents.PROCESS.leave(outputEvents);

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

    private static void DisplayError(String action, int error) {
        Logger.Error(Logger.CATEGORY_SOUND, "Error when " + action + ": " + ErrorDescription(error));
    }

    private static String ErrorDescription(int error) {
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
