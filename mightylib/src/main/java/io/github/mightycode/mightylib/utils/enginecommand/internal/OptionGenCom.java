package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.options.Option;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.ArgumentType;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandContext;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.suggest;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.argument;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.literal;

/** The options of the player (Engine.options): listed, read, changed as by a screen of options, and kept. */
public final class OptionGenCom extends BaseCommand {
    static final String COMMAND_NAME = "option";

    private static final String NAME = "name";
    private static final String VALUE = "value";
    private static final String NAMESPACE = "namespace";
    private static final String ALL = "all";
    private static final String NAME_HELP = "Its identifier (game:volume), or its path alone when no other option has it"
            + " (volume), case ignored";

    private final Supplier<EngineOptions> options;

    OptionGenCom() {
        this(() -> Views.engine().options());
    }

    // The options read when the command runs (tests give their own)
    OptionGenCom(Supplier<EngineOptions> options) {
        super(ListGeneralCommand.Id(COMMAND_NAME), ECommandLevel.USER,
                "The options of the game (volumes, picture...): list, read, change; kept for the next runs");
        this.options = options;
    }

    @Override
    protected void syntax(CommandNode root) {
        root.then(literal("list").executes("Every option with its value", context -> list(null))
                        .then(argument(NAMESPACE, suggest(this::namespaces), "The game or a mod")
                                .executes("The options of one of them", context -> list(context.get(NAMESPACE)))))
                .then(literal("get").then(name().executes("The value of an option and what it allows",
                        context -> withOption(context, option -> CommandResult.ok(describe(option), json(option))))))
                .then(literal("set").then(name().then(argument(VALUE, new ValueType(), "One the option allows (see get)")
                        .executes("Change an option", context -> withOption(context,
                                option -> set(option, context.get(VALUE)))))))
                .then(literal("reset").option(io.github.mightycode.mightylib.utils.enginecommand.syntax.Option.of(ALL,
                                "Every option"))
                        .executes("With --all: every option back to its default", context -> context.has(ALL)
                                ? resetAll() : CommandResult.error("Name an option, or --all for every one"))
                        .then(name().executes("An option back to its default", context -> context.has(ALL)
                                ? CommandResult.error("An option or --all, not both")
                                : withOption(context, this::reset))))
                .then(literal("confirm").executes("Keep the changes that wait for a confirmation",
                        context -> endConfirmation("kept", EngineOptions::confirm)))
                .then(literal("revert").executes("Undo the changes that wait for a confirmation, as after its delay",
                        context -> endConfirmation("back to their previous value", EngineOptions::revert)));
    }

    private CommandNode name() {
        return argument(NAME, suggest(() -> options.get().completions()), NAME_HELP);
    }

    private Collection<String> namespaces() {
        return options.get().list().stream().map(option -> option.identifier().namespace())
                .collect(Collectors.toCollection(TreeSet::new));
    }

    private interface IOnOption {
        CommandResult run(Option<?> option);
    }

    private CommandResult withOption(CommandContext context, IOnOption action) {
        String name = context.get(NAME);
        List<Option<?>> matches = options.get().match(name);
        if (matches.isEmpty())
            return CommandResult.error("Unknown option ->" + name + "<-: see " + COMMAND_NAME + " list");
        if (matches.size() > 1)
            return CommandResult.error("Ambiguous option ->" + name + "<-, give its identifier: "
                    + matches.stream().map(Option::toString).collect(Collectors.joining(", ")));
        return action.run(matches.get(0));
    }

    private <T> CommandResult set(Option<T> option, String text) {
        T value;
        try {
            value = option.type().parse(text);
        } catch (IllegalArgumentException e) {
            value = null;
        }
        // A list that depends on the machine reads any text. Checked before the change, whose effect may fail too
        if (value == null || (!value.equals(option.defaultValue()) && option.type().constrain(value, options.get()) == null))
            return CommandResult.error("The option " + option + " refuses ->" + text + "<-: " + option.type().allowed(options.get())
                    + " expected");
        options.get().set(option, value);
        return CommandResult.ok(line(option), json(option));
    }

    private CommandResult reset(Option<?> option) {
        options.get().reset(option);
        return CommandResult.ok(line(option), json(option));
    }

    private CommandResult resetAll() {
        options.get().resetAll();
        int count = options.get().list().size();
        return CommandResult.ok(count + " option(s) back to their default", new JSONObject().put("count", count));
    }

    private CommandResult endConfirmation(String done, Consumer<EngineOptions> end) {
        List<Option<?>> waiting = options.get().unconfirmed();
        if (waiting.isEmpty())
            return CommandResult.error("No option waits for a confirmation");
        end.accept(options.get());
        JSONArray list = new JSONArray();
        StringBuilder message = new StringBuilder(waiting.size() + " option(s) " + done);
        for (Option<?> option : waiting) {
            list.put(json(option));
            message.append('\n').append(line(option));
        }
        return CommandResult.ok(message.toString(), new JSONObject().put("count", waiting.size()).put("options", list));
    }

    private boolean isUnconfirmed(Option<?> option) {
        return options.get().unconfirmed().contains(option);
    }

    private CommandResult list(String namespace) {
        JSONArray list = new JSONArray();
        StringBuilder message = new StringBuilder();
        for (Option<?> option : options.get().list()) {
            if (namespace != null && !option.identifier().namespace().equalsIgnoreCase(namespace))
                continue;
            list.put(json(option));
            message.append('\n').append(line(option)).append(", ").append(option.label());
        }
        return CommandResult.ok(list.length() + " option(s)" + (namespace == null ? "" : " of " + namespace) + message,
                new JSONObject().put("count", list.length()).put("options", list));
    }

    private <T> String line(Option<T> option) {
        return option + " = " + option.type().format(options.get().get(option))
                + (options.get().isDefault(option) ? " (default)" : "")
                + (isUnconfirmed(option) ? String.format(Locale.ROOT, " (to confirm, %.0f s left)",
                Math.ceil(options.get().confirmationTimeLeft())) : "");
    }

    private <T> String describe(Option<T> option) {
        return line(option) + "\n" + option.label() + (option.description().isEmpty() ? "" : ": " + option.description())
                + "\nAllowed: " + option.type().allowed(options.get()) + "; default "
                + option.type().format(option.defaultValue());
    }

    private <T> JSONObject json(Option<T> option) {
        return new JSONObject()
                .put("id", option.toString())
                .put("value", option.type().write(options.get().get(option)))
                .put("text", option.text(options.get().get(option)))
                .put("default", option.type().write(option.defaultValue()))
                .put("isDefault", options.get().isDefault(option))
                .put("allowed", option.type().allowed(options.get()))
                .put("label", option.label())
                .put("description", option.description())
                .put("page", option.page())
                .put("scope", option.scope().name().toLowerCase(Locale.ROOT))
                .put("enabled", option.isEnabled(options.get()))
                .put("hidden", option.isHidden())
                .put("needsConfirmation", option.needsConfirmation())
                .put("unconfirmed", isUnconfirmed(option));
    }

    // Any word, read by the option named before; completed by it
    private final class ValueType implements ArgumentType<String> {
        @Override
        public String parse(String word, CommandContext context) { return word; }

        @Override
        public Collection<String> complete(String start, CommandContext context) {
            List<Option<?>> matches = options.get().match(context.getOr(NAME, null));
            return matches.size() == 1 ? matches.get(0).type().completions(options.get()) : List.of();
        }

        @Override
        public String describe() { return "value"; }
    }
}
