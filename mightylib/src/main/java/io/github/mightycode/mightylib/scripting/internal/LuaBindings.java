package io.github.mightycode.mightylib.scripting.internal;

import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.HostFunction;
import io.github.mightycode.mightylib.scripting.ScriptSignature;

import java.util.List;

/**
 * The Lua side of a function of Java that takes names (SYMBOL): a Lua function written from the signature, that
 * replaces each name by its integer before it calls the function of Java.
 *
 * Only the names are handled in Lua: the integer of a name already met is one read of a Lua table, where Java would
 * read the string through JNI (a new String) and look it up. The other types are checked in Java, one JNI call per
 * argument: measured cheaper than a call of math.type or type from Lua (ScriptCallBenchTest). A function without
 * name has no Lua function at all: the scripts call the function of Java directly.
 */
final class LuaBindings {
    private LuaBindings() {}

    /**
     * The source of a chunk that receives the function of Java and the helpers of the prelude (kernel.bind) and
     * returns the function the scripts call, which gives the function of Java one value per declared argument (nil
     * for an optional one left out). Null for a function that takes no name.
     */
    static String WrapperSource(HostFunction function) {
        List<ScriptSignature.Parameter> arguments = function.signature().arguments();
        boolean names = false;
        for (ScriptSignature.Parameter parameter : arguments)
            names |= parameter.type() == EScriptType.SYMBOL;
        if (!names)
            return null;

        StringBuilder source = new StringBuilder(256);
        source.append("local fn, symbols, symbol = ...\n");
        source.append("return function(");
        for (int index = 1; index <= arguments.size(); ++index)
            source.append(index > 1 ? ", a" : "a").append(index);
        source.append(")\nreturn fn(");

        for (int index = 1; index <= arguments.size(); ++index) {
            ScriptSignature.Parameter parameter = arguments.get(index - 1);
            String value = "a" + index;
            if (index > 1)
                source.append(", ");
            if (parameter.type() != EScriptType.SYMBOL) {
                source.append(value);
                continue;
            }

            // The integer of a name already met is one read of a table; the first meet asks Java, and what is not
            // a string is refused there
            String known = "symbols[" + value + "] or symbol(\"" + function.qualifiedName() + "\", " + index + ", \""
                    + parameter.name() + "\", \"" + Expected(parameter) + "\", " + value + ")";
            if (parameter.optional())
                source.append(value).append(" ~= nil and (").append(known).append(") or nil");
            else
                source.append(known);
        }

        source.append(")\nend\n");
        return source.toString();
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
