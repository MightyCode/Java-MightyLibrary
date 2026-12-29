package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.main.internal.MainAccess;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.word;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.argument;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.literal;

// The folder of the player data, its files, its operations waiting and its last failures
public final class PlayerDataGenCom extends BaseCommand {
    public static final String COMMAND_NAME = "playerdata";
    // Failures in the message, the latest ones; all of them in the data
    private static final int SHOWN_FAILURES = 5;
    private static final String FOLDER = "folder";

    private final Supplier<PlayerData> playerData;

    public PlayerDataGenCom() {
        this(() -> Views.engine().playerData());
    }

    // The data of the player given (tests)
    public PlayerDataGenCom(Supplier<PlayerData> playerData) {
        super(ListGeneralCommand.Id(COMMAND_NAME), ECommandLevel.DEV,
                "The folder of the player data (saves, screenshots, configurations), its writes waiting and its last failures");
        this.playerData = playerData;
    }

    @Override
    protected void syntax(CommandNode root) {
        root.executes("The folder, the operations waiting and the last failures", context -> describe())
                .then(literal("list").executes("The files of the folder of the player", context -> list(""))
                        .then(argument(FOLDER, word(), "A folder in it, \"saves\"")
                                .executes("The files of one of its folders", context -> list(context.get(FOLDER)))));
    }

    private CommandResult list(String folder) {
        PlayerData data = playerData.get();
        List<String> paths;
        try {
            paths = data.list(folder);
        } catch (IOException | IllegalArgumentException e) {
            return CommandResult.error("Can't list the folder \"" + folder + "\" of the player data: " + e);
        }

        Map<String, String> pending = MainAccess.playerData().pending(data);
        StringBuilder message = new StringBuilder().append(paths.isEmpty() ? "No" : paths.size()).append(" file(s) in ")
                .append(folder.isEmpty() ? data.folder() : folder);
        JSONArray files = new JSONArray();
        for (String path : paths) {
            JSONObject file = new JSONObject().put("path", path);
            message.append("\n  ").append(path);
            try {
                // One not written yet is only in memory
                long size = pending.containsKey(path) ? data.read(path).map(content -> (long) content.length).orElse(0L)
                        : Files.size(data.resolve(path));
                file.put("size", size);
                message.append("  ").append(size).append(" bytes");
            } catch (IOException e) {
                message.append("  size unknown: ").append(e);
            }
            files.put(file);
        }

        return CommandResult.ok(message.toString(), new JSONObject().put("folder", folder).put("files", files));
    }

    private CommandResult describe() {
        PlayerData data = playerData.get();
        Map<String, String> pending = MainAccess.playerData().pending(data);
        List<JSONObject> failures = MainAccess.playerData().failures(data);

        StringBuilder message = new StringBuilder("Player data: ").append(data.folder());
        JSONArray pendingData = new JSONArray();
        message.append('\n').append(pending.isEmpty() ? "No operation waiting" : pending.size() + " operation(s) waiting:");
        for (Map.Entry<String, String> operation : pending.entrySet()) {
            message.append("\n  ").append(operation.getValue()).append(' ').append(operation.getKey());
            pendingData.put(new JSONObject().put("path", operation.getKey()).put("operation", operation.getValue()));
        }

        message.append('\n').append(failures.isEmpty() ? "No failure" : failures.size() + " last failure(s):");
        for (int i = Math.max(0, failures.size() - SHOWN_FAILURES); i < failures.size(); ++i) {
            JSONObject failure = failures.get(i);
            message.append("\n  ").append(failure.getString("date")).append(' ').append(failure.getString("operation"))
                    .append(' ').append(failure.getString("path")).append(": ").append(failure.getString("message"));
        }

        JSONObject result = new JSONObject();
        result.put("folder", data.folder().toString());
        result.put("pending", pendingData);
        result.put("failures", new JSONArray(failures));
        return CommandResult.ok(message.toString(), result);
    }
}
