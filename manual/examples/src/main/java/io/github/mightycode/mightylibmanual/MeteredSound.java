package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.services.EngineServices;
import io.github.mightycode.mightylib.sounds.ISoundDevice;
import io.github.mightycode.mightylib.sounds.ISoundStreamSource;
import io.github.mightycode.mightylib.sounds.OpenALSoundDevice;
import io.github.mightycode.mightylib.sounds.SilentSoundDevice;
import io.github.mightycode.mightylib.sounds.SoundLoadInfo;
import io.github.mightycode.mightylib.sounds.SoundService;

/** The example of an output of a game: a device around the one of the engine, that tells how loud the game is. */
public final class MeteredSound {
    private MeteredSound() {}

    /** The settings of the game. */
    public static EngineConfig config() {
        return new EngineConfig().addPlugin(new MeterPlugin());
    }

    // @start region=plugin
    private static final class MeterPlugin implements IPlugin {
        @Override
        public String namespace() {
            return "meter";
        }

        @Override
        public void register(EngineRegistry registry) {
            // The service of the engine keeps its rules; without a sound card, a silent one
            registry.services().replace(EngineServices.SOUND, engine -> new SoundService(engine.resources(), null,
                            new LevelMeter(OpenALSoundDevice.Open()), engine.config().getSoundVoices()))
                    .fallback(engine -> new SoundService(engine.resources(), null, new SilentSoundDevice(),
                            engine.config().getSoundVoices()));
        }
    }
    // @end

    // @start region=meter
    /** Every call goes to the device; the volumes are noted on their way. */
    public static final class LevelMeter implements ISoundDevice {
        private final ISoundDevice device;
        private float[] volumes = {};

        public LevelMeter(ISoundDevice device) {
            this.device = device;
        }

        /** The volumes of the voices that play, summed as sounds that have nothing in common: 0 is silence. */
        public float level() {
            float power = 0;
            for (int voice = 0; voice < volumes.length; ++voice) {
                if (device.isPlaying(voice))
                    power += volumes[voice] * volumes[voice];
            }
            return (float) Math.sqrt(power);
        }

        @Override
        public int openVoices(int wanted) {
            int voices = device.openVoices(wanted);
            volumes = new float[voices];
            return voices;
        }

        @Override
        public boolean play(int voice, int buffer, float seconds, boolean loop, float volume, float pitch) {
            volumes[voice] = volume;
            return device.play(voice, buffer, seconds, loop, volume, pitch);
        }

        @Override
        public boolean playTogether(int[] voices, int[] streams, float seconds, boolean loop, float[] volumes) {
            for (int i = 0; i < voices.length; ++i)
                this.volumes[voices[i]] = volumes[i];
            return device.playTogether(voices, streams, seconds, loop, volumes);
        }

        @Override
        public void setVolume(int voice, float volume) {
            volumes[voice] = volume;
            device.setVolume(voice, volume);
        }
        // @end

        @Override
        public void update(float seconds) { device.update(seconds); }

        @Override
        public boolean isConnected() { return device.isConnected(); }

        @Override
        public void setPan(int voice, boolean placed, float pan) { device.setPan(voice, placed, pan); }

        @Override
        public void setPitch(int voice, float pitch) { device.setPitch(voice, pitch); }

        @Override
        public void setLoop(int voice, boolean loop) { device.setLoop(voice, loop); }

        @Override
        public void stop(int voice) { device.stop(voice); }

        @Override
        public boolean isPlaying(int voice) { return device.isPlaying(voice); }

        @Override
        public float playedSeconds(int voice) { return device.playedSeconds(voice); }

        @Override
        public boolean isSilent() { return device.isSilent(); }

        @Override
        public int keptStreams() { return device.keptStreams(); }

        @Override
        public int openStreams() { return device.openStreams(); }

        @Override
        public long streamUnderruns() { return device.streamUnderruns(); }

        @Override
        public void closeVoices() { device.closeVoices(); }

        @Override
        public void terminate() { device.terminate(); }

        @Override
        public int createBuffer(SoundLoadInfo info) { return device.createBuffer(info); }

        @Override
        public int createStream(ISoundStreamSource source) { return device.createStream(source); }

        @Override
        public void deleteBuffer(int bufferId) { device.deleteBuffer(bufferId); }
    }
}
