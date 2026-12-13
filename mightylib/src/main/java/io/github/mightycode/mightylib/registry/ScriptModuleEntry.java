package io.github.mightycode.mightylib.registry;

import io.github.mightycode.mightylib.scripting.HostFunction;

// A module of script functions while the plugins register: its owner and its functions by name
final class ScriptModuleEntry {
    final String name;
    final String plugin;
    final Entries<String, HostFunction> functions;

    ScriptModuleEntry(String name, String plugin) {
        this.name = name;
        this.plugin = plugin;
        functions = new Entries<>("Script function", function -> name + "." + function);
    }
}
