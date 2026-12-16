package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.scripting.ScriptSignature;

import java.util.Objects;

/**
 * A function a script of an entity may define and the game calls ({@code onInteract}), declared in the registry
 * ({@code registry.scripting().callback(...)}), as the callbacks of the engine ({@code init}, {@code update}...):
 * the arguments of its signature come after {@code self}. A callback the script does not define costs nothing.
 */
public final class EntityCallback {
    private final String name;
    private final ScriptSignature signature;
    private final String plugin;

    /** @param plugin the namespace of the plugin that declared it */
    public EntityCallback(String name, ScriptSignature signature, String plugin) {
        this.name = Objects.requireNonNull(name, "name");
        this.signature = Objects.requireNonNull(signature, "signature");
        this.plugin = Objects.requireNonNull(plugin, "plugin");
    }

    public String name() {
        return name;
    }

    public ScriptSignature signature() {
        return signature;
    }

    public String plugin() {
        return plugin;
    }

    /** {@code onInteract(player: entity)} */
    @Override
    public String toString() {
        return name + signature;
    }
}
