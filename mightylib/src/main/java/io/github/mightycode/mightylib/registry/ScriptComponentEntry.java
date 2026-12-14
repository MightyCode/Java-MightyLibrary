package io.github.mightycode.mightylib.registry;

import io.github.mightycode.mightylib.entities.EntityComponent;
import io.github.mightycode.mightylib.entities.ScriptedComponent;

// A class of component seen by the scripts while the plugins register: its owner and its functions by name
final class ScriptComponentEntry {
    final Class<? extends EntityComponent> type;
    final String name;
    final String plugin;
    final Entries<String, ScriptedComponent.Function> functions;

    ScriptComponentEntry(Class<? extends EntityComponent> type, String name, String plugin) {
        this.type = type;
        this.name = name;
        this.plugin = plugin;
        functions = new Entries<>("Function of the component", function -> name + ":" + function);
    }
}
