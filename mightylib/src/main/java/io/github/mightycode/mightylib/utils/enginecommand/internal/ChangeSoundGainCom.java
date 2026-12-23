package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.main.Views;

import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandContext;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;

import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.decimal;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.word;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.argument;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.literal;

public final class ChangeSoundGainCom extends BaseCommand {
    public static final String COMMAND_NAME = "changegain";
    private static final double MOST_SECONDS = 3600;

    public ChangeSoundGainCom() {
        super(ListGeneralCommand.Id(COMMAND_NAME), ECommandLevel.DEV, "Change the gain of a gain node");
    }

    @Override
    protected void syntax(CommandNode root) {
        root.then(literal("list", "List all of the gain nodes and their value").executes(context -> {
                    Views.engine().sound().printGainTree();

                    return CommandResult.ok("Gain tree printed in the program console");
                }))
                .then(argument("node", word(), "Name of the gain node (see list)")
                        .then(argument("value", decimal(), "New gain")
                                .executes("Change the gain of a gain node by the written value",
                                        context -> change(context, 0))
                                .then(argument("seconds", decimal(0, MOST_SECONDS), "How long the gain takes to change")
                                        .executes("Change the gain of a gain node little by little",
                                                context -> change(context, context.get("seconds"))))));
    }

    private static CommandResult change(CommandContext context, double seconds) {
        String node = context.get("node");
        double value = context.get("value");
        if (!Views.engine().sound().changeGain(node, (float) value, (float) seconds))
            return CommandResult.error("Unknown node called " + node + ", or its gain is already " + value);
        return CommandResult.ok("Update " + node + " node to a new gain of " + value
                + (seconds > 0 ? " in " + seconds + " s" : ""));
    }
}
