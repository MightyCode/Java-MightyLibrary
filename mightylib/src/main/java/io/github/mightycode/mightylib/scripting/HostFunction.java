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
    private final boolean method;

    /** @param plugin the namespace of the plugin that registered the function */
    public HostFunction(String module, String name, ScriptSignature signature, IHostFunction body, String plugin) {
        this(module, name, signature, body, plugin, false);
    }

    private HostFunction(String module, String name, ScriptSignature signature, IHostFunction body, String plugin,
                         boolean method) {
        this.module = Objects.requireNonNull(module, "module");
        this.name = Objects.requireNonNull(name, "name");
        this.signature = Objects.requireNonNull(signature, "signature");
        this.body = Objects.requireNonNull(body, "body");
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.method = method;
    }

    /**
     * A method of the entities ({@code self:name(...)}): the script gives {@code self} first, an entity the body
     * reads by {@link IHostCall#receiver()}; the arguments of the signature come after it, read from 0.
     *
     * @param plugin the namespace of the plugin that registered the method
     */
    public static HostFunction Method(String name, ScriptSignature signature, IHostFunction body, String plugin) {
        return new HostFunction("self", name, signature, body, plugin, true);
    }

    /** A method of the entities ({@link #Method}), not a function of a module. */
    public boolean isMethod() {
        return method;
    }

    public String module() {
        return module;
    }

    public String name() {
        return name;
    }

    /** {@code module.name}, or {@code self:name} for a method, as a script writes it. */
    public String qualifiedName() {
        return method ? "self:" + name : module + "." + name;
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
