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
    // 0: a function of a module; 1: a method of the entities; 2: a function of a sub-object of a component; 3: a
    // function of a module written by its glue
    private final int receiver;

    /** @param plugin the namespace of the plugin that registered the function */
    public HostFunction(String module, String name, ScriptSignature signature, IHostFunction body, String plugin) {
        this(module, name, signature, body, plugin, 0);
    }

    private HostFunction(String module, String name, ScriptSignature signature, IHostFunction body, String plugin,
                         int receiver) {
        this.module = Objects.requireNonNull(module, "module");
        this.name = Objects.requireNonNull(name, "name");
        this.signature = Objects.requireNonNull(signature, "signature");
        this.body = Objects.requireNonNull(body, "body");
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.receiver = receiver;
    }

    /**
     * A method of the entities ({@code self:name(...)}): the script gives {@code self} first, an entity the body
     * reads by {@link IHostCall#receiver()}; the arguments of the signature come after it, read from 0.
     *
     * @param plugin the namespace of the plugin that registered the method
     */
    public static HostFunction Method(String name, ScriptSignature signature, IHostFunction body, String plugin) {
        return new HostFunction("self", name, signature, body, plugin, 1);
    }

    /**
     * A function of the sub-object of a component ({@code self.sprite:setVisible(false)}): the script gives the
     * sub-object first, a component the body reads by {@link IHostCall#receiver()}; the arguments of the signature
     * come after it, read from 0.
     *
     * @param component the name of the sub-object ({@code sprite})
     * @param plugin    the namespace of the plugin that registered the function
     */
    public static HostFunction ComponentMethod(String component, String name, ScriptSignature signature,
                                               IHostFunction body, String plugin) {
        return new HostFunction(component, name, signature, body, plugin, 2);
    }

    /**
     * A function of a module written in Lua by the glue of its module ({@link ModuleGlue}): its signature documents
     * it (it may take tables and functions of the script, return a table); Java never runs it.
     *
     * @param plugin the namespace of the plugin that registered the function
     */
    public static HostFunction Scripted(String module, String name, ScriptSignature signature, String plugin) {
        return new HostFunction(module, name, signature, call -> {
            throw new IllegalStateException(module + "." + name + " is written by the glue of its module");
        }, plugin, 3);
    }

    /** A method of the entities ({@link #Method}) or of a component ({@link #ComponentMethod}): self first. */
    public boolean isMethod() {
        return receiver == 1 || receiver == 2;
    }

    /** A function written in Lua by the glue of its module ({@link #Scripted}). */
    public boolean isScripted() {
        return receiver == 3;
    }

    /** A function of the sub-object of a component ({@link #ComponentMethod}). */
    public boolean isComponentMethod() {
        return receiver == 2;
    }

    public String module() {
        return module;
    }

    public String name() {
        return name;
    }

    /**
     * {@code module.name}, {@code self:name} for a method, {@code self.sprite:name} for a function of a component,
     * as a script writes it.
     */
    public String qualifiedName() {
        if (receiver == 1)
            return "self:" + name;
        if (receiver == 2)
            return "self." + module + ":" + name;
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
