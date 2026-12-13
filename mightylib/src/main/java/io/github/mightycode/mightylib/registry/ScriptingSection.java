package io.github.mightycode.mightylib.registry;

import io.github.mightycode.mightylib.scripting.HostFunction;
import io.github.mightycode.mightylib.scripting.IHostFunction;
import io.github.mightycode.mightylib.scripting.ScriptSignature;

import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The functions of Java a plugin gives to the scripts (EngineRegistry.scripting), by module: a function registered
 * as {@code play} in the module {@code sound} is called {@code sound.play(...)} by every script. The name of a module
 * is a global name of the scripts, so no namespace: two plugins cannot share one. Read once by the script service
 * when it starts: nothing is registered afterwards.
 *
 * <pre>{@code
 * registry.scripting().module("stone")
 *         .function("holder", ScriptSignature.of("The name of who holds the stone")
 *                 .returnsOptional("name", EScriptType.STRING), call -> call.result(stone.holderName()));
 * }</pre>
 */
public final class ScriptingSection {
    private static final Pattern NAME = Pattern.compile("[a-z][a-zA-Z0-9_]*");
    // The words of Lua: sound.end(...) cannot be written
    private static final Set<String> WORDS = Set.of(
            "and", "break", "do", "else", "elseif", "end", "false", "for", "function", "goto", "if", "in", "local",
            "nil", "not", "or", "repeat", "return", "then", "true", "until", "while");
    // Every global name of a script or of the Lua libraries: never the name of a module, so that a script reads the
    // same whatever the plugins are
    private static final Set<String> GLOBALS = Set.of(
            "assert", "collectgarbage", "dofile", "error", "getmetatable", "ipairs", "load", "loadfile", "loadstring",
            "next", "pairs", "pcall", "print", "rawequal", "rawget", "rawlen", "rawset", "require", "select",
            "setmetatable", "tonumber", "tostring", "type", "warn", "xpcall",
            "coroutine", "debug", "io", "java", "math", "os", "package", "string", "table", "utf8", "self");

    private final Registrations registrations;
    private final EngineRegistry registry;

    ScriptingSection(Registrations registrations, EngineRegistry registry) {
        this.registrations = registrations;
        this.registry = registry;
    }

    /** The functions of one module, as the plugin that owns it registers them. */
    public final class Module {
        private final ScriptModuleEntry entry;

        private Module(ScriptModuleEntry entry) {
            this.entry = entry;
        }

        /**
         * @param name the name of the function in the module: a lower case letter, then letters, digits and '_'
         * @throws IllegalArgumentException for a name that is refused or a word of the script language
         * @throws IllegalStateException    if the module already has a function of this name
         */
        public Module function(String name, ScriptSignature signature, IHostFunction body) {
            registrations.checkOpen();
            entry.functions.register(registry.namespace(), CheckName(name, "function"),
                    new HostFunction(entry.name, name, signature, body, registry.namespace()));
            return this;
        }
    }

    /**
     * The module of this name, created at the first call: the same plugin may call it again to add functions.
     *
     * @param name a lower case letter, then letters, digits and '_'
     * @throws IllegalArgumentException for a name that is refused or reserved (a word, a function or a library of
     *                                  the script language)
     * @throws IllegalStateException    if another plugin registered a module of this name: the message names both
     */
    public Module module(String name) {
        registrations.checkOpen();
        CheckName(name, "module");
        ScriptModuleEntry existing = registrations.scriptModules.get(name);
        if (existing != null && existing.plugin.equals(registry.namespace()))
            return new Module(existing);

        ScriptModuleEntry entry = new ScriptModuleEntry(name, registry.namespace());
        registrations.scriptModules.register(registry.namespace(), name, entry);
        return new Module(entry);
    }

    /**
     * Replaces the whole module of a previous plugin (the engine included) by a new one, empty.
     *
     * @throws IllegalStateException if no module has this name
     */
    public Module replaceModule(String name) {
        registrations.checkOpen();
        Objects.requireNonNull(name, "name");
        ScriptModuleEntry entry = new ScriptModuleEntry(name, registry.namespace());
        registrations.scriptModules.replace(registry.namespace(), name, entry);
        return new Module(entry);
    }

    /**
     * Replaces one function of the module of a previous plugin (the engine included): a mod that changes what a
     * function does. The new function states its own signature.
     *
     * @throws IllegalStateException if no module or no function has this name
     */
    public ScriptingSection replaceFunction(String module, String name, ScriptSignature signature,
                                            IHostFunction body) {
        registrations.checkOpen();
        Objects.requireNonNull(module, "module");
        Objects.requireNonNull(name, "name");
        ScriptModuleEntry entry = registrations.scriptModules.get(module);
        if (entry == null)
            throw new IllegalStateException("Script function " + module + "." + name + " can't be replaced by "
                    + registry.namespace() + ": no module " + module);

        entry.functions.replace(registry.namespace(), name,
                new HostFunction(module, name, signature, body, registry.namespace()));
        return this;
    }

    private static String CheckName(String name, String kind) {
        Objects.requireNonNull(name, "name");
        if (!NAME.matcher(name).matches())
            throw new IllegalArgumentException("The name of the script " + kind + " ->" + name
                    + "<- is refused: a lower case letter, then letters, digits and '_'");
        if (WORDS.contains(name) || ("module".equals(kind) && GLOBALS.contains(name)))
            throw new IllegalArgumentException("The name of the script " + kind + " ->" + name
                    + "<- is reserved by the script language");
        return name;
    }
}
