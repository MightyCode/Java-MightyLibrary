package io.github.mightycode.mightylib.sounds.internal;

import io.github.mightycode.mightylib.sounds.ESoundPriority;
import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

// The priorities as the data of a game writes them
class SoundPrioritiesTest {
    @Test
    void aPriorityIsWrittenInSmallLetters() {
        assertSame(ESoundPriority.LOW, SoundPriorities.Of("low"));
        assertSame(ESoundPriority.ALWAYS, SoundPriorities.Of("always"));
        assertNull(SoundPriorities.Of("HIGH"));
        assertNull(SoundPriorities.Of(null));
        for (ESoundPriority priority : ESoundPriority.values())
            assertTrue(SoundPriorities.NAMES.contains(priority.name().toLowerCase(Locale.ROOT)));
    }
}
