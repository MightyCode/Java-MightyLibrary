package io.github.mightycode.mightylib.utils.internal;

import io.github.mightycode.mightylib.utils.EngineLog;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.function.LongSupplier;
import java.util.regex.Pattern;

/**
 * The log of a session in the folder of the player: {@code logs/latest.log}, each message of the {@link Logger} channel
 * that passed its threshold as a readable line ({@code 2026-11-28 14:03:12.345 INFO  [resources] (main) message}, then
 * the stack trace). At the opening, the previous {@code latest.log} is renamed after its last change
 * ({@code yyyy-MM-dd_HH-mm-ss.log}) and only the newest sessions are kept. Written on the thread of the message, under
 * the lock of the file; flushed at each WARNING and ERROR (a crash goes through an ERROR: the file is up to date), at
 * an INFO or DEBUG more than a second after the last flush, and at the closing. Past its maximum size, a last line says
 * so and nothing more is written.
 */
public final class LogFile implements ILogListener {
    public static final String FOLDER = "logs";
    public static final String LATEST = "latest.log";
    public static final int DEFAULT_COUNT = 5;
    public static final long DEFAULT_MAX_BYTES = 10L * 1024 * 1024;

    private static final long FLUSH_INTERVAL_NANOS = 1_000_000_000L;
    private static final DateTimeFormatter FILE_DATE =
            DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss", Locale.ROOT).withZone(ZoneId.systemDefault());
    private static final DateTimeFormatter LINE_DATE =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS", Locale.ROOT).withZone(ZoneId.systemDefault());
    // The files of the previous sessions (a suffix when two sessions ended in the same second)
    private static final Pattern PREVIOUS = Pattern.compile("\\d{4}-\\d{2}-\\d{2}_\\d{2}-\\d{2}-\\d{2}(_\\d+)?\\.log");
    private static final String NEW_LINE = System.lineSeparator();

    private final int count;
    private final long maxBytes;
    private final LongSupplier nanoTime;

    private OutputStream out;
    // The log listened to while the file is open
    private EngineLog log;
    private Path path;
    private long bytes;
    private boolean full;
    private long lastFlush;

    /** count: the sessions kept, this one included (at least 1); maxBytes: the size of the file at most. */
    public LogFile(int count, long maxBytes) {
        this(count, maxBytes, System::nanoTime);
    }

    // The clock given (tests of the flush)
    LogFile(int count, long maxBytes, LongSupplier nanoTime) {
        if (count < 1)
            throw new IllegalArgumentException("A log file keeps at least its own session, got " + count);
        if (maxBytes < 1)
            throw new IllegalArgumentException("The maximum size of a log file is positive, got " + maxBytes);
        this.count = count;
        this.maxBytes = maxBytes;
        this.nanoTime = nanoTime;
    }

    /**
     * Opens {@code logs/latest.log} of the folder after the rotation, then listens to the messages of the engine of
     * this log (and the ones without engine). A failure is a WARNING: the game runs without log file.
     */
    public synchronized void install(EngineLog log, Path playerFolder) {
        if (out != null)
            return;

        Path folder = playerFolder.resolve(FOLDER);
        Path latest = folder.resolve(LATEST);
        try {
            Files.createDirectories(folder);
            rotate(folder, latest);
            out = new BufferedOutputStream(Files.newOutputStream(latest, StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE));
        } catch (IOException | RuntimeException e) {
            Logger.Warn(Logger.CATEGORY_ENGINE, "Log file not opened in " + folder + ": " + e);
            return;
        }

        path = latest;
        bytes = 0;
        full = false;
        lastFlush = nanoTime.getAsLong();
        this.log = log;
        log.addListener(this);
    }

    // The previous latest.log takes the date of its last change, the oldest sessions are deleted
    private void rotate(Path folder, Path latest) throws IOException {
        if (Files.exists(latest)) {
            String date = FILE_DATE.format(Files.getLastModifiedTime(latest).toInstant());
            Path target = folder.resolve(date + ".log");
            for (int i = 1; Files.exists(target); ++i)
                target = folder.resolve(date + "_" + i + ".log");
            Files.move(latest, target);
        }

        List<String> previous = new ArrayList<>();
        try (DirectoryStream<Path> files = Files.newDirectoryStream(folder)) {
            for (Path file : files) {
                // An entry of a directory always has a name; a root path (no name) is not a session
                Path fileName = file.getFileName();
                if (fileName == null)
                    continue;
                String name = fileName.toString();
                if (PREVIOUS.matcher(name).matches() && Files.isRegularFile(file))
                    previous.add(name);
            }
        }

        // The names sort by date; the session of this file is one of the kept ones
        Collections.sort(previous);
        for (int i = 0; i < previous.size() - (count - 1); ++i)
            Files.deleteIfExists(folder.resolve(previous.get(i)));
    }

    /** Stops listening, writes what remains and closes the file. */
    public synchronized void uninstall() {
        stopListening();
        if (out == null)
            return;

        try {
            out.close();
        } catch (IOException e) {
            Logger.Warn(Logger.CATEGORY_ENGINE, "Log file " + path + " not closed: " + e);
        }
        out = null;
    }

    /** The file being written, null if none. */
    public synchronized Path path() {
        return out == null ? null : path;
    }

    /** The bytes written in the file of this session. */
    public synchronized long size() {
        return bytes;
    }

    /** True once the maximum size is reached: nothing more is written. */
    public synchronized boolean isFull() {
        return full;
    }

    public long maxBytes() {
        return maxBytes;
    }

    @Override
    public synchronized void onLog(LogEntry entry) {
        if (out == null || full)
            return;

        byte[] line = Line(entry).getBytes(StandardCharsets.UTF_8);
        try {
            if (bytes + line.length > maxBytes) {
                full = true;
                byte[] last = (LINE_DATE.format(Instant.now()) + " INFO  [" + Logger.CATEGORY_ENGINE + "] ("
                        + Thread.currentThread().getName() + ") Log file full (" + maxBytes
                        + " bytes): nothing more is written" + NEW_LINE).getBytes(StandardCharsets.UTF_8);
                out.write(last);
                bytes += last.length;
                out.flush();
                return;
            }

            out.write(line);
            bytes += line.length;
            long now = nanoTime.getAsLong();
            if (entry.level().isProblem() || now - lastFlush > FLUSH_INTERVAL_NANOS) {
                out.flush();
                lastFlush = now;
            }
        } catch (IOException e) {
            // Printed only (no loop: the channel does not send the problems of its listeners); no more writes
            closeAfterFailure();
            Logger.Warn(Logger.CATEGORY_ENGINE, "Log file " + path + " not written, it stops: " + e);
        }
    }

    private void closeAfterFailure() {
        try {
            out.close();
        } catch (IOException ignored) {
            // The failure that stops the file is already reported
        }
        out = null;
        stopListening();
    }

    private void stopListening() {
        if (log != null)
            log.removeListener(this);
        log = null;
    }

    // The line of the entry, then its stack trace; ends with a line separator
    static String Line(LogEntry entry) {
        StringBuilder line = new StringBuilder(96);
        line.append(LINE_DATE.format(entry.time())).append(' ');
        String level = entry.level().name();
        line.append(level);
        for (int i = level.length(); i < 5; ++i)
            line.append(' ');
        line.append(" [").append(entry.category()).append("] (").append(entry.thread());
        // An entry of a thread of the game, given to every running engine
        if (entry.engine() == null)
            line.append(", no engine");
        line.append(") ").append(entry.message());
        if (entry.error() != null) {
            // The stack trace starts with the exception itself: on the line of the message, as in the console
            line.append(": ");
            StringWriter stack = new StringWriter();
            entry.error().printStackTrace(new PrintWriter(stack));
            line.append(stack);
            if (line.length() < NEW_LINE.length()
                    || !line.substring(line.length() - NEW_LINE.length()).equals(NEW_LINE))
                line.append(NEW_LINE);
            return line.toString();
        }
        return line.append(NEW_LINE).toString();
    }
}
