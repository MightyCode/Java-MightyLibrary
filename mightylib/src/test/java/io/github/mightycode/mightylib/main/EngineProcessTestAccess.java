package io.github.mightycode.mightylib.main;

// Gives tests access to the state shared by the engines of the process, without starting a real engine
public final class EngineProcessTestAccess {
    private EngineProcessTestAccess() {}

    // As at the start of the setup of an engine: the first one sets the default handler
    public static void engineStarted() {
        EngineProcess.engineStarted();
    }

    // As at the end of the shutdown of an engine: the last one removes the default handler and stops the pool
    public static void engineStopped() {
        EngineProcess.engineStopped();
    }

    public static int runningEngines() {
        return EngineProcess.runningEngines();
    }
}
