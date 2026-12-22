package io.github.mightycode.mightylib.main;

import java.nio.file.Path;

// Gives the tests of other packages an engine without window nor GL (setupHeadless), on the thread of the test
public final class HeadlessEngineTestAccess {
    private HeadlessEngineTestAccess() {}

    /**
     * Starts the engine of the config (resources folder, no log file, silent sound), run by the test kit when asked;
     * null when its setup failed.
     */
    public static Engine start(EngineConfig config, Path resources, boolean underTest) {
        System.setProperty(EngineConfig.SOUND_PROPERTY, "silent");
        try {
            return setUp(config, resources, underTest);
        } finally {
            System.clearProperty(EngineConfig.SOUND_PROPERTY);
        }
    }

    // The same with the sound service a plugin of the config replaces: the silent one would win over it
    public static Engine startWithItsSound(EngineConfig config, Path resources) {
        return setUp(config, resources, false);
    }

    private static Engine setUp(EngineConfig config, Path resources, boolean underTest) {
        Engine engine = new Engine(config.setResourcesFolder(resources.toString()).setLogFile(false));
        if (underTest)
            engine.setUnderTest(false);
        return engine.setupHeadless(new HeadlessEngineTest.RecordingSink()) == ListError.NO_ERROR ? engine : null;
    }

    // On the thread of the test, as a step of this engine (Engine.current)
    public static void run(Engine engine, Runnable step) {
        Engine.RunActivated(engine, step);
    }

    // The engine of the thread of the test until what is returned is run: the one before it is restored
    public static Runnable enter(Engine engine) {
        return engine.activate()::close;
    }

    // Stops it, once: NO_ERROR when it is already stopped
    public static int shutdown(Engine engine) {
        if ("stopping".equals(engine.describe().getString("state")))
            return ListError.NO_ERROR;
        return engine.shutdown(ListError.NO_ERROR);
    }
}
