package io.github.mightycode.mightylib.replay;

import java.util.List;

/** What a replay gave: how far it went, and the first tick whose state is not the recorded one. Immutable. */
public final class ReplayReport {
    /** {@link #firstDifference()} when every tick was identical. */
    public static final int NONE = -1;

    private final Replay replay;
    private final int ticks;
    private final int checkedTicks;
    private final int firstDifference;
    private final List<String> differences;
    private final List<String> warnings;

    ReplayReport(Replay replay, int ticks, int checkedTicks, int firstDifference, List<String> differences,
                 List<String> warnings) {
        this.replay = replay;
        this.ticks = ticks;
        this.checkedTicks = checkedTicks;
        this.firstDifference = firstDifference;
        this.differences = List.copyOf(differences);
        this.warnings = List.copyOf(warnings);
    }

    public Replay replay() { return replay; }

    /** The ticks played, those of the replay when it went to its end. */
    public int ticks() { return ticks; }

    /** The ticks whose state was compared: one stopped by a crash has none recorded. */
    public int checkedTicks() { return checkedTicks; }

    /** Every tick of the replay was played. */
    public boolean isComplete() { return ticks == replay.ticks(); }

    /** Every tick played gave the recorded state. */
    public boolean isIdentical() { return firstDifference == NONE; }

    /** The first tick whose state differs, from 1; {@link #NONE} without any. */
    public int firstDifference() { return firstDifference; }

    /**
     * What differs at that tick: {@code entities}, {@code physics}, {@code random:<stream>}, {@code clock},
     * {@code camera2D} or the identifier of a check of the scene. Empty when nothing does.
     */
    public List<String> differences() { return differences; }

    /** What may make the two runs differ, known before the first tick: another version of the game, an option gone. */
    public List<String> warnings() { return warnings; }

    @Override
    public String toString() {
        String played = ticks + "/" + replay.ticks() + " ticks of " + replay.scene();
        return isIdentical() ? played + ", identical"
                : played + ", first difference at the tick " + firstDifference + ": " + String.join(", ", differences);
    }
}
