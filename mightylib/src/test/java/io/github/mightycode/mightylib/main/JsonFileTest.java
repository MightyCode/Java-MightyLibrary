package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.algorithms.OutputCapture;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

// A JSON object with its format: what is read, and the files never written over
class JsonFileTest {
    private static final String PATH = "progress.json";
    private static final int FORMAT = 2;

    @TempDir
    Path folder;

    private final ManualExecutor executor = new ManualExecutor();

    // Another launch of the game each time
    private JsonFile file() {
        return new PlayerData(folder, executor).jsonFile(PATH, FORMAT);
    }

    private void put(String name, String content) throws IOException {
        Files.writeString(folder.resolve(name), content);
    }

    private String disk() throws IOException {
        return Files.readString(folder.resolve(PATH));
    }

    // The number of WARNING is the one expected, nothing worse is told
    private static Optional<JSONObject> read(JsonFile file, int warnings) {
        List<LogEntry> entries = new CopyOnWriteArrayList<>();
        List<Optional<JSONObject>> json = new CopyOnWriteArrayList<>();
        ILogListener listener = entries::add;
        Logger.AddListener(listener);
        try {
            OutputCapture.errorsOf(() -> json.add(file.read()));
        } finally {
            Logger.RemoveListener(listener);
        }

        entries.removeIf(entry -> !Logger.CATEGORY_PLAYER_DATA.equals(entry.category()));
        assertEquals(warnings, entries.size(), entries.toString());
        assertTrue(entries.stream().allMatch(entry -> entry.level() == ELogLevel.WARNING), entries.toString());
        return json.get(0);
    }

    private void write(JsonFile file, JSONObject json) {
        CompletableFuture<Void> written = file.write(json);
        executor.runAll();
        written.join();
    }

    // Neither read nor written, whether the game reads it first or not
    private void assertLocked(int warnings) throws IOException {
        String before = disk();
        JsonFile file = file();
        assertFalse(file.isLocked(), "not looked at");
        assertEquals(Optional.empty(), read(file, warnings));
        assertTrue(file.isLocked());
        write(file, new JSONObject());
        assertEquals(before, disk());

        JsonFile unread = file();
        OutputCapture.errorsOf(() -> write(unread, new JSONObject()));
        assertTrue(unread.isLocked());
        assertEquals(before, disk());
    }

    @Test
    void whatIsWrittenIsReadAtTheNextLaunch() throws IOException {
        JsonFile file = file();
        assertEquals(PATH, file.path());
        assertEquals(Optional.empty(), read(file, 0));
        assertFalse(file.isLocked());

        // The format is the one of the game, in the file only
        JSONObject given = new JSONObject().put("won", 3).put(JsonFile.FORMAT, 1);
        write(file, given);
        assertEquals(1, given.getInt(JsonFile.FORMAT));
        assertTrue(new JSONObject().put("won", 3).put("format", FORMAT).similar(new JSONObject(disk())), disk());

        JSONObject read = read(file(), 0).orElseThrow();
        assertEquals(3, read.getInt("won"));
        assertEquals(FORMAT, read.getInt(JsonFile.FORMAT));
    }

    @Test
    void anOlderFormatIsGivenForTheGameToConvert() throws IOException {
        put(PATH, "{\"format\": 1, \"won\": 3}");
        assertEquals(1, read(file(), 0).orElseThrow().getInt(JsonFile.FORMAT));

        // Written before the game counted them
        put(PATH, "{\"won\": 3}");
        JsonFile file = file();
        assertEquals(1, read(file, 0).orElseThrow().getInt(JsonFile.FORMAT));
        assertFalse(file.isLocked());
    }

    @Test
    void aFormatTheGameDoesNotKnowIsNeverWrittenOver() throws IOException {
        for (String format : new String[]{"3", "99999999999", "0", "-1", "1.5", "\"2\"", "true", "null"}) {
            put(PATH, "{\"format\": " + format + ", \"won\": 3}");
            assertLocked(1);
        }

        // Later in the copy that is read in place of the damaged file: the warning of the copy too
        put(PATH, "{\"for");
        put(PATH + ".bak", "{\"format\": 3}");
        assertLocked(2);
    }

    @Test
    void aFileTheSystemRefusesIsNotTakenForAnAbsentOne() throws IOException {
        Files.createDirectories(folder.resolve(PATH));
        JsonFile file = file();
        assertEquals(Optional.empty(), read(file, 1));
        assertTrue(file.isLocked());
        write(file, new JSONObject());
        assertTrue(Files.isDirectory(folder.resolve(PATH)));
    }

    @Test
    void aDamagedFileIsPutAsideByTheNextWrite() throws IOException {
        put(PATH, "{\"won\": ");
        JsonFile file = file();
        assertEquals(Optional.empty(), read(file, 1));
        assertFalse(file.isLocked());
        OutputCapture.errorsOf(() -> write(file, new JSONObject().put("won", 1)));
        assertEquals(1, new JSONObject(disk()).getInt("won"));
        assertEquals("{\"won\": ", Files.readString(folder.resolve(PATH + ".invalid")));
    }

    @Test
    void aFormatStartsAtOne() {
        PlayerData data = new PlayerData(folder, executor);
        assertThrows(IllegalArgumentException.class, () -> data.jsonFile(PATH, 0));
        assertThrows(IllegalArgumentException.class, () -> data.jsonFile("../" + PATH, 1));
    }
}
