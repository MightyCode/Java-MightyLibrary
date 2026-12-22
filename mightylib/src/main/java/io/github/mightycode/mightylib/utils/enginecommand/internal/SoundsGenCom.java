package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.sounds.ESoundPriority;
import io.github.mightycode.mightylib.sounds.ISound;
import io.github.mightycode.mightylib.sounds.ISoundService;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import io.github.mightycode.mightylib.utils.math.KeyTreeNode;
import org.joml.Vector3f;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Locale;

import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.literal;

public final class SoundsGenCom extends BaseCommand {
    public static final String COMMAND_NAME = "sounds";

    public SoundsGenCom() {
        super(ListGeneralCommand.Id(COMMAND_NAME), ECommandLevel.DEV,
                "The voices and the sounds (state, position, volumes) with the listener, or the gain tree");
    }

    @Override
    protected void syntax(CommandNode root) {
        root.executes("Compare the sounds across scenes before and after a scene change to find the forgotten ones",
                        context -> sounds())
                .then(literal("gains", "The nodes of the gain tree: own value and value with their ancestors")
                        .executes(context -> gains()));
    }

    private static CommandResult sounds() {
        ISoundService service = Views.engine().sound();

        JSONArray sounds = new JSONArray();
        StringBuilder message = new StringBuilder();
        int acrossScenes = 0;
        for (ISound sound : service.getSounds()) {
            if (sound.isAcrossScenes())
                ++acrossScenes;

            String state = sound.state().name().toLowerCase(Locale.ROOT);
            Vector3f position = sound.position();

            JSONObject json = new JSONObject();
            json.put("sound", sound.name());
            json.put("state", state);
            json.put("virtual", sound.isVirtual());
            json.put("seconds", round(sound.playedSeconds()));
            json.put("acrossScenes", sound.isAcrossScenes());
            json.put("priority", sound.priority().name());
            json.put("loop", sound.isLooping());
            json.put("pitch", round(sound.pitch()));
            json.put("relative", sound.isRelative());
            json.put("fallback", sound.playsFallback());
            json.put("position", vector(position));
            json.put("volume", round(sound.volume()));
            json.put("finalVolume", round(sound.finalVolume()));
            json.put("node", sound.node() == null ? JSONObject.NULL : sound.node());
            sounds.put(json);

            message.append("\n").append(sound.name()).append(" ").append(state)
                    .append(sound.isVirtual() ? " (virtual)" : "")
                    .append(" at ").append(format(sound.playedSeconds())).append(" s")
                    .append(sound.isAcrossScenes() ? ", across scenes" : "")
                    .append(sound.priority() == ESoundPriority.NORMAL ? "" : ", priority " + sound.priority())
                    .append(sound.isLooping() ? ", loop" : "")
                    .append(sound.pitch() == 1 ? "" : ", pitch " + format(sound.pitch()))
                    .append(sound.playsFallback() ? ", fallback" : "")
                    .append(", placed at ").append(text(position)).append(sound.isRelative() ? " (relative)" : "")
                    .append(", volume ").append(format(sound.volume()))
                    .append(" -> ").append(format(sound.finalVolume()))
                    .append(" (").append(sound.node() == null ? "no node" : sound.node()).append(")");
        }

        Vector3f listener = service.getListener().get3DPosition();

        JSONObject data = new JSONObject();
        data.put("count", sounds.length());
        data.put("voices", service.getVoices());
        data.put("usedVoices", service.getUsedVoices());
        data.put("virtual", service.getVirtualSounds());
        data.put("dropped", service.getDroppedSounds());
        data.put("acrossScenes", acrossScenes);
        data.put("silent", service.isSilent());
        data.put("listener", vector(listener));
        data.put("sounds", sounds);

        return CommandResult.ok(service.getUsedVoices() + "/" + service.getVoices() + " voice(s) used, "
                + service.getVirtualSounds() + " virtual sound(s), " + service.getDroppedSounds()
                + " dropped since the start; " + sounds.length() + " sound(s) followed, " + acrossScenes
                + " across scenes; listener at " + text(listener) + message, data);
    }

    private static CommandResult gains() {
        ISoundService manager = Views.engine().sound();

        JSONArray nodes = new JSONArray();
        StringBuilder message = new StringBuilder();
        for (KeyTreeNode<String, Float> node : manager.getGainNodes()) {
            Float value = node.getValue();
            float total = manager.getNodeGain(node.getKey());

            JSONObject json = new JSONObject();
            json.put("node", node.getKey());
            json.put("parent", node.parent() == null ? JSONObject.NULL : node.parent().getKey());
            json.put("value", value == null ? JSONObject.NULL : round(value));
            json.put("total", round(total));
            nodes.put(json);

            message.append("\n").append(node.getKey())
                    .append(node.parent() == null ? "" : " (in " + node.parent().getKey() + ")")
                    .append(": ").append(value == null ? "-" : format(value))
                    .append(" -> ").append(format(total));
        }

        JSONObject data = new JSONObject();
        data.put("count", nodes.length());
        data.put("nodes", nodes);
        return CommandResult.ok(nodes.length() + " gain node(s)" + message, data);
    }

    private static JSONObject vector(Vector3f vector) {
        JSONObject json = new JSONObject();
        json.put("x", round(vector.x));
        json.put("y", round(vector.y));
        json.put("z", round(vector.z));
        return json;
    }

    private static String text(Vector3f vector) {
        return "(" + format(vector.x) + ", " + format(vector.y) + ", " + format(vector.z) + ")";
    }

    private static double round(float value) {
        return Math.round(value * 1000) / 1000.0;
    }

    private static String format(float value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }
}
