package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.scenes.ISceneManager;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.internal.ScenesAccess;
import io.github.mightycode.mightylib.scheduling.Phases;
import io.github.mightycode.mightylib.scheduling.Scheduler;
import io.github.mightycode.mightylib.scheduling.internal.SchedulingAccess;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandCondition;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.suggest;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.argument;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.literal;

// What the current scene has still to do: the actions of its scheduler, its phases and theirs, changed by go. Those of an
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
                context -> describe())
                .then(literal("go", "Change the phase of the current scene")
                        .then(argument("phase", suggest(SchedulerGenCom::phaseNames),
                                "Name of the phase, or Type.NAME when several phases have it")
                                .executes("Leave the current phase and enter this one, as the game does",
                                        context -> go(context.get("phase")))));
    }

    // Those of the current scene, none while it loads: they are not entered yet
    private static List<Phases<?>> currentPhases() {
        ISceneManager scenes = ListGeneralCommand.targetScenes();
        Scene scene = scenes.getCurrentScene();
        return scene == null || scenes.isCurrentSceneLoading() ? List.of() : ScenesAccess.state().phasesOf(scene);
    }

    private static List<String> phaseNames() {
        List<String> names = new ArrayList<>();
        for (Phases<?> phases : currentPhases())
            names.addAll(SchedulingAccess.phases().names(phases));
        return names;
    }

    private static CommandResult go(String phase) {
        return Go(currentPhases(), phase);
    }

    // phase: its name, after the name of its enum and a point or not, case ignored
    static CommandResult Go(List<Phases<?>> phases, String phase) {
        int point = phase.lastIndexOf('.');
        String name = phase.substring(point + 1);
        List<Phases<?>> owners = new ArrayList<>();
        List<String> known = new ArrayList<>();
        for (Phases<?> candidate : phases) {
            String type = SchedulingAccess.scheduled().typeOf(candidate).getSimpleName();
            for (String existing : SchedulingAccess.phases().names(candidate)) {
                known.add(type + '.' + existing);
                if (existing.equalsIgnoreCase(name) && (point < 0 || type.equalsIgnoreCase(phase.substring(0, point))))
                    owners.add(candidate);
            }
        }
        if (known.isEmpty())
            return CommandResult.error("The current scene has no phases (or is still loading)");
        if (owners.size() != 1)
            return CommandResult.error((owners.isEmpty() ? "No phase " : "Several phases ") + phase + ": "
                    + String.join(", ", known));

        Phases<?> owner = owners.get(0);
        Object before = owner.current();
        SchedulingAccess.phases().go(owner, name);
        // Its entry may already have gone to another one
        String type = SchedulingAccess.scheduled().typeOf(owner).getSimpleName();
        return CommandResult.ok("phases " + type + ": " + (before == null ? "none" : before) + " -> "
                        + owner.current(),
                new JSONObject().put("type", type)
                        .put("before", before == null ? JSONObject.NULL : before.toString())
                        .put("current", owner.current() == null ? JSONObject.NULL : owner.current().toString()));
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
