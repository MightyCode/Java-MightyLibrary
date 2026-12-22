package io.github.mightycode.mightylib.entities.internal;

import io.github.mightycode.mightylib.sounds.SilentSoundDevice;
import io.github.mightycode.mightylib.sounds.SoundService;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// The nodes of the gain tree the data of a game names
class SoundNodesTest {
    @Test
    void aNodeIsOneOfTheTree() {
        SoundService service = new SoundService(null,
                new JSONObject("{\"all\": {\"value\": 1, \"sfx\": {\"value\": 1}}}"), new SilentSoundDevice(), 1);
        assertTrue(SoundNodes.Has(service, "sfx"), service.getGainNodes().toString());
        assertFalse(SoundNodes.Has(service, "music"));
    }
}
