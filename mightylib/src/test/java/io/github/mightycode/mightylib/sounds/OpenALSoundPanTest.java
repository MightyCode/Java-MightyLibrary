package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.lwjgl.BufferUtils;
import org.lwjgl.openal.ALC10;
import org.lwjgl.openal.EXTThreadLocalContext;
import org.lwjgl.openal.SOFTHRTF;
import org.lwjgl.openal.SOFTLoopback;

import java.nio.ShortBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

// The levels heard on each side, measured on the samples OpenAL Soft gives without output (ALC_SOFT_loopback)
class OpenALSoundPanTest {
    private static final int RATE = 44100;
    private static final int FRAMES = 4410;
    private static final float TOLERANCE = 0.01f;

    private final List<LogEntry> problems = new CopyOnWriteArrayList<>();
    private final ILogListener listener = entry -> {
        if (entry.level().compareTo(ELogLevel.WARNING) >= 0 && Logger.CATEGORY_SOUND.equals(entry.category()))
            problems.add(entry);
    };
    private final List<Integer> buffers = new ArrayList<>();
    private OpenALSoundDevice device;

    @BeforeEach
    void open() {
        open(false);
        Logger.AddListener(listener);
    }

    private void open(boolean hrtf) {
        device = OpenALSoundDevice.OpenLoopback(RATE, hrtf);
        assumeTrue(device != null, "no ALC_SOFT_loopback");
        device.openVoices(1);
    }

    @AfterEach
    void close() {
        Logger.RemoveListener(listener);
        closeDevice();
    }

    private void closeDevice() {
        if (device == null)
            return;
        device.closeVoices();
        buffers.forEach(device::deleteBuffer);
        buffers.clear();
        device.terminate();
        device = null;
    }

    // One second of a tone of 441 Hz, a whole number of periods in the samples measured, at these levels by side
    private int tone(float... levels) {
        ShortBuffer samples = BufferUtils.createShortBuffer(RATE * levels.length);
        for (int i = 0; i < RATE; ++i) {
            for (float level : levels)
                samples.put((short) (Math.sin(2 * Math.PI * 441 * i / RATE) * level * Short.MAX_VALUE));
        }
        int buffer = device.createBuffer(new SoundLoadInfo(levels.length, RATE, samples.flip(), false));
        buffers.add(buffer);
        return buffer;
    }

    // {left, right}, 1 for a tone at full level; the first samples, where OpenAL moves its gains, are left out
    private float[] levels() {
        float[] samples = new float[FRAMES * 2];
        long handle = ALC10.alcGetContextsDevice(EXTThreadLocalContext.alcGetThreadContext());
        SOFTLoopback.alcRenderSamplesSOFT(handle, samples, FRAMES);
        SOFTLoopback.alcRenderSamplesSOFT(handle, samples, FRAMES);
        double left = 0;
        double right = 0;
        for (int i = 0; i < FRAMES; ++i) {
            left += samples[2 * i] * samples[2 * i];
            right += samples[2 * i + 1] * samples[2 * i + 1];
        }
        return new float[]{(float) Math.sqrt(2 * left / FRAMES), (float) Math.sqrt(2 * right / FRAMES)};
    }

    private float[] levels(int buffer, boolean placed, float pan) {
        device.setPan(0, placed, pan);
        assertTrue(device.play(0, buffer, 0, true, 0.5f, 1));
        return levels();
    }

    @Test
    void theSideHeardIsTheOneOfThePan() {
        int tone = tone(0.5f);
        float[] center = levels(tone, true, 0);
        assertTrue(center[0] > 0.05f, "heard");
        assertEquals(center[0], center[1], TOLERANCE, "in the middle");
        float[] everywhere = levels(tone, false, 0);
        assertEquals(center[0], everywhere[0], TOLERANCE, "as loud as a sound that is not placed");
        assertEquals(center[1], everywhere[1], TOLERANCE);

        float previousLeft = center[0];
        float previousRight = center[1];
        for (int i = 1; i <= 10; ++i) {
            float[] right = levels(tone, true, i / 10f);
            assertTrue(right[0] < previousLeft, "the left falls at " + i / 10f);
            assertTrue(right[1] > previousRight, "the right grows at " + i / 10f);
            assertEquals(0.25f * i / 10f, right[1] - right[0], TOLERANCE, "regularly");
            previousLeft = right[0];
            previousRight = right[1];
            float[] left = levels(tone, true, -i / 10f);
            assertEquals(right[0], left[1], TOLERANCE, "both sides alike");
            assertEquals(right[1], left[0], TOLERANCE);
        }
        assertEquals(0, previousLeft, TOLERANCE, "one side alone");
        float[] strongest = levels(tone, true, ISoundService.DEFAULT_PAN_STRENGTH);
        assertTrue(strongest[0] > strongest[1] / 10, "the other ear still hears the sound: " + strongest[0]);
    }

    // Headphones, for a system that tells them: OpenAL Soft then plays each source as the head hears it
    @Test
    void withHrtfAStereoFileIsPlacedAsAMonoOne() {
        closeDevice();
        open(true);
        long handle = ALC10.alcGetContextsDevice(EXTThreadLocalContext.alcGetThreadContext());
        assumeTrue(ALC10.alcGetInteger(handle, SOFTHRTF.ALC_HRTF_SOFT) == ALC10.ALC_TRUE, "no HRTF");
        int mono = tone(0.5f);
        int both = tone(0.5f, 0.5f);
        float[] center = levels(mono, true, 0);
        assertEquals(center[0], center[1], TOLERANCE);
        for (float pan : new float[]{0.4f, 0.8f, 1}) {
            float[] expected = levels(mono, true, pan);
            assertTrue(expected[1] > expected[0] + TOLERANCE, "on the right at " + pan);
            assertArrayEquals(expected, levels(both, true, pan), TOLERANCE);
        }
    }

    // Another output: headphones plugged or unplugged while a placed stereo file plays
    @Test
    void aVoiceIsPlacedAgainWhenHrtfChanges() {
        long handle = ALC10.alcGetContextsDevice(EXTThreadLocalContext.alcGetThreadContext());
        assumeTrue(ALC10.alcIsExtensionPresent(handle, "ALC_SOFT_HRTF"), "no ALC_SOFT_HRTF");
        int both = tone(0.5f, 0.5f);
        float[] speakers = levels(both, true, 0.4f);

        reset(handle, true);
        assumeTrue(ALC10.alcGetInteger(handle, SOFTHRTF.ALC_HRTF_SOFT) == ALC10.ALC_TRUE, "no HRTF");
        float[] kept = levels();
        device.update(0);
        float[] followed = levels();
        assertArrayEquals(levels(both, true, 0.4f), followed, TOLERANCE, "as if it were launched now");
        assertTrue(followed[1] - followed[0] > kept[1] - kept[0] + TOLERANCE, "further than its former angle");

        reset(handle, false);
        device.update(0);
        assertArrayEquals(speakers, levels(), TOLERANCE);
    }

    private static void reset(long handle, boolean hrtf) {
        assertTrue(SOFTHRTF.alcResetDeviceSOFT(handle, new int[]{
                SOFTLoopback.ALC_FORMAT_CHANNELS_SOFT, SOFTLoopback.ALC_STEREO_SOFT,
                SOFTLoopback.ALC_FORMAT_TYPE_SOFT, SOFTLoopback.ALC_FLOAT_SOFT, ALC10.ALC_FREQUENCY, RATE,
                SOFTHRTF.ALC_HRTF_SOFT, hrtf ? ALC10.ALC_TRUE : ALC10.ALC_FALSE, 0}));
    }

    @Test
    void aPlacedStereoFileIsMixedAndAsLoudAsInMono() {
        int mono = tone(0.5f);
        int both = tone(0.5f, 0.5f);
        int leftOnly = tone(0.5f, 0);
        for (float pan : new float[]{0, 0.2f, 0.4f, 0.8f, -0.8f, 1}) {
            float[] expected = levels(mono, true, pan);
            float[] stereo = levels(both, true, pan);
            float[] one = levels(leftOnly, true, pan);
            for (int side = 0; side < 2; ++side) {
                assertEquals(expected[side], stereo[side], TOLERANCE);
                assertEquals(expected[side] / 2, one[side], TOLERANCE, "each side of the file goes on both sides");
            }
        }
        float[] recorded = levels(leftOnly, false, 0);
        assertEquals(0.25f, recorded[0], TOLERANCE, "as recorded when it is not placed");
        assertEquals(0, recorded[1], TOLERANCE);

        // Placed while it plays: its volume goes with it
        assertEquals(levels(mono, true, 0.8f)[1] / 2, placedWhilePlaying(leftOnly)[1], TOLERANCE);
        assertEquals(List.of(), problems);
    }

    // The layers of a music are decoded while they play: mixed too, from their start or later
    @Test
    void theStreamsPlayedTogetherAreHeardAsTheirVoicesSay() {
        device.streamer.threaded = false;
        // A tone of its own on each side
        int stream = device.createStream(new ToneSource(2, RATE, RATE));
        buffers.add(stream);
        device.setPan(0, true, 0);
        assertTrue(playAsOne(stream));
        assertEquals(0, gapBetweenTheSides(), TOLERANCE, "both sides of the file go on both sides");

        device.stop(0);
        device.setPan(0, false, 0);
        assertTrue(playAsOne(stream));
        assertTrue(gapBetweenTheSides() > 0.2f, "as recorded");
        device.setPan(0, true, 0);
        assertEquals(0, gapBetweenTheSides(), TOLERANCE, "changed while it plays");
        assertEquals(List.of(), problems);
    }

    private boolean playAsOne(int stream) {
        return device.playTogether(new int[]{0}, new int[]{stream}, 0, true, new float[]{1});
    }

    // The largest one of a sound that is heard; the first samples, where OpenAL moves its gains, are left out
    private float gapBetweenTheSides() {
        float[] samples = new float[FRAMES * 2];
        long handle = ALC10.alcGetContextsDevice(EXTThreadLocalContext.alcGetThreadContext());
        for (int i = 0; i < 2; ++i) {
            device.streamer.fill();
            SOFTLoopback.alcRenderSamplesSOFT(handle, samples, FRAMES);
        }
        float gap = 0;
        float loudest = 0;
        for (int i = 0; i < FRAMES; ++i) {
            gap = Math.max(gap, Math.abs(samples[2 * i] - samples[2 * i + 1]));
            loudest = Math.max(loudest, Math.abs(samples[2 * i]));
        }
        assertTrue(loudest > 0.05f, "heard: " + loudest);
        return gap;
    }

    private float[] placedWhilePlaying(int buffer) {
        levels(buffer, false, 0);
        device.setPan(0, true, 0.8f);
        return levels();
    }

    @Test
    void withoutTheExtensionAPlacedStereoFileIsReportedOnce() {
        device.spatializes = false;
        int stereo = tone(0.5f, 0.5f);
        levels(tone(0.5f), true, 0.5f);
        levels(stereo, false, 0);
        assertEquals(List.of(), problems);
        device.setPan(0, true, 0.5f);
        assertEquals(1, problems.size(), "placed while it plays");
        levels(stereo, true, 0.5f);
        assertEquals(1, problems.size());
        levels(tone(0.5f, 0.5f), true, 0.5f);
        assertEquals(2, problems.size(), "another sound");
        assertEquals(0.25f, levels()[0], TOLERANCE, "its volume is not halved");
    }
}
