package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.joml.Vector3f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.lwjgl.BufferUtils;
import org.lwjgl.openal.ALC10;
import org.lwjgl.openal.EXTThreadLocalContext;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

// The voices of the OpenAL device, on the null output of OpenAL Soft: positions, settings, errors
class OpenALSoundDeviceTest {
    private static final int RATE = 8000;

    private final List<LogEntry> problems = new CopyOnWriteArrayList<>();
    private final ILogListener listener = entry -> {
        if (entry.level().compareTo(ELogLevel.WARNING) >= 0 && Logger.CATEGORY_SOUND.equals(entry.category()))
            problems.add(entry);
    };
    private final List<Integer> buffers = new ArrayList<>();
    private OpenALSoundDevice device;

    @BeforeEach
    void open() {
        Logger.AddListener(listener);
        device = OpenALSoundDevice.Open();
    }

    @AfterEach
    void close() {
        try {
            device.closeVoices();
            buffers.forEach(device::deleteBuffer);
            device.terminate();
        } finally {
            Logger.RemoveListener(listener);
        }
    }

    private int buffer(int channels, int seconds) {
        int buffer = device.createBuffer(new SoundLoadInfo(channels, RATE,
                BufferUtils.createShortBuffer(seconds * channels * RATE), false));
        assertTrue(buffer > 0);
        buffers.add(buffer);
        return buffer;
    }

    @Test
    void aVoiceStartsAtAPosition() {
        assertEquals(2, device.openVoices(2));
        assertFalse(device.isSilent());
        device.setSpace(1, true, new Vector3f(1, 2, 3), new Vector3f(), 2);
        assertTrue(device.play(1, buffer(2, 60), 30, false, 0.5f, 1));
        assertTrue(device.isPlaying(1));
        assertFalse(device.isPlaying(0));
        float seconds = device.playedSeconds(1);
        assertTrue(seconds >= 30 && seconds < 40, seconds + " s");

        device.setVolume(1, 0.25f);
        device.setPitch(1, 2);
        device.setLoop(1, true);
        device.stop(1);
        assertFalse(device.isPlaying(1));
        device.update(0.1f);
        assertEquals(List.of(), problems);
    }

    // Another default output, as an event of the system tells it: the device opens the null output again if it accepts
    // it, the voice goes on
    @Test
    void theOutputIsOpenedAgainWithoutCuttingTheVoices() {
        device.openVoices(1);
        assertTrue(device.play(0, buffer(1, 60), 30, false, 1, 1));
        long handle = ALC10.alcGetContextsDevice(EXTThreadLocalContext.alcGetThreadContext());
        assumeTrue(ALC10.alcIsExtensionPresent(handle, "ALC_SOFT_reopen_device"), "no ALC_SOFT_reopen_device");
        assumeTrue(device.outputEvents != null, "no ALC_SOFT_system_events");
        List<String> followed = new CopyOnWriteArrayList<>();
        ILogListener reopened = entry -> {
            if (entry.message().contains("The sound follows the default output"))
                followed.add(entry.message());
        };
        Logger.AddListener(reopened);
        try {
            device.outputEvents.changed(true);
            device.update(0.1f);
        } finally {
            Logger.RemoveListener(reopened);
        }
        assumeTrue(problems.stream().noneMatch(entry -> entry.message().contains("can't be opened")), "refused");
        assertEquals(1, followed.size());
        assertTrue(device.isConnected());
        assertTrue(device.isPlaying(0));
        assertTrue(device.playedSeconds(0) >= 30);
        assertEquals(List.of(), problems);
    }

    // A rounding may give the duration itself, which OpenAL refuses
    @Test
    void aPositionAtTheEndIsTheLastSample() {
        device.openVoices(1);
        assertTrue(device.play(0, buffer(1, 1), 1, true, 1, 1));
        assertTrue(device.isPlaying(0));
        assertEquals(List.of(), problems);
    }

    // The limit of OpenAL Soft: 256 sources by context
    @Test
    void theDeviceGivesTheVoicesItCan() {
        int made = device.openVoices(1000);
        assertTrue(made >= 32 && made < 1000, made + " voices");
        device.update(0.1f);
        assertEquals(List.of(), problems);
    }

    @Test
    void aBufferThatDoesNotExistIsAnErrorAndLeavesTheVoiceUsable() {
        device.openVoices(1);
        assertFalse(device.play(0, 123456, 0, false, 1, 1));
        assertEquals(1, problems.size(), problems.toString());
        assertTrue(device.play(0, buffer(1, 1), 0, true, 1, 1));
        assertEquals(1, problems.size(), problems.toString());
    }
}
