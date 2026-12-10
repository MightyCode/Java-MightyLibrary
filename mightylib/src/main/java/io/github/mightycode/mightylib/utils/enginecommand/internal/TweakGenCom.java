package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.tweaks.ETweakEntryKind;
import io.github.mightycode.mightylib.tweaks.ITweakEntry;
import io.github.mightycode.mightylib.tweaks.Tweak;
import io.github.mightycode.mightylib.tweaks.TweakButton;
import io.github.mightycode.mightylib.tweaks.TweakMonitor;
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
import java.util.function.Supplier;

import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.integer;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.suggest;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.word;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.argument;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.literal;

// The tweakable values of the game (Tweaks) seen by the engine of the command: list, tree, read, change, reset, press.
// The path of the debug window and of the web page to the tweaks
public final class TweakGenCom extends BaseCommand {
    public static final String COMMAND_NAME = "tweak";
    private static final String ID = "id";
    private static final String VALUE = "value";
    private static final String FILTER = "filter";
    private static final String CHANGED = "changed";
    private static final String ALL = "all";
    private static final String NODE = "node";
    private static final String SEARCH = "search";
    private static final String DEPTH = "depth";

    public TweakGenCom() {
        super(ListGeneralCommand.Id(COMMAND_NAME), ECommandLevel.DEV,
                "The tweakable values of the game: list, read, change and reset them while it runs, watch the "
                        + "monitors, press the buttons");
    }

    @Override
    protected void syntax(CommandNode root) {
        root.executes("Every value: identifier, value, default", context -> list(context, false))
                .then(literal("list", "The values, monitors and buttons: identifier, type, value, default, bounds, "
                        + "place of the declaration")
                        .option(Option.of(CHANGED, "Only the values that differ from the default of the code"))
                        .executes("Every value", context -> list(context, true))
                        .then(argument(FILTER, word(), "Keep the identifiers that contain this text, case ignored")
                                .executes("The values whose identifier contains the text",
                                        context -> list(context, true))))
                .then(literal("tree", "The tree of the values deduced from their identifiers: Settings (a root by "
                        + "namespace) and Objects (the groups alive)")
                        .option(Option.of(SEARCH, "Keep the entries whose identifier or description contains the "
                                + "text, case ignored").value("text", word()))
                        .option(Option.of(DEPTH, "The levels of nodes under the node given with their entries")
                                .value("levels", integer(0, Integer.MAX_VALUE)))
                        .executes("Every node", this::tree)
                        .then(argument(NODE, suggest(TweakGenCom::nodePaths), "Path of a node (demo:crates, "
                                + "world#2, @settings, @objects)")
                                .executes("The node and its children", this::tree)))
                .then(literal("get", "One value, its default, bounds, description and declaration; a monitor read")
                        .then(entryId(TweakGenCom::identifiers).executes("Read the value", this::get)))
                .then(literal("set", "Change a value for this engine (bounds checked)")
                        .then(entryId(TweakGenCom::valueIdentifiers).then(argument(VALUE, new ValueType(),
                                "The value as text: true, 12, 1.5, a constant of the enum, x y, r g b [a] or "
                                        + "#rrggbb[aa], a text")
                                .executes("Change the value", this::set))))
                .then(literal("reset", "Give back the default of the code: a value, or every value under a node")
                        .option(Option.of(ALL, "Every value changed"))
                        .executes("Reset every value changed (with --all)", this::resetAll)
                        .then(entryId(TweakGenCom::resetTargets).executes("Reset the value or the node", this::reset)))
                .then(literal("press", "Run the action of a button, on the main thread of the engine")
                        .then(entryId(TweakGenCom::buttonIdentifiers).executes("Press the button", this::press)))
                .then(literal("changes", "The file of the values changed (tweaks.txt of the player folder, debug "
                        + "mode), to report them in the code")
                        .executes("The content of the file", context -> changes()))
                .then(literal("window", "A window to change the values with the mouse: filter, sliders, "
                        + "checkboxes, fields")
                        .requires(CommandCondition.window())
                        .executes("Open the window (or bring it to the front)", context -> window()));
    }

    // The identifier of an entry of the engine, completed with the words given (any word parsed: an unknown entry,
    // or one of another kind, is refused with its reason)
    private static CommandNode entryId(Supplier<List<String>> completion) {
        return argument(ID, suggest(completion), "Identifier of a value (namespace:path or group.name)");
    }

    private static List<String> identifiers() {
        List<String> ids = new ArrayList<>();
        for (ITweakEntry entry : Tweaks.entries())
            ids.add(entry.id());
        return ids;
    }

    private static List<String> valueIdentifiers() {
        List<String> ids = new ArrayList<>();
        for (Tweak<?> tweak : Tweaks.all())
            ids.add(tweak.id());
        return ids;
    }

    private static List<String> buttonIdentifiers() {
        List<String> ids = new ArrayList<>();
        for (ITweakEntry entry : Tweaks.entries()) {
            if (entry.kind() == ETweakEntryKind.BUTTON)
                ids.add(entry.id());
        }
        return ids;
    }

    // The values, then the nodes
    private static List<String> resetTargets() {
        List<String> targets = valueIdentifiers();
        targets.addAll(nodePaths());
        return targets;
    }

    private static List<String> nodePaths() {
        List<String> paths = new ArrayList<>();
        for (TweaksAccess.ITweakNode root : tree("").roots())
            addPaths(root, paths);
        return paths;
    }

    private static void addPaths(TweaksAccess.ITweakNode node, List<String> paths) {
        paths.add(node.path());
        for (TweaksAccess.ITweakNode child : node.children())
            addPaths(child, paths);
    }

    private static TweaksAccess.ITweakTree tree(String search) {
        return TweaksAccess.tweaks().tree(Engine.current(), search);
    }

    private static ITweakEntry entryOf(CommandContext context) {
        String id = context.get(ID);
        ITweakEntry entry = Tweaks.findEntry(id);
        if (entry == null)
            throw new CommandException("No tweak " + id);
        return entry;
    }

    // The value of the identifier; a monitor or a button refused with the reason
    private static Tweak<?> tweakOf(CommandContext context) {
        ITweakEntry entry = entryOf(context);
        if (entry instanceof Tweak)
            return (Tweak<?>) entry;
        throw new CommandException(entry.id() + " is a " + kindName(entry) + ": "
                + (entry.kind() == ETweakEntryKind.MONITOR ? "a value of the game observed, read only (tweak get)"
                : "an action of the game, run by tweak press"));
    }

    private static String kindName(ITweakEntry entry) {
        return entry.kind().name().toLowerCase(Locale.ROOT);
    }

    private static CommandResult list(CommandContext context, boolean detailed) {
        String filter = context.getOr(FILTER, "").toLowerCase(Locale.ROOT);
        boolean changedOnly = context.has(CHANGED);
        List<ITweakEntry> shown = new ArrayList<>();
        for (ITweakEntry entry : Tweaks.entries()) {
            boolean changed = entry instanceof Tweak && ((Tweak<?>) entry).isChanged();
            if ((!changedOnly || changed) && entry.id().toLowerCase(Locale.ROOT).contains(filter))
                shown.add(entry);
        }

        JSONArray array = new JSONArray();
        StringBuilder message = new StringBuilder(count(shown));
        if (changedOnly)
            message.append(" changed");
        for (ITweakEntry entry : shown) {
            array.put(describe(entry));
            message.append('\n').append(line(entry, entry.id()));
            if (detailed)
                message.append(details(entry));
        }
        return CommandResult.ok(message.toString(), new JSONObject().put("tweaks", array));
    }

    // "2 values", "3 values, 1 monitor, 2 buttons"
    private static String count(List<ITweakEntry> entries) {
        int[] counts = new int[ETweakEntryKind.values().length];
        for (ITweakEntry entry : entries)
            ++counts[entry.kind().ordinal()];
        StringBuilder text = new StringBuilder().append(counts[0]).append(counts[0] == 1 ? " value" : " values");
        for (ETweakEntryKind kind : List.of(ETweakEntryKind.MONITOR, ETweakEntryKind.BUTTON)) {
            int count = counts[kind.ordinal()];
            if (count > 0)
                text.append(", ").append(count).append(' ').append(kind.name().toLowerCase(Locale.ROOT))
                        .append(count == 1 ? "" : "s");
        }
        return text.toString();
    }

    // "* name = value (default d)": the star marks a value changed; "  name -> value" a monitor, "  [name]" a button
    private static String line(ITweakEntry entry, String name) {
        if (entry instanceof TweakMonitor)
            return "  " + name + " -> " + ((TweakMonitor) entry).text();
        if (entry instanceof TweakButton)
            return "  [" + name + "]";
        Tweak<?> tweak = (Tweak<?>) entry;
        String line = (tweak.isChanged() ? "* " : "  ") + name + " = " + tweak.text();
        return tweak.isChanged() ? line + " (default " + tweak.defaultText() + ")" : line;
    }

    // "  [float 0..40]  File.java:12 (Class)"
    private static String details(ITweakEntry entry) {
        StringBuilder text = new StringBuilder("  [");
        if (entry instanceof Tweak) {
            Tweak<?> tweak = (Tweak<?>) entry;
            text.append(tweak.type().name().toLowerCase(Locale.ROOT));
            if (!tweak.constraints().isEmpty())
                text.append(' ').append(tweak.constraints());
        } else if (entry instanceof TweakMonitor) {
            text.append("monitor ").append(((TweakMonitor) entry).type().name().toLowerCase(Locale.ROOT));
        } else {
            text.append("button");
        }
        text.append(']');
        if (entry.site() != null)
            text.append("  ").append(entry.site());
        return text.toString();
    }

    private CommandResult tree(CommandContext context) {
        String search = context.getOr(SEARCH, "");
        int depth = context.getOr(DEPTH, Integer.MAX_VALUE);
        TweaksAccess.ITweakTree tree = tree(search);
        JSONObject data = new JSONObject().put("version", tree.version()).put(SEARCH, search);
        StringBuilder message = new StringBuilder();

        if (context.has(NODE)) {
            String path = context.get(NODE);
            TweaksAccess.ITweakNode node = tree.find(path);
            if (node == null)
                return CommandResult.error("No node " + path + " (see tweak tree)", data);
            data.put(NODE, node(tree, node, depth, message, 0));
        } else {
            JSONArray sections = new JSONArray();
            for (TweaksAccess.ITweakNode root : tree.roots())
                sections.put(node(tree, root, depth, message, 0));
            data.put("sections", sections);
        }
        return CommandResult.ok(message.toString().stripTrailing(), data);
    }

    // The node as JSON and as lines of text: its entries found, then its children down to depth levels (beyond, the
    // children without their entries nor children, "more": true)
    private static JSONObject node(TweaksAccess.ITweakTree tree, TweaksAccess.ITweakNode node, int depth,
                                   StringBuilder message, int indent) {
        JSONObject data = summary(node);
        String margin = "  ".repeat(indent);
        message.append(margin).append(node.name());
        if (node.changed() > 0)
            message.append("  (").append(node.changed()).append(" changed)");
        message.append('\n');

        JSONArray entries = new JSONArray();
        List<ITweakEntry> own = node.entries();
        for (int i = 0; i < own.size(); ++i) {
            if (!node.isFound(i))
                continue;
            ITweakEntry entry = own.get(i);
            entries.put(describe(entry).put("name", entry.name()));
            message.append(margin).append("  ").append(line(entry, entry.name())).append('\n');
        }
        data.put("entries", entries);

        JSONArray children = new JSONArray();
        for (TweaksAccess.ITweakNode child : node.children()) {
            if (tree.isSearching() && child.found() == 0)
                continue;
            if (depth > 0)
                children.put(node(tree, child, depth - 1, message, indent + 1));
            else
                children.put(summary(child).put("more", true));
        }
        data.put("children", children);
        return data;
    }

    private static JSONObject summary(TweaksAccess.ITweakNode node) {
        JSONObject data = new JSONObject()
                .put("path", node.path())
                .put("name", node.name())
                .put("changed", node.changed())
                .put("found", node.found());
        if (node.group() != null)
            data.put("group", node.group().name());
        return data;
    }

    private CommandResult press(CommandContext context) {
        ITweakEntry entry = entryOf(context);
        if (!(entry instanceof TweakButton))
            return CommandResult.error(entry.id() + " is a " + kindName(entry) + ", not a button", describe(entry));
        TweakButton button = (TweakButton) entry;
        if (button.press())
            return CommandResult.ok(button.id() + " pressed", describe(button));
        String failure = button.lastFailure();
        return CommandResult.error(failure == null ? button.id() + ": its group is closed"
                : button.id() + " failed: " + failure, describe(button));
    }

    private CommandResult get(CommandContext context) {
        ITweakEntry entry = entryOf(context);
        if (!(entry instanceof Tweak))
            return getOther(entry);
        Tweak<?> tweak = (Tweak<?>) entry;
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

    // A monitor read, or a button described
    private static CommandResult getOther(ITweakEntry entry) {
        StringBuilder message = new StringBuilder(entry.id());
        if (entry instanceof TweakMonitor)
            message.append(" -> ").append(((TweakMonitor) entry).text()).append("\nmonitor, ")
                    .append(((TweakMonitor) entry).type().name().toLowerCase(Locale.ROOT));
        else
            message.append("\nbutton (tweak press ").append(entry.id()).append(')');
        if (!entry.description().isEmpty())
            message.append('\n').append(entry.description());
        if (entry.site() != null)
            message.append("\ndeclared at ").append(entry.site());
        return CommandResult.ok(message.toString(), describe(entry));
    }

    private CommandResult reset(CommandContext context) {
        String id = context.get(ID);
        if (Tweaks.findEntry(id) == null) {
            TweaksAccess.ITweakTree tree = tree("");
            TweaksAccess.ITweakNode node = tree.find(id);
            if (node != null)
                return resetNode(tree, node);
        }
        Tweak<?> tweak = tweakOf(context);
        if (!tweak.isChanged())
            return CommandResult.ok(tweak.id() + " already has its default " + tweak.defaultText(), describe(tweak));
        tweak.reset();
        return CommandResult.ok(tweak.id() + " = " + tweak.text() + " (default)", describe(tweak));
    }

    // Every value under the node back to its default
    private static CommandResult resetNode(TweaksAccess.ITweakTree tree, TweaksAccess.ITweakNode node) {
        JSONArray ids = new JSONArray();
        List<String> names = new ArrayList<>();
        for (ITweakEntry entry : tree.entriesUnder(node)) {
            if (entry instanceof Tweak && ((Tweak<?>) entry).isChanged()) {
                ((Tweak<?>) entry).reset();
                ids.put(entry.id());
                names.add(entry.id());
            }
        }
        JSONObject data = new JSONObject().put(NODE, node.path()).put("reset", ids);
        return CommandResult.ok(names.isEmpty() ? "No value changed under " + node.path()
                : "Reset: " + String.join(", ", names), data);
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

    private static JSONObject describe(ITweakEntry entry) {
        if (entry instanceof Tweak)
            return describe((Tweak<?>) entry);
        JSONObject data = new JSONObject()
                .put("id", entry.id())
                .put("kind", kindName(entry))
                .put("description", entry.description());
        if (entry instanceof TweakMonitor) {
            TweakMonitor monitor = (TweakMonitor) entry;
            data.put("type", monitor.type().name().toLowerCase(Locale.ROOT)).put("value", monitor.text());
        } else if (((TweakButton) entry).lastFailure() != null) {
            data.put("failure", ((TweakButton) entry).lastFailure());
        }
        if (entry.site() != null)
            data.put("site", entry.site());
        if (entry.group() != null)
            data.put("group", entry.group().name());
        return data;
    }

    private static JSONObject describe(Tweak<?> tweak) {
        JSONObject data = new JSONObject()
                .put("id", tweak.id())
                .put("kind", kindName(tweak))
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
