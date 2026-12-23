package io.github.mightycode.mightylibdemo.scenes.sound;

import io.github.mightycode.mightylib.resources.sound.Music;
import io.github.mightycode.mightylib.sounds.ISoundStream;
import io.github.mightycode.mightylib.sounds.ISoundStreamSource;

import java.nio.ShortBuffer;

/**
 * A music without file nor end: a drum with its bass, and bells whose notes are drawn. Each sample is computed from its
 * place alone, so that a layer can start anywhere and always gives the same tune.
 */
final class GeneratedTune implements ISoundStreamSource {
    static final String DRUM = "drum";
    static final String BELLS = "bells";

    private static final int RATE = 22050;
    private static final int BPM = 90;
    // Two steps in a beat, a whole number of samples
    private static final int STEP_FRAMES = RATE * 60 / BPM / 2;
    private static final double STEP_SECONDS = (double) STEP_FRAMES / RATE;
    // In Hz: a scale of five notes, any two of them go well together
    private static final double[] SCALE = {440, 523.25, 587.33, 659.26, 783.99, 880};
    private static final double[] BASSES = {110, 87.31, 130.81, 98};
    private static final int STEPS_PER_BASS = 8;

    private interface IVoice {
        // From -1 to 1, at this time of this step
        double sample(long step, double seconds);
    }

    private final IVoice voice;

    private GeneratedTune(IVoice voice) {
        this.voice = voice;
    }

    static Music music() {
        return Music.builder()
                .layer(DRUM, () -> new GeneratedTune(GeneratedTune::Drum))
                .layer(BELLS, () -> new GeneratedTune(GeneratedTune::Bell))
                .mix("both", DRUM, 1).mix("both", BELLS, 1)
                .mix("quiet", BELLS, 0.8f)
                .startMix("both").bpm(BPM).build();
    }

    // The drum on the beat, the bass between two
    private static double Drum(long step, double seconds) {
        if (step % 2 == 0)
            return 0.7 * Math.sin(2 * Math.PI * (50 * seconds + 2.5 * (1 - Math.exp(-30 * seconds))))
                    * Math.exp(-9 * seconds);
        double pulse = 2 * Math.PI * BASSES[(int) (step / STEPS_PER_BASS % BASSES.length)] * seconds;
        return (0.35 * Math.sin(pulse) + 0.12 * Math.sin(2 * pulse)) * Math.exp(-3 * seconds);
    }

    private static double Bell(long step, double seconds) {
        // The same draw each time for a step
        long draw = step * 0x9E3779B97F4A7C15L;
        draw = (draw ^ (draw >>> 31)) * 0xBF58476D1CE4E5B9L >>> 33;
        if (draw % 4 == 0)
            return 0;
        double pulse = 2 * Math.PI * SCALE[(int) (draw / 4 % SCALE.length)] * seconds;
        return (0.3 * Math.sin(pulse) + 0.1 * Math.sin(2.76 * pulse)) * Math.exp(-6 * seconds);
    }

    private short sample(long frame) {
        double seconds = (double) (frame % STEP_FRAMES) / RATE;
        // No click between two steps: 2 ms at the start, silent at the end
        double level = Math.min(1, seconds / 0.002) * (1 - seconds / STEP_SECONDS);
        return (short) Math.round(voice.sample(frame / STEP_FRAMES, seconds) * level * Short.MAX_VALUE);
    }

    @Override
    public int channels() { return 1; }

    @Override
    public int sampleRate() { return RATE; }

    @Override
    public long frames() { return ENDLESS; }

    @Override
    public long bytes() { return 0; }

    @Override
    public ISoundStream open() {
        return new Reading();
    }

    @Override
    public void release() {}

    private final class Reading implements ISoundStream {
        private long frame;

        @Override
        public int read(ShortBuffer samples) {
            int count = samples.remaining();
            for (int i = 0; i < count; ++i)
                samples.put(sample(frame++));
            return count;
        }

        @Override
        public void seek(long frame) {
            this.frame = frame;
        }

        @Override
        public void close() {}
    }
}
