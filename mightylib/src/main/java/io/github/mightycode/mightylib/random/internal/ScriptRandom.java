package io.github.mightycode.mightylib.random.internal;

import io.github.mightycode.mightylib.random.RandomStreams;
import io.github.mightycode.mightylib.random.SeededRandom;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.registry.ScriptingSection;
import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.HostFunction;
import io.github.mightycode.mightylib.scripting.IHostCall;
import io.github.mightycode.mightylib.scripting.IHostFunction;
import io.github.mightycode.mightylib.scripting.ModuleGlue;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.scripting.ScriptSignature;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * The module {@code random} of the scripts: draws outside of the stream of the game, which {@code math.random} reads
 * (prelude), with the same rules. Written in Lua by its glue ({@link #GLUE_PATH}): the type of the value depends on
 * the arguments, which a signature cannot say.
 */
public final class ScriptRandom {
    public static final String MODULE = "random";
    /** The glue in the sources of the engine. */
    public static final String GLUE_PATH = "assets/mightylib/scripting/random.lua";
    private static final String GLUE_FILE = "mightylib/scripting/random.lua";

    private final Supplier<RandomStreams> streams;
    // The streams the scripts named, at the place the glue keeps: no name read again at each draw
    private final List<SeededRandom> named = new ArrayList<>();

    private ScriptRandom(Supplier<RandomStreams> streams) {
        this.streams = Objects.requireNonNull(streams, "streams");
    }

    /**
     * Registers the module random and its glue.
     *
     * @param streams the streams the scripts draw from, read when a script names one for the first time
     */
    public static void Register(ScriptingSection scripting, Supplier<RandomStreams> streams) {
        scripting.module(MODULE)
                .scriptFunction("effects", ScriptSignature.of("A draw for what is only seen or heard, which changes "
                                + "nothing in the draws of the game (math.random): a number from 0 to 1 excluded "
                                + "without argument, an integer from 1 to m, or from m to n, both included")
                        .optional("m", EScriptType.INTEGER).optional("n", EScriptType.INTEGER)
                        .returns("value", EScriptType.NUMBER))
                .scriptFunction("stream", ScriptSignature.of("A draw of the stream of this name (\"game:loot\"), "
                                + "which changes nothing in the others: a number from 0 to 1 excluded without other "
                                + "argument, an integer from 1 to m, or from m to n, both included")
                        .argument("name", EScriptType.STRING)
                        .optional("m", EScriptType.INTEGER).optional("n", EScriptType.INTEGER)
                        .returns("value", EScriptType.NUMBER))
                .glue(new ModuleGlue(GLUE_FILE, ScriptRandom::ReadGlue, new ScriptRandom(streams).hostFunctions(),
                        (service, glue) -> glue.release()));
    }

    private static byte[] ReadGlue() {
        try (InputStream input = ScriptRandom.class.getResourceAsStream("/" + GLUE_PATH)) {
            if (input == null)
                throw new IllegalStateException("The glue of the module random " + GLUE_PATH + " is not in the engine");
            return input.readAllBytes();
        } catch (IOException e) {
            throw new IllegalStateException("The glue of the module random " + GLUE_PATH + " cannot be read", e);
        }
    }

    private List<HostFunction> hostFunctions() {
        return List.of(
                Host("find", ScriptSignature.of("The place of the stream of this name")
                        .argument("name", EScriptType.STRING).returns("place", EScriptType.INTEGER), this::find),
                Host("number", ScriptSignature.of("A number from 0 to 1 excluded")
                        .argument("place", EScriptType.INTEGER).returns("value", EScriptType.NUMBER),
                        call -> call.result(named.get(call.intValue(0)).nextDouble())),
                Host("integer", ScriptSignature.of("An integer between two others, both included")
                        .argument("place", EScriptType.INTEGER).argument("low", EScriptType.INTEGER)
                        .argument("high", EScriptType.INTEGER).returns("value", EScriptType.INTEGER),
                        call -> call.result(named.get(call.intValue(0)).range(call.integer(1), call.integer(2)))));
    }

    private static HostFunction Host(String name, ScriptSignature signature, IHostFunction body) {
        return new HostFunction("host", name, signature, body, Identifier.ENGINE_NAMESPACE);
    }

    private void find(IHostCall call) {
        String name = call.string(0);
        Identifier identifier;
        try {
            identifier = Identifier.parse(name);
        } catch (IllegalArgumentException e) {
            throw new ScriptException("random.stream: the stream ->" + name + "<- is not an identifier "
                    + "(\"game:loot\")");
        }
        SeededRandom stream = streams.get().stream(identifier);
        int place = named.indexOf(stream);
        if (place < 0) {
            place = named.size();
            named.add(stream);
        }
        call.result((long) place);
    }
}
