package io.github.mightycode.mightylib.utils.enginecommand.internal;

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
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandContext;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.code;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.argument;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.literal;

// The scripts of the engine: a piece of code run in the state of the scripts, the state itself, its memory
public final class LuaGenCom extends BaseCommand {
    public static final String COMMAND_NAME = "lua";

    // Names of the failed scripts in the message; all of them in the data
    private static final int SHOWN_FAILED = 10;
    private static final long KILOBYTE = 1024;

    private final Supplier<IScriptService> scripts;
    private final Supplier<List<HostModule>> modules;
    private final Supplier<Resources> resources;

    public LuaGenCom() {
        this(() -> Views.engine().scripting(), () -> Views.engine().registrations().scriptModules(),
                () -> Views.engine().resources());
    }

    /**
     * What the command reads when it runs (the tests give their own).
     *
     * @param resources the resources whose scripts are counted, giving null for none
     */
    LuaGenCom(Supplier<IScriptService> scripts, Supplier<List<HostModule>> modules, Supplier<Resources> resources) {
        super(ListGeneralCommand.Id(COMMAND_NAME), ECommandLevel.DEV,
                "The scripts of the engine: run a piece of code, the state of the scripts, its memory");
        this.scripts = Objects.requireNonNull(scripts, "scripts");
        this.modules = Objects.requireNonNull(modules, "modules");
        this.resources = Objects.requireNonNull(resources, "resources");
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
                .then(literal("gc", "Free the memory no script reaches any more")
                        .executes("A full collection: the memory of the state before and after", context -> gc()));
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
