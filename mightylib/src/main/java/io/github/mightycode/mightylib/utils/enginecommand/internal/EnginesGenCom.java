package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.internal.MainAccess;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import org.json.JSONArray;
import org.json.JSONObject;

// The engines of the process: name, project, thread, state, windows, sound, debug port and folder of the player of each
public final class EnginesGenCom extends BaseCommand {
    public static final String COMMAND_NAME = "engines";

    public EnginesGenCom() {
        super(ListGeneralCommand.Id(COMMAND_NAME), ECommandLevel.DEV,
                "The engines of the process (name, project, version, thread, state, windows, sound, debug port, player "
                        + "folder)");
    }

    @Override
    protected void syntax(CommandNode root) {
        root.executes("Every engine running in the process, the one running the command marked", context -> list());
    }

    private static CommandResult list() {
        Engine current = Engine.currentOrNull();
        JSONArray engines = new JSONArray();
        StringBuilder message = new StringBuilder();
        for (Engine engine : MainAccess.engine().engines()) {
            JSONObject json = MainAccess.engine().describe(engine);
            json.put("current", engine == current);
            engines.put(json);

            message.append('\n').append(engine == current ? "* " : "  ").append(json.getString("name"))
                    .append(projectSuffix(json)).append(": ").append(json.getString("state"))
                    .append(", thread ").append(json.opt("thread"))
                    .append(", ").append(json.getBoolean("headless") ? "no window" : json.getInt("windows") + " window(s)")
                    .append(", sound ").append(json.opt("sound"))
                    .append(json.isNull("debugPort") ? "" : ", debug port " + json.get("debugPort"));
        }

        JSONObject data = new JSONObject();
        data.put("count", engines.length());
        data.put("engines", engines);
        return CommandResult.ok(engines.length() + " engine(s)" + message, data);
    }

    // The project after the name, when they differ
    private static String projectSuffix(JSONObject json) {
        String project = json.getString("project");
        return project.equals(json.getString("name")) ? "" : " (" + project + ")";
    }
}
