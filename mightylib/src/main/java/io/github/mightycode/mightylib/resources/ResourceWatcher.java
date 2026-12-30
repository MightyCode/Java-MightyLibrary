package io.github.mightycode.mightylib.resources;

import io.github.mightycode.mightylib.resources.source.IResourceSource;

import io.github.mightycode.mightylib.utils.Logger;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Hot reload on file change: when a source file of a selected, loaded data changes, the data is read again
 * (Resources.reload); one that failed is read again too when a file of a dependency it had changes. Started with the
 * engine in debug mode, off in release until the code or a command asks for it (EngineConfig.setWatchResources,
 * Resources.watcher(), command "watch", system property mightylib.resources.watch): watching costs a thread and a stat
 * per file (polling).
 * <p>
 * Selections add up: a data is watched when any selection matches. Only data with a source file are watched
 * (not placeholders nor data created by the code). Modifications and creations reload; a deleted file is ignored.
 */
public final class ResourceWatcher {
    /**
     * How the watcher of the resources detects the files that changed.
     */
    public enum Mode {
        /** Compare date and size of the files each interval: works everywhere (default). */
        POLLING,
        /** Ask the OS (WatchService): cheaper, not recursive, not reliable on every file system. */
        SERVICE
    }

    public static final long DEFAULT_INTERVAL_MS = 1000;
    private static final long DEBOUNCE_MS = 200;
    private static final long REFRESH_MS = 1000;
    // The changes of one data (description file + sources, written one after the other) make a single reload
    private static final long GROUP_MS = 300;

    private final Resources resources;
    private final List<ResourceSelection> selections = new CopyOnWriteArrayList<>();
    private Mode mode = Mode.POLLING;
    private long intervalMs = DEFAULT_INTERVAL_MS;
    private FileChangeDetector detector;
    private volatile Map<Path, List<DataType>> dataByPath = Collections.emptyMap();
    private volatile Set<Path> folders = Collections.emptySet();
    // Detector thread only: data changed, reloaded once nothing changed for GROUP_MS
    private final Map<DataType, Long> waiting = new LinkedHashMap<>();
    // Written by the detector thread only, volatile for the readers (commands, tests)
    private volatile int reloadCount;

    ResourceWatcher(Resources resources) {
        this.resources = resources;
    }

    /** Mode and interval used the next time the watcher starts (restarts it when running). */
    public synchronized void configure(Mode mode, long intervalMs) {
        boolean wasRunning = isRunning();
        stopDetector();
        this.mode = mode == null ? Mode.POLLING : mode;
        this.intervalMs = intervalMs > 0 ? intervalMs : DEFAULT_INTERVAL_MS;
        if (wasRunning)
            startDetector();
    }

    /** Watch this selection too; starts the watcher when it is not running. */
    public synchronized void watch(ResourceSelection selection) {
        selections.add(selection);
        if (!isRunning())
            startDetector();
    }

    public void watchAll() {
        watch(ResourceSelection.all());
    }

    public void watchType(Class<? extends DataType> type) {
        watch(ResourceSelection.ofType(type));
    }

    /** Stop watching and forget the selections. */
    public synchronized void stop() {
        stopDetector();
        selections.clear();
        dataByPath = Collections.emptyMap();
    }

    public synchronized boolean isRunning() {
        return detector != null;
    }

    public List<ResourceSelection> getSelections() {
        return new ArrayList<>(selections);
    }

    public int getReloadCount() {
        return reloadCount;
    }

    public synchronized String status() {
        if (!isRunning())
            return "Resource watcher off";

        return "Resource watcher " + mode + " every " + intervalMs + " ms, " + detector.trackedCount()
                + " files, " + reloadCount + " reloads, selections: " + selections;
    }

    private void startDetector() {
        detector = new FileChangeDetector(
                mode == Mode.SERVICE ? FileChangeDetector.Mode.WATCH_SERVICE : FileChangeDetector.Mode.POLLING,
                intervalMs, DEBOUNCE_MS, REFRESH_MS, this::selectedPaths, this::filesChanged);
        detector.start();
        Logger.Info(Logger.CATEGORY_RESOURCES, "Watch resources: " + mode + " every " + intervalMs + " ms");
    }

    private void stopDetector() {
        if (detector == null)
            return;

        detector.stop();
        detector = null;
        Logger.Info(Logger.CATEGORY_RESOURCES, "Watch resources: stopped");
    }

    // Watcher thread: the source files of the selected data that can be read again
    private Set<Path> selectedPaths() {
        Map<Path, List<DataType>> byPath = new HashMap<>();

        resources.forEachRegistered((type, data) -> {
            if (!data.isLoaded() && !data.hasFailed())
                return;
            if (!resources.isReloadable(data) || !matches(type, data))
                return;

            // Its file in every source on the disk, existing or not: one created in a higher source replaces it
            watchSources(data, data.sourcePaths(), byPath);
            // It released the dependencies it failed with: nothing else may watch their files
            watchSources(data, data.failureSources, byPath);
        });

        dataByPath = byPath;

        // The folders too: a file created in one is a new data (see filesChanged)
        Set<Path> watched = new HashSet<>(byPath.keySet());
        Set<Path> directories = selections.isEmpty() ? Collections.emptySet() : listFolders();
        watched.addAll(directories);
        folders = directories;
        return watched;
    }

    private void watchSources(DataType data, List<String> sources, Map<Path, List<DataType>> byPath) {
        for (String source : sources) {
            List<Path> candidates;
            try {
                candidates = resources.sources().localCandidates(source);
            } catch (IllegalArgumentException e) {
                // A source that is not a logical path (generated data): nothing to watch
                continue;
            }
            for (Path path : candidates)
                byPath.computeIfAbsent(path, p -> new ArrayList<>(1)).add(data);
        }
    }

    // The folders of every source on the disk (a classpath source in a jar is never watched)
    private Set<Path> listFolders() {
        Set<Path> directories = new HashSet<>();
        for (IResourceSource source : resources.sources().sources()) {
            Optional<Path> root = source.localFile("");
            if (root.isEmpty() || !Files.isDirectory(root.get()))
                continue;

            try {
                Files.walkFileTree(root.get(), new SimpleFileVisitor<>() {
                    @Override
                    public FileVisitResult preVisitDirectory(Path directory, BasicFileAttributes attributes) {
                        directories.add(directory);
                        return FileVisitResult.CONTINUE;
                    }

                    @Override
                    public FileVisitResult visitFileFailed(Path file, IOException e) {
                        return FileVisitResult.CONTINUE;
                    }
                });
            } catch (IOException e) {
                Logger.Warn(Logger.CATEGORY_RESOURCES, "Watch: can't list the folders of " + source.name() + " (" + e + ")");
            }
        }
        return directories;
    }

    private boolean matches(Class<? extends DataType> type, DataType data) {
        for (ResourceSelection selection : selections) {
            if (selection.matches(type, data))
                return true;
        }
        return false;
    }

    // Watcher thread, at every check (changes may be empty): Resources.reload hands over to the main thread.
    // The watcher thread is the only writer of reloadCount: its increment needs no atomic operation.
    @SuppressWarnings("NonAtomicVolatileUpdate")
    private void filesChanged(List<Path> files) {
        long now = System.currentTimeMillis();
        Map<Path, List<DataType>> byPath = dataByPath;
        Set<Path> directories = folders;
        boolean foldersChanged = false;

        for (Path file : files) {
            if (directories.contains(file)) {
                foldersChanged = true;
                continue;
            }

            List<DataType> data = byPath.get(file);
            if (data != null) {
                for (DataType source : data)
                    waiting.put(source, now);
            }
        }

        List<DataType> changed = new ArrayList<>();
        Iterator<Map.Entry<DataType, Long>> entries = waiting.entrySet().iterator();
        while (entries.hasNext()) {
            Map.Entry<DataType, Long> entry = entries.next();
            if (now - entry.getValue() < GROUP_MS)
                continue;

            entries.remove();
            changed.add(entry.getKey());
        }

        // A failed dependency before what failed with it, which has its files and more: asked first, it is waited for
        // (sizes read once: the main thread may replace a list during the sort)
        Map<DataType, Integer> sizes = new HashMap<>();
        for (DataType data : changed)
            sizes.put(data, data.failureSources.size());
        changed.sort(Comparator.comparingInt(sizes::get));
        for (DataType data : changed) {
            Logger.Info(Logger.CATEGORY_RESOURCES, "Watch: source of " + data.getClass().getSimpleName() + " " + data.getDataName()
                    + " changed, reloading");
            //noinspection NonAtomicOperationOnVolatileField
            ++reloadCount;
            resources.reload(data);
        }

        if (foldersChanged)
            resources.discoverNewFiles(this::matches);
    }
}
