package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityCallback;
import io.github.mightycode.mightylib.entities.EntityMethod;
import io.github.mightycode.mightylib.entities.EntityScriptApi;
import io.github.mightycode.mightylib.entities.ScriptDeclarable;
import io.github.mightycode.mightylib.entities.ScriptedComponent;
import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.HostFunction;
import io.github.mightycode.mightylib.scripting.HostModule;
import io.github.mightycode.mightylib.scripting.ScriptFields;
import io.github.mightycode.mightylib.scripting.ScriptSignature;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * What the scripts can call, as the plugins declared it (the registry frozen): the modules, the methods of the
 * entities by class, the components seen as sub-objects, the callbacks. The documentation is written from it: a text
 * (command lua api), JSON (lua api --json, the page of the manual) and the definitions of LuaLS (lua api --luals).
 */
public final class ScriptApi {
    /** The LuaLS class of every entity. */
    static final String ENTITY_CLASS = "mightylib.Entity";
    /** The LuaLS class of the table a script of an entity returns (its callbacks). */
    static final String SCRIPT_CLASS = "mightylib.EntityScript";
    // The table of the components a script declares
    static final String COMPONENTS_CLASS = "mightylib.Components";

    private final List<HostModule> modules;
    private final EntityScriptApi entities;

    public ScriptApi(List<HostModule> modules, EntityScriptApi entities) {
        this.modules = List.copyOf(modules);
        this.entities = Objects.requireNonNull(entities, "entities");
    }

    // JSON

    public JSONObject toJson() {
        JSONArray moduleArray = new JSONArray();
        for (HostModule module : modules) {
            JSONArray functions = new JSONArray();
            for (HostFunction function : module.functions())
                functions.put(Signature(function.name(), function.signature(), function.plugin()));
            moduleArray.put(new JSONObject().put("name", module.name()).put("plugin", module.plugin())
                    .put("functions", functions));
        }

        JSONArray methods = new JSONArray();
        for (EntityMethod method : entities.methods()) {
            methods.put(Signature(method.name(), method.signature(), method.plugin())
                    .put("class", Entity.class.equals(method.type()) ? "Entity" : method.type().getName())
                    .put("kind", method.isField() ? "field" : "method").put("glue", method.isDocOnly()));
        }

        JSONArray components = new JSONArray();
        for (ScriptedComponent component : entities.components()) {
            JSONArray functions = new JSONArray();
            for (ScriptedComponent.Function function : component.functions())
                functions.put(Signature(function.name(), function.signature(), function.plugin()));
            components.put(new JSONObject().put("name", component.name()).put("class", component.type().getName())
                    .put("plugin", component.plugin()).put("functions", functions));
        }

        JSONArray callbacks = new JSONArray();
        for (EntityCallback callback : entities.callbacks())
            callbacks.put(Signature(callback.name(), callback.signature(), callback.plugin()));

        JSONArray declarables = new JSONArray();
        for (ScriptDeclarable declarable : entities.declarables()) {
            JSONArray fields = new JSONArray();
            for (ScriptFields.Field field : declarable.fields().fields())
                fields.put(new JSONObject().put("name", field.name()).put("type", field.type().label())
                        .put("description", field.description()));
            declarables.put(new JSONObject().put("name", declarable.name()).put("plugin", declarable.plugin())
                    .put("description", declarable.fields().description()).put("fields", fields));
        }

        return new JSONObject().put("modules", moduleArray).put("methods", methods).put("components", components)
                .put("callbacks", callbacks).put("declarables", declarables);
    }

    private static JSONObject Signature(String name, ScriptSignature signature, String plugin) {
        return new JSONObject().put("name", name).put("description", signature.description()).put("plugin", plugin)
                .put("arguments", Parameters(signature.arguments())).put("results", Parameters(signature.results()))
                .put("signature", signature.toString());
    }

    private static JSONArray Parameters(List<ScriptSignature.Parameter> parameters) {
        JSONArray array = new JSONArray();
        for (ScriptSignature.Parameter parameter : parameters)
            array.put(new JSONObject().put("name", parameter.name()).put("type", parameter.type().label())
                    .put("optional", parameter.optional()));
        return array;
    }

    // Text

    /** One line per function, method, sub-object and callback, with its description. */
    public String text() {
        StringBuilder text = new StringBuilder();
        text.append("Modules:");
        for (HostModule module : modules) {
            for (HostFunction function : module.functions())
                Line(text, module.name() + "." + function.name() + function.signature(),
                        function.signature().description());
        }
        text.append("\nMethods of the entities (self:name):");
        for (EntityMethod method : entities.methods()) {
            String owner = Entity.class.equals(method.type()) ? "" : " [" + method.type().getSimpleName() + "]";
            if (method.isField())
                Line(text, "self." + method.name() + owner, method.signature().description());
            else
                Line(text, "self:" + method.name() + method.signature() + owner, method.signature().description());
        }
        text.append("\nComponents (self.name:function):");
        for (ScriptedComponent component : entities.components()) {
            for (ScriptedComponent.Function function : component.functions())
                Line(text, "self." + component.name() + ":" + function.name() + function.signature() + " ["
                        + component.type().getSimpleName() + "]", function.signature().description());
        }
        text.append("\nCallbacks (function Script:name):");
        for (EntityCallback callback : entities.callbacks())
            Line(text, callback.name() + callback.signature(), callback.signature().description());
        text.append("\nDeclared components (Script.components = { name = { field = value } }, or a function of "
                + "self.props that returns it):");
        for (ScriptDeclarable declarable : entities.declarables()) {
            Line(text, "components." + declarable.name(), declarable.fields().description());
            for (ScriptFields.Field field : declarable.fields().fields())
                Line(text, "  " + field.name() + "?: " + field.type().label(), field.description());
        }
        return text.toString();
    }

    private static void Line(StringBuilder text, String call, String description) {
        text.append("\n  ").append(call);
        if (!description.isEmpty())
            text.append("  -- ").append(description);
    }

    // LuaLS

    /** The type of a parameter for LuaLS. */
    static String LuaType(EScriptType type) {
        switch (type) {
            case NUMBER:
                return "number";
            case INTEGER:
                return "integer";
            case BOOLEAN:
                return "boolean";
            case STRING:
            case SYMBOL:
                return "string";
            case ENTITY:
                return ENTITY_CLASS;
            case ENTITIES:
                return ENTITY_CLASS + "[]";
            case TABLE:
                // A flat table of names to values
                return "table<string, number|string|boolean|" + ENTITY_CLASS + ">";
            case FUNCTION:
                return "function";
            default:
                return "any";
        }
    }

    // The LuaLS class of a class of entity with methods of its own: the namespace of the plugin of its first method
    private String classOf(Class<?> type) {
        if (Entity.class.equals(type))
            return ENTITY_CLASS;
        for (EntityMethod method : entities.methods()) {
            if (method.type().equals(type))
                return method.plugin() + "." + type.getSimpleName();
        }
        return ENTITY_CLASS;
    }

    // The nearest class above with methods, the entity at least
    private String parentOf(Class<?> type, List<Class<?>> declared) {
        for (Class<?> above = type.getSuperclass(); above != null; above = above.getSuperclass()) {
            if (declared.contains(above))
                return classOf(above);
        }
        return ENTITY_CLASS;
    }

    /**
     * The definitions of LuaLS ({@code ---@meta}): the entity and its methods, its components as optional fields,
     * a class per class of entity with methods of its own, the table of a script with its callbacks, the modules as
     * globals.
     */
    public String luals() {
        StringBuilder lua = new StringBuilder();
        lua.append("---@meta\n");
        lua.append("-- The API of the scripts of MightyLibrary, written by the command `lua api --luals` from what the ")
                .append("plugins declare: do not edit, write it again.\n\n");

        // The entity: its fields (glue and components), then its methods
        lua.append("---An entity of a world, as its script sees it (self)\n");
        lua.append("---@class ").append(ENTITY_CLASS).append('\n');
        for (EntityMethod method : entities.methods()) {
            if (method.isField() && Entity.class.equals(method.type()))
                lua.append("---@field ").append(method.name()).append(" table ").append(method.signature()
                        .description()).append('\n');
        }
        for (ScriptedComponent component : entities.components())
            lua.append("---@field ").append(component.name()).append("? ").append(ComponentClass(component))
                    .append(" The ").append(component.type().getSimpleName()).append(" of the entity, nil for none\n");
        lua.append("local Entity = {}\n");

        Map<Class<?>, List<EntityMethod>> byClass = new LinkedHashMap<>();
        for (EntityMethod method : entities.methods()) {
            if (!method.isField())
                byClass.computeIfAbsent(method.type(), type -> new ArrayList<>()).add(method);
        }
        List<Class<?>> declared = new ArrayList<>(byClass.keySet());
        for (EntityMethod method : byClass.getOrDefault(Entity.class, List.of()))
            Function(lua, "Entity:" + method.name(), method.signature());

        for (Map.Entry<Class<?>, List<EntityMethod>> entry : byClass.entrySet()) {
            if (Entity.class.equals(entry.getKey()))
                continue;
            String local = entry.getKey().getSimpleName();
            lua.append("\n---@class ").append(classOf(entry.getKey())).append(" : ")
                    .append(parentOf(entry.getKey(), declared)).append('\n');
            lua.append("local ").append(local).append(" = {}\n");
            for (EntityMethod method : entry.getValue())
                Function(lua, local + ":" + method.name(), method.signature());
        }

        for (ScriptedComponent component : entities.components()) {
            String local = "Component_" + component.name();
            lua.append("\n---The sub-object ").append(component.name()).append(" (").append(component.type()
                    .getSimpleName()).append(")\n");
            lua.append("---@class ").append(ComponentClass(component)).append('\n');
            lua.append("local ").append(local).append(" = {}\n");
            for (ScriptedComponent.Function function : component.functions())
                Function(lua, local + ":" + function.name(), function.signature());
        }

        // The callbacks a script may define
        lua.append("\n---The table a script of an entity returns: its callbacks\n");
        lua.append("---@class ").append(SCRIPT_CLASS).append('\n');
        for (EntityCallback callback : entities.callbacks()) {
            lua.append("---@field ").append(callback.name()).append("? fun(self: ").append(ENTITY_CLASS);
            for (ScriptSignature.Parameter parameter : callback.signature().arguments())
                lua.append(", ").append(parameter.name()).append(": ").append(LuaType(parameter.type()))
                        .append(parameter.optional() ? "?" : "");
            lua.append(')');
            if (!callback.signature().results().isEmpty()) {
                lua.append(": ");
                List<ScriptSignature.Parameter> results = callback.signature().results();
                for (int index = 0; index < results.size(); ++index)
                    lua.append(index > 0 ? ", " : "").append(LuaType(results.get(index).type()));
            }
            lua.append(' ').append(callback.signature().description()).append('\n');
        }
        lua.append("---@field components? ").append(COMPONENTS_CLASS).append("|fun(props: table): ")
                .append(COMPONENTS_CLASS).append(" The components of its entities, made before init\n");

        // The components a script declares
        lua.append("\n---The components a script declares for its entities\n");
        lua.append("---@class ").append(COMPONENTS_CLASS).append('\n');
        for (ScriptDeclarable declarable : entities.declarables())
            lua.append("---@field ").append(declarable.name()).append("? ").append(DeclarableClass(declarable))
                    .append(' ').append(declarable.fields().description()).append('\n');
        for (ScriptDeclarable declarable : entities.declarables()) {
            lua.append("\n---@class ").append(DeclarableClass(declarable)).append('\n');
            for (ScriptFields.Field field : declarable.fields().fields())
                lua.append("---@field ").append(field.name()).append("? ").append(field.type().label()).append(' ')
                        .append(field.description()).append('\n');
        }

        for (HostModule module : modules) {
            lua.append("\n---@class mightylib.module.").append(module.name()).append('\n');
            lua.append(module.name()).append(" = {}\n");
            for (HostFunction function : module.functions())
                Function(lua, module.name() + "." + function.name(), function.signature());
        }
        return lua.toString();
    }

    private static String DeclarableClass(ScriptDeclarable declarable) {
        return declarable.plugin() + ".declare." + declarable.name();
    }

    private static String ComponentClass(ScriptedComponent component) {
        return component.plugin() + "." + component.name();
    }

    // ---Description, ---@param, ---@return, then an empty function
    private static void Function(StringBuilder lua, String name, ScriptSignature signature) {
        lua.append('\n');
        if (!signature.description().isEmpty())
            lua.append("---").append(signature.description()).append('\n');
        for (ScriptSignature.Parameter parameter : signature.arguments())
            lua.append("---@param ").append(parameter.name()).append(parameter.optional() ? "? " : " ")
                    .append(LuaType(parameter.type())).append('\n');
        for (ScriptSignature.Parameter result : signature.results())
            lua.append("---@return ").append(LuaType(result.type())).append(result.optional() ? "? " : " ")
                    .append(result.name()).append('\n');
        lua.append("function ").append(name).append('(');
        List<ScriptSignature.Parameter> arguments = signature.arguments();
        for (int index = 0; index < arguments.size(); ++index)
            lua.append(index > 0 ? ", " : "").append(arguments.get(index).name());
        lua.append(") end\n");
    }
}
