package io.github.mightycode.mightylib.main.internal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

// The folder of the player for each system, whatever the one that runs the tests, and the names it can have
class PlayerFoldersTest {
    private static final String HOME = "/home/ada";

    private static Path folder(String osName, Map<String, String> environment) {
        return PlayerFolders.of(osName, environment::get, HOME, "Tanks");
    }

    @Test
    void windowsGivesTheRoamingFolder() {
        assertEquals(Path.of("/profile/Roaming", "Tanks"), folder("Windows 11", Map.of("APPDATA", "/profile/Roaming")));
    }

    @Test
    void windowsWithoutItsVariableUsesTheHomeFolder() {
        Path expected = Path.of(HOME, "AppData", "Roaming", "Tanks");
        assertEquals(expected, folder("Windows 11", Map.of()));
        assertEquals(expected, folder("Windows 11", Map.of("APPDATA", " ")));
    }

    @Test
    void linuxGivesTheDataFolderOfTheUser() {
        assertEquals(Path.of("/data/ada", "Tanks"), folder("Linux", Map.of("XDG_DATA_HOME", "/data/ada")));
    }

    // Absent, empty or relative: the default of the specification
    @Test
    void linuxWithoutAValidVariableUsesTheHomeFolder() {
        Path expected = Path.of(HOME, ".local", "share", "Tanks");
        assertEquals(expected, folder("Linux", Map.of("APPDATA", "/profile/Roaming")));
        assertEquals(expected, folder("Linux", Map.of("XDG_DATA_HOME", "")));
        assertEquals(expected, folder("Linux", Map.of("XDG_DATA_HOME", "data/ada")));
    }

    @Test
    void macGivesTheApplicationSupport() {
        assertEquals(Path.of(HOME, "Library", "Application Support", "Tanks"), folder("Mac OS X", Map.of()));
    }

    @Test
    void theFolderOfThisComputerIsAbsoluteAndHasTheName() {
        Path folder = PlayerFolders.current("Tanks");
        assertTrue(folder.isAbsolute(), folder.toString());
        assertEquals("Tanks", folder.getFileName().toString());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", ".", "..", "a/b", "a\\b", "C:", "what?", "a*", "\"a\"", "<a>", "a|b", "a\nb",
            "Tanks.", "Tanks ", "CON", "nul", "Com1", "LPT9", "NUL.txt", "aux .cfg"})
    void aNameASystemRefusesIsRefused(String name) {
        assertThrows(IllegalArgumentException.class, () -> PlayerFolders.checked(name));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Tanks", "Historia — La Pierre de Vision", ".tanks", "Tanks 2.0", "Console", "COM", "COM10"})
    void anyOtherNameIsKept(String name) {
        assertEquals(name, PlayerFolders.checked(name));
        assertEquals(name, PlayerFolders.from(name, "fallback"));
    }

    @ParameterizedTest
    @CsvSource({"'Tanks: the duel', 'Tanks- the duel'", "'a/b\\c', 'a-b-c'", "'Who?', 'Who-'", "'Tanks...', 'Tanks..-'",
            "'Tanks ', 'Tanks-'", "'..', '.-'", "'CON', '-CON'", "'nul.txt', '-nul.txt'", "' ', 'fallback'",
            "'', 'fallback'", ", 'fallback'"})
    void aNameMadeFromTheProjectIsAlwaysAccepted(String project, String expected) {
        String name = PlayerFolders.from(project, "fallback");
        assertEquals(expected, name);
        assertEquals(name, PlayerFolders.checked(name));
    }
}
