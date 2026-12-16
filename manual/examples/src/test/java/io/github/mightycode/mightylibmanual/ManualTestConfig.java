package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.main.EngineConfig;

import java.nio.file.Paths;
import java.util.function.Supplier;

/**
 * The game of the tests of the manual's examples: the engine alone, no resources of a game (the folder does not
 * exist), each test starts the scene it checks.
 */
public final class ManualTestConfig implements Supplier<EngineConfig> {
    @Override
    public EngineConfig get() {
        return new EngineConfig().setResourcesFolder(Paths.get("target", "no-game-folder").toString());
    }
}
