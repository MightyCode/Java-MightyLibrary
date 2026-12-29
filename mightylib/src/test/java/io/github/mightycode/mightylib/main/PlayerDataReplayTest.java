package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.main.internal.MainAccess;
import io.github.mightycode.mightylib.main.internal.SeenFiles;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

// The folder of the player during a replay: what the scene recorded had found there, whatever the disk holds since, and
// nothing written
class PlayerDataReplayTest {
    @TempDir
    Path folder;

    private PlayerData data;
    private SeenFiles seen;

    @BeforeEach
    void setUp() {
        data = new PlayerData(folder, Runnable::run);
        data.write("saves/a.txt", "old").join();
        data.write("saves/b.txt", "kept").join();
        seen = new SeenFiles();
    }

    private String read(String path) throws IOException {
        return data.read(path).map(String::new).orElse(null);
    }

    // Without the copies of the safe files, written after the file: there or not yet
    private List<String> list() throws IOException {
        return data.list("saves").stream().filter(path -> !path.endsWith(".bak")).collect(Collectors.toList());
    }

    // What the scene does, told as text: the same in the replay
    private String scene() throws IOException {
        StringBuilder log = new StringBuilder();
        log.append(read("saves/a.txt")).append(data.exists("saves/new.txt"));
        data.write("saves/a.txt", "fresh");
        data.write("saves/new.txt", "made");
        data.delete("saves/b.txt");
        log.append(read("saves/a.txt")).append(read("saves/b.txt")).append(list());
        log.append(data.exists("saves/b.txt")).append(read("none.txt"));
        SafeFile safe = data.safeFile("saves/state.json", content -> {
            if (!new String(content).startsWith("ok"))
                throw new IllegalArgumentException("not ok");
        });
        log.append(safe.exists()).append(safe.read().state());
        safe.write("ok 1");
        safe.write("ok 2");
        return log.append(safe.exists()).append(safe.read().text()).append(list()).toString();
    }

    @Test
    void theSceneFindsWhatItHadFound() throws IOException {
        MainAccess.playerData().note(data, seen);
        String recorded = scene();
        MainAccess.playerData().note(data, null);
        assertTrue(recorded.startsWith("oldfalsefreshnull[saves/a.txt, saves/new.txt]falsenull"), recorded);

        // The disk is no longer the one of the start, here from the scene itself, there with a file of another day
        data.write("saves/other.txt", "of another day").join();
        for (int i = 0; i < 2; ++i) {
            MainAccess.playerData().detach(data, seen);
            assertEquals(recorded, scene());
            MainAccess.playerData().detach(data, null);
        }

        assertEquals("fresh", read("saves/a.txt"));
        assertFalse(data.exists("saves/b.txt"));
        assertTrue(data.exists("saves/other.txt"));
    }

    @Test
    void nothingOfAReplayReachesTheDisk() throws IOException {
        MainAccess.playerData().detach(data, seen);
        data.write("saves/a.txt", "replayed").join();
        data.write("replayed.txt", "x").join();
        data.delete("saves/b.txt").join();
        assertEquals("replayed", read("saves/a.txt"));
        assertEquals("old", Files.readString(folder.resolve("saves/a.txt")));
        MainAccess.playerData().detach(data, null);

        assertEquals("old", read("saves/a.txt"));
        assertEquals("kept", read("saves/b.txt"));
        assertFalse(data.exists("replayed.txt"));
        assertEquals(List.of("saves/a.txt", "saves/b.txt"), data.list("saves"));
    }

    // The write of the player asked before the replay goes on, unseen by the scene that had not found it
    @Test
    void aWriteThatWaitsIsNotTheOneOfTheScene() throws IOException {
        MainAccess.playerData().note(data, seen);
        assertFalse(data.exists("late.txt"));
        MainAccess.playerData().note(data, null);

        Runnable[] waiting = new Runnable[1];
        PlayerData slow = new PlayerData(folder, task -> waiting[0] = task);
        slow.write("late.txt", "x");
        MainAccess.playerData().detach(slow, seen);
        assertFalse(slow.exists("late.txt"));
        waiting[0].run();
        assertFalse(slow.exists("late.txt"));
        MainAccess.playerData().detach(slow, null);
        assertTrue(slow.exists("late.txt"));
    }
}
