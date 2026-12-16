package io.github.mightycode.mightylib.utils.internal;

import io.github.mightycode.mightylib.algorithms.OutputCapture;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(BareEngineExtension.class)
class LogFileTest {
    // Unique category: the messages of other code of the process are recognized
    private static final String CATEGORY = "logfile-test";

    private final AtomicLong clock = new AtomicLong();
    private LogFile file;

    @AfterEach
    void close() {
        if (file != null)
            file.uninstall();
    }

    private LogFile open(Path player, int count, long maxBytes) {
        file = new LogFile(count, maxBytes, clock::get);
        file.install(Engine.current().log(), player);
        return file;
    }

    private static Path latest(Path player) {
        return player.resolve(LogFile.FOLDER).resolve(LogFile.LATEST);
    }

    private static List<String> lines(Path player) throws IOException {
        return Files.readAllLines(latest(player), StandardCharsets.UTF_8).stream()
                .filter(line -> !line.contains("[") || line.contains("[" + CATEGORY + "]") || line.contains("full"))
                .collect(Collectors.toList());
    }

    private static List<String> folder(Path player) throws IOException {
        try (Stream<Path> files = Files.list(player.resolve(LogFile.FOLDER))) {
            return files.map(path -> path.getFileName().toString()).sorted().collect(Collectors.toList());
        }
    }

    @Test
    void theLineAndItsStackTrace() {
        Instant time = LocalDateTime.of(2026, 11, 28, 14, 3, 12, 345_000_000).atZone(ZoneId.systemDefault()).toInstant();
        assertEquals("2026-11-28 14:03:12.345 INFO  [resources] (main) Load batch: menu" + System.lineSeparator(),
                LogFile.Line(new LogEntry(ELogLevel.INFO, "resources", "Load batch: menu", null, "main", "game",
                        time)));
        assertTrue(LogFile.Line(new LogEntry(ELogLevel.WARNING, "gl", "x", null, "w", "game", time))
                .startsWith("2026-11-28 14:03:12.345 WARNING [gl] (w) x"));

        String[] withError = LogFile.Line(new LogEntry(ELogLevel.ERROR, "engine", "Hook failed",
                new IllegalStateException("boom"), "main", "game", time)).split("\\R");
        assertEquals("2026-11-28 14:03:12.345 ERROR [engine] (main) Hook failed: java.lang.IllegalStateException: boom",
                withError[0]);
        // The exception once, then its stack
        assertTrue(withError[1].trim().startsWith("at "), withError[1]);
        // An entry of a thread of the game, sent without engine
        assertEquals("2026-11-28 14:03:12.345 INFO  [input] (game-thread, no engine) Pressed" + System.lineSeparator(),
                LogFile.Line(new LogEntry(ELogLevel.INFO, "input", "Pressed", null, "game-thread", null, time)));
    }

    @Test
    void theMessagesThatPassTheirThresholdAreWritten(@TempDir Path player) throws IOException {
        open(player, 5, LogFile.DEFAULT_MAX_BYTES);
        OutputCapture.of(() -> OutputCapture.errorsOf(() -> {
            Logger.Info(CATEGORY, "started");
            Logger.Debug(CATEGORY, "dropped");
            Engine.current().log().setLevel(CATEGORY, ELogLevel.DEBUG);
            Logger.Debug(CATEGORY, "detail");
            Logger.Error(CATEGORY, "failed");
        }));

        // Flushed by the error
        List<String> lines = lines(player);
        assertEquals(3, lines.size(), lines.toString());
        assertTrue(lines.get(0).endsWith("INFO  [" + CATEGORY + "] (" + Thread.currentThread().getName() + ") started"));
        assertTrue(lines.get(1).contains("DEBUG [" + CATEGORY + "]") && lines.get(1).endsWith("detail"));
        assertTrue(lines.get(2).contains("ERROR [" + CATEGORY + "]") && lines.get(2).endsWith("failed"));
        assertEquals(latest(player), file.path());
        assertEquals(Files.size(latest(player)), file.size());
    }

    @Test
    void anInfoIsFlushedASecondAfterTheLastFlush(@TempDir Path player) throws IOException {
        open(player, 5, LogFile.DEFAULT_MAX_BYTES);
        file.onLog(entry(ELogLevel.INFO, "first"));
        assertEquals(0, Files.size(latest(player)));

        clock.addAndGet(1_500_000_000L);
        file.onLog(entry(ELogLevel.INFO, "second"));
        assertEquals(2, lines(player).size());

        // The closing writes what remains
        file.onLog(entry(ELogLevel.INFO, "third"));
        file.uninstall();
        assertEquals(3, lines(player).size());
        assertNull(file.path());
    }

    @Test
    void pastItsMaximumALastLineThenNothing(@TempDir Path player) throws IOException {
        open(player, 5, 200);
        file.onLog(entry(ELogLevel.ERROR, "a".repeat(100)));
        assertFalse(file.isFull());
        file.onLog(entry(ELogLevel.ERROR, "b".repeat(100)));
        assertTrue(file.isFull());
        file.onLog(entry(ELogLevel.ERROR, "c"));

        List<String> lines = lines(player);
        assertEquals(2, lines.size(), lines.toString());
        assertTrue(lines.get(1).contains("Log file full (200 bytes)"), lines.get(1));
    }

    @Test
    void thePreviousSessionsAreRenamedByDateAndTheOldestDeleted(@TempDir Path player) throws IOException {
        Path logs = Files.createDirectories(player.resolve(LogFile.FOLDER));
        for (int day = 1; day <= 5; ++day)
            Files.writeString(logs.resolve("2026-11-0" + day + "_10-00-00.log"), "day " + day);
        Files.writeString(logs.resolve("notes.txt"), "kept: not a session");
        Path previous = Files.writeString(logs.resolve(LogFile.LATEST), "previous session");
        Instant end = LocalDateTime.of(2026, 11, 27, 21, 30, 5).atZone(ZoneId.systemDefault()).toInstant();
        Files.setLastModifiedTime(previous, FileTime.from(end));

        open(player, 5, LogFile.DEFAULT_MAX_BYTES);

        // This session and the 4 newest previous ones; what is not a session stays
        assertEquals(List.of("2026-11-03_10-00-00.log", "2026-11-04_10-00-00.log", "2026-11-05_10-00-00.log",
                "2026-11-27_21-30-05.log", LogFile.LATEST, "notes.txt"), folder(player));
        assertEquals("previous session", Files.readString(logs.resolve("2026-11-27_21-30-05.log")));
        assertEquals(0, Files.size(latest(player)));
    }

    @Test
    void twoSessionsEndedInTheSameSecondKeepBothFiles(@TempDir Path player) throws IOException {
        Path logs = Files.createDirectories(player.resolve(LogFile.FOLDER));
        Files.writeString(logs.resolve("2026-11-27_21-30-05.log"), "first");
        Path previous = Files.writeString(logs.resolve(LogFile.LATEST), "second");
        Files.setLastModifiedTime(previous, FileTime.from(
                LocalDateTime.of(2026, 11, 27, 21, 30, 5).atZone(ZoneId.systemDefault()).toInstant()));

        open(player, 5, LogFile.DEFAULT_MAX_BYTES);
        assertEquals("second", Files.readString(logs.resolve("2026-11-27_21-30-05_1.log")));
        assertEquals("first", Files.readString(logs.resolve("2026-11-27_21-30-05.log")));
    }

    @Test
    void oneSessionKeptMeansNoPreviousFile(@TempDir Path player) throws IOException {
        Path logs = Files.createDirectories(player.resolve(LogFile.FOLDER));
        Files.writeString(logs.resolve(LogFile.LATEST), "previous");

        open(player, 1, LogFile.DEFAULT_MAX_BYTES);
        assertEquals(List.of(LogFile.LATEST), folder(player));
    }

    @Test
    void aFolderThatCantBeCreatedIsAWarning(@TempDir Path player) throws IOException {
        // A file where the folder logs/ should be
        Files.writeString(player.resolve(LogFile.FOLDER), "not a folder");
        String err = OutputCapture.errorsOf(() -> open(player, 5, LogFile.DEFAULT_MAX_BYTES));

        assertTrue(err.contains("--Log file not opened in "), err);
        assertNull(file.path());
        // Not a listener: nothing happens on a message
        OutputCapture.errorsOf(() -> Logger.Error(CATEGORY, "after"));
    }

    @Test
    void refusedSettings() {
        assertThrows(IllegalArgumentException.class, () -> new LogFile(0, 10));
        assertThrows(IllegalArgumentException.class, () -> new LogFile(1, 0));
    }

    private static LogEntry entry(ELogLevel level, String message) {
        return new LogEntry(level, CATEGORY, message, null, "main", "game", Instant.now());
    }
}
