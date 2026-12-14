package io.github.mightycode.mightylib.scripting.internal;

import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.HostFunction;
import io.github.mightycode.mightylib.scripting.ScriptSignature;

import java.util.List;

/**
 * The Lua side of a function of Java that takes names (SYMBOL), entities (ENTITY, ENTITIES) or flat tables (TABLE):
 * a Lua function written from the signature, that replaces each name by its integer, each entity by its handle and
 * each table by its triples before it calls the function of Java, and each handle the function returns by the table
 * of its entity.
 *
 * Only these are handled in Lua: the integer of a name already met (the handle of an entity) is one read of a Lua
 * table, where Java would read the string through JNI (a new String) and look it up. The other types are checked in
 * Java, one JNI call per argument: measured cheaper than a call of math.type or type from Lua (ScriptCallBenchTest).
 * A function without them has no Lua function at all: the scripts call the function of Java directly.
 */
final class LuaBindings {
    private LuaBindings() {}

    /**
     * The source of a chunk that receives the function of Java and the helpers of the prelude (kernel.bind) and
     * returns the function the scripts call, which gives the function of Java one value per declared argument (nil
     * for an optional one left out). Null for a function that converts nothing; never for a method of the
     * entities, whose Lua function gives the handle of self first.
     */
    static String WrapperSource(HostFunction function) {
        List<ScriptSignature.Parameter> arguments = function.signature().arguments();
        List<ScriptSignature.Parameter> results = function.signature().results();
        boolean convertsArguments = false;
        for (ScriptSignature.Parameter parameter : arguments)
            convertsArguments |= Converted(parameter.type());
        boolean convertsResults = false;
        for (ScriptSignature.Parameter parameter : results)
            convertsResults |= Converted(parameter.type());
        boolean method = function.isMethod();
        if (!convertsArguments && !convertsResults && !method)
            return null;

        String quoted = "\"" + function.qualifiedName() + "\"";
        StringBuilder source = new StringBuilder(512);
        source.append("local fn, symbols, symbol, kit = ...\n");
        source.append("local handles, entity, entity_result, out_table, entity_results, receiver = kit.handles, ")
                .append("kit.entity, kit.entity_result, kit.out_table, kit.entity_results, kit.receiver\n");
        source.append("local flat_table = kit.flat_table\n");
        if (function.isComponentMethod())
            source.append("local component_handles, component_receiver = kit.component_handles, ")
                    .append("kit.component_receiver\n");
        source.append("return function(");
        if (method)
            source.append(arguments.isEmpty() ? "self" : "self, ");
        for (int index = 1; index <= arguments.size(); ++index)
            source.append(index > 1 ? ", a" : "a").append(index);
        source.append(")\n");

        // The table out of a result ENTITIES: the one the script gives, else a new one
        for (int index = 1; index <= arguments.size(); ++index) {
            if (arguments.get(index - 1).type() == EScriptType.ENTITIES)
                source.append("local out = out_table(").append(quoted).append(", ").append(index).append(", a")
                        .append(index).append(")\n");
        }

        if (convertsResults) {
            source.append("local ");
            for (int index = 1; index <= results.size(); ++index)
                source.append(index > 1 ? ", r" : "r").append(index);
            source.append(" = fn(");
        } else {
            source.append("return fn(");
        }

        // The handle of self is one read of a table; a call with '.' or a table that is not an entity is refused
        if (function.isComponentMethod())
            source.append("component_handles[self] or component_receiver(").append(quoted).append(", self)")
                    .append(arguments.isEmpty() ? "" : ", ");
        else if (method)
            source.append("handles[self] or receiver(").append(quoted).append(", self)")
                    .append(arguments.isEmpty() ? "" : ", ");
        for (int index = 1; index <= arguments.size(); ++index) {
            ScriptSignature.Parameter parameter = arguments.get(index - 1);
            String value = "a" + index;
            if (index > 1)
                source.append(", ");
            String known;
            switch (parameter.type()) {
                case SYMBOL:
                    // The integer of a name already met is one read of a table; the first meet asks Java, and what
                    // is not a string is refused there
                    known = "symbols[" + value + "] or symbol(" + quoted + ", " + index + ", \"" + parameter.name()
                            + "\", \"" + Expected(parameter) + "\", " + value + ")";
                    break;
                case ENTITY:
                    // The handle of an entity is one read of a table; what is not the table of an entity in its
                    // world is refused by the helper
                    known = "handles[" + value + "] or entity(" + quoted + ", " + index + ", \"" + parameter.name()
                            + "\", \"" + Expected(parameter) + "\", " + value + ")";
                    break;
                case ENTITIES:
                    source.append("out");
                    continue;
                case TABLE:
                    // A copy the function of Java reads as triples (name, kind, value), an entity as its handle;
                    // what is not a flat table is refused by the helper
                    known = "flat_table(" + quoted + ", " + index + ", \"" + parameter.name() + "\", \""
                            + Expected(parameter) + "\", " + value + ")";
                    break;
                default:
                    source.append(value);
                    continue;
            }
            if (parameter.optional())
                source.append(value).append(" ~= nil and (").append(known).append(") or nil");
            else
                source.append(known);
        }
        source.append(")\n");

        if (convertsResults) {
            source.append("return ");
            for (int index = 1; index <= results.size(); ++index) {
                String value = "r" + index;
                if (index > 1)
                    source.append(", ");
                EScriptType type = results.get(index - 1).type();
                if (type == EScriptType.ENTITY)
                    source.append("entity_result(").append(value).append(')');
                else if (type == EScriptType.ENTITIES)
                    source.append("entity_results(out, ").append(value).append(')');
                else
                    source.append(value);
            }
            source.append('\n');
        }
        source.append("end\n");
        return source.toString();
    }

    // A type converted by the Lua function of the signature
    private static boolean Converted(EScriptType type) {
        return type == EScriptType.SYMBOL || type == EScriptType.ENTITY || type == EScriptType.ENTITIES
                || type == EScriptType.TABLE;
    }

    // What the message of a refused argument says it should be
    static String Expected(ScriptSignature.Parameter parameter) {
        return parameter.type().label() + (parameter.optional() ? " or nil" : "");
    }

    // The types of the parameters, read at each call without the list
    static EScriptType[] Types(List<ScriptSignature.Parameter> parameters) {
        EScriptType[] types = new EScriptType[parameters.size()];
        for (int index = 0; index < types.length; ++index)
            types[index] = parameters.get(index).type();
        return types;
    }

    static boolean[] Optional(List<ScriptSignature.Parameter> parameters) {
        boolean[] optional = new boolean[parameters.size()];
        for (int index = 0; index < optional.length; ++index)
            optional[index] = parameters.get(index).optional();
        return optional;
    }
}
