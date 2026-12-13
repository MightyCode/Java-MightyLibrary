package io.github.mightycode.mightylib.integrations.discord.internal;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

// The paths where Discord listens: named pipes 0 to 9 on Windows; elsewhere the first folder that exists among the
// variables (absent or empty skipped, /tmp otherwise), then its Flatpak and Snap folders
class DiscordPathsTest {
    private static List<String> unix(Map<String, String> environment, Set<String> folders) {
        return DiscordPaths.candidates("Linux", environment::get, path -> folders.contains(path.toString()));
    }

    private static String path(String first, String... more) {
        return Paths.get(first, more).toString();
    }

    @Test
    void windowsTriesTheTenPipes() {
        List<String> paths = DiscordPaths.candidates("Windows 11", name -> null, path -> false);
        assertEquals(10, paths.size());
        assertEquals("\\\\.\\pipe\\discord-ipc-0", paths.get(0));
        assertEquals("\\\\.\\pipe\\discord-ipc-9", paths.get(9));
        assertTrue(DiscordPaths.isWindows("windows 10"));
        assertFalse(DiscordPaths.isWindows("Mac OS X"));
    }

    @Test
    void firstExistingFolderIsUsed() {
        Map<String, String> environment = new HashMap<>();
        environment.put("XDG_RUNTIME_DIR", path("/run/user/1000"));
        environment.put("TMPDIR", path("/var/tmp"));
        List<String> paths = unix(environment, Set.of(path("/run/user/1000"), path("/var/tmp")));

        assertEquals(30, paths.size());
        assertEquals(path("/run/user/1000", "discord-ipc-0"), paths.get(0));
        assertEquals(path("/run/user/1000", "discord-ipc-9"), paths.get(9));
        assertEquals(path("/run/user/1000", "app", "com.discordapp.Discord", "discord-ipc-0"), paths.get(10));
        assertEquals(path("/run/user/1000", "snap.discord", "discord-ipc-9"), paths.get(29));
    }

    @Test
    void missingOrEmptyVariablesAreSkipped() {
        Map<String, String> environment = new HashMap<>();
        environment.put("XDG_RUNTIME_DIR", "");
        environment.put("TMPDIR", path("/missing"));
        environment.put("TEMP", path("/home/me/tmp"));
        List<String> paths = unix(environment, Set.of(path("/home/me/tmp")));
        assertEquals(path("/home/me/tmp", "discord-ipc-0"), paths.get(0));
    }

    @Test
    void tmpWithoutAnyFolder() {
        List<String> paths = unix(new HashMap<>(), Set.of());
        Path tmp = Paths.get(DiscordPaths.DEFAULT_FOLDER);
        assertEquals(tmp.resolve("discord-ipc-0").toString(), paths.get(0));
        assertEquals(30, paths.size());
    }

    @Test
    void currentPathsAreThoseOfThisSystem() {
        List<String> paths = DiscordPaths.current();
        assertEquals(DiscordPaths.isWindows(System.getProperty("os.name")) ? 10 : 30, paths.size());
        assertNotNull(DiscordTransports.current());
    }
}
