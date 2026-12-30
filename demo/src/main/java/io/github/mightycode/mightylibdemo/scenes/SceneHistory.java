package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.utils.Logger;

import io.github.mightycode.mightylibdemo.main.DemoPlugin;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.ToLongFunction;

/**
 * When each scene of the demo was added and last modified, read from git: the first and last commit of its source
 * file (renames followed), or the date of the file on disk when it has changes not committed. Development only: the
 * demo runs from the repository; without git (or outside it) there are no dates and the menu sorts by name. One object
 * for one reading, which can be cancelled.
 */
final class SceneHistory {
    static final class Dates {
        private final long added;
        private final long modified;

        Dates(long added, long modified) {
            this.added = added;
            this.modified = modified;
        }

        /** Seconds since the epoch. */
        long added() { return added; }

        /** Seconds since the epoch. */
        long modified() { return modified; }
    }

    /**
     * The folders the scene sources were ever in, from the root of the repository: the current one, then the old ones.
     * Asking git for all of them lets it see a move between them as a rename, so the dates of addition survive it.
     */
    static final List<String> SCENES_DIRECTORIES = List.of(
            "demo/src/main/java/io/github/mightycode/mightylibdemo/scenes/",
            "src/io/github/mightycode/mightylibdemo/scenes/");
    static final String SCENES_DIRECTORY = SCENES_DIRECTORIES.get(0);

    // The command that runs git, before its arguments
    private final List<String> git;
    // Under the lock of this: the process running, null when none
    private Process process;
    private boolean cancelled;

    SceneHistory() {
        this(List.of("git"));
    }

    // For the tests: another command than git
    SceneHistory(List<String> git) {
        this.git = List.copyOf(git);
    }

    /**
     * The dates of the scenes, by relative class name (DemoScenes.RelativeName); empty if git fails, null once
     * cancelled. Runs processes: not on the main thread.
     */
    Map<String, Dates> read() {
        String log = git(WithPaths(SCENES_DIRECTORIES, "log", "--reverse", "-M", "--format=@%ct", "--name-status", "--"));
        if (isCancelled())
            return null;
        if (log == null)
            return Collections.emptyMap();

        Map<String, Dates> byPath = ParseLog(log);
        String status = git(WithPaths(SCENES_DIRECTORIES, "status", "--porcelain", "--untracked-files=all", "--"));
        if (isCancelled())
            return null;
        if (status != null)
            ApplyStatus(byPath, status, path -> new File(path).lastModified() / 1000);

        return ByRelativeName(byPath);
    }

    /**
     * Ends the reading, from any thread: git is destroyed, so the worker that reads its output is given back at once
     * (an interruption does not end that read). Nothing after the end of the reading.
     */
    synchronized void cancel() {
        cancelled = true;
        if (process != null)
            Destroy(process);
    }

    private synchronized boolean isCancelled() {
        return cancelled;
    }

    // For the tests: the process running, null when none
    synchronized Process process() {
        return process;
    }

    // Its children first: the git.exe of the PATH of Windows only starts the real one, which would keep the output open
    private static void Destroy(Process process) {
        process.descendants().forEach(ProcessHandle::destroy);
        process.destroy();
    }

    // Started unless the reading is cancelled (null)
    private synchronized Process start(List<String> command) throws IOException {
        if (cancelled)
            return null;

        process = new ProcessBuilder(command)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start();
        return process;
    }

    private synchronized void ended() {
        process = null;
    }

    /**
     * Reads "git log --reverse -M --format=@%ct --name-status": the dates of the files still there, by path from the
     * root of the repository.
     */
    static Map<String, Dates> ParseLog(String log) {
        Map<String, Dates> byPath = new HashMap<>();
        long time = 0;
        for (String line : log.split("\n")) {
            line = line.trim();
            if (line.isEmpty())
                continue;

            if (line.startsWith("@")) {
                time = Long.parseLong(line.substring(1));
                continue;
            }

            String[] parts = line.split("\t");
            char kind = parts[0].charAt(0);
            switch (kind) {
                case 'A':
                    byPath.put(parts[1], new Dates(time, time));
                    break;
                case 'M':
                case 'T': {
                    Dates old = byPath.get(parts[1]);
                    byPath.put(parts[1], new Dates(old == null ? time : old.added, time));
                    break;
                }
                case 'D':
                    byPath.remove(parts[1]);
                    break;
                case 'R':
                case 'C': {
                    // R keeps the history of the file under its new name; a copy is a new file
                    Dates old = kind == 'R' ? byPath.remove(parts[1]) : null;
                    byPath.put(parts[2], new Dates(old == null ? time : old.added, time));
                    break;
                }
                default:
                    break;
            }
        }

        return byPath;
    }

    /**
     * Reads "git status --porcelain": a file with changes not committed was modified when it was last written
     * (lastModified, in seconds); one never committed was also added then.
     */
    static void ApplyStatus(Map<String, Dates> byPath, String status, ToLongFunction<String> lastModified) {
        for (String line : status.split("\n")) {
            if (line.length() < 4)
                continue;

            String code = line.substring(0, 2);
            String path = line.substring(3).trim();
            int arrow = path.indexOf(" -> ");
            String oldPath = null;
            if (arrow >= 0) {
                oldPath = path.substring(0, arrow);
                path = path.substring(arrow + 4);
            }

            if (code.indexOf('D') >= 0) {
                byPath.remove(path);
                continue;
            }

            Dates old = byPath.get(oldPath != null && byPath.containsKey(oldPath) ? oldPath : path);
            if (oldPath != null)
                byPath.remove(oldPath);

            long time = lastModified.applyAsLong(path);
            byPath.put(path, new Dates(old == null ? time : old.added, Math.max(time, old == null ? 0 : old.modified)));
        }
    }

    /** The paths of the scene sources become relative class names (sub.MyScene). */
    static Map<String, Dates> ByRelativeName(Map<String, Dates> byPath) {
        Map<String, Dates> byName = new HashMap<>();
        for (Map.Entry<String, Dates> entry : byPath.entrySet()) {
            String path = entry.getKey();
            if (!path.startsWith(SCENES_DIRECTORY) || !path.endsWith(".java"))
                continue;

            String relative = path.substring(SCENES_DIRECTORY.length(), path.length() - ".java".length());
            byName.put(relative.replace('/', '.'), entry.getValue());
        }

        return byName;
    }

    // The arguments followed by the paths
    private static List<String> WithPaths(List<String> paths, String... arguments) {
        List<String> all = new ArrayList<>(Arrays.asList(arguments));
        all.addAll(paths);
        return all;
    }

    // The output of a git command run from the working directory, null if it fails or is cancelled
    private String git(List<String> arguments) {
        List<String> command = new ArrayList<>(git);
        // The reading can be destroyed at any time: git must hold no lock then, or the index.lock left behind would
        // block the next commits (git status takes it to refresh the index)
        command.add("--no-optional-locks");
        command.addAll(arguments);

        try {
            Process running = start(command);
            if (running == null)
                return null;

            ByteArrayOutputStream output = new ByteArrayOutputStream();
            try (InputStream input = running.getInputStream()) {
                input.transferTo(output);
            }

            if (!running.waitFor(10, TimeUnit.SECONDS)) {
                Destroy(running);
                return null;
            }

            return running.exitValue() == 0 ? output.toString(StandardCharsets.UTF_8) : null;
        } catch (IOException e) {
            if (isCancelled())
                return null;

            // No git: the menu sorts by name only
            Logger.Warn(DemoPlugin.CATEGORY, "Menu: git unavailable, no dates for the scenes (" + e.getMessage() + ")");
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } finally {
            ended();
        }
    }
}
