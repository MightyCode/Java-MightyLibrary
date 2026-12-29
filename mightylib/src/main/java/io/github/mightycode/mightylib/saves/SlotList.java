package io.github.mightycode.mightylib.saves;

import io.github.mightycode.mightylib.utils.Logger;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Predicate;

/**
 * The slots of the player for a menu ({@link GameSaves#readList}), filled by the workers while the menu is shown: first
 * their names, then each of them as it is read. Once done it does not change: read the list again after a write or a
 * deletion. Any thread, without waiting.
 */
public final class SlotList {
    // The loading of the game goes on meanwhile: the other workers are for it
    private static final int TASKS = 2;

    // What reads the slots; names in their order
    interface ISource {
        List<String> names() throws IOException;

        SlotEntry read(String name) throws IOException;
    }

    private final ISource source;
    private final Executor workers;
    // Never changed: replaced by another one
    private volatile List<SlotEntry> entries = List.of();
    private volatile IOException failure;
    private volatile boolean done;
    // Guarded by this: the names to read, the next one, and those not read yet
    private List<String> names = List.of();
    private int next;
    private int left;

    private SlotList(ISource source, Executor workers) {
        this.source = source;
        this.workers = workers;
    }

    static SlotList Start(ISource source, Executor workers) {
        SlotList list = new SlotList(source, workers);
        workers.execute(list::readNames);
        return list;
    }

    /**
     * The slots that are not empty, sorted by name, read-only: none while the folder is not read, then all of them, those
     * whose file is not read yet too ({@link SlotEntry#isReady}). A slot deleted meanwhile leaves the list.
     */
    public List<SlotEntry> entries() {
        return entries;
    }

    /** True once every slot is read, or when their names can't be ({@link #failure}). */
    public boolean isDone() {
        return done;
    }

    /**
     * Why the folder of the saves can't be read, or what the filter of {@link GameSaves#readList(Predicate)} threw:
     * the list is then empty and done. {@code null} without problem.
     */
    public IOException failure() {
        return failure;
    }

    /**
     * The last save written among those read so far, for "Continue": VALID or BACKUP, with a date; empty for none. To ask
     * once the list is done. {@link SaveSummary#slot} says where the one of the slot of the exit was played.
     */
    public Optional<SlotEntry> latest() {
        SlotEntry latest = null;
        for (SlotEntry entry : entries)
            latest = SlotEntry.Latest(latest, entry);
        return Optional.ofNullable(latest);
    }

    // ---- On the workers ----

    private void readNames() {
        List<String> found = List.of();
        try {
            found = source.names();
        } catch (IOException e) {
            Logger.Warn(Logger.CATEGORY_PLAYER_DATA, "The folder of the saves can't be read: " + e);
            failure = e;
        } catch (RuntimeException e) {
            // Not expected; the menu must not wait for ever
            Logger.LogException("The listing of the saves failed", e);
            failure = new IOException(e);
        }

        List<SlotEntry> shown = new ArrayList<>(found.size());
        for (String name : found)
            shown.add(SlotEntry.NotReady(name));
        synchronized (this) {
            names = found;
            left = found.size();
            entries = List.copyOf(shown);
            done = left == 0;
        }
        for (int i = 0; i < Math.min(TASKS, found.size()); ++i)
            readLater();
    }

    // A task by slot: those of the loading pass between two of them
    private void readLater() {
        try {
            workers.execute(this::readNext);
        } catch (RejectedExecutionException e) {
            Logger.Debug(Logger.CATEGORY_PLAYER_DATA, "The engine stops: the list of the saves is not finished");
        }
    }

    private void readNext() {
        String name;
        synchronized (this) {
            if (next == names.size())
                return;
            name = names.get(next++);
        }
        put(name, read(name));
        readLater();
    }

    private SlotEntry read(String name) {
        try {
            return source.read(name);
        } catch (IOException e) {
            Logger.Warn(Logger.CATEGORY_PLAYER_DATA, "The slot " + name + " can't be read: " + e);
            return SlotEntry.Refused(name, e);
        } catch (RuntimeException | StackOverflowError e) {
            // Not expected; the menu must not wait for this slot for ever
            Logger.LogException("The reading of the slot " + name + " failed", e);
            return SlotEntry.Refused(name, new IOException(e));
        }
    }

    private synchronized void put(String name, SlotEntry read) {
        List<SlotEntry> changed = new ArrayList<>(entries);
        // Empty: deleted since the names were read
        if (read.failure() == null && read.state() == ESaveState.ABSENT)
            changed.removeIf(entry -> entry.name().equals(name));
        else
            changed.replaceAll(entry -> entry.name().equals(name) ? read : entry);
        entries = List.copyOf(changed);
        --left;
        done = left == 0;
    }

    @Override
    public String toString() {
        return "SlotList (" + (done ? "done" : "being read") + ", " + entries + ")";
    }
}
