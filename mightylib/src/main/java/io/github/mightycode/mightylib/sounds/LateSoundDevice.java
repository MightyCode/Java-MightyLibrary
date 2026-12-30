package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.utils.Logger;
import org.lwjgl.system.MemoryUtil;

import java.nio.ShortBuffer;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/*
 * The device of an engine started without any sound output: until one comes, it is a device whose output is lost (the
 * service gives no voice, the time of the sounds goes on), that keeps the samples a real one would have copied. The
 * first output opens the real device (OutputFollower: at an event of the system, never at each tick), which receives
 * them, then every call. The buffers keep their numbers: nothing is launched nor loaded again.
 */
final class LateSoundDevice implements ISoundDevice {
    // Opens the default output: null while there is none; an exception for one that will never open
    interface IOpener {
        ISoundDevice open();
    }

    // A sound given: its samples or its stream until the real device has them, then its number there (-1: refused)
    private static final class Kept {
        final boolean streamed;
        SoundLoadInfo samples;
        ISoundStreamSource source;
        int number;

        Kept(SoundLoadInfo samples, ISoundStreamSource source) {
            this.samples = samples;
            this.source = source;
            streamed = source != null;
        }

        void giveTo(ISoundDevice device) {
            if (streamed) {
                number = device.createStream(source);
                source = null;
            } else {
                number = device.createBuffer(samples);
                samples.release();
                samples = null;
            }
        }

        void release() {
            if (samples != null)
                samples.release();
            if (source != null)
                source.release();
        }
    }

    private final class Output implements OutputFollower.IOutput {
        @Override
        public boolean isConnected() { return device != null; }

        @Override
        public boolean canReopen() { return !gaveUp; }

        @Override
        public boolean reopen() { return openDevice(); }
    }

    private final IOpener opener;
    private final OutputEvents events;
    private final OutputEvents.Flags flags;
    private final OutputFollower follower;

    // By our number, never 0 (no buffer): the workers add some
    private final Map<Integer, Kept> kept = new ConcurrentHashMap<>();
    private final AtomicInteger lastNumber = new AtomicInteger();
    // A sound made by a worker is given to the real device by the main thread, or by the worker: never by none
    private final Object giving = new Object();
    // Null while waiting
    private volatile ISoundDevice device;
    private boolean gaveUp;
    private int voices;

    /** @param events null for a system that does not tell the changes of its outputs: looked for at each check */
    LateSoundDevice(IOpener opener, OutputEvents events) {
        this.opener = opener;
        this.events = events;
        flags = events == null ? null : events.follow();
        follower = OutputFollower.WithoutOutput(new Output(), flags);
    }

    // Main thread, the engine current
    private boolean openDevice() {
        ISoundDevice opened = null;
        try {
            opened = opener.open();
            if (opened == null)
                return false;
            int made = opened.openVoices(voices);
            synchronized (giving) {
                for (Kept sound : kept.values())
                    sound.giveTo(opened);
                device = opened;
            }
            voices = made;
            return true;
        } catch (RuntimeException e) {
            if (opened != null)
                opened.terminate();
            gaveUp = true;
            Logger.Warn(Logger.CATEGORY_SOUND, "A sound output came but can't be used, no sound until the game starts "
                    + "again: " + e);
            return false;
        }
    }

    /** The voices there are: those of the real device, once open, may be fewer than those asked for. */
    int voices() {
        return voices;
    }

    @Override
    public int openVoices(int wanted) {
        voices = wanted;
        return wanted;
    }

    @Override
    public void update(float seconds) {
        if (device == null)
            follower.update(seconds);
        else
            device.update(seconds);
    }

    @Override
    public boolean isConnected() {
        return device != null && device.isConnected();
    }

    @Override
    public boolean isSilent() {
        return device == null || device.isSilent();
    }

    // ---- Voices: the service gives none before the real device ----

    @Override
    public void setPan(int voice, boolean placed, float pan) {
        if (device != null)
            device.setPan(voice, placed, pan);
    }

    @Override
    public boolean play(int voice, int buffer, float seconds, boolean loop, float volume, float pitch) {
        int number = numberOf(buffer);
        return number != -1 && device.play(voice, number, seconds, loop, volume, pitch);
    }

    @Override
    public boolean playTogether(int[] voices, int[] streams, float seconds, boolean loop, float[] volumes) {
        int[] numbers = new int[streams.length];
        for (int i = 0; i < streams.length; ++i) {
            numbers[i] = numberOf(streams[i]);
            if (numbers[i] == -1)
                return false;
        }
        return device.playTogether(voices, numbers, seconds, loop, volumes);
    }

    // In the real device; -1 without it, or if it refused the sound (reported by it)
    private int numberOf(int buffer) {
        Kept sound = device == null ? null : kept.get(buffer);
        return sound == null ? -1 : sound.number;
    }

    @Override
    public void setVolume(int voice, float volume) {
        if (device != null)
            device.setVolume(voice, volume);
    }

    @Override
    public void setPitch(int voice, float pitch) {
        if (device != null)
            device.setPitch(voice, pitch);
    }

    @Override
    public void setPitchTogether(int[] voices, float pitch) {
        if (device != null)
            device.setPitchTogether(voices, pitch);
    }

    @Override
    public void setLoop(int voice, boolean loop) {
        if (device != null)
            device.setLoop(voice, loop);
    }

    @Override
    public void stop(int voice) {
        if (device != null)
            device.stop(voice);
    }

    @Override
    public boolean isPlaying(int voice) {
        return device != null && device.isPlaying(voice);
    }

    @Override
    public float playedSeconds(int voice) {
        return device == null ? 0 : device.playedSeconds(voice);
    }

    @Override
    public int keptStreams() {
        if (device != null)
            return device.keptStreams();
        int streams = 0;
        for (Kept sound : kept.values()) {
            if (sound.streamed)
                ++streams;
        }
        return streams;
    }

    @Override
    public int openStreams() {
        return device == null ? 0 : device.openStreams();
    }

    @Override
    public long streamUnderruns() {
        return device == null ? 0 : device.streamUnderruns();
    }

    @Override
    public void closeVoices() {
        if (device != null)
            device.closeVoices();
    }

    // ---- Buffers ----

    @Override
    public int createBuffer(SoundLoadInfo info) {
        synchronized (giving) {
            if (device == null)
                return keep(new Kept(Copy(info), null));
        }
        return keepGiven(new Kept(info, null), device.createBuffer(info));
    }

    @Override
    public int createStream(ISoundStreamSource source) {
        if (!SoundLoop.Accept(source))
            return -1;
        synchronized (giving) {
            if (device == null)
                return keep(new Kept(null, source));
        }
        return keepGiven(new Kept(null, source), device.createStream(source));
    }

    private int keep(Kept sound) {
        int number = lastNumber.incrementAndGet();
        kept.put(number, sound);
        return number;
    }

    // The real device has it already: neither the samples of the caller nor the source are ours
    private int keepGiven(Kept sound, int number) {
        sound.samples = null;
        sound.source = null;
        sound.number = number;
        return number == -1 ? -1 : keep(sound);
    }

    // The caller frees its own samples once given
    private static SoundLoadInfo Copy(SoundLoadInfo info) {
        ShortBuffer samples = info.getBuffer().duplicate();
        ShortBuffer copy = MemoryUtil.memAllocShort(samples.remaining());
        copy.put(samples).flip();
        return new SoundLoadInfo(info.getChannels(), info.getSampleRate(), copy, true);
    }

    @Override
    public void deleteBuffer(int bufferId) {
        Kept sound = kept.remove(bufferId);
        if (sound == null)
            return;
        sound.release();
        if (device != null && sound.number != -1)
            device.deleteBuffer(sound.number);
    }

    @Override
    public void terminate() {
        if (flags != null)
            events.leave(flags);
        for (Kept sound : kept.values())
            sound.release();
        kept.clear();
        if (device != null)
            device.terminate();
    }
}
