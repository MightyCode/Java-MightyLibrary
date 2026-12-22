package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.sounds.internal.SoundAccess;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.internal.ThreadValue;
import org.joml.Vector3fc;
import org.lwjgl.openal.AL;
import org.lwjgl.openal.ALC;
import org.lwjgl.openal.ALCCapabilities;
import org.lwjgl.openal.ALCapabilities;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.lwjgl.openal.AL10.*;
import static org.lwjgl.openal.AL11.AL_SEC_OFFSET;
import static org.lwjgl.openal.ALC10.*;
import static org.lwjgl.openal.EXTDisconnect.ALC_CONNECTED;
import static org.lwjgl.openal.EXTThreadLocalContext.alcSetThreadContext;
import static org.lwjgl.openal.SOFTReopenDevice.alcReopenDeviceSOFT;

/**
 * The device of the sounds with OpenAL: the default output and a context of its own, current on the thread of its engine during each
 * step of the engine (ALC_EXT_thread_local_context, OpenAL Soft): several engines of the process play at once. Without
 * this extension, the context is the one of the process: the first engine has the sound, the next ones fall back to the
 * silent device. It follows the default output of the system when it changes or is lost (headphones unplugged), with the
 * extensions of OpenAL Soft that allow it.
 */
public final class OpenALSoundDevice implements ISoundDevice {
    private static final long NULL = 0L;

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
    }

    private final long device;
    private final long context;
    // The capabilities of its thread context; null: the context of the process (no ALC_EXT_thread_local_context)
    private final ALCapabilities capabilities;
    private boolean terminated;

    private final OpenALSoundListener listener;

    // The changes of the outputs of the system, null without ALC_SOFT_system_events; raised by the tests too
    final OutputEvents.Flags outputEvents;
    private final OutputFollower output;

    // The OpenAL source of each voice
    private int[] sources = {};

    private OpenALSoundDevice(long device, long context, ALCapabilities capabilities, ALCCapabilities deviceCaps) {
        this.device = device;
        this.context = context;
        this.capabilities = capabilities;
        listener = new OpenALSoundListener();
        outputEvents = deviceCaps.ALC_SOFT_system_events ? OutputEvents.PROCESS.follow() : null;
        output = new OutputFollower(new Output(device, deviceCaps), outputEvents);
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

    // Tests: without the thread contexts, as on a device without ALC_EXT_thread_local_context
    static OpenALSoundDevice Open(boolean threadContexts) {
        long device = alcOpenDevice((ByteBuffer) null);
        if (device == NULL)
            throw new IllegalStateException("No OpenAL device can be opened");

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

            context = alcCreateContext(device, (IntBuffer) null);
            if (context == NULL)
                throw new IllegalStateException("The OpenAL context can't be created");

            if (threadLocal)
                alcSetThreadContext(context);
            else
                alcMakeContextCurrent(context);
            ALCapabilities capabilities = AL.createCapabilities(deviceCaps);

            OpenALSoundDevice opened = new OpenALSoundDevice(device, context, threadLocal ? capabilities : null,
                    deviceCaps);
            if (threadLocal)
                CURRENT.set(opened);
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
        }
        return sources.length;
    }

    /** Follows the default output of the system, and reports what OpenAL refused since the last tick. */
    @Override
    public void update(float seconds) {
        output.update(seconds);
        int error = alGetError();
        if (error != AL_NO_ERROR)
            DisplayError("al sources", error);
    }

    @Override
    public boolean isConnected() {
        return output.isConnected();
    }

    @Override
    public void setSpace(int voice, boolean relative, Vector3fc position, Vector3fc speed, float referenceDistance) {
        int source = sources[voice];
        alSourcei(source, AL_SOURCE_RELATIVE, relative ? AL_TRUE : AL_FALSE);
        alSource3f(source, AL_POSITION, position.x(), position.y(), position.z());
        alSource3f(source, AL_VELOCITY, speed.x(), speed.y(), speed.z());
        alSourcef(source, AL_REFERENCE_DISTANCE, referenceDistance);
    }

    @Override
    public boolean play(int voice, int buffer, float seconds, boolean loop, float volume, float pitch) {
        int source = sources[voice];
        alSourceStop(source);
        alSourcei(source, AL_BUFFER, buffer);
        alSourcei(source, AL_LOOPING, loop ? AL_TRUE : AL_FALSE);
        alSourcef(source, AL_GAIN, volume);
        alSourcef(source, AL_PITCH, pitch);
        if (seconds > 0)
            alSourcef(source, AL_SEC_OFFSET, Math.min(seconds, LastSample(buffer)));
        alSourcePlay(source);

        int error = alGetError();
        if (error == AL_NO_ERROR)
            return true;
        DisplayError("al source play", error);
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
        alSourcef(sources[voice], AL_GAIN, volume);
    }

    @Override
    public void setPitch(int voice, float pitch) {
        alSourcef(sources[voice], AL_PITCH, pitch);
    }

    @Override
    public void setLoop(int voice, boolean loop) {
        alSourcei(sources[voice], AL_LOOPING, loop ? AL_TRUE : AL_FALSE);
    }

    @Override
    public void stop(int voice) {
        alSourceStop(sources[voice]);
        alSourcei(sources[voice], AL_BUFFER, 0);
    }

    @Override
    public boolean isPlaying(int voice) {
        return alGetSourcei(sources[voice], AL_SOURCE_STATE) == AL_PLAYING;
    }

    @Override
    public float playedSeconds(int voice) {
        return alGetSourcef(sources[voice], AL_SEC_OFFSET);
    }

    @Override
    public void closeVoices() {
        for (int voice = 0; voice < sources.length; ++voice) {
            stop(voice);
            alDeleteSources(sources[voice]);
        }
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

    // OpenAL refuses to delete a buffer a source holds: the service stopped the voices that play it
    @Override
    public void deleteBuffer(int bufferId) {
        OpenALSoundDevice previous = ACCESS.enter(this);
        try {
            alDeleteBuffers(bufferId);
            int error = alGetError();
            if (error != AL_NO_ERROR)
                DisplayError("al delete buffers", error);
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
