package io.github.mightycode.mightylib.main;

import java.util.Objects;

/**
 * The version of a game, as its build gives it ({@code 1.6.0-SNAPSHOT}): shown in a menu, written in a save or a
 * report. Read by {@link Engine#projectVersion()}. Immutable.
 */
public final class ProjectVersion {
    private static final String UNKNOWN_TEXT = "unknown";
    private static final String SNAPSHOT = "-SNAPSHOT";
    private static final ProjectVersion UNKNOWN = new ProjectVersion(UNKNOWN_TEXT, false);

    private final String text;
    private final boolean known;

    private ProjectVersion(String text, boolean known) {
        this.text = text;
        this.known = known;
    }

    /**
     * The version of this text, the spaces around it removed.
     *
     * @throws IllegalArgumentException when it is blank
     */
    public static ProjectVersion of(String version) {
        Objects.requireNonNull(version, "version");
        if (version.isBlank())
            throw new IllegalArgumentException("The version of a project is not blank");
        return new ProjectVersion(version.strip(), true);
    }

    /** The version of a game that gives none: its texts are {@code unknown}. */
    public static ProjectVersion unknown() {
        return UNKNOWN;
    }

    /** False when the game gives no version. */
    public boolean isKnown() {
        return known;
    }

    /** The whole text, {@code 1.6.0-SNAPSHOT}: what tells two builds apart. */
    public String full() {
        return text;
    }

    /** The text without {@code -SNAPSHOT}, {@code 1.6.0}: for the player. Another suffix stays (1.6.0-beta.2). */
    public String release() {
        return isSnapshot() ? text.substring(0, text.length() - SNAPSHOT.length()) : text;
    }

    /** Whether it is a version still in development, which ends with {@code -SNAPSHOT}. */
    public boolean isSnapshot() {
        return text.length() > SNAPSHOT.length() && text.endsWith(SNAPSHOT);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof ProjectVersion && known == ((ProjectVersion) other).known
                && text.equals(((ProjectVersion) other).text);
    }

    @Override
    public int hashCode() {
        return Objects.hash(text, known);
    }

    /** As {@link #full()}. */
    @Override
    public String toString() {
        return text;
    }
}
