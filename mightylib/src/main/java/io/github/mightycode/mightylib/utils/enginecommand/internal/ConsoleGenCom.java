package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.console.internal.ConsoleLog;
import io.github.mightycode.mightylib.console.IConsoleService;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.main.internal.MainAccess;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandContext;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.Option;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.choice;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.enumOf;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.integer;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.longValue;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.argument;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.literal;

/**
 * Drive the in-game console and read its log (program output and commands of every source).
 */
public final class ConsoleGenCom extends BaseCommand {
    public static final String COMMAND_NAME = "console";
    private static final int DEFAULT_LOG_LINES = 20;
    private static final int DEFAULT_HISTORY_LINES = 20;


    public ConsoleGenCom() {
        super(ListGeneralCommand.Id(COMMAND_NAME), ECommandLevel.USER,
                "Drive the in-game console and read its log");
    }

    @Override
    protected void syntax(CommandNode root) {
        root.executes("Mode of the in-game console (closed, overlay, detached)",
                        context -> status(Views.engine().console()))
                .then(drive("open", "The console over the main window (²)", IConsoleService::open))
                .then(drive("close", "Close the console", IConsoleService::close))
                .then(drive("toggle", "Open the console, or close it", IConsoleService::toggle))
                .then(drive("detach", "The console in a window of its own (F2)", IConsoleService::detach))
                .then(drive("attach", "The console back on the main window", IConsoleService::attach))
                .then(literal("clear", "Clear the lines of the console").executes(context -> {
                    ConsoleLog log = consoleLog();
                    if (log == null)
                        return CommandResult.error("No console log");
                    // Below DEV, only for the source and the levels below: the developer keeps the log
                    log.clear(context.currentLevel());
                    return CommandResult.ok("");
                }))
                // The player may see and empty their own history, in release too
                .then(literal("history", "The last commands typed in the console, kept between the sessions")
                        .executes(context -> history(DEFAULT_HISTORY_LINES))
                        .then(literal("clear", "Forget the commands typed in the console").executes(context -> {
                            IConsoleService console = Views.engine().console();
                            if (console == null || Views.engine().config().getConsoleHistorySize() == 0)
                                return noHistory(console);
                            console.clearHistory();
                            return CommandResult.ok("History of the console cleared");
                        }))
                        .then(argument("count", integer(1, Integer.MAX_VALUE),
                                "Number of lines shown (" + DEFAULT_HISTORY_LINES + " by default)")
                                .executes(context -> history(context.get("count")))))
                // The whole log (program output included) is for the developer
                .then(literal("log", "The last lines of the log, with their id").level(ECommandLevel.DEV)
                        .executes(context -> log(consoleLog(), DEFAULT_LOG_LINES, null))
                        .then(literal("since", "The lines written after the line with this id")
                                .then(argument("id", longValue(0, Long.MAX_VALUE), "Id of a line")
                                        .executes(context -> log(consoleLog(), 0, context.get("id")))))
                        .then(argument("count", integer(1, Integer.MAX_VALUE),
                                "Number of lines (" + DEFAULT_LOG_LINES + " by default)")
                                .executes(context -> log(consoleLog(), context.get("count"), null))))
                .then(literal("copy", "Copy the last lines of the console to the clipboard, as shown"
                        + " (the program output and the data only when they are shown)")
                        .option(Option.of("all", "Copy the program output and the data too, even when the console hides them")
                                .level(ECommandLevel.DEV))
                        .executes("Copy every line of the console", context -> copy(context, 0))
                        .then(argument("count", integer(1, Integer.MAX_VALUE), "Number of lines, the last ones")
                                .executes(context -> copy(context, context.get("count")))))
                // The program output is seen in DEV only
                .then(literal("level", "The messages of the log (Logger) shown: this level and the more severe ones")
                        .level(ECommandLevel.DEV)
                        .executes(context -> logLevel(null))
                        .then(argument("level", enumOf(ELogLevel.class), "debug, info, warning or error")
                                .executes(context -> logLevel(context.get("level")))))
                .then(literal("logs", "Show or hide the program output (stdout, stderr, messages of the log) in the console")
                        .level(ECommandLevel.DEV)
                        .executes(context -> logs(null))
                        .then(argument("state", choice("on", "off"), "Show the program output or hide it")
                                .executes(context -> logs(context.get("state").equals("on")))))
                // The data of the results is seen in DEV only
                .then(literal("data", "Show or hide the data of the command results (JSON) in the console")
                        .level(ECommandLevel.DEV)
                        .executes(context -> data(null))
                        .then(argument("state", choice("on", "off"), "Show the data or hide it")
                                .executes(context -> data(context.get("state").equals("on")))))
                .then(literal("follow", "Receive every new line of the log (debug server, see DebugServer)")
                        .level(ECommandLevel.DEV)
                        .executes(context -> follow(true))
                        .then(argument("state", choice("on", "off"), "Follow the log or stop")
                                .executes(context -> follow(context.get("state").equals("on")))));
    }

    // A sub-command that acts on the console
    private static CommandNode drive(String word, String description, Consumer<IConsoleService> action) {
        return literal(word, description).executes(context -> {
            IConsoleService console = Views.engine().console();
            if (console == null)
                return status(null);

            action.accept(console);
            return status(console);
        });
    }

    // What the console of the engine shows, null without console nor debug mode
    private static ConsoleLog consoleLog() {
        return MainAccess.engine().consoleLog(Views.engine());
    }

    private static CommandResult copy(CommandContext context, int count) {
        IConsoleService console = Views.engine().console();
        if (console == null)
            return status(null);

        // Commands run on the main thread just after their echo: the newest COMMAND line is this one, not copied
        ConsoleLog log = consoleLog();
        long echo = log == null ? 0 : log.newestId(ConsoleLog.EType.COMMAND);
        String text = console.copyLast(count, context.currentLevel(), context.has("all"),
                echo > 0 ? echo - 1 : Long.MAX_VALUE);
        if (text.isEmpty())
            return CommandResult.ok("No line to copy", new JSONObject().put("lines", 0).put("chars", 0));

        int lines = text.split("\n", -1).length;
        return CommandResult.ok(lines + (lines == 1 ? " line copied" : " lines copied"),
                new JSONObject().put("lines", lines).put("chars", text.length()));
    }

    // The last count lines in the message, every line in the data
    private static CommandResult history(int count) {
        IConsoleService console = Views.engine().console();
        if (console == null || Views.engine().config().getConsoleHistorySize() == 0)
            return noHistory(console);

        List<String> lines = console.getHistory();
        if (lines.isEmpty())
            return CommandResult.ok("No command in the history", new JSONObject().put("lines", new JSONArray()));

        StringBuilder message = new StringBuilder();
        for (int i = Math.max(0, lines.size() - count); i < lines.size(); ++i) {
            if (message.length() > 0)
                message.append('\n');
            message.append(lines.get(i));
        }
        return CommandResult.ok(message.toString(), new JSONObject().put("lines", new JSONArray(lines)));
    }

    private static CommandResult noHistory(IConsoleService console) {
        return console == null ? status(null) : CommandResult.error("The console keeps no history");
    }

    // null: switch
    private static CommandResult logs(Boolean shown) {
        IConsoleService console = Views.engine().console();
        if (console == null)
            return status(null);

        console.setLogsShown(shown == null ? !console.areLogsShown() : shown);
        return CommandResult.ok(console.areLogsShown() ? "Logs shown" : "Logs hidden",
                new JSONObject().put("logsShown", console.areLogsShown()));
    }

    // null: the current level
    private static CommandResult logLevel(ELogLevel level) {
        IConsoleService console = Views.engine().console();
        if (console == null)
            return status(null);

        if (level != null)
            console.setLogLevel(level);
        String name = console.getLogLevel().name().toLowerCase(Locale.ROOT);
        return CommandResult.ok("Log messages shown from " + name, new JSONObject().put("logLevel", name));
    }

    // null: switch
    private static CommandResult data(Boolean shown) {
        IConsoleService console = Views.engine().console();
        if (console == null)
            return status(null);

        console.setDataShown(shown == null ? !console.isDataShown() : shown);
        return CommandResult.ok(console.isDataShown() ? "Data shown" : "Data hidden",
                new JSONObject().put("dataShown", console.isDataShown()));
    }

    private CommandResult follow(boolean on) {
        Engine engine = Views.engine();
        if (MainAccess.engine().consoleLog(engine) == null)
            return CommandResult.error("No console log: enable the console or the debug mode");
        if (!commands().getCurrentSource().setFollowLog(on))
            return CommandResult.error("The source " + commands().getCurrentSource().name() + " can't follow the console log");

        return CommandResult.ok(on ? "Following the console log" : "Console log no longer followed");
    }

    private static CommandResult status(IConsoleService console) {
        if (console == null)
            return CommandResult.error("The console is disabled (EngineConfig.setCommandAccess)");

        return CommandResult.ok("Console " + console.getMode().name().toLowerCase(Locale.ROOT), console.stateJson());
    }

    // The last lines, or the lines after the id (when not null)
    private static CommandResult log(ConsoleLog log, int count, Long since) {
        if (log == null)
            return CommandResult.error("No console log: enable the console or the debug mode");

        List<ConsoleLog.Line> lines = since == null ? log.last(count) : log.since(since);

        JSONArray array = new JSONArray();
        for (ConsoleLog.Line line : lines) {
            array.put(new JSONObject()
                    .put("id", line.getId())
                    .put("type", line.getType().name())
                    .put("level", line.getLevel().name())
                    .put("source", line.getSource() == null ? JSONObject.NULL : line.getSource())
                    .put("text", line.getText()));
        }

        return CommandResult.ok(lines.size() + " line(s) of the console log", new JSONObject().put("lines", array));
    }
}
