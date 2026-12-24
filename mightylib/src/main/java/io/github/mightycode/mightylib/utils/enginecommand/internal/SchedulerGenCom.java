package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.scenes.ISceneManager;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.internal.ScenesAccess;
import io.github.mightycode.mightylib.scheduling.Phases;
import io.github.mightycode.mightylib.scheduling.Scheduler;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandCondition;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.List;
import java.util.Locale;

// What the current scene has still to do: the actions of its scheduler, its phases and theirs; read only. Those of an
// entity: entities info
final class SchedulerGenCom extends BaseCommand {
    static final String COMMAND_NAME = "scheduler";

    SchedulerGenCom() {
        super(ListGeneralCommand.Id(COMMAND_NAME), ECommandLevel.DEV,
                "What the current scene has still to do: its pending actions and its phases");
    }

    @Override
    protected void syntax(CommandNode root) {
        root.requires(CommandCondition.window());
        root.executes("Pending actions of the current scene (name, kind, seconds left), its phases and theirs",
                context -> describe());
    }

    private static CommandResult describe() {
        ISceneManager scenes = ListGeneralCommand.targetScenes();
        Scene scene = scenes.getCurrentScene();
        if (scene == null)
            return CommandResult.error("No current scene");
        String name = scene.getClass().getSimpleName();
        if (scenes.isCurrentSceneLoading())
            return CommandResult.error(name + " is still loading: its actions and its phases move once it is loaded");
        return Describe(name, ScenesAccess.state().existingScheduler(scene), ScenesAccess.state().phasesOf(scene));
    }

    // scheduler: null for a scene that asked for none
    static CommandResult Describe(String scene, Scheduler scheduler, List<Phases<?>> phases) {
        JSONArray actions = scheduler == null ? new JSONArray() : ScheduledText.Actions(scheduler);
        JSONArray phasesJson = ScheduledText.PhasesJson(phases);

        StringBuilder message = new StringBuilder(scene).append(": ").append(ScheduledText.Count(actions.length()));
        ScheduledText.AppendActions(message, actions, "  ");
        for (int i = 0; i < phasesJson.length(); ++i) {
            JSONObject json = phasesJson.getJSONObject(i);
            message.append("\nphases ").append(json.getString("type")).append(": ");
            if (json.isNull("current")) {
                message.append("none");
                continue;
            }
            JSONArray ofPhase = json.getJSONArray("actions");
            message.append(json.getString("current"))
                    .append(String.format(Locale.ROOT, " for %.3f s, ", json.getDouble("elapsed")))
                    .append(ScheduledText.Count(ofPhase.length()));
            ScheduledText.AppendActions(message, ofPhase, "  ");
        }
        return CommandResult.ok(message.toString(),
                new JSONObject().put("scene", scene).put("actions", actions).put("phases", phasesJson));
    }
}
