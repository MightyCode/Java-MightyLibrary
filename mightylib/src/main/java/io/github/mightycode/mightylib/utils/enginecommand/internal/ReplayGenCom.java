package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.replay.Replay;
import io.github.mightycode.mightylib.replay.ReplayReport;
import io.github.mightycode.mightylib.replay.Replays;
import io.github.mightycode.mightylib.replay.internal.ReplaysAccess;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandContext;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Supplier;

import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.integer;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.suggest;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.word;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.argument;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.literal;

// The runs of the scenes: the one recorded now, the files, and the one played again
final class ReplayGenCom extends BaseCommand {
    static final String COMMAND_NAME = "replay";
    private static final String NAME = "name";
    private static final String TICK = "tick";
    private static final int MAX_SPEED = 1000;
    private static final int MAX_TICK = 100_000_000;
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss");

    private interface IFileTask {
        CommandResult run() throws IOException;
    }

    private final Supplier<Replays> replays;

    ReplayGenCom() {
        this(() -> Views.engine().replays());
    }

    ReplayGenCom(Supplier<Replays> replays) {
        super(ListGeneralCommand.Id(COMMAND_NAME), ECommandLevel.DEV,
                "The runs of the scenes: records the one in progress, plays one again identically");
        this.replays = Objects.requireNonNull(replays, "replays");
    }

    @Override
    protected void syntax(CommandNode root) {
        root.executes("The run recorded, or the replay in progress and what differs", context -> status())
                .then(literal("save", "Write the run of the scene in progress in a file, up to now")
                        .executes("Named by the date", context -> save(replays.get().take(), stamp()))
                        .then(argument(NAME, word(), "Name of the file")
                                .executes("In this file", context -> save(replays.get().take(), context.get(NAME)))))
                .then(literal("previous", "Write the run of the scene before this one in a file")
                        .executes("Named by the date", context -> save(replays.get().previousTake(), stamp()))
                        .then(argument(NAME, word(), "Name of the file").executes("In this file",
                                context -> save(replays.get().previousTake(), context.get(NAME)))))
                .then(literal("list").executes("The files, the crashes included", context -> list()))
                .then(literal("info").then(argument(NAME, suggest(this::names), "A file")
                        .executes("What a file holds", this::info)))
                .then(literal("play", "Play a run again; Escape stops it and gives the control back")
                        .then(argument(NAME, suggest(this::names), "A file")
                                .executes("To its end", context -> play(context.get(NAME), MAX_TICK))
                                .then(literal("until").then(argument(TICK, integer(1, MAX_TICK), "Last tick played")
                                        .executes("To this tick, the time of the game then paused",
                                                context -> play(context.get(NAME), context.get(TICK)))))))
                .then(literal("speed", "How fast the runs are played")
                        .then(literal("max").executes("As fast as the machine can",
                                context -> speed(Replays.FASTEST)))
                        .then(argument("times", integer(1, MAX_SPEED), "Times the real speed, 1 by default")
                                .executes("This many times the real speed", context -> speed(context.get("times")))))
                .then(literal("stop").executes("Stop the replay: the game goes on from there", context -> stop()));
    }

    private static String stamp() { return LocalDateTime.now(ZoneId.systemDefault()).format(STAMP); }

    // For the completion: nothing to propose when they can't be read
    private List<String> names() {
        try {
            return replays.get().list();
        } catch (IOException e) {
            return List.of();
        }
    }

    private static CommandResult onFiles(IFileTask task) {
        try {
            return task.run();
        } catch (IOException e) {
            return CommandResult.error("The replay can't be read or written: " + e.getMessage());
        } catch (IllegalArgumentException | IllegalStateException e) {
            return CommandResult.error(e.getMessage());
        }
    }

    private CommandResult status() {
        Replays current = replays.get();
        JSONObject data = new JSONObject().put("recording", current.isRecording()).put("playing", current.isPlaying())
                .put("speed", current.speed());
        ReplayReport report = current.report();
        if (report != null)
            data.put("report", Data(report));
        if (current.isPlaying())
            return CommandResult.ok(report == null ? "The scene of the replay loads" : "Plays " + report, data);

        StringBuilder message = new StringBuilder();
        Replay take = current.take();
        if (take != null) {
            data.put("take", ReplaysAccess.replays().describe(take));
            message.append("Records ").append(Text(take)).append(" (replay save)");
        } else {
            message.append(current.isRecording() ? "The next scenes are recorded, not this one" : "Records nothing");
        }
        if (report != null)
            message.append("\nLast replay: ").append(report);
        return CommandResult.ok(message.toString(), data);
    }

    private static String Text(Replay replay) {
        return replay.scene() + (replay.args().isEmpty() ? "" : " " + String.join(" ", replay.args())) + ", "
                + replay.ticks() + " ticks, " + String.format(Locale.ROOT, "%.1f s", replay.seconds())
                + (replay.failure() == null ? "" : ", ended by " + replay.failure());
    }

    private static JSONObject Data(ReplayReport report) {
        JSONObject data = ReplaysAccess.replays().describe(report.replay());
        return data.put("played", report.ticks()).put("checked", report.checkedTicks())
                .put("complete", report.isComplete()).put("identical", report.isIdentical())
                .put("firstDifference", report.isIdentical() ? JSONObject.NULL : report.firstDifference())
                .put("differences", new JSONArray(report.differences()))
                .put("warnings", new JSONArray(report.warnings()));
    }

    private CommandResult save(Replay take, String name) {
        if (take == null)
            return CommandResult.error(replays.get().isPlaying() ? "Nothing is recorded during a replay"
                    : "This scene was not recorded (EngineConfig.setReplayRecording, -Dmightylib.replays=true)");
        return onFiles(() -> {
            Path file = replays.get().save(take, name);
            return CommandResult.ok("Saved " + Text(take) + " in " + file,
                    ReplaysAccess.replays().describe(take).put(NAME, name).put("file", file.toString()));
        });
    }

    private CommandResult list() {
        return onFiles(() -> {
            List<String> names = replays.get().list();
            return CommandResult.ok(names.isEmpty() ? "No replay" : String.join("\n", names),
                    new JSONObject().put("replays", new JSONArray(names)));
        });
    }

    private CommandResult info(CommandContext context) {
        return onFiles(() -> {
            Replay replay = replays.get().read(context.get(NAME));
            StringBuilder message = new StringBuilder(Text(replay)).append("\n  recorded ").append(replay.date());
            if (!replay.gameVersion().isEmpty())
                message.append(", version ").append(replay.gameVersion());
            return CommandResult.ok(message.toString(), ReplaysAccess.replays().describe(replay));
        });
    }

    private CommandResult play(String name, int until) {
        return onFiles(() -> {
            Replay replay = replays.get().read(name);
            replays.get().play(replay, until);
            return CommandResult.ok("Plays " + Text(replay) + " (Escape stops it)",
                    ReplaysAccess.replays().describe(replay));
        });
    }

    private CommandResult speed(int speed) {
        replays.get().setSpeed(speed);
        return CommandResult.ok(speed == Replays.FASTEST ? "The runs are played as fast as the machine can"
                : "The runs are played at " + speed + " times the real speed", new JSONObject().put("speed", speed));
    }

    private CommandResult stop() {
        if (!replays.get().isPlaying())
            return CommandResult.error("No replay is played");
        replays.get().stop();
        ReplayReport report = replays.get().report();
        return CommandResult.ok(report == null ? "Stopped before its scene" : "Stopped: " + report,
                report == null ? new JSONObject() : Data(report));
    }
}
