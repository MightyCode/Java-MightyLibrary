package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.scripting.ScriptFields;

import java.util.Objects;

/**
 * A component a script of an entity can declare under a name of its {@code components} ({@code body}), with its
 * fields and the reader that makes it, declared in the registry ({@code registry.scripting().declarable(...)}).
 */
public final class ScriptDeclarable {
    private final String name;
    private final ScriptFields fields;
    private final IDeclarationReader reader;
    private final String plugin;

    /** @param plugin the namespace of the plugin that registered it */
    public ScriptDeclarable(String name, ScriptFields fields, IDeclarationReader reader, String plugin) {
        this.name = Objects.requireNonNull(name, "name");
        this.fields = Objects.requireNonNull(fields, "fields");
        this.reader = Objects.requireNonNull(reader, "reader");
        this.plugin = Objects.requireNonNull(plugin, "plugin");
    }

    /** The key in {@code components}. */
    public String name() {
        return name;
    }

    public ScriptFields fields() {
        return fields;
    }

    public IDeclarationReader reader() {
        return reader;
    }

    public String plugin() {
        return plugin;
    }

    @Override
    public String toString() {
        return name + " " + fields;
    }
}
