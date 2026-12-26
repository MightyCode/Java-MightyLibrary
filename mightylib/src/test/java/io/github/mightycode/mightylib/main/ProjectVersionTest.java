package io.github.mightycode.mightylib.main;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class ProjectVersionTest {
    @ParameterizedTest
    @CsvSource({"1.6.0-SNAPSHOT, 1.6.0, true", "1.6.0, 1.6.0, false", "1.6.0-beta.2, 1.6.0-beta.2, false",
            "1.6.0-beta.2-SNAPSHOT, 1.6.0-beta.2, true", "2026-12, 2026-12, false", "-SNAPSHOT, -SNAPSHOT, false"})
    void onlyTheSuffixOfTheDevelopmentIsRemoved(String text, String release, boolean snapshot) {
        ProjectVersion version = ProjectVersion.of(text);
        assertTrue(version.isKnown());
        assertEquals(text, version.full());
        assertEquals(text, version.toString());
        assertEquals(release, version.release());
        assertEquals(snapshot, version.isSnapshot());
    }

    @Test
    void anUnknownVersionHasTextsAllTheSame() {
        ProjectVersion version = ProjectVersion.unknown();
        assertFalse(version.isKnown());
        assertFalse(version.isSnapshot());
        assertEquals("unknown", version.full());
        assertEquals("unknown", version.release());
    }

    @Test
    void equalByTheirText() {
        assertEquals(ProjectVersion.of("1.0"), ProjectVersion.of(" 1.0 "));
        assertEquals(ProjectVersion.of("1.0").hashCode(), ProjectVersion.of("1.0").hashCode());
        assertNotEquals(ProjectVersion.of("1.0"), ProjectVersion.of("1.0-SNAPSHOT"));
        assertNotEquals(ProjectVersion.unknown(), ProjectVersion.of("unknown"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  "})
    void aBlankVersionIsRefused(String text) {
        assertThrows(IllegalArgumentException.class, () -> ProjectVersion.of(text));
        assertThrows(IllegalArgumentException.class, () -> new EngineConfig().setProjectVersion(text));
    }

    // The tests of the library have no file of a game
    @Test
    void theVersionOfTheConfigurationWins() {
        EngineConfig config = new EngineConfig();
        assertEquals(ProjectVersion.unknown(), config.getProjectVersion());
        assertEquals("2.1", config.setProjectVersion("2.1").getProjectVersion().full());
        assertEquals(ProjectVersion.unknown(), config.setProjectVersion(null).getProjectVersion());
    }
}
