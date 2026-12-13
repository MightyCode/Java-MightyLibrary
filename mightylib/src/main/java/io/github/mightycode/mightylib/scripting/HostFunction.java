package io.github.mightycode.mightylib.scripting;

import java.util.Objects;

/**
 * A function of Java registered for the scripts ({@code registry.scripting()}): its module, its name, its signature
 * and its body. Read by the script service, which makes it callable as {@code module.name(...)}.
 */
public final class HostFunction {
    private final String module;
    private final String name;
    private final ScriptSignature signature;
    private final IHostFunction body;
    private final String plugin;

    /** @param plugin the namespace of the plugin that registered the function */
    public HostFunction(String module, String name, ScriptSignature signature, IHostFunction body, String plugin) {
        this.module = Objects.requireNonNull(module, "module");
        this.name = Objects.requireNonNull(name, "name");
        this.signature = Objects.requireNonNull(signature, "signature");
        this.body = Objects.requireNonNull(body, "body");
        this.plugin = Objects.requireNonNull(plugin, "plugin");
    }

    public String module() {
        return module;
    }

    public String name() {
        return name;
    }

    /** {@code module.name}, as a script writes it. */
    public String qualifiedName() {
        return module + "." + name;
    }

    public ScriptSignature signature() {
        return signature;
    }

    public IHostFunction body() {
        return body;
    }

    public String plugin() {
        return plugin;
    }

    @Override
    public String toString() {
        return qualifiedName() + signature;
    }
}
