package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.registry.ScriptingSection;
import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.HostFunction;
import io.github.mightycode.mightylib.scripting.IHostCall;
import io.github.mightycode.mightylib.scripting.IHostFunction;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.IScriptFunction;
import io.github.mightycode.mightylib.scripting.IScriptRef;
import io.github.mightycode.mightylib.scripting.IScriptService;
import io.github.mightycode.mightylib.scripting.ModuleGlue;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.scripting.ScriptSignature;
import io.github.mightycode.mightylib.scripting.internal.LuaScriptService;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.CommandOwner;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.Commands;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.ArgumentType;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandContext;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * The module {@code commands} of the scripts: the commands a script declares ({@code commands.declare { name =, level
 * =, description =, args =, sub =, run = function(args, out) end }}), with the same help, completion and errors as
 * the commands of Java. Their identifier takes the namespace of the script (its first folder: {@code demo:spawn} for
 * {@code scripts/demo/spawner.lua}); their owner is the script ({@link CommandOwner#Script}), so that they are
 * removed and declared again at each version of the file (those of the version that runs given back when the new one
 * fails), and removed when it is unloaded. An error of the script in run fails the command at its line, without
 * disabling anything. Written in Lua by its glue ({@link #GLUE_PATH}).
 */
public final class ScriptCommands {
    public static final String MODULE = "commands";
    /** The glue in the sources of the engine. */
    public static final String GLUE_PATH = "assets/mightylib/scripting/commands.lua";
    private static final String GLUE_FILE = "mightylib/scripting/commands.lua";
    // The namespace of the commands of a script at the root of the scripts
    private static final String ROOT_NAMESPACE = "scripts";

    private ScriptCommands() {}

    /** Registers the module commands and its glue. */
    public static void Register(ScriptingSection scripting) {
        scripting.module(MODULE)
                .scriptFunction("declare", ScriptSignature.of("Declares a command of the console, at the top of the "
                        + "file of the script: { name =, level = \"user\"|\"cheat\"|\"dev\" (dev by default), "
                        + "description =, args = { { \"count\", \"int\", optional = true, description = } }, sub = { "
                        + "name = { ... } }, run = function(args, out) end }. Types: int, number, bool, word, text "
                        + "(the rest of the line), choice (choices = { ... }). run reads args by name and writes "
                        + "out.message and out.data (or returns the message); an error in it fails the command. "
                        + "Declared again at each version of the script").argument("command", EScriptType.TABLE))
                .glue(new ModuleGlue(GLUE_FILE, ScriptCommands::ReadGlue, HostFunctions(), State::Loaded));
    }

    private static byte[] ReadGlue() {
        try (InputStream input = ScriptCommands.class.getResourceAsStream("/" + GLUE_PATH)) {
            if (input == null)
                throw new IllegalStateException("The glue of the module commands " + GLUE_PATH + " is not in the "
                        + "engine");
            return input.readAllBytes();
        } catch (IOException e) {
            throw new IllegalStateException("The glue of the module commands " + GLUE_PATH + " cannot be read", e);
        }
    }

    /**
     * The namespace of the commands of a script file: its first folder ({@code scripts/demo/spawner.lua} gives
     * {@code demo}), {@code scripts} for a file at the root or a folder that is no namespace.
     */
    public static String NamespaceOf(String file) {
        String name = file.startsWith("scripts/") ? file.substring("scripts/".length()) : file;
        int slash = name.indexOf('/');
        if (slash <= 0)
            return ROOT_NAMESPACE;
        String folder = name.substring(0, slash);
        return Identifier.IsNamespace(folder) ? folder : ROOT_NAMESPACE;
    }

    /**
     * The commands the scripts of this service register in, in place of those of the engine of the thread (tests).
     * Main thread.
     */
    public static void UseCommands(IScriptService service, Commands commands) {
        State.Of(service).commands = () -> commands;
    }

    private static List<HostFunction> HostFunctions() {
        return List.of(
                Host("command", ScriptSignature.of("A command of a file at the line of its declaration")
                        .argument("file", EScriptType.STRING).argument("line", EScriptType.INTEGER)
                        .argument("name", EScriptType.STRING).argument("level", EScriptType.STRING)
                        .argument("description", EScriptType.STRING).returns("command", EScriptType.INTEGER)
                        .returns("root", EScriptType.INTEGER), call -> State.Of(call.service()).command(call)),
                Host("literal", ScriptSignature.of("A sub-command under a node").argument("command",
                                EScriptType.INTEGER).argument("parent", EScriptType.INTEGER)
                        .argument("name", EScriptType.STRING).argument("description", EScriptType.STRING)
                        .returns("node", EScriptType.INTEGER), call -> State.Of(call.service()).literal(call)),
                Host("argument", ScriptSignature.of("An argument under a node").argument("command",
                                EScriptType.INTEGER).argument("parent", EScriptType.INTEGER)
                        .argument("name", EScriptType.STRING).argument("type", EScriptType.STRING)
                        .argument("optional", EScriptType.BOOLEAN).argument("description", EScriptType.STRING)
                        .optional("choices", EScriptType.STRING).returns("node", EScriptType.INTEGER),
                        call -> State.Of(call.service()).argument(call)),
                Host("executes", ScriptSignature.of("The branch ending at a node runs").argument("command",
                                EScriptType.INTEGER).argument("node", EScriptType.INTEGER)
                        .argument("description", EScriptType.STRING),
                        call -> State.Of(call.service()).executes(call)),
                Host("register", ScriptSignature.of("The command declared registered").argument("command",
                        EScriptType.INTEGER), call -> State.Of(call.service()).register(call)));
    }

    private static HostFunction Host(String name, ScriptSignature signature, IHostFunction body) {
        return new HostFunction("host", name, signature, body, Identifier.ENGINE_NAMESPACE);
    }

    // A node of the syntax a script declares
    private static final class Node {
        final String name;
        final String description;
        // Null for a sub-command (literal) and the root
        final ArgumentType<?> type;
        final boolean optional;
        final Node parent;
        final List<Node> children = new ArrayList<>();
        // The branch ending here runs, with this description; null when it does not
        String executes;

        Node(String name, String description, ArgumentType<?> type, boolean optional, Node parent) {
            this.name = name;
            this.description = description;
            this.type = type;
            this.optional = optional;
            this.parent = parent;
        }
    }

    // A command of a script: its syntax replayed from the nodes the script declared, its branches run by the glue
    private static final class ScriptCommand extends BaseCommand {
        private final State state;
        private final int index;
        private final String file;
        private final List<Node> nodes;

        ScriptCommand(State state, int index, String file, Identifier id, ECommandLevel level, String description,
                      List<Node> nodes) {
            super(id, level, description);
            this.state = state;
            this.index = index;
            this.file = file;
            this.nodes = nodes;
        }

        @Override
        protected void syntax(CommandNode root) {
            build(root, nodes.get(0));
        }

        private void build(CommandNode made, Node node) {
            if (node.executes != null) {
                int place = nodes.indexOf(node);
                made.executes(node.executes.isEmpty() ? null : node.executes,
                        context -> state.run(this, place, context));
            }
            for (Node child : node.children) {
                CommandNode next = child.type == null ? CommandNode.literal(child.name, child.description)
                        : CommandNode.argument(child.name, child.type, child.description);
                if (child.optional)
                    next.optional();
                build(next, child);
                made.then(next);
            }
        }

        @Override
        public String toString() {
            return getId() + " (" + file + ")";
        }
    }

    // The commands of the scripts of one service, main thread
    private static final class State implements LuaScriptService.IFileListener {
        private final LuaScriptService service;
        private final IScriptFunction argFunction;
        private final IScriptFunction runFunction;
        private final IScriptFunction forgetFunction;
        Supplier<Commands> commands = () -> {
            Engine engine = Engine.currentOrNull();
            return engine == null ? null : engine.commands();
        };
        // The commands being declared, registered or replaced, by their integer
        private final Map<Integer, Declared> declared = new HashMap<>();
        // The integers of the commands of each file
        private final Map<String, List<Integer>> byFile = new HashMap<>();
        // The files running that declared a command
        private final Set<String> declaring = new HashSet<>();
        // By file running, the integers of the commands its new version replaced, out of the registry: forgotten when
        // the run succeeds, registered again when it fails
        private final Map<String, List<Integer>> replaced = new HashMap<>();
        private int next;

        private static final class Declared {
            final String file;
            final Identifier id;
            final ECommandLevel level;
            final String description;
            final List<Node> nodes = new ArrayList<>();
            // Null until registered (a declaration refused)
            ScriptCommand command;

            Declared(String file, Identifier id, ECommandLevel level, String description) {
                this.file = file;
                this.id = id;
                this.level = level;
                this.description = description;
            }
        }

        private State(LuaScriptService service, IScriptRef glue) {
            this.service = service;
            argFunction = glue.function("arg");
            runFunction = glue.function("run");
            forgetFunction = glue.function("forget");
        }

        static void Loaded(IScriptService service, IScriptRef glue) {
            if (!(service instanceof LuaScriptService))
                throw new IllegalStateException("The module commands runs in the Lua service, not " + service);
            LuaScriptService lua = (LuaScriptService) service;
            State state = new State(lua, glue);
            lua.attach(State.class, state);
            lua.addFileListener(state);
        }

        static State Of(IScriptService service) {
            State state = service instanceof LuaScriptService
                    ? ((LuaScriptService) service).attachment(State.class) : null;
            if (state == null)
                throw new IllegalStateException("The module commands is not loaded in this service");
            return state;
        }

        // Declaration

        void command(IHostCall call) {
            String file = call.string(0);
            String name = call.string(2);
            // The first command of a new version: those of the previous one are put aside until it ran
            if (declaring.add(file) && byFile.containsKey(file)) {
                replaced.put(file, byFile.remove(file));
                unregister(file);
            }
            Identifier id;
            try {
                id = Identifier.of(NamespaceOf(file), name);
            } catch (IllegalArgumentException e) {
                throw new ScriptException("commands.declare: " + e.getMessage());
            }
            ECommandLevel level = ECommandLevel.valueOf(call.string(3).toUpperCase(Locale.ROOT));
            Declared made = new Declared(file, id, level, call.string(4));
            made.nodes.add(new Node(name, call.string(4), null, false, null));
            int index = ++next;
            declared.put(index, made);
            byFile.computeIfAbsent(file, key -> new ArrayList<>()).add(index);
            call.result((long) index);
            call.result(0L);
        }

        private Declared declaredOf(IHostCall call) {
            Declared made = declared.get(call.intValue(0));
            if (made == null)
                throw new IllegalStateException("No command being declared " + call.intValue(0));
            return made;
        }

        private Node add(Declared made, IHostCall call, Node node) {
            Node parent = made.nodes.get(call.intValue(1));
            parent.children.add(node);
            made.nodes.add(node);
            call.result((long) (made.nodes.size() - 1));
            return node;
        }

        void literal(IHostCall call) {
            Declared made = declaredOf(call);
            add(made, call, new Node(call.string(2), call.string(3), null, false,
                    made.nodes.get(call.intValue(1))));
        }

        void argument(IHostCall call) {
            Declared made = declaredOf(call);
            String name = call.string(2);
            ArgumentType<?> type;
            switch (call.string(3)) {
                case "int":
                    type = Arguments.integer();
                    break;
                case "number":
                    type = Arguments.decimal();
                    break;
                case "bool":
                    type = Arguments.bool();
                    break;
                case "text":
                    type = Arguments.text();
                    break;
                case "choice":
                    type = Arguments.choice(call.string(6).split("\n", -1));
                    break;
                default:
                    type = Arguments.word();
                    break;
            }
            add(made, call, new Node(name, call.string(5), type, call.bool(4), made.nodes.get(call.intValue(1))));
        }

        void executes(IHostCall call) {
            Declared made = declaredOf(call);
            made.nodes.get(call.intValue(1)).executes = call.string(2);
        }

        void register(IHostCall call) {
            int index = call.intValue(0);
            Declared made = declaredOf(call);
            Commands target = commands.get();
            if (target == null)
                throw new ScriptException("commands.declare: " + made.id + ": this engine has no commands");
            ScriptCommand command = new ScriptCommand(this, index, made.file, made.id, made.level, made.description,
                    made.nodes);
            try {
                target.register(command, CommandOwner.Script(made.file));
            } catch (IllegalArgumentException | IllegalStateException e) {
                // Taken by another owner, or a syntax refused
                throw new ScriptException("commands.declare: " + made.id + ": " + e.getMessage());
            }
            made.command = command;
        }

        // Runs

        CommandResult run(ScriptCommand command, int place, CommandContext context) {
            List<Node> path = new ArrayList<>();
            for (Node node = command.nodes.get(place); node != null; node = node.parent)
                path.add(node);
            for (Node node : path) {
                if (node.type == null || !context.has(node.name))
                    continue;
                Object value = context.get(node.name);
                IScriptCall arg = argFunction.call().arg(node.name);
                if (value instanceof Integer)
                    arg.arg((long) (Integer) value);
                else if (value instanceof Double)
                    arg.arg((double) (Double) value);
                else if (value instanceof Boolean)
                    arg.arg((boolean) (Boolean) value);
                else
                    arg.arg(String.valueOf(value));
                arg.invoke();
            }
            IScriptCall call = runFunction.call().arg((long) command.index).arg((long) place);
            if (!call.invoke(2))
                return CommandResult.error(FirstLine(service.lastError()));
            JSONObject data;
            try {
                data = new JSONObject(call.string(1));
            } catch (JSONException e) {
                data = new JSONObject();
            }
            return CommandResult.ok(call.string(0), data);
        }

        private static String FirstLine(String message) {
            if (message == null)
                return "unknown error of the script";
            int end = message.indexOf('\n');
            return end < 0 ? message : message.substring(0, end).trim();
        }

        // Files

        // The commands of a file removed, their functions forgotten
        private void removeAll(String file) {
            List<Integer> indices = byFile.remove(file);
            if (indices == null)
                return;
            unregister(file);
            forget(indices);
        }

        private void unregister(String file) {
            Commands target = commands.get();
            if (target != null)
                target.removeOwnedBy(CommandOwner.Script(file));
        }

        private void forget(List<Integer> indices) {
            for (int index : indices) {
                declared.remove(index);
                forgetFunction.call().arg((long) index).invoke();
            }
        }

        // The commands put aside by a version that failed, registered again
        private void giveBack(String file, List<Integer> indices) {
            byFile.put(file, indices);
            Commands target = commands.get();
            if (target == null)
                return;
            for (int index : indices) {
                ScriptCommand command = declared.get(index).command;
                if (command != null)
                    target.register(command, CommandOwner.Script(file));
            }
        }

        @Override
        public void running(String file) {
            // Its first declaration says what it replaces
        }

        @Override
        public void ran(String file, boolean ok) {
            boolean declaredSome = declaring.remove(file);
            List<Integer> previous = replaced.remove(file);
            // A new version that declares nothing, or a version that fails after a declaration: what the file has
            // now goes
            if (ok != declaredSome)
                removeAll(file);
            if (previous == null)
                return;
            if (ok)
                forget(previous);
            else
                giveBack(file, previous);
        }

        @Override
        public void unloaded(String file) {
            removeAll(file);
        }
    }
}
