package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.scheduling.Phases;
import io.github.mightycode.mightylib.scheduling.ScheduledAction;
import io.github.mightycode.mightylib.scheduling.Scheduler;
import io.github.mightycode.mightylib.scheduling.internal.SchedulingAccess;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.List;
import java.util.Locale;

// The actions of a scheduler and the phases, as the data and the lines of a command (scheduler, entities info)
final class ScheduledText {
    private ScheduledText() {}

    // What is pending, in the order of the calls: name (null for none), kind, seconds left (null for a tween, a sequence)
    static JSONArray Actions(Scheduler scheduler) {
        JSONArray array = new JSONArray();
        for (ScheduledAction action : scheduler.actions()) {
            double remaining = action.remaining();
            array.put(new JSONObject()
                    .put("name", action.name() == null ? JSONObject.NULL : action.name())
                    .put("kind", SchedulingAccess.scheduled().kindOf(action))
                    .put("remaining", Double.isNaN(remaining) ? JSONObject.NULL : (Object) remaining));
        }
        return array;
    }

    // Each phases: its enum, its current phase (null for none), the seconds spent in it and its actions
    static JSONArray PhasesJson(List<Phases<?>> list) {
        JSONArray array = new JSONArray();
        for (Phases<?> phases : list) {
            Enum<?> current = phases.current();
            array.put(new JSONObject()
                    .put("type", SchedulingAccess.scheduled().typeOf(phases).getSimpleName())
                    .put("current", current == null ? JSONObject.NULL : current.name())
                    .put("elapsed", phases.elapsed())
                    .put("actions", current == null ? new JSONArray() : Actions(phases.scheduler())));
        }
        return array;
    }

    // "\n<indent>shot: after, 0.350 s", a line by action
    static void AppendActions(StringBuilder message, JSONArray actions, String indent) {
        for (int i = 0; i < actions.length(); ++i) {
            JSONObject action = actions.getJSONObject(i);
            message.append('\n').append(indent)
                    .append(action.isNull("name") ? "(no name)" : action.getString("name"))
                    .append(": ").append(action.getString("kind"));
            if (!action.isNull("remaining"))
                message.append(String.format(Locale.ROOT, ", %.3f s", action.getDouble("remaining")));
        }
    }

    static String Count(int actions) {
        return actions == 0 ? "no action" : actions == 1 ? "1 action" : actions + " actions";
    }
}
