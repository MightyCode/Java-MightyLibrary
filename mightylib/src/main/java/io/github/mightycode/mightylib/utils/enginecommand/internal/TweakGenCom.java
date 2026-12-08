package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.tweaks.Tweak;
import io.github.mightycode.mightylib.tweaks.Tweaks;
import io.github.mightycode.mightylib.tweaks.internal.TweaksAccess;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.CommandException;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.ArgumentType;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandCondition;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandContext;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.Option;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.oneOf;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.word;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.argument;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.literal;

// The tweakable values of the game (Tweaks) seen by the engine of the command: list, read, change, reset
public final class TweakGenCom extends BaseCommand {
    public static final String COMMAND_NAME = "tweak";
    private static final String ID = "id";
    private static final String VALUE = "value";
    private static final String FILTER = "filter";
    private static final String CHANGED = "changed";
    private static final String ALL = "all";

    public TweakGenCom() {
        super(ListGeneralCommand.Id(COMMAND_NAME), ECommandLevel.DEV,
                "The tweakable values of the game: list, read, change and reset them while it runs");
    }

    @Override
    protected void syntax(CommandNode root) {
        root.executes("Every value: identifier, value, default", context -> list(context, false))
                .then(literal("list", "The values: identifier, type, value, default, bounds, place of the declaration")
                        .option(Option.of(CHANGED, "Only the values that differ from the default of the code"))
                        .executes("Every value", context -> list(context, true))
                        .then(argument(FILTER, word(), "Keep the identifiers that contain this text, case ignored")
                                .executes("The values whose identifier contains the text",
                                        context -> list(context, true))))
                .then(literal("get", "One value, its default, bounds, description and declaration")
                        .then(tweakId().executes("Read the value", this::get)))
                .then(literal("set", "Change a value for this engine (bounds checked)")
                        .then(tweakId().then(argument(VALUE, new ValueType(), "The value as text: true, 12, 1.5, "
                                + "a constant of the enum, x y, r g b [a] or #rrggbb[aa], a text")
                                .executes("Change the value", this::set))))
                .then(literal("reset", "Give back the default of the code")
                        .option(Option.of(ALL, "Every value changed"))
                        .executes("Reset every value changed (with --all)", this::resetAll)
                        .then(tweakId().executes("Reset the value", this::reset)))
                .then(literal("changes", "The file of the values changed (tweaks.txt of the player folder, debug "
                        + "mode), to report them in the code")
                        .executes("The content of the file", context -> changes()))
                .then(literal("window", "A window to change the values with the mouse: filter, sliders, "
                        + "checkboxes, fields")
                        .requires(CommandCondition.window())
                        .executes("Open the window (or bring it to the front)", context -> window()));
    }

    // The identifier of a tweak of the engine, completed with every identifier
    private static CommandNode tweakId() {
        return argument(ID, oneOf(TweakGenCom::identifiers), "Identifier of a value (namespace:path or group.name)");
    }

    private static List<String> identifiers() {
        List<String> ids = new ArrayList<>();
        for (Tweak<?> tweak : Tweaks.all())
            ids.add(tweak.id());
        return ids;
    }

    private static Tweak<?> tweakOf(CommandContext context) {
        String id = context.get(ID);
        Tweak<?> tweak = Tweaks.find(id);
        if (tweak == null)
            throw new CommandException("No tweak " + id);
        return tweak;
    }

    private static CommandResult list(CommandContext context, boolean detailed) {
        String filter = context.getOr(FILTER, "").toLowerCase(Locale.ROOT);
        boolean changedOnly = context.has(CHANGED);
        List<Tweak<?>> shown = new ArrayList<>();
        for (Tweak<?> tweak : Tweaks.all()) {
            if ((!changedOnly || tweak.isChanged()) && tweak.id().toLowerCase(Locale.ROOT).contains(filter))
                shown.add(tweak);
        }

        JSONArray array = new JSONArray();
        StringBuilder message = new StringBuilder().append(shown.size()).append(shown.size() == 1 ? " value" : " values");
        if (changedOnly)
            message.append(" changed");
        for (Tweak<?> tweak : shown) {
            array.put(describe(tweak));
            message.append('\n').append(line(tweak));
            if (detailed) {
                message.append("  [").append(tweak.type().name().toLowerCase(Locale.ROOT));
                if (!tweak.constraints().isEmpty())
                    message.append(' ').append(tweak.constraints());
                message.append(']');
                if (tweak.site() != null)
                    message.append("  ").append(tweak.site());
            }
        }
        return CommandResult.ok(message.toString(), new JSONObject().put("tweaks", array));
    }

    // "* id = value (default d)": the star marks a value changed
    private static String line(Tweak<?> tweak) {
        String line = (tweak.isChanged() ? "* " : "  ") + tweak.id() + " = " + tweak.text();
        return tweak.isChanged() ? line + " (default " + tweak.defaultText() + ")" : line;
    }

    private CommandResult get(CommandContext context) {
        Tweak<?> tweak = tweakOf(context);
        StringBuilder message = new StringBuilder(tweak.id()).append(" = ").append(tweak.text())
                .append("\ndefault ").append(tweak.defaultText())
                .append(", ").append(tweak.type().name().toLowerCase(Locale.ROOT));
        if (!tweak.constraints().isEmpty())
            message.append(' ').append(tweak.constraints());
        if (!tweak.description().isEmpty())
            message.append('\n').append(tweak.description());
        if (tweak.site() != null)
            message.append("\ndeclared at ").append(tweak.site());
        return CommandResult.ok(message.toString(), describe(tweak));
    }

    private CommandResult set(CommandContext context) {
        Tweak<?> tweak = tweakOf(context);
        String before = tweak.text();
        try {
            tweak.setText(context.get(VALUE));
        } catch (IllegalArgumentException e) {
            return CommandResult.error(tweak.id() + ": " + e.getMessage(), describe(tweak));
        }
        return CommandResult.ok(tweak.id() + " = " + tweak.text() + " (was " + before + ", default "
                + tweak.defaultText() + ")", describe(tweak).put("previous", before));
    }

    private CommandResult reset(CommandContext context) {
        Tweak<?> tweak = tweakOf(context);
        if (!tweak.isChanged())
            return CommandResult.ok(tweak.id() + " already has its default " + tweak.defaultText(), describe(tweak));
        tweak.reset();
        return CommandResult.ok(tweak.id() + " = " + tweak.text() + " (default)", describe(tweak));
    }

    private CommandResult resetAll(CommandContext context) {
        if (!context.has(ALL))
            return CommandResult.error("Give the identifier of a value, or --all for every value changed");

        JSONArray ids = new JSONArray();
        List<String> names = new ArrayList<>();
        for (Tweak<?> tweak : Tweaks.all()) {
            if (tweak.isChanged()) {
                tweak.reset();
                ids.put(tweak.id());
                names.add(tweak.id());
            }
        }
        return CommandResult.ok(names.isEmpty() ? "No value changed" : "Reset: " + String.join(", ", names),
                new JSONObject().put("reset", ids));
    }

    private static CommandResult window() {
        String message = TweaksAccess.tweaks().openWindow(Engine.current());
        return CommandResult.ok(message, new JSONObject().put("window", true));
    }

    private static CommandResult changes() {
        // The engine of the thread: the one whose values the tweaks read
        Engine engine = Engine.current();
        String text = TweaksAccess.tweaks().fileText(engine);
        if (text == null)
            return CommandResult.ok("No file of the changes: debug mode only", new JSONObject().put("file", false));

        String path = TweaksAccess.tweaks().filePath(engine);
        JSONObject data = new JSONObject().put("file", true).put("path", path).put("text", text);
        return CommandResult.ok(text.isEmpty() ? "No value changed (" + path + ")" : path + "\n" + text.trim(), data);
    }

    private static JSONObject describe(Tweak<?> tweak) {
        JSONObject data = new JSONObject()
                .put("id", tweak.id())
                .put("type", tweak.type().name().toLowerCase(Locale.ROOT))
                .put("value", tweak.text())
                .put("default", tweak.defaultText())
                .put("changed", tweak.isChanged())
                .put("constraints", tweak.constraints())
                .put("description", tweak.description());
        if (tweak.site() != null)
            data.put("site", tweak.site());
        if (tweak.group() != null)
            data.put("group", tweak.group().name());
        return data;
    }

    // The rest of the line as the value, completed with the words of the tweak named before (true, false, constants)
    private static final class ValueType implements ArgumentType<String> {
        @Override
        public String parse(String word, CommandContext context) {
            return word;
        }

        @Override
        public Collection<String> complete(String start, CommandContext context) {
            if (!context.has(ID))
                return Collections.emptyList();
            Tweak<?> tweak = Tweaks.find(context.get(ID));
            if (tweak == null)
                return Collections.emptyList();
            if (!tweak.suggestions().isEmpty())
                return tweak.suggestions();
            // Proposes the value read, to edit it
            return List.of(tweak.text());
        }

        @Override
        public String describe() {
            return "value";
        }

        @Override
        public boolean isGreedy() {
            return true;
        }
    }
}
