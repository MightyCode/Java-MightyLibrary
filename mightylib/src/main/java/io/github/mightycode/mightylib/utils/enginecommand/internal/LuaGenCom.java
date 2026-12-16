package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityScriptApi;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.entities.internal.EntitiesAccess;
import io.github.mightycode.mightylib.entities.internal.EntityWorlds;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.script.ScriptData;
import io.github.mightycode.mightylib.scripting.HostFunction;
import io.github.mightycode.mightylib.scripting.HostModule;
import io.github.mightycode.mightylib.scripting.IScriptService;
import io.github.mightycode.mightylib.scripting.NoScriptService;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.scripting.internal.LuaScriptService;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.ArgumentType;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandContext;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.Option;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.code;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.argument;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.literal;

// The scripts of the engine: a piece of code run in the state of the scripts, the state itself, its memory, the API
// the plugins declared
public final class LuaGenCom extends BaseCommand {
    public static final String COMMAND_NAME = "lua";

    // Names of the failed scripts in the message; all of them in the data
    private static final int SHOWN_FAILED = 10;
    private static final long KILOBYTE = 1024;

    private final Supplier<IScriptService> scripts;
    private final Supplier<List<HostModule>> modules;
    private final Supplier<Resources> resources;
    private final Supplier<List<EntityWorld>> worlds;
    private final Supplier<EntityScriptApi> entityApi;
    // Where lua api --luals writes its file: the working folder of the game
    private final Supplier<Path> folder;

    // The file of the definitions of LuaLS, in the working folder of the game
    static final String LUALS_FILE = ".luals/mightylib.lua";
    private static final String JSON = "json";
    private static final String LUALS = "luals";
    private static final String SCRIPT = "script";
    private static final String RESTART = "restart";
    private static final String ALL = "all";

    public LuaGenCom() {
        this(() -> Views.engine().scripting(), () -> Views.engine().registrations().scriptModules(),
                () -> Views.engine().resources(), () -> EntityWorlds.of(Views.engine()).worlds(),
                () -> Views.engine().registrations().entityScripting(), () -> Paths.get("").toAbsolutePath());
    }

    LuaGenCom(Supplier<IScriptService> scripts, Supplier<List<HostModule>> modules, Supplier<Resources> resources,
              Supplier<List<EntityWorld>> worlds) {
        this(scripts, modules, resources, worlds, () -> EntityScriptApi.NONE, () -> Paths.get("").toAbsolutePath());
    }

    /**
     * What the command reads when it runs (the tests give their own).
     *
     * @param resources the resources whose scripts are counted, giving null for none
     * @param worlds    the worlds whose scripted entities are counted
     */
    LuaGenCom(Supplier<IScriptService> scripts, Supplier<List<HostModule>> modules, Supplier<Resources> resources,
              Supplier<List<EntityWorld>> worlds, Supplier<EntityScriptApi> entityApi, Supplier<Path> folder) {
        super(ListGeneralCommand.Id(COMMAND_NAME), ECommandLevel.DEV,
                "The scripts of the engine: run a piece of code, the state of the scripts, its memory, its API");
        this.scripts = Objects.requireNonNull(scripts, "scripts");
        this.modules = Objects.requireNonNull(modules, "modules");
        this.resources = Objects.requireNonNull(resources, "resources");
        this.worlds = Objects.requireNonNull(worlds, "worlds");
        this.entityApi = Objects.requireNonNull(entityApi, "entityApi");
        this.folder = Objects.requireNonNull(folder, "folder");
    }

    @Override
    protected void syntax(CommandNode root) {
        root.then(literal("eval", "Run a piece of code where the scripts run")
                        .then(argument("code", code(), "The code, as typed: an expression (its value is the answer) "
                                + "or statements; a global it writes stays for the next eval")
                                .executes("Run the code, answer the value of an expression", this::eval)))
                .then(literal("info", "The state of the scripts")
                        .executes("Language, memory, references alive, scripts loaded and failed, modules, budget",
                                context -> info()))
                .then(literal("api", "What the scripts can call, as the plugins declared it: modules, methods of the "
                        + "entities, components, callbacks")
                        .option(Option.of(JSON, "The whole API in the data, as the page of the manual reads it"))
                        .option(Option.of(LUALS, "Write the definitions of LuaLS (completion in an editor) into "
                                + LUALS_FILE + " of the working folder of the game"))
                        .executes("The API, one line per function", this::api))
                .then(literal("gc", "Free the memory no script reaches any more")
                        .executes("A full collection: the memory of the state before and after", context -> gc()))
                .then(literal("reload", "Run scripts again: their entities keep their fields and run the new "
                        + "version (onReload) from their next update")
                        .option(Option.of(RESTART, "Run init again for the entities, in place of onReload"))
                        .option(Option.of(ALL, "Every script loaded, changed or not"))
                        .then(argument(SCRIPT, scriptNames(), "A script loaded, run again even when its file did not "
                                + "change; without it, the scripts whose file changed since it was read")
                                .optional()
                                .executes("Reload the scripts, answer how many and their entities", this::reload)));
    }

    // The names of the scripts loaded, proposed
    private ArgumentType<String> scriptNames() {
        return new ArgumentType<>() {
            @Override
            public String parse(String word, CommandContext context) {
                return word;
            }

            @Override
            public Collection<String> complete(String start, CommandContext context) {
                return loadedScripts().stream().map(ScriptData::getDataName).collect(Collectors.toList());
            }

            @Override
            public String describe() {
                return "script";
            }
        };
    }

    // The scripts of the game loaded, in the order of their names
    private List<ScriptData> loadedScripts() {
        Resources read = resources.get();
        List<ScriptData> loaded = new ArrayList<>();
        if (read == null)
            return loaded;
        List<String> names = new ArrayList<>(read.getResourceNames(ScriptData.class));
        names.remove(Resources.FALLBACK_NAME);
        names.sort(null);
        for (String name : names) {
            ScriptData script = read.getResource(ScriptData.class, name);
            if (script != null && script.isLoaded())
                loaded.add(script);
        }
        return loaded;
    }

    private CommandResult reload(CommandContext context) {
        Resources read = resources.get();
        if (read == null)
            return CommandResult.error("No resources: no script to reload");
        String named = context.getOr(SCRIPT, null);
        boolean all = context.has(ALL);
        boolean restart = context.has(RESTART);
        if (named != null && all)
            return CommandResult.error("A script or --all, not both");

        List<ScriptData> chosen = new ArrayList<>();
        if (named != null) {
            ScriptData script = read.isExistingResource(ScriptData.class, named)
                    ? read.getResource(ScriptData.class, named) : null;
            if (script == null || !script.isLoaded() || named.equals(Resources.FALLBACK_NAME))
                return CommandResult.error("No script loaded named " + named + " (" + ScriptData.PathOf(named)
                        + "); lua info lists the scripts");
            chosen.add(script);
        } else {
            for (ScriptData script : loadedScripts()) {
                if (all || script.sourceChanged())
                    chosen.add(script);
            }
        }

        // The entities of each script, in the worlds: rebound at their next update
        Map<String, Integer> entities = new TreeMap<>();
        for (ScriptData script : chosen)
            entities.put(script.getDataName(), 0);
        for (EntityWorld world : worlds.get()) {
            for (Entity entity : world.entities()) {
                ScriptComponent script = entity.component(ScriptComponent.class);
                if (script == null || !entities.containsKey(script.script()))
                    continue;
                entities.merge(script.script(), 1, Integer::sum);
                if (restart)
                    EntitiesAccess.scriptReloads().restart(entity);
            }
        }
        for (ScriptData script : chosen)
            read.reload(script);

        JSONArray list = new JSONArray();
        int total = 0;
        for (Map.Entry<String, Integer> entry : entities.entrySet()) {
            list.put(new JSONObject().put("script", entry.getKey()).put("entities", entry.getValue()));
            total += entry.getValue();
        }
        JSONObject data = new JSONObject().put("scripts", list).put("entities", total).put("restart", restart);
        if (chosen.isEmpty())
            return CommandResult.ok("No script changed since it was read (lua reload <script> or --all to run them "
                    + "again anyway)", data);
        StringBuilder message = new StringBuilder("Reloading ").append(chosen.size())
                .append(chosen.size() == 1 ? " script" : " scripts").append(" (")
                .append(String.join(", ", entities.keySet().stream().limit(SHOWN_FAILED)
                        .collect(Collectors.toList()))).append(chosen.size() > SHOWN_FAILED ? ", ..." : "")
                .append("): ").append(total).append(total == 1 ? " entity runs" : " entities run")
                .append(" the new version from its next update")
                .append(restart ? ", init run again" : "");
        return CommandResult.ok(message.toString(), data);
    }

    // Why no script runs, for the answer of a command
    private static String Unavailable(IScriptService service) {
        String reason = service instanceof NoScriptService ? ((NoScriptService) service).reason() : service.language();
        return "No script runs in this engine (" + reason + ")";
    }

    private CommandResult eval(CommandContext context) {
        String code = context.get("code");
        try {
            String value = scripts.get().eval(code);
            return CommandResult.ok(value.isEmpty() ? "(no value)" : value, new JSONObject().put("value", value));
        } catch (ScriptException e) {
            // The message of the script: its line in the code typed, and its stack
            return CommandResult.error(e.getMessage());
        }
    }

    private CommandResult info() {
        IScriptService service = scripts.get();
        JSONObject data = new JSONObject();
        data.put("language", service.language());
        data.put("available", service.available());
        data.put("memoryBytes", service.memoryBytes());
        data.put("liveReferences", service.liveReferences());

        StringBuilder message = new StringBuilder();
        if (service.available())
            message.append(service.language()).append(": ").append(Kilobytes(service.memoryBytes())).append(", ")
                    .append(service.liveReferences()).append(" reference(s) alive");
        else
            message.append(Unavailable(service));

        describeScripts(data, message);
        describeEntityScripts(data, message);
        describeModules(data, message);

        if (service instanceof LuaScriptService) {
            int budget = ((LuaScriptService) service).budgetTweak().get();
            data.put("budget", budget);
            message.append("\nBudget: ").append(budget == 0 ? "no limit"
                    : budget + " instructions per call").append(" (tweak scripting.budget)");
        }
        return CommandResult.ok(message.toString(), data);
    }

    private void describeScripts(JSONObject data, StringBuilder message) {
        Resources read = resources.get();
        if (read == null)
            return;

        int loaded = 0;
        List<String> failed = new ArrayList<>();
        List<String> names = new ArrayList<>(read.getResourceNames(ScriptData.class));
        // The script used in place of the failed ones is not one of the game
        names.remove(Resources.FALLBACK_NAME);
        names.sort(null);
        for (String name : names) {
            ScriptData script = read.getResource(ScriptData.class, name);
            if (script == null)
                continue;
            if (script.isLoaded())
                ++loaded;
            else if (script.hasFailed())
                failed.add(name);
        }

        data.put("scripts", new JSONObject().put("known", names.size()).put("loaded", loaded)
                .put("failed", new JSONArray(failed)));
        message.append("\nScripts: ").append(loaded).append(" loaded of ").append(names.size()).append(", ")
                .append(failed.size()).append(" failed");
        if (!failed.isEmpty()) {
            List<String> shown = failed.subList(0, Math.min(SHOWN_FAILED, failed.size()));
            message.append(" (").append(String.join(", ", shown)).append(failed.size() > shown.size() ? ", ..." : "")
                    .append(')');
        }
    }

    // The scripts of the entities of the worlds: entities and disabled ones by script, in the order of the names;
    // nothing without scripted entity
    private void describeEntityScripts(JSONObject data, StringBuilder message) {
        Map<String, int[]> counts = new TreeMap<>();
        JSONArray disabled = new JSONArray();
        for (EntityWorld world : worlds.get()) {
            for (Entity entity : world.entities()) {
                ScriptComponent script = entity.component(ScriptComponent.class);
                if (script == null)
                    continue;
                int[] count = counts.computeIfAbsent(script.script(), name -> new int[2]);
                ++count[0];
                if (script.isDisabled()) {
                    ++count[1];
                    disabled.put(new JSONObject().put("world", world.name()).put("entity", entity.toString())
                            .put("script", script.script()).put("failure", script.failure()));
                }
            }
        }
        if (counts.isEmpty())
            return;
        JSONArray array = new JSONArray();
        int entities = 0;
        int off = 0;
        for (Map.Entry<String, int[]> entry : counts.entrySet()) {
            array.put(new JSONObject().put("script", entry.getKey()).put("entities", entry.getValue()[0])
                    .put("disabled", entry.getValue()[1]));
            entities += entry.getValue()[0];
            off += entry.getValue()[1];
        }
        data.put("entityScripts", new JSONObject().put("scripts", array).put("disabled", disabled));
        message.append("\nEntity scripts: ").append(entities).append(entities == 1 ? " entity" : " entities")
                .append(" of ").append(counts.size()).append(counts.size() == 1 ? " script" : " scripts")
                .append(", ").append(off).append(" disabled");
        for (int i = 0; i < Math.min(SHOWN_FAILED, disabled.length()); ++i) {
            JSONObject entry = disabled.getJSONObject(i);
            message.append("\n  ").append(entry.getString("entity")).append(" (").append(entry.getString("script"))
                    .append("): ").append(entry.getString("failure"));
        }
        if (disabled.length() > SHOWN_FAILED)
            message.append("\n  ... ").append(disabled.length() - SHOWN_FAILED).append(" more in the data");
    }

    private void describeModules(JSONObject data, StringBuilder message) {
        JSONArray array = new JSONArray();
        List<HostModule> registered = modules.get();
        message.append("\nModules: ").append(registered.isEmpty() ? "none" : "");
        boolean first = true;
        for (HostModule module : registered) {
            JSONArray functions = new JSONArray();
            for (HostFunction function : module.functions())
                functions.put(new JSONObject().put("name", function.name())
                        .put("signature", function.signature().toString()).put("plugin", function.plugin()));
            array.put(new JSONObject().put("name", module.name()).put("plugin", module.plugin())
                    .put("functions", functions));

            message.append(first ? "" : ", ").append(module.name()).append(" (").append(module.functions().size())
                    .append(module.functions().size() == 1 ? " function)" : " functions)");
            first = false;
        }
        data.put("modules", array);
    }

    private CommandResult api(CommandContext context) {
        if (context.has(LUALS) && context.has(JSON))
            return CommandResult.error("lua api: --json or --luals, not both");
        ScriptApi api = new ScriptApi(modules.get(), entityApi.get());
        JSONObject data = api.toJson();
        int functions = 0;
        for (int index = 0; index < data.getJSONArray("modules").length(); ++index)
            functions += data.getJSONArray("modules").getJSONObject(index).getJSONArray("functions").length();
        String counts = data.getJSONArray("modules").length() + " module(s) (" + functions + " function(s)), "
                + data.getJSONArray("methods").length() + " method(s) and field(s) of the entities, "
                + data.getJSONArray("components").length() + " component(s), "
                + data.getJSONArray("callbacks").length() + " callback(s)";
        if (context.has(LUALS)) {
            Path file = folder.get().resolve(LUALS_FILE);
            try {
                Files.createDirectories(file.getParent());
                Files.write(file, api.luals().getBytes(StandardCharsets.UTF_8));
            } catch (IOException e) {
                return CommandResult.error("The definitions of LuaLS can't be written into " + file + ": " + e);
            }
            return CommandResult.ok("Definitions of LuaLS written into " + file + " (" + counts + "): add the folder "
                    + "to the workspace of the Lua extension (Lua.workspace.library)", new JSONObject()
                    .put("file", file.toString()));
        }
        if (context.has(JSON))
            return CommandResult.ok("API of the scripts: " + counts, data);
        return CommandResult.ok(api.text(), new JSONObject().put("counts", counts));
    }

    private CommandResult gc() {
        IScriptService service = scripts.get();
        if (!service.available())
            return CommandResult.error(Unavailable(service));

        long before = service.memoryBytes();
        long after = service.collectGarbage();
        return CommandResult.ok("Memory of the scripts: " + Kilobytes(before) + " -> " + Kilobytes(after),
                new JSONObject().put("beforeBytes", before).put("afterBytes", after));
    }

    private static String Kilobytes(long bytes) {
        return (bytes + KILOBYTE / 2) / KILOBYTE + " KB";
    }
}
