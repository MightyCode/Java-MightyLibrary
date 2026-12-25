package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.random.RandomStreams;
import io.github.mightycode.mightylib.random.SeededRandom;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandContext;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.longValue;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.argument;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.literal;

// The random draws of the engine: the master seed read and changed, the state of each stream
final class RandomGenCom extends BaseCommand {
    static final String COMMAND_NAME = "random";

    // The streams of the engine, read when the command runs (tests give their own)
    private final Supplier<RandomStreams> streams;

    RandomGenCom() {
        this(() -> Views.engine().random());
    }

    RandomGenCom(Supplier<RandomStreams> streams) {
        super(ListGeneralCommand.Id(COMMAND_NAME), ECommandLevel.DEV,
                "The random draws of the engine: the seed they all come from, the state of each stream");
        this.streams = Objects.requireNonNull(streams, "streams");
    }

    @Override
    protected void syntax(CommandNode root) {
        root.executes("The master seed, and the seed and the state of each stream", context -> describe())
                .then(literal("seed", "Change the master seed: every stream starts its draws again")
                        .then(argument("seed", longValue(), "The new master seed")
                                .executes("Start every stream again from this seed, to replay a run", this::seed)));
    }

    private CommandResult describe() {
        RandomStreams random = streams.get();
        StringBuilder message = new StringBuilder("seed ").append(random.seed());
        for (Map.Entry<Identifier, SeededRandom> stream : random.streams().entrySet())
            message.append("\n  ").append(stream.getKey()).append(" : seed ").append(stream.getValue().seed())
                    .append(", state ").append(stream.getValue().state());
        return CommandResult.ok(message.toString(), Data(random));
    }

    private CommandResult seed(CommandContext context) {
        long seed = context.get("seed");
        RandomStreams random = streams.get();
        random.setSeed(seed);
        return CommandResult.ok("Seed " + seed + ": every stream starts again", Data(random));
    }

    // The numbers in text: the ones of JSON lose digits above 2^53 in a browser
    private static JSONObject Data(RandomStreams random) {
        JSONArray list = new JSONArray();
        for (Map.Entry<Identifier, SeededRandom> stream : random.streams().entrySet())
            list.put(new JSONObject()
                    .put("name", stream.getKey().toString())
                    .put("seed", Long.toString(stream.getValue().seed()))
                    .put("state", Long.toString(stream.getValue().state())));
        return new JSONObject().put("seed", Long.toString(random.seed())).put("streams", list);
    }
}
