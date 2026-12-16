package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.scenes.SceneArguments;
import io.github.mightycode.mightylib.scenes.SceneRegistry;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.ArgumentType;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandContext;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandSyntaxException;

import java.util.Collection;
import java.util.Collections;
import java.util.function.Supplier;

/**
 * The words given to a scene by the command scene (variadic): each one is read by the type of its place in the
 * arguments the chosen scene declares (SceneArguments), and kept as typed. A scene that declares none, or a name that
 * is unknown or ambiguous (the command answers it), takes any words.
 */
public final class SceneArgumentsType implements ArgumentType<String> {
    private final Supplier<SceneRegistry> scenes;
    private final String nameArgument;
    private final String argsArgument;

    /**
     * @param nameArgument the argument holding the name of the scene, read before
     * @param argsArgument the variadic argument of this type: its values read before give the place of the word
     */
    public SceneArgumentsType(Supplier<SceneRegistry> scenes, String nameArgument, String argsArgument) {
        this.scenes = scenes;
        this.nameArgument = nameArgument;
        this.argsArgument = argsArgument;
    }

    // The scene named before, null if unknown or ambiguous
    private SceneRegistry.Entry entry(CommandContext context) {
        String name = context.getOr(nameArgument, null);
        return name == null ? null : scenes.get().find(name);
    }

    @Override
    public String parse(String word, CommandContext context) {
        SceneRegistry.Entry entry = entry(context);
        SceneArguments arguments = entry == null ? null : entry.arguments();
        if (arguments == null)
            return word;

        int place = context.getList(argsArgument).size();
        if (place >= arguments.size())
            throw CommandSyntaxException.withUsage((arguments.size() == 0 ? "The scene " + entry + " takes no argument"
                    : "The scene " + entry + " takes at most " + arguments.size() + " argument"
                    + (arguments.size() > 1 ? "s" : "")) + ", got ->" + word + "<-. " + Usage(entry));

        SceneArguments.Argument argument = arguments.list().get(place);
        try {
            argument.type().parse(word, context);
        } catch (CommandSyntaxException e) {
            String refused = e.getExpected() == null ? e.getMessage()
                    : "Expected " + e.getExpected() + " for <" + argument.name() + ">, got ->" + word + "<-";
            // The usage of the scene, not the one of the command: the parser adds none
            throw CommandSyntaxException.withUsage(refused + ". " + Usage(entry));
        }

        // The scene reads the words as typed
        return word;
    }

    @Override
    public Collection<String> complete(String start, CommandContext context) {
        SceneRegistry.Entry entry = entry(context);
        SceneArguments arguments = entry == null ? null : entry.arguments();
        if (arguments == null)
            return Collections.emptyList();

        int place = context.getList(argsArgument).size();
        return place < arguments.size()
                ? arguments.list().get(place).type().complete(start, context) : Collections.emptyList();
    }

    @Override
    public String describe() {
        return "words of the scene";
    }

    /**
     * "Usage of the scene: scene demo:room {@code <room> [arrival]}", a missing required argument included in the
     * messages of the command.
     */
    static String Usage(SceneRegistry.Entry entry) {
        SceneArguments arguments = entry.arguments();
        StringBuilder usage = new StringBuilder("Usage of the scene: ").append(SceneGenCom.COMMAND_NAME).append(' ')
                .append(entry.identifier());
        if (arguments != null && arguments.size() > 0)
            usage.append(' ').append(arguments.usage());
        if (arguments != null) {
            for (SceneArguments.Argument argument : arguments.list())
                usage.append("\n  ").append(argument.usage()).append(' ').append(argument.type().describe())
                        .append(": ").append(argument.description());
        }
        return usage.toString();
    }
}
