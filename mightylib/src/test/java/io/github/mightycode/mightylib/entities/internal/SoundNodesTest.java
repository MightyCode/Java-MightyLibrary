package io.github.mightycode.mightylib.entities.internal;

import io.github.mightycode.mightylib.sounds.ESoundPriority;
import io.github.mightycode.mightylib.sounds.SilentSoundDevice;
import io.github.mightycode.mightylib.sounds.SoundService;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

// The names the data of a game writes: nodes and priorities
class SoundNodesTest {
    @Test
    void aNodeIsOneOfTheTree() {
        SoundService service = new SoundService(null,
                new JSONObject("{\"all\": {\"value\": 1, \"sfx\": {\"value\": 1}}}"), new SilentSoundDevice(), 1);
        assertTrue(SoundNodes.Has(service, "sfx"), service.getGainNodes().toString());
        assertFalse(SoundNodes.Has(service, "music"));
    }

    @Test
    void aPriorityIsWrittenInSmallLetters() {
        assertSame(ESoundPriority.LOW, SoundNodes.Priority("low"));
        assertSame(ESoundPriority.ALWAYS, SoundNodes.Priority("always"));
        assertNull(SoundNodes.Priority("HIGH"));
        assertNull(SoundNodes.Priority(null));
        for (ESoundPriority priority : ESoundPriority.values())
            assertTrue(SoundNodes.PRIORITIES.contains(priority.name().toLowerCase(Locale.ROOT)));
    }
}
