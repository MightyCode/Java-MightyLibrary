package io.github.mightycode.mightylib.console;

import io.github.mightycode.mightylib.inputs.text.CommandLineEditor;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.main.PlayerDataTestAccess;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

// The history of the console in console-history.txt of the player folder: read once, written at each change
@ExtendWith(BareEngineExtension.class)
class ConsoleHistoryTest {
    @TempDir
    Path folder;

    private final List<LogEntry> logs = new CopyOnWriteArrayList<>();
    private final ILogListener listener = logs::add;

    @BeforeEach
    void setUp() {
        Engine.current().log().addListener(listener);
    }

    @AfterEach
    void tearDown() {
        Engine.current().log().removeListener(listener);
    }

    private PlayerData data() {
        return PlayerDataTestAccess.withExecutor(folder, Runnable::run);
    }

    private Path file() {
        return folder.resolve(ConsoleHistory.PATH);
    }

    private static void type(CommandLineEditor editor, String line) {
        editor.insert(line);
        editor.submit();
    }

    private List<String> warnings() {
        return logs.stream().filter(entry -> entry.level() == ELogLevel.WARNING).map(LogEntry::message)
                .collect(Collectors.toList());
    }

    @Test
    void roundTrip() throws IOException {
        ConsoleHistory history = ConsoleHistory.Of(10, data());
        CommandLineEditor editor = new CommandLineEditor(10);
        history.load(editor);
        assertFalse(Files.exists(file()), "nothing written before a line");

        type(editor, "help");
        history.save(editor);
        type(editor, "stats fps");
        history.save(editor);
        assertEquals("help\nstats fps\n", Files.readString(file(), StandardCharsets.UTF_8));

        CommandLineEditor reopened = new CommandLineEditor(10);
        ConsoleHistory.Of(10, data()).load(reopened);
        assertEquals(List.of("help", "stats fps"), reopened.getHistory());
        reopened.previous();
        assertEquals("stats fps", reopened.getText());
        assertTrue(warnings().isEmpty(), warnings().toString());
    }

    @Test
    void lastLinesKeptAtTheReading() throws IOException {
        Files.writeString(file(), "a\r\n\nb\nb\nc\n  \nd\ne", StandardCharsets.UTF_8);
        CommandLineEditor editor = new CommandLineEditor(3);
        ConsoleHistory.Of(3, data()).load(editor);
        assertEquals(List.of("c", "d", "e"), editor.getHistory());
        assertTrue(warnings().isEmpty(), warnings().toString());
    }

    @Test
    void fileAbsentGivesAnEmptyHistory() {
        CommandLineEditor editor = new CommandLineEditor(10);
        ConsoleHistory.Of(10, data()).load(editor);
        assertEquals(List.of(), editor.getHistory());
        assertTrue(warnings().isEmpty(), warnings().toString());
    }

    @Test
    void fileUnreadableWarnedAndHistoryEmpty() throws IOException {
        // A folder in place of the file: it can't be read
        Files.createDirectory(file());
        CommandLineEditor editor = new CommandLineEditor(10);
        ConsoleHistory.Of(10, data()).load(editor);
        assertEquals(List.of(), editor.getHistory());
        List<String> warnings = warnings();
        assertEquals(1, warnings.size(), warnings.toString());
        assertTrue(warnings.get(0).startsWith(ConsoleHistory.PATH), warnings.get(0));
    }

    @Test
    void historyUnchangedNotWrittenAgain() throws IOException {
        Files.writeString(file(), "help\n", StandardCharsets.UTF_8);
        FileTime old = FileTime.fromMillis(0);
        Files.setLastModifiedTime(file(), old);

        ConsoleHistory history = ConsoleHistory.Of(10, data());
        CommandLineEditor editor = new CommandLineEditor(10);
        history.load(editor);
        // The repetition of the last line doesn't change the history
        type(editor, "help");
        history.save(editor);
        assertEquals(old, Files.getLastModifiedTime(file()), "not written again");

        type(editor, "gl");
        history.save(editor);
        assertEquals("help\ngl\n", Files.readString(file(), StandardCharsets.UTF_8));
    }

    @Test
    void noStoreWithoutSizeOrPlayerData() {
        assertNull(ConsoleHistory.Of(0, data()), "no store for a size 0");
        assertNull(ConsoleHistory.Of(10, null), "no store without player data");
    }
}
