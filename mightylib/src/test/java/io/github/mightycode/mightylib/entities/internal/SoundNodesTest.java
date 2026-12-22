package io.github.mightycode.mightylib.entities.internal;

import io.github.mightycode.mightylib.sounds.ESoundPriority;
import io.github.mightycode.mightylib.sounds.SilentSoundDevice;
import io.github.mightycode.mightylib.sounds.SoundService;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

// The node of a sound of a script or of a map that names none, and the names the data writes
class SoundNodesTest {
    private static SoundService service(String tree) {
        return new SoundService(null, tree == null ? null : new JSONObject(tree), new SilentSoundDevice(), 1);
    }

    @Test
    void theNodeIsSfxOtherwiseTheRoot() {
        SoundService effects = service("{\"all\": {\"value\": 1, \"sfx\": {\"value\": 1}}}");
        assertTrue(SoundNodes.Has(effects, "sfx"), effects.getGainNodes().toString());
        assertEquals("sfx", SoundNodes.Default(effects));
        assertFalse(SoundNodes.Has(effects, "music"));
        assertEquals("all", SoundNodes.Default(service("{\"all\": {\"value\": 1}}")));
        assertNull(SoundNodes.Default(service(null)));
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
