package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.saves.ESaveState;
import io.github.mightycode.mightylib.saves.GameSave;
import io.github.mightycode.mightylib.saves.GameSaves;
import io.github.mightycode.mightylib.saves.SaveResult;
import io.github.mightycode.mightylib.saves.SaveSummary;
import io.github.mightycode.mightylib.saves.SavedValues;
import io.github.mightycode.mightylib.saves.SlotEntry;
import io.github.mightycode.mightylib.saves.internal.SavedJson;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.suggest;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.argument;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.literal;

// The slots of the saves and the save played. None is loaded: only the game knows how to make its scene again
public final class SavesGenCom extends BaseCommand {
    public static final String COMMAND_NAME = "saves";
    private static final String SLOT = "slot";
    // Of a slot the system refuses to read: no ESaveState, neither empty nor damaged
    private static final String UNREADABLE = "UNREADABLE";
    private static final String MISSING = "missingPlugins";

    private final Supplier<GameSaves> saves;

    public SavesGenCom() {
        this(() -> Views.engine().saves());
    }

    // The saves given (tests)
    public SavesGenCom(Supplier<GameSaves> saves) {
        super(ListGeneralCommand.Id(COMMAND_NAME), ECommandLevel.DEV,
                "The slots of the saves of the player and the save played");
        this.saves = saves;
    }

    @Override
    protected void syntax(CommandNode root) {
        root.executes("The save played and what is written when the game stops", context -> describePlayed())
                .then(literal("list").executes("The slots that are not empty, their state and their summary", context -> list()))
                .then(literal("show").executes("The content of the save played", context -> showCurrent())
                        .then(argument(SLOT, suggest(this::slots), "A slot")
                                .executes("The content of a slot, as it is on the disk",
                                        context -> show(context.get(SLOT)))))
                .then(literal("write").executes("Writes the save played in its slot", context -> write()))
                .then(literal("delete").then(argument(SLOT, suggest(this::slots), "A slot")
                        .executes("Deletes a slot, its copy and its original", context -> delete(context.get(SLOT)))))
                .then(literal("restore").then(argument(SLOT, suggest(this::slots), "A slot")
                        .executes("Puts back the file of a slot as it was before its conversion to this version of the "
                                + "game", context -> restore(context.get(SLOT)))));
    }

    // For the completion: nothing to propose when they can't be read
    private List<String> slots() {
        try {
            return saves.get().list();
        } catch (IOException e) {
            return List.of();
        }
    }

    private static Object orNull(Object value) {
        return value == null ? JSONObject.NULL : value;
    }

    private CommandResult describePlayed() {
        GameSaves current = saves.get();
        String slot = current.hasCurrent() ? current.currentSlot() : null;
        StringBuilder message = new StringBuilder(slot == null ? "No save played" : "Save played: " + slot);
        if (slot != null)
            message.append("\n  ").append(current.current()).append("\n  Summary: ")
                    .append(text(current.current().summary()));
        message.append("\nWritten when the game stops: ").append(current.isWriteOnExit() ? "yes" : "no");
        if (current.exitSlot() != null)
            message.append(", in ").append(current.exitSlot());

        return CommandResult.ok(message.toString(), new JSONObject().put("current", orNull(slot))
                .put("summary", slot == null ? JSONObject.NULL : json(current.current().summary()))
                .put("sections", slot == null ? new JSONArray() : new JSONArray(current.current().sections().keySet()))
                .put("writeOnExit", current.isWriteOnExit()).put("exitSlot", orNull(current.exitSlot())));
    }

    private CommandResult list() {
        GameSaves current = saves.get();
        List<String> names;
        try {
            names = current.list();
        } catch (IOException e) {
            return CommandResult.error("Can't list the saves: " + e);
        }

        String played = current.hasCurrent() ? current.currentSlot() : null;
        StringBuilder message = new StringBuilder().append(names.isEmpty() ? "No" : names.size()).append(" slot(s)");
        JSONArray slots = new JSONArray();
        for (String name : names) {
            JSONObject slot = new JSONObject().put(SLOT, name).put("current", name.equals(played));
            message.append("\n  ").append(name);
            try {
                SaveResult result = current.read(name);
                describe(result, slot);
                message.append("  ").append(result.state().name().toLowerCase(Locale.ROOT));
                if (result.problem() != null)
                    message.append(": ").append(result.problem());
                SlotEntry refused = refused(current, name, result);
                SaveSummary summary = result.hasSave() ? result.save().summary()
                        : refused != null && refused.hasSummary() ? refused.summary() : null;
                List<String> missing = refused == null ? result.missingPlugins() : refused.missingPlugins();
                slot.put(MISSING, new JSONArray(missing))
                        .put("summary", summary == null ? JSONObject.NULL : json(summary));
                if (summary != null)
                    message.append(", ").append(text(summary));
                message.append(text(missing));
            } catch (IOException e) {
                slot.put("state", UNREADABLE).put("error", e.toString()).put("summary", JSONObject.NULL)
                        .put(MISSING, new JSONArray());
                message.append("  ").append(UNREADABLE.toLowerCase(Locale.ROOT)).append(": ").append(e);
            }
            boolean original = current.hasOriginal(name);
            slot.put("original", original);
            if (original)
                message.append(", original kept");
            if (name.equals(played))
                message.append(", played");
            slots.put(slot);
        }
        return CommandResult.ok(message.toString(), new JSONObject().put("slots", slots));
    }

    // The slot of a save refused, read apart as a menu shows it; null for the other states
    private static SlotEntry refused(GameSaves saves, String slot, SaveResult result) throws IOException {
        return result.state() == ESaveState.TOO_RECENT || result.state() == ESaveState.FAILED
                ? saves.readSummary(slot) : null;
    }

    private static String text(List<String> missingPlugins) {
        return missingPlugins.isEmpty() ? "" : ", without its plugin(s) " + String.join(", ", missingPlugins);
    }

    private static String text(SaveSummary summary) {
        long seconds = (long) summary.playTime();
        return (summary.date() == null ? "no date" : "written " + summary.date())
                + String.format(Locale.ROOT, ", time played %d:%02d:%02d", seconds / 3600, seconds / 60 % 60,
                seconds % 60) + (summary.gameVersion() == null ? "" : ", version " + summary.gameVersion());
    }

    // slot: the one it was played in, not always the one that holds it
    private static JSONObject json(SaveSummary summary) {
        JSONObject values = new JSONObject();
        for (Map.Entry<String, SavedValues> entry : summary.values().entrySet())
            values.put(entry.getKey(), SavedJson.ToJson(entry.getValue()));
        return new JSONObject().put("date", orNull(summary.date() == null ? null : summary.date().toString()))
                .put("playTime", summary.playTime()).put("version", orNull(summary.gameVersion()))
                .put(SLOT, orNull(summary.slot())).put("values", values);
    }

    // The state of a slot, and what refuses it or null
    private static void describe(SaveResult result, JSONObject data) {
        data.put("state", result.state().name()).put("namespace", orNull(result.namespace()))
                .put("problem", orNull(result.problem()));
    }

    private CommandResult showCurrent() {
        GameSaves current = saves.get();
        if (!current.hasCurrent())
            return CommandResult.error("No save is played (saves show <slot> for one on the disk)");
        return content(current.currentSlot(), "PLAYED", current.current(), null);
    }

    private CommandResult show(String slot) {
        SaveResult result;
        try {
            result = saves.get().read(slot);
        } catch (IllegalArgumentException e) {
            return CommandResult.error(e.getMessage());
        } catch (IOException e) {
            return CommandResult.error("Can't read the slot " + slot + ": " + e);
        }
        String state = result.state().name();
        if (!result.hasSave()) {
            JSONObject data = new JSONObject().put(SLOT, slot);
            describe(result, data);
            return CommandResult.error("No save to show in the slot " + slot + ": " + state.toLowerCase(Locale.ROOT)
                    + (result.problem() == null ? "" : " (" + result.problem() + ")"), data);
        }
        return content(slot, state, result.save(), result.missingPlugins());
    }

    // Missing: null for the save played, whose plugins were looked for when it was read
    private static CommandResult content(String slot, String state, GameSave save, List<String> missing) {
        JSONObject json = save.toJson();
        JSONObject data = new JSONObject().put(SLOT, slot).put("state", state).put("save", json);
        if (missing != null)
            data.put(MISSING, new JSONArray(missing));
        return CommandResult.ok(slot + " (" + state.toLowerCase(Locale.ROOT)
                + (missing == null ? "" : text(missing)) + ")\n" + json.toString(2), data);
    }

    private CommandResult write() {
        GameSaves current = saves.get();
        if (!current.hasCurrent())
            return CommandResult.error("No save is played: nothing to write");
        String slot = current.currentSlot();
        return after(current.write(), slot, "Save played written in the slot " + slot,
                "The save played is not written in the slot " + slot);
    }

    private CommandResult delete(String slot) {
        GameSaves current = saves.get();
        CompletableFuture<Void> deleted;
        boolean played = current.hasCurrent() && current.currentSlot().equals(slot);
        try {
            if (!current.exists(slot) && !played)
                return CommandResult.error("The slot " + slot + " is empty");
            deleted = current.delete(slot);
        } catch (IllegalArgumentException e) {
            return CommandResult.error(e.getMessage());
        }
        String closed = played ? ", its save is played no more" : "";
        return after(deleted, slot, "Slot " + slot + " deleted" + closed,
                "The slot " + slot + " can't be deleted" + closed);
    }

    private CommandResult restore(String slot) {
        GameSaves current = saves.get();
        boolean played = current.hasCurrent() && current.currentSlot().equals(slot);
        CompletableFuture<Void> restored;
        try {
            if (!current.hasOriginal(slot))
                return CommandResult.error("The slot " + slot + " has no original: its save was not converted");
            restored = current.restoreOriginal(slot);
        } catch (IllegalArgumentException e) {
            return CommandResult.error(e.getMessage());
        } catch (IOException e) {
            return CommandResult.error("Can't read the original of the slot " + slot + ": " + e);
        }
        String closed = played && !current.hasCurrent() ? ", its save is played no more" : "";
        return after(restored, slot, "Slot " + slot + " as it was before its conversion" + closed,
                "The original of the slot " + slot + " is not restored" + closed);
    }

    // The answer once the disk is done
    private static CommandResult after(CompletableFuture<Void> operation, String slot, String message, String problem) {
        JSONObject data = new JSONObject().put(SLOT, slot);
        return CommandResult.later(operation.handle((ignored, failure) -> failure == null
                ? CommandResult.ok(message, data)
                : CommandResult.error(problem + ": " + failure, data)));
    }
}
