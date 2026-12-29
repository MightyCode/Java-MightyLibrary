package io.github.mightycode.mightylib.main;

import java.nio.file.Path;

/**
 * Why the engine of a game stopped by itself: its start failed, or an exception escaped its loop. Given to the
 * {@link IFailureHandler}.
 */
public final class EngineFailure {
    private final String projectName;
    private final int status;
    private final Throwable error;
    private final Path logFile;
    private final Path replay;

    EngineFailure(String projectName, int status, Throwable error, Path logFile, Path replay) {
        this.projectName = projectName;
        this.status = status;
        this.error = error;
        this.logFile = logFile;
        this.replay = replay;
    }

    /** The name of the game (EngineConfig.setProjectName). */
    public String projectName() { return projectName; }

    /** The code of the failure (ListError), never NO_ERROR. */
    public int status() { return status; }

    /** The exception that stopped the engine, null when the start failed without one (its reason is in the log). */
    public Throwable error() { return error; }

    /** The log file of the session, closed; null without log file. */
    public Path logFile() { return logFile; }

    /**
     * The scene in progress written in a file, to play it again up to the failure ({@code Replay.Read}); null when it
     * was not recorded ({@code EngineConfig.setReplayRecording}).
     */
    public Path replay() { return replay; }
}
