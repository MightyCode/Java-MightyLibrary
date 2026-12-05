package io.github.mightycode.mightylib.utils.internal;

import io.github.mightycode.mightylib.utils.EngineLog;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.json.JSONObject;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

/**
 * Writes each problem (WARNING, ERROR) of the {@link Logger} channel as one JSON line (level, category, message, error, thread) in the
 * file named by the system property {@link #PROPERTY}, from the start of the engine to the end of its shutdown: the
 * tools read there the problems the command {@code problems} can no longer give (shutdown), see tools/scenario.py.
 */
public final class ProblemFile implements ILogListener {
    public static final String PROPERTY = "mightylib.problems.file";

    private BufferedWriter writer;
    // The log listened to while the file is open
    private EngineLog log;

    /** True when the property names a file: an engine of the process writes it. */
    public static boolean isAsked() {
        String path = System.getProperty(PROPERTY);
        return path != null && !path.isEmpty();
    }

    /**
     * Opens the file of the property (replaced) and listens to the messages of the engine of this log (and the ones
     * without engine); nothing without the property.
     */
    public synchronized void install(EngineLog log) {
        String path = System.getProperty(PROPERTY);
        if (writer != null || path == null || path.isEmpty())
            return;

        try {
            writer = Files.newBufferedWriter(Paths.get(path), StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException e) {
            Logger.Warn(Logger.CATEGORY_ENGINE, "Problems can't be written in " + path + " : " + e);
            return;
        }
        this.log = log;
        log.addListener(this);
    }

    public synchronized void uninstall() {
        if (writer == null)
            return;

        log.removeListener(this);
        log = null;
        try {
            writer.close();
        } catch (IOException e) {
            Logger.Warn(Logger.CATEGORY_ENGINE, "Problem file not closed: " + e);
        }
        writer = null;
    }

    // A threshold of the channel does not hide a problem from the tools
    @Override
    public boolean receivesAllProblems() {
        return true;
    }

    @Override
    public synchronized void onLog(LogEntry entry) {
        if (writer == null || !entry.level().isProblem())
            return;

        JSONObject line = new JSONObject()
                .put("level", entry.level().name())
                .put("category", entry.category())
                .put("message", entry.message())
                .put("thread", entry.thread())
                // The name of its engine, null for an entry without engine
                .put("engine", entry.engine() == null ? JSONObject.NULL : entry.engine());
        if (entry.error() != null)
            line.put("error", entry.error().toString());

        try {
            writer.write(line.toString());
            writer.newLine();
            // Read while the game runs, and after a crash
            writer.flush();
        } catch (IOException e) {
            // Printed only: a listener that logs is not called again for its own problem
            Logger.Warn(Logger.CATEGORY_ENGINE, "Problem not written in the problem file: " + e);
        }
    }
}
