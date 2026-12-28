package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.registry.IPlugin;

import java.nio.file.Path;

// Gives tests the plugin of the engine: its actions, their keys and their rules
public final class EnginePluginTestAccess {
    private EnginePluginTestAccess() {}

    // console: the player has it
    public static IPlugin plugin(boolean console) {
        EngineConfig config = new EngineConfig();
        return new EnginePlugin(config, () -> null, () -> null, new PlayerData(Path.of(config.getPlayerDataFolder())),
                console);
    }
}
