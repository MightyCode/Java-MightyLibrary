package io.github.mightycode.mightylib.achievements;

import java.util.Objects;

/** An achievement as the plugins registered it (EngineRegistry.achievements). Immutable. */
public final class AchievementDeclaration {
    private final Achievement achievement;
    private final String plugin;

    /** Created by the registry. */
    public AchievementDeclaration(Achievement achievement, String plugin) {
        this.achievement = Objects.requireNonNull(achievement, "achievement");
        this.plugin = Objects.requireNonNull(plugin, "plugin");
    }

    public Achievement achievement() { return achievement; }

    /** The namespace of the plugin that registered (or replaced) the achievement. */
    public String plugin() { return plugin; }

    @Override
    public String toString() { return achievement + " (plugin " + plugin + ")"; }
}
