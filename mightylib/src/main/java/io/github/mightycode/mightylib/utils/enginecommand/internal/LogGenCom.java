package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.main.internal.MainAccess;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.EngineLog;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.Option;
import io.github.mightycode.mightylib.utils.internal.LogFile;
import org.json.JSONArray;
import org.json.JSONObject;

import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.enumOf;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.suggest;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.argument;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.literal;

// The thresholds of the log of the engine of the command (the global one and the ones of the categories) and the
// log file
public final class LogGenCom extends BaseCommand {
    public static final String COMMAND_NAME = "log";

    private final Supplier<LogFile> file;

    public LogGenCom() {
        this(() -> MainAccess.engine().logFile(Views.engine()));
    }

    // The log file given (tests); it gives null without log file
    public LogGenCom(Supplier<LogFile> file) {
        super(ListGeneralCommand.Id(COMMAND_NAME), ECommandLevel.DEV,
                "The log of the engine: thresholds of the levels, global and by category, and its file");
        this.file = file;
    }

    @Override
    protected void syntax(CommandNode root) {
        // A category no message used yet is accepted: its messages may come later
        Option category = Option.of("category", "The threshold of this category instead of the global one")
                .value("category", suggest(() -> Log().knownCategories()));

        root.then(literal("level", "The thresholds: messages under the threshold of their category are dropped")
                .executes("The global threshold and the ones of the categories", context -> list())
                .then(literal("reset", "Back to the default thresholds (all of them, or the one of the category)")
                        .option(category)
                        .executes(context -> reset(context.getOr("category", null))))
                .then(argument("level", enumOf(ELogLevel.class), "debug, info, warning or error")
                        .option(category)
                        .executes("Sets the threshold",
                                context -> set(context.get("level"), context.getOr("category", null)))))
                .then(literal("file", "The log file of the session: path, size, full or not")
                        .executes(context -> file()));
    }

    private CommandResult file() {
        LogFile log = file.get();
        Path path = log == null ? null : log.path();
        if (path == null)
            return CommandResult.ok("No log file", new JSONObject().put("enabled", false));

        long size = log.size();
        boolean full = log.isFull();
        JSONObject data = new JSONObject()
                .put("enabled", true)
                .put("path", path.toString())
                .put("bytes", size)
                .put("maxBytes", log.maxBytes())
                .put("full", full);
        return CommandResult.ok("Log file " + path + ": " + size + " / " + log.maxBytes() + " bytes"
                + (full ? ", full: nothing more is written" : ""), data);
    }

    // The log of the engine that runs the command
    private static EngineLog Log() {
        return Engine.current().log();
    }

    private static CommandResult list() {
        EngineLog log = Log();
        ELogLevel global = log.getLevel();
        Map<String, ELogLevel> categories = log.categoryLevels();

        StringBuilder message = new StringBuilder("Global threshold: ").append(Name(global));
        JSONObject byCategory = new JSONObject();
        for (Map.Entry<String, ELogLevel> entry : categories.entrySet()) {
            message.append("\n  ").append(entry.getKey()).append(": ").append(Name(entry.getValue()));
            byCategory.put(entry.getKey(), Name(entry.getValue()));
        }

        JSONObject data = new JSONObject();
        data.put("global", Name(global));
        data.put("categories", byCategory);
        data.put("known", new JSONArray(log.knownCategories()));
        return CommandResult.ok(message.toString(), data);
    }

    private static CommandResult set(ELogLevel level, String category) {
        if (category == null) {
            Log().setLevel(level);
            return CommandResult.ok("Global threshold: " + Name(level));
        }

        Log().setLevel(category, level);
        return CommandResult.ok("Threshold of " + category + ": " + Name(level));
    }

    private static CommandResult reset(String category) {
        EngineLog log = Log();
        if (category == null) {
            log.resetLevels();
            return CommandResult.ok("Thresholds reset, global threshold: " + Name(log.getLevel()));
        }

        log.setLevel(category, null);
        return CommandResult.ok("Threshold of " + category + " reset: " + Name(log.getLevel(category))
                + " (the global one)");
    }

    private static String Name(ELogLevel level) {
        return level.name().toLowerCase(Locale.ROOT);
    }
}
