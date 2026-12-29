package io.github.mightycode.mightylib.saves;

import java.io.IOException;
import java.util.List;

/**
 * A slot as a menu shows it ({@link GameSaves#readList}, {@link GameSaves#readSummary}): its state and the summary of
 * its save, read without the code of the game. It does not change: read the slot again after a write.
 */
public final class SlotEntry {
    private final String name;
    // Null when not read yet, or refused by the system
    private final ESaveState state;
    // The three may be null
    private final SaveSummary summary;
    private final String namespace;
    private final String problem;
    private final IOException failure;
    private final List<String> missingPlugins;

    private SlotEntry(String name, ESaveState state, SaveSummary summary, String namespace, String problem,
                      IOException failure, List<String> missingPlugins) {
        this.name = name;
        this.state = state;
        this.summary = summary;
        this.namespace = namespace;
        this.problem = problem;
        this.failure = failure;
        this.missingPlugins = missingPlugins;
    }

    static SlotEntry NotReady(String name) {
        return new SlotEntry(name, null, null, null, null, null, List.of());
    }

    static SlotEntry Refused(String name, IOException failure) {
        return new SlotEntry(name, null, null, null, failure.toString(), failure, List.of());
    }

    // Summary: null for none, and no missing plugin then. The rest as the result says it, whose save is not kept
    static SlotEntry Of(String name, SaveResult result, SaveSummary summary, List<String> missingPlugins) {
        return new SlotEntry(name, result.state(), summary, result.namespace(), result.problem(), null,
                missingPlugins);
    }

    /** The name of the slot, to give to {@link GameSaves#load}. */
    public String name() {
        return name;
    }

    /** False while the file of the slot is not read yet, in a list being filled. */
    public boolean isReady() {
        return state != null || failure != null;
    }

    /**
     * What the slot holds. Never FAILED: the code of the game that may fail runs when the save is loaded only.
     *
     * @throws IllegalStateException when it is not known: not read yet ({@link #isReady}), or refused by the system
     *                               ({@link #failure})
     */
    public ESaveState state() {
        if (state == null)
            throw new IllegalStateException("The state of the slot " + name + " is not known: "
                    + (failure == null ? "not read yet" : failure));
        return state;
    }

    /**
     * True for VALID and BACKUP, and for a save TOO_RECENT by the section of the game or of a mod ({@link #namespace}
     * is then not {@code null}).
     */
    public boolean hasSummary() {
        return summary != null;
    }

    /**
     * The summary, as the version of the game that wrote it left it: a value this one added since is absent. The same
     * object at each call, for one thread; changing it changes nothing in the slot.
     *
     * @throws IllegalStateException without summary ({@link #hasSummary})
     */
    public SaveSummary summary() {
        if (summary == null)
            throw new IllegalStateException("No summary was read: the slot " + name + " is " + describe());
        return summary;
    }

    /** As {@link SaveResult#namespace}: the section that refuses the save, for TOO_RECENT; else {@code null}. */
    public String namespace() {
        return namespace;
    }

    /**
     * As {@link SaveResult#missingPlugins}, for a menu that warns the player before the save is played; known as soon as
     * there is a summary ({@link #hasSummary}), for TOO_RECENT too. Empty without.
     */
    public List<String> missingPlugins() {
        return missingPlugins;
    }

    /** What is wrong, in English, for a log or a report; {@code null} without problem. */
    public String problem() {
        return problem;
    }

    /**
     * Why the system refused to read the file, {@code null} when it did not: the slot is neither empty nor damaged, its
     * save may be whole.
     */
    public IOException failure() {
        return failure;
    }

    // The most recent of the two that a menu can go on with, null for none
    static SlotEntry Latest(SlotEntry first, SlotEntry second) {
        if (!second.isPlayable())
            return first;
        return first == null || second.summary.date().isAfter(first.summary.date()) ? second : first;
    }

    private boolean isPlayable() {
        return (state == ESaveState.VALID || state == ESaveState.BACKUP) && summary.date() != null;
    }

    private String describe() {
        return state != null ? state + (problem == null ? "" : " (" + problem + ")")
                : failure == null ? "not read yet" : "refused (" + failure + ")";
    }

    @Override
    public String toString() {
        return "SlotEntry (" + name + ": " + describe() + (summary == null ? "" : ", " + summary) + ")";
    }
}
