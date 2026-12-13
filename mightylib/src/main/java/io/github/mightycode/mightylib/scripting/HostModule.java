package io.github.mightycode.mightylib.scripting;

import java.util.List;
import java.util.Objects;

/**
 * A module of functions of Java registered for the scripts ({@code registry.scripting().module("sound")}): a
 * read-only table of the scripts under its name.
 */
public final class HostModule {
    private final String name;
    private final String plugin;
    private final List<HostFunction> functions;

    /** @param plugin the namespace of the plugin that registered the module */
    public HostModule(String name, String plugin, List<HostFunction> functions) {
        this.name = Objects.requireNonNull(name, "name");
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.functions = List.copyOf(functions);
    }

    public String name() {
        return name;
    }

    public String plugin() {
        return plugin;
    }

    /** In registration order; unmodifiable. */
    public List<HostFunction> functions() {
        return functions;
    }

    @Override
    public String toString() {
        return name + " (" + functions.size() + " function(s), " + plugin + ")";
    }
}
