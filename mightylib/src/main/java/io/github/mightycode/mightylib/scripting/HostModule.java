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
    private final ModuleGlue glue;

    /** @param plugin the namespace of the plugin that registered the module */
    public HostModule(String name, String plugin, List<HostFunction> functions) {
        this(name, plugin, functions, null);
    }

    /**
     * @param plugin the namespace of the plugin that registered the module
     * @param glue   the part written in Lua, which writes its functions {@link HostFunction#isScripted()}; null for
     *               none
     */
    public HostModule(String name, String plugin, List<HostFunction> functions, ModuleGlue glue) {
        this.name = Objects.requireNonNull(name, "name");
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.functions = List.copyOf(functions);
        this.glue = glue;
    }

    /** The part of the module written in Lua, {@code null} for none. */
    public ModuleGlue glue() {
        return glue;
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
