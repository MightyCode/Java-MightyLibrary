package io.github.mightycode.mightylibdemo.main;

import io.github.mightycode.mightylib.main.EngineConfig;

import java.nio.file.Paths;
import java.util.function.Supplier;

/** The demo of a player who took the mod of Greenhouse2D out (-Ddemo.herbs=off). */
public final class WithoutHerbsConfig implements Supplier<EngineConfig> {
    @Override
    public EngineConfig get() {
        return Main.createConfig(false).setResourcesFolder(Paths.get("..", "resources").toString());
    }
}
