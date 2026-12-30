package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.sounds.ESoundPriority;
import io.github.mightycode.mightylib.sounds.ESoundState;
import io.github.mightycode.mightylib.sounds.ISound;
import io.github.mightycode.mightylib.sounds.ISoundGroup;
import io.github.mightycode.mightylib.sounds.ISoundListener;
import io.github.mightycode.mightylib.sounds.ISoundService;
import io.github.mightycode.mightylib.sounds.internal.SoundAccess;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import io.github.mightycode.mightylib.utils.math.KeyTreeNode;
import org.joml.Vector2f;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Locale;

import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.literal;

public final class SoundsGenCom extends BaseCommand {
    public static final String COMMAND_NAME = "sounds";

    public SoundsGenCom() {
        super(ListGeneralCommand.Id(COMMAND_NAME), ECommandLevel.DEV,
                "The voices and the sounds (state, place, volumes) with the listener, or the gain tree");
    }

    @Override
    protected void syntax(CommandNode root) {
        root.executes("Compare the sounds across scenes before and after a scene change to find the forgotten ones",
                        context -> sounds())
                .then(literal("gains", "The nodes of the gain tree: own value and value with their ancestors")
                        .executes(context -> gains()))
                .then(literal("draw", "Debug drawing of the listener and the placed sounds (the scene calls debugDraw)")
                        .then(literal("on", "Draw the listener, the sounds, their box, their full volume radius and their range")
                                .executes(context -> draw(true)))
                        .then(literal("off", "Draw nothing")
                                .executes(context -> draw(false))));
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
            Vector2f position = sound.position(new Vector2f());

            JSONObject json = new JSONObject();
            json.put("sound", sound.name());
            json.put("state", state);
            json.put("virtual", sound.isVirtual());
            json.put("seconds", round(sound.playedSeconds()));
            json.put("acrossScenes", sound.isAcrossScenes());
            json.put("priority", sound.priority().name());
            json.put("loop", sound.isLooping());
            json.put("pitch", round(sound.pitch()));
            json.put("placed", sound.isPlaced());
            json.put("fallback", sound.playsFallback());
            if (sound.variant() != null) {
                json.put("variant", sound.variant());
                json.put("drawnVolume", round(SoundAccess.played().drawnVolume(sound)));
                json.put("drawnPitch", round(SoundAccess.played().drawnPitch(sound)));
            }
            SoundData source = SoundAccess.played().source(sound);
            json.put("streamed", source != null && source.isStreamed());
            if (source != null) {
                // JSON has no infinite number
                boolean endless = Float.isInfinite(source.duration());
                json.put("duration", endless ? JSONObject.NULL : round(source.duration()));
                json.put("loopStart", round(source.loopStart()));
                json.put("loopEnd", endless ? JSONObject.NULL : round(source.loopEnd()));
            }
            if (sound.isPlaced()) {
                json.put("position", vector(position));
                json.put("width", round(sound.width()));
                json.put("height", round(sound.height()));
                json.put("on", sound.target() != null ? "target" : "point");
                json.put("distance", round(sound.distance()));
                json.put("range", round(sound.range()));
                json.put("distanceVolume", round(sound.distanceVolume()));
            }
            json.put("pan", round(sound.pan()));
            json.put("volume", round(sound.volume()));
            json.put("finalVolume", round(sound.finalVolume()));
            json.put("node", sound.node() == null ? JSONObject.NULL : sound.node());
            sounds.put(json);

            message.append("\n").append(sound.name()).append(" ").append(state)
                    .append(sound.isVirtual() ? " (virtual)" : "")
                    .append(" at ").append(format(sound.playedSeconds())).append(" s")
                    .append(sound.isAcrossScenes() ? ", across scenes" : "")
                    .append(sound.priority() == ESoundPriority.NORMAL ? "" : ", priority " + sound.priority())
                    .append(source != null && source.isStreamed() ? ", streamed" : "")
                    .append(sound.isLooping() ? ", loop" + points(source) : "")
                    .append(sound.pitch() == 1 ? "" : ", pitch " + format(sound.pitch()))
                    .append(sound.playsFallback() ? ", fallback" : "")
                    .append(sound.variant() != null ? drawn(sound) : "")
                    .append(sound.isPlaced() ? place(sound, position)
                            : sound.pan() != 0 ? ", pan " + format(sound.pan()) : "")
                    .append(", volume ").append(format(sound.volume()))
                    .append(" -> ").append(format(sound.finalVolume()))
                    .append(" (").append(sound.node() == null ? "no node" : sound.node()).append(")");
        }

        JSONArray groups = groups(service, message);

        ISoundListener heardFrom = targetListener(service);
        Vector2f point = heardFrom.position(new Vector2f());
        String follows = Follows(heardFrom);
        JSONObject listener = vector(point);
        listener.put("on", follows);

        JSONObject data = new JSONObject();
        data.put("count", sounds.length());
        data.put("voices", service.getVoices());
        data.put("usedVoices", service.getUsedVoices());
        data.put("virtual", service.getVirtualSounds());
        data.put("dropped", service.getDroppedSounds());
        data.put("limited", service.getLimitedSounds());
        data.put("keptStreams", service.getKeptStreams());
        data.put("openStreams", service.getOpenStreams());
        data.put("streamUnderruns", service.getStreamUnderruns());
        // Of a tick, during the last full second; negative: not measured
        double cpuMs = Views.engine().stats().getSoundTickCpuMs();
        data.put("cpuMs", Math.round(cpuMs * 1000) / 1000.0);
        data.put("acrossScenes", acrossScenes);
        data.put("silent", service.isSilent());
        data.put("listener", listener);
        data.put("panStrength", round(service.getPanStrength()));
        data.put("mono", service.isMono());
        data.put("masterVolume", round(service.getMasterVolume()));
        data.put("mutedWithoutFocus", service.isMutedWithoutFocus());
        data.put("draw", service.isDebugDrawEnabled());
        data.put("sounds", sounds);
        data.put("groups", groups);

        return CommandResult.ok(service.getUsedVoices() + "/" + service.getVoices() + " voice(s) used, "
                + service.getVirtualSounds() + " virtual sound(s), " + service.getDroppedSounds()
                + " dropped and " + service.getLimitedSounds() + " limited (by their description) since the start; "
                + sounds.length() + " sound(s) followed, " + acrossScenes + " across scenes; "
                + service.getOpenStreams() + " stream(s) decoded of " + service.getKeptStreams() + " kept, "
                + service.getStreamUnderruns() + " silence(s) for want of samples; "
                + (cpuMs < 0 ? "tick not measured" : String.format(Locale.ROOT, "%.3f ms of CPU per tick", cpuMs))
                + "; listener at "
                + text(point) + " (" + follows + "), pan strength "
                + format(service.getPanStrength()) + (service.isMono() ? ", mono" : "")
                + ", master volume " + format(service.getMasterVolume())
                + (service.isMutedWithoutFocus() ? ", muted without focus" : "") + message, data);
    }

    // The sounds that play as one: a voice each, all or none
    private static JSONArray groups(ISoundService service, StringBuilder message) {
        JSONArray groups = new JSONArray();
        for (ISoundGroup group : service.getGroups()) {
            boolean heard = group.state() == ESoundState.PLAYING && !group.isVirtual();
            JSONObject json = new JSONObject();
            json.put("state", group.state().name().toLowerCase(Locale.ROOT));
            json.put("virtual", group.isVirtual());
            json.put("seconds", round(group.playedSeconds()));
            json.put("loop", group.isLooping());
            json.put("acrossScenes", group.isAcrossScenes());
            json.put("node", group.node() == null ? JSONObject.NULL : group.node());
            json.put("voices", heard ? group.sounds().size() : 0);
            JSONArray sounds = new JSONArray();
            message.append("\ngroup ").append(json.getString("state")).append(group.isVirtual() ? " (virtual)" : "")
                    .append(" at ").append(format(group.playedSeconds())).append(" s")
                    .append(group.isAcrossScenes() ? ", across scenes" : "")
                    .append(group.isLooping() ? ", loop" : "")
                    .append(", ").append(heard ? group.sounds().size() : 0).append(" voice(s) (")
                    .append(group.node() == null ? "no node" : group.node()).append("):");
            for (int i = 0; i < group.sounds().size(); ++i) {
                String name = group.sounds().get(i).getDataName();
                sounds.put(new JSONObject().put("sound", name).put("volume", round(group.volume(i)))
                        .put("finalVolume", round(group.finalVolume(i))));
                message.append(i == 0 ? " " : ", ").append(name).append(" ").append(format(group.volume(i)))
                        .append(" -> ").append(format(group.finalVolume(i)));
            }
            json.put("sounds", sounds);
            groups.put(json);
        }
        return groups;
    }

    // Of the current scene of the targeted window, of the view that runs in an engine without window
    private static ISoundListener targetListener(ISoundService service) {
        WindowContext window = Views.engine().targetWindow();
        if (window == null)
            return service.getListener();
        try (Views.Scope ignored = Views.enter(window.getContext())) {
            return service.getListener();
        }
    }

    // Where its loop goes back and from where, when it is not the whole sound
    private static String points(SoundData source) {
        if (source == null || (source.loopStart() == 0 && source.loopEnd() == source.duration()))
            return "";
        return " from " + format(source.loopStart()) + " to " + format(source.loopEnd()) + " s";
    }

    private static String drawn(ISound sound) {
        return ", drawn " + sound.variant() + " (volume x" + format(SoundAccess.played().drawnVolume(sound)) + ", pitch x"
                + format(SoundAccess.played().drawnPitch(sound)) + ")";
    }

    private static String place(ISound sound, Vector2f position) {
        return (sound.target() != null ? ", on a target at " : ", placed at ") + text(position)
                + (sound.width() == 0 && sound.height() == 0 ? "" : ", size " + format(sound.width()) + " x "
                + format(sound.height()))
                + " (distance " + format(sound.distance()) + " of " + format(sound.range()) + ", volume x"
                + format(sound.distanceVolume()) + ", pan " + format(sound.pan()) + ")";
    }

    // What the listener of the current scene is on
    private static String Follows(ISoundListener listener) {
        if (listener.isOnCamera())
            return "camera";
        return listener.target() != null ? "target" : "point";
    }

    private static CommandResult draw(boolean enabled) {
        Views.engine().sound().setDebugDrawEnabled(enabled);
        return CommandResult.ok(enabled ? "Drawing on" : "Drawing off", new JSONObject().put("draw", enabled));
    }

    private static CommandResult gains() {
        ISoundService manager = Views.engine().sound();

        JSONArray nodes = new JSONArray();
        StringBuilder message = new StringBuilder();
        for (KeyTreeNode<String, Float> node : manager.getGainNodes()) {
            Float value = node.getValue();
            float volume = manager.getNodeVolume(node.getKey());
            float total = manager.getNodeGain(node.getKey());

            JSONObject json = new JSONObject();
            json.put("node", node.getKey());
            json.put("parent", node.parent() == null ? JSONObject.NULL : node.parent().getKey());
            json.put("value", value == null ? JSONObject.NULL : round(value));
            json.put("volume", round(volume));
            json.put("total", round(total));
            nodes.put(json);

            message.append("\n").append(node.getKey())
                    .append(node.parent() == null ? "" : " (in " + node.parent().getKey() + ")")
                    .append(": ").append(value == null ? "-" : format(value))
                    .append(volume == 1 ? "" : " x " + format(volume) + " (player)")
                    .append(" -> ").append(format(total));
        }

        JSONObject data = new JSONObject();
        data.put("count", nodes.length());
        data.put("nodes", nodes);
        return CommandResult.ok(nodes.length() + " gain node(s)" + message, data);
    }

    private static JSONObject vector(Vector2f vector) {
        JSONObject json = new JSONObject();
        json.put("x", round(vector.x));
        json.put("y", round(vector.y));
        return json;
    }

    private static String text(Vector2f vector) {
        return "(" + format(vector.x) + ", " + format(vector.y) + ")";
    }

    private static double round(float value) {
        return Math.round(value * 1000) / 1000.0;
    }

    private static String format(float value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }
}
