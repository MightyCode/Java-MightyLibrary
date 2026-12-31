package io.github.mightycode.mightylib.registry;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityCallback;
import io.github.mightycode.mightylib.entities.EntityComponent;
import io.github.mightycode.mightylib.entities.EntityMethod;
import io.github.mightycode.mightylib.entities.IComponentFunction;
import io.github.mightycode.mightylib.entities.IDeclarationReader;
import io.github.mightycode.mightylib.entities.IEntityMethod;
import io.github.mightycode.mightylib.entities.ScriptDeclarable;
import io.github.mightycode.mightylib.entities.ScriptedComponent;
import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.HostFunction;
import io.github.mightycode.mightylib.scripting.IHostFunction;
import io.github.mightycode.mightylib.scripting.ModuleGlue;
import io.github.mightycode.mightylib.scripting.ScriptFields;
import io.github.mightycode.mightylib.scripting.ScriptSignature;

import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * What a plugin gives to the scripts (EngineRegistry.scripting), as the engine does for its own: the functions of
 * Java by module ({@code sound.play(...)}), the methods of the entities by class ({@code self:takeKey()}) and the
 * callbacks a script of an entity may define ({@code onInteract}), the components seen as sub-objects of {@code self}
 * ({@code self.sprite:setVisible(false)}), the components a script declares in its {@code components}
 * ({@code Thief.components = { body = { categories = {"enemy"} } }}). A name is a name of the scripts, so no namespace:
 * two plugins cannot share one. Read once when the scripts start: nothing is registered afterwards.
 *
 * <pre>{@code
 * registry.scripting().module("key")
 *         .function("holder", ScriptSignature.of("The name of who holds the key")
 *                 .returnsOptional("name", EScriptType.STRING), call -> call.result(key.holderName()));
 * registry.scripting().entityMethod(Player.class, "takeKey", ScriptSignature.of("Takes the key")
 *         .returns("taken", EScriptType.BOOLEAN), (player, call) -> call.result(player.takeKey()));
 * registry.scripting().callback("onInteract", ScriptSignature.of("Someone interacts with the entity")
 *         .argument("who", EScriptType.ENTITY));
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
            CheckTypes(signature, "The script function " + entry.name + "." + name);
            entry.functions.register(registry.namespace(), CheckName(name, "function"),
                    new HostFunction(entry.name, name, signature, body, registry.namespace()));
            return this;
        }

        /**
         * Declares a function of the module written in Lua by its glue ({@link #glue}): one that takes tables or
         * functions of the script ({@link EScriptType#FUNCTION}) or returns a table. Its signature documents it (the
         * API, the definitions of LuaLS); the glue writes it.
         *
         * @throws IllegalArgumentException for a name that is refused or a word of the script language
         * @throws IllegalStateException    if the module already has a function of this name
         */
        public Module scriptFunction(String name, ScriptSignature signature) {
            registrations.checkOpen();
            Objects.requireNonNull(signature, "signature");
            entry.functions.register(registry.namespace(), CheckName(name, "function"),
                    HostFunction.Scripted(entry.name, name, signature, registry.namespace()));
            return this;
        }

        /**
         * Gives the part of the module written in Lua, which writes its functions {@link #scriptFunction}: run once by
         * the script service of each engine, before any script.
         *
         * @throws IllegalStateException if the module already has a glue
         */
        public Module glue(ModuleGlue glue) {
            registrations.checkOpen();
            Objects.requireNonNull(glue, "glue");
            if (entry.glue != null)
                throw new IllegalStateException("The module " + entry.name + " already has the glue "
                        + entry.glue.file());
            entry.glue = glue;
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
        CheckTypes(signature, "The script function " + module + "." + name);

        entry.functions.replace(registry.namespace(), name,
                new HostFunction(module, name, signature, body, registry.namespace()));
        return this;
    }

    // Methods of the entities

    /**
     * A method of the tables of the entities of this class and of its subclasses ({@code Entity.class}: all of
     * them), called {@code self:name(...)}: its body receives the entity, already of this class, and the call (the
     * arguments after {@code self}). A field of a script that has this name is refused (the script is disabled).
     *
     * @param name a lower case letter, then letters, digits and '_'
     * @throws IllegalArgumentException for a name that is refused, or a signature that takes {@code VALUE}
     * @throws IllegalStateException    if a method, a field or a callback of the entities has this name, of any
     *                                  class: the message names both plugins
     */
    public <E extends Entity> ScriptingSection entityMethod(Class<E> type, String name, ScriptSignature signature,
                                                            IEntityMethod<? super E> body) {
        Objects.requireNonNull(body, "body");
        return addMethod(new EntityMethod(type, CheckName(name, "method"), signature, body, false,
                registry.namespace()), true);
    }

    /**
     * Replaces the method of a previous plugin (the engine included): a mod that changes what a method does, or the
     * class that has it.
     *
     * @throws IllegalStateException if no method has this name
     */
    public <E extends Entity> ScriptingSection replaceEntityMethod(Class<E> type, String name,
                                                                   ScriptSignature signature,
                                                                   IEntityMethod<? super E> body) {
        registrations.checkOpen();
        Objects.requireNonNull(body, "body");
        CheckTypes(signature, "The method " + name + " of the entities");
        EntityMethod existing = registrations.entityMethods.get(name);
        if (existing != null && existing.isDocOnly())
            throw new IllegalStateException("The " + (existing.isField() ? "field " : "method ") + name + " of the "
                    + "entities is made by the glue of the engine: " + registry.namespace() + " can't replace it");
        registrations.entityMethods.replace(registry.namespace(), name,
                new EntityMethod(type, name, signature, body, false, registry.namespace()));
        return this;
    }

    /**
     * A method a glue of the engine makes itself (in Lua): declared for the documentation and for its name, which
     * no other method, callback or field of a script takes. A game has no use for it.
     */
    public ScriptingSection docOnlyMethod(Class<? extends Entity> type, String name, ScriptSignature signature) {
        return addMethod(new EntityMethod(type, CheckName(name, "method"), signature, null, false,
                registry.namespace()), false);
    }

    /**
     * A field a glue of the engine makes itself ({@code self.props}): declared for the documentation and for its
     * name. A game has no use for it.
     */
    public ScriptingSection docOnlyField(Class<? extends Entity> type, String name, String description) {
        return addMethod(new EntityMethod(type, CheckName(name, "field"), ScriptSignature.of(description), null,
                true, registry.namespace()), false);
    }

    private ScriptingSection addMethod(EntityMethod method, boolean checked) {
        registrations.checkOpen();
        if (checked)
            CheckTypes(method.signature(), "The method " + method.name() + " of the entities");
        EntityCallback callback = registrations.entityCallbacks.get(method.name());
        if (callback != null)
            throw new IllegalStateException("The method " + method.name() + " of the entities of "
                    + registry.namespace() + " has the name of a callback of " + callback.plugin());
        checkNoComponent(method.name(), "method");
        registrations.entityMethods.register(registry.namespace(), method.name(), method);
        return this;
    }

    // Callbacks

    /** The most callbacks: one bit each in the mask of the callbacks a script defines. */
    public static final int MAX_CALLBACKS = 64;

    /**
     * A function a script of an entity may define, which the game calls ({@code ScriptComponent.call(name)}) or the
     * engine does ({@code init}, {@code update}...): the arguments of the signature come after {@code self}, its
     * results are what the caller reads. A function of a script named {@code on} and an upper case letter that is
     * not a callback is reported (a warning at its line).
     *
     * @param name a lower case letter, then letters, digits and '_'
     * @throws IllegalArgumentException for a name that is refused, or an argument of type TABLE (a call of the game
     *                                  passes none)
     * @throws IllegalStateException    if a callback or a method of the entities has this name (the message names
     *                                  both plugins), or beyond {@link #MAX_CALLBACKS}
     */
    public ScriptingSection callback(String name, ScriptSignature signature) {
        registrations.checkOpen();
        Objects.requireNonNull(signature, "signature");
        for (ScriptSignature.Parameter parameter : signature.arguments()) {
            if (parameter.type() == EScriptType.TABLE)
                throw new IllegalArgumentException("The callback " + name + " takes the argument " + parameter.name()
                        + " of type TABLE: an argument of a function of Java only, a call of the game passes none");
        }
        EntityCallback callback = new EntityCallback(CheckName(name, "callback"), signature, registry.namespace());
        EntityMethod method = registrations.entityMethods.get(name);
        if (method != null)
            throw new IllegalStateException("The callback " + name + " of " + registry.namespace()
                    + " has the name of a method of the entities of " + method.plugin());
        checkNoComponent(name, "callback");
        if (registrations.entityCallbacks.get(name) == null
                && registrations.entityCallbacks.values().size() >= MAX_CALLBACKS)
            throw new IllegalStateException("The callback " + name + " of " + registry.namespace() + " is one too "
                    + "many: " + MAX_CALLBACKS + " at most");
        registrations.entityCallbacks.register(registry.namespace(), name, callback);
        return this;
    }

    /**
     * Replaces the declaration of a callback of a previous plugin (the engine included): its signature.
     *
     * @throws IllegalStateException if no callback has this name
     */
    public ScriptingSection replaceCallback(String name, ScriptSignature signature) {
        registrations.checkOpen();
        registrations.entityCallbacks.replace(registry.namespace(), name,
                new EntityCallback(name, signature, registry.namespace()));
        return this;
    }

    private void checkNoComponent(String name, String kind) {
        ScriptComponentEntry component = registrations.scriptComponents.get(name);
        if (component != null)
            throw new IllegalStateException("The " + kind + " " + name + " of " + registry.namespace() + " has the "
                    + "name of the component " + name + " of " + component.plugin);
    }

    // Components

    /** The functions of the sub-object of a class of component, as the plugin that declared it registers them. */
    public final class Component<C extends EntityComponent> {
        private final ScriptComponentEntry entry;

        private Component(ScriptComponentEntry entry) {
            this.entry = entry;
        }

        /**
         * A function of the sub-object ({@code self.sprite:setVisible(false)}): its body receives the component,
         * already of this class, and the call (the arguments after the sub-object).
         *
         * @param name a lower case letter, then letters, digits and '_'
         * @throws IllegalArgumentException for a name that is refused, or a signature that takes {@code VALUE}
         * @throws IllegalStateException    if the sub-object already has a function of this name
         */
        public Component<C> function(String name, ScriptSignature signature, IComponentFunction<? super C> body) {
            registrations.checkOpen();
            Objects.requireNonNull(body, "body");
            CheckTypes(signature, "The function " + entry.name + ":" + name);
            entry.functions.register(registry.namespace(), CheckName(name, "function"),
                    new ScriptedComponent.Function(name, signature, body, registry.namespace()));
            return this;
        }
    }

    /**
     * The components of this class and of its subclasses, seen by the scripts as the sub-object {@code self.<name>}
     * ({@code nil} on an entity without one); created at the first call, the same plugin may call it again to add
     * functions. A second component of the same name on an entity is not seen, unless it has its own
     * ({@link EntityComponent#setScriptName}). No field of a script can have the name.
     *
     * @param name a lower case letter, then letters, digits and '_'
     * @throws IllegalArgumentException for a name that is refused
     * @throws IllegalStateException    if another plugin declared this name, or this class under another name, or a
     *                                  method or a callback of the entities has it
     */
    public <C extends EntityComponent> Component<C> component(Class<C> type, String name) {
        registrations.checkOpen();
        Objects.requireNonNull(type, "type");
        CheckName(name, "component");
        ScriptComponentEntry existing = registrations.scriptComponents.get(name);
        if (existing != null && existing.plugin.equals(registry.namespace()) && existing.type == type)
            return new Component<>(existing);
        for (ScriptComponentEntry other : registrations.scriptComponents.values()) {
            if (other.type == type && !other.name.equals(name))
                throw new IllegalStateException("The component " + type.getSimpleName() + " of "
                        + registry.namespace() + " is already seen as " + other.name + " (" + other.plugin + ")");
        }
        checkNoMember(name);
        ScriptComponentEntry entry = new ScriptComponentEntry(type, name, registry.namespace());
        registrations.scriptComponents.register(registry.namespace(), name, entry);
        return new Component<>(entry);
    }

    /**
     * Replaces the sub-object of a previous plugin (the engine included) by a new one, empty, maybe of another
     * class.
     *
     * @throws IllegalStateException if no component has this name
     */
    public <C extends EntityComponent> Component<C> replaceComponent(Class<C> type, String name) {
        registrations.checkOpen();
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(name, "name");
        ScriptComponentEntry entry = new ScriptComponentEntry(type, name, registry.namespace());
        registrations.scriptComponents.replace(registry.namespace(), name, entry);
        return new Component<>(entry);
    }

    /**
     * Replaces one function of the sub-object of a previous plugin (the engine included); its body receives the
     * component as the class of the sub-object.
     *
     * @throws IllegalStateException if no component or no function has this name
     */
    public ScriptingSection replaceComponentFunction(String component, String name, ScriptSignature signature,
                                                     IComponentFunction<EntityComponent> body) {
        registrations.checkOpen();
        Objects.requireNonNull(body, "body");
        ScriptComponentEntry entry = registrations.scriptComponents.get(component);
        if (entry == null)
            throw new IllegalStateException("The function " + component + ":" + name + " can't be replaced by "
                    + registry.namespace() + ": no component " + component);
        CheckTypes(signature, "The function " + component + ":" + name);
        entry.functions.replace(registry.namespace(), name,
                new ScriptedComponent.Function(name, signature, body, registry.namespace()));
        return this;
    }

    private void checkNoMember(String name) {
        EntityMethod method = registrations.entityMethods.get(name);
        if (method != null)
            throw new IllegalStateException("The component " + name + " of " + registry.namespace() + " has the "
                    + "name of a method of the entities of " + method.plugin());
        EntityCallback callback = registrations.entityCallbacks.get(name);
        if (callback != null)
            throw new IllegalStateException("The component " + name + " of " + registry.namespace() + " has the "
                    + "name of a callback of " + callback.plugin());
    }

    // Declarations

    /**
     * A component a script of an entity declares under this name in its {@code components}: a table of these
     * fields, or a function of {@code self.props} that returns the tables. The fields are checked (their names and
     * types) before the reader makes the component, when the entity enters its world and before the {@code init} of
     * its script; the engine adds it. A key of {@code components} that no plugin declared, a field of another type,
     * or a component the entity already has under this name (a sub-object of this name) is an error of the script.
     *
     * @param name a lower case letter, then letters, digits and '_'
     * @throws IllegalArgumentException for a name that is refused
     * @throws IllegalStateException    if a plugin already declared this name: the message names both
     */
    public ScriptingSection declarable(String name, ScriptFields fields, IDeclarationReader reader) {
        registrations.checkOpen();
        registrations.scriptDeclarables.register(registry.namespace(), CheckName(name, "declarable"),
                new ScriptDeclarable(name, fields, reader, registry.namespace()));
        return this;
    }

    /**
     * Replaces the declarable of a previous plugin (the engine included): its fields and its reader, with what that
     * reader kept of a component through a reload ({@link IDeclarationReader#keep}).
     *
     * @throws IllegalStateException if no declarable has this name
     */
    public ScriptingSection replaceDeclarable(String name, ScriptFields fields, IDeclarationReader reader) {
        registrations.checkOpen();
        Objects.requireNonNull(name, "name");
        registrations.scriptDeclarables.replace(registry.namespace(), name,
                new ScriptDeclarable(name, fields, reader, registry.namespace()));
        return this;
    }

    // VALUE is declared by the callbacks and the glue of the engine only: a function of Java does not take it yet;
    // TABLE is an argument only
    private static void CheckTypes(ScriptSignature signature, String what) {
        Objects.requireNonNull(signature, "signature");
        for (ScriptSignature.Parameter parameter : signature.arguments()) {
            if (parameter.type() == EScriptType.VALUE || parameter.type() == EScriptType.FUNCTION)
                throw new IllegalArgumentException(what + " takes the argument " + parameter.name() + " of type "
                        + parameter.type() + ": a function of Java does not take it");
        }
        for (ScriptSignature.Parameter parameter : signature.results()) {
            if (parameter.type() == EScriptType.VALUE || parameter.type() == EScriptType.FUNCTION)
                throw new IllegalArgumentException(what + " returns " + parameter.name() + " of type "
                        + parameter.type() + ": a function of Java does not return it");
            if (parameter.type() == EScriptType.TABLE)
                throw new IllegalArgumentException(what + " returns " + parameter.name() + " of type TABLE: an "
                        + "argument only");
        }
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
