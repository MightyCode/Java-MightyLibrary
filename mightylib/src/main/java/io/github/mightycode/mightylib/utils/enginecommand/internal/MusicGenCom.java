package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.services.EngineServices;
import io.github.mightycode.mightylib.sounds.IMusicService;
import io.github.mightycode.mightylib.sounds.internal.SoundAccess;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandContext;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Locale;

import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.decimal;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.word;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.argument;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.literal;

public final class MusicGenCom extends BaseCommand {
    public static final String COMMAND_NAME = "music";
    private static final double MOST_SECONDS = 3600;
    // The fade is not given
    private static final double OWN = -1;

    public MusicGenCom() {
        super(ListGeneralCommand.Id(COMMAND_NAME), ECommandLevel.DEV,
                "The music: its mix, its layers, its position, its beat, those that leave; plays, mixes or stops it");
    }

    @Override
    protected void syntax(CommandNode root) {
        root.executes("What plays now", context -> state())
                .then(literal("play", "Replace the music in a fade")
                        .then(argument("name", word(), "Name of a music (.music), or of an audio file")
                                .executes("Play a music, in its own fade", context -> play(context, OWN))
                                .then(argument("seconds", decimal(0, MOST_SECONDS), "How long the fade lasts")
                                        .executes("Play a music, in this fade",
                                                context -> play(context, context.get("seconds"))))))
                .then(literal("mix", "Change the mix of the music in a fade")
                        .then(argument("name", word(), "Name of one of its mixes")
                                .executes("Change the mix, in the fade of the music", context -> mix(context, OWN))
                                .then(argument("seconds", decimal(0, MOST_SECONDS), "How long the fade lasts")
                                        .executes("Change the mix, in this fade",
                                                context -> mix(context, context.get("seconds"))))))
                .then(literal("stop", "Stop the music in a fade")
                        .executes("Stop the music, in its own fade", context -> stop(OWN))
                        .then(argument("seconds", decimal(0, MOST_SECONDS), "How long the fade lasts")
                                .executes("Stop the music, in this fade", context -> stop(context.get("seconds")))));
    }

    private static IMusicService music() {
        return Views.engine().service(EngineServices.MUSIC);
    }

    private static CommandResult play(CommandContext context, double seconds) {
        String name = context.get("name");
        IMusicService music = music();
        if (seconds == OWN)
            music.play(name);
        else
            music.play(name, (float) seconds);
        return name.equals(music.current()) ? state()
                : CommandResult.error("No music nor sound called " + name + ", or its files failed (see the log)");
    }

    private static CommandResult mix(CommandContext context, double seconds) {
        String name = context.get("name");
        IMusicService music = music();
        if (music.current() == null)
            return CommandResult.error("No music plays");
        if (seconds == OWN)
            music.mix(name);
        else
            music.mix(name, (float) seconds);
        return name.equals(music.currentMix()) ? state()
                : CommandResult.error("The music " + music.current() + " has no mix " + name + " (see the log)");
    }

    private static CommandResult stop(double seconds) {
        IMusicService music = music();
        String stopped = music.current();
        if (seconds == OWN)
            music.stop();
        else
            music.stop((float) seconds);
        return CommandResult.ok(stopped == null ? "No music played" : "The music " + stopped + " stops");
    }

    private static CommandResult state() {
        IMusicService music = music();
        JSONArray detail = SoundAccess.music().pieces(music);
        JSONArray pieces = detail == null ? new JSONArray() : detail;
        String current = music.current();
        double beat = music.beat();

        JSONObject data = new JSONObject();
        data.put("current", current == null ? JSONObject.NULL : current);
        data.put("mix", music.currentMix() == null ? JSONObject.NULL : music.currentMix());
        data.put("paused", music.isPaused());
        data.put("position", round(music.position()));
        data.put("beat", Double.isNaN(beat) ? JSONObject.NULL : round(beat));
        data.put("musics", pieces);

        StringBuilder message = new StringBuilder();
        message.append(current == null ? "No music" : "Music " + current);
        if (music.currentMix() != null)
            message.append(", mix ").append(music.currentMix());
        if (music.isPaused())
            message.append(", paused");
        if (current != null)
            message.append(", at ").append(format(music.position())).append(" s");
        if (!Double.isNaN(beat))
            message.append(", beat ").append(format(beat));

        // The music service of a game tells no more
        if (detail == null)
            return CommandResult.ok(message.toString(), data);

        // Asked for and not among those heard: its files are awaited
        boolean heard = current == null;
        int voices = 0;
        for (int i = 0; i < pieces.length(); ++i) {
            JSONObject piece = pieces.getJSONObject(i);
            JSONArray layers = piece.getJSONArray("layers");
            boolean leaving = piece.getBoolean("leaving");
            heard |= !leaving && piece.getString("name").equals(current);
            boolean virtual = piece.getBoolean("virtual");
            int used = piece.getString("state").equals("playing") && !virtual ? layers.length() : 0;
            piece.put("voices", used).put("level", round(piece.getDouble("level")))
                    .put("seconds", round(piece.getDouble("seconds")));
            voices += used;
            message.append("\n  ").append(piece.getString("name")).append(leaving ? " leaves, " : ", ")
                    .append(piece.getString("state")).append(virtual ? " (virtual)" : "").append(", level ")
                    .append(format(piece.getDouble("level"))).append(", ").append(used).append(" voice(s):");
            for (int layer = 0; layer < layers.length(); ++layer) {
                JSONObject json = layers.getJSONObject(layer);
                double volume = round(json.getDouble("volume"));
                double target = round(json.getDouble("target"));
                json.put("volume", volume).put("target", target)
                        .put("finalVolume", round(json.getDouble("finalVolume")));
                message.append(layer == 0 ? " " : ", ").append(json.getString("name")).append(" ")
                        .append(format(volume)).append(volume == target ? "" : " to " + format(target));
            }
        }
        data.put("voices", voices);
        data.put("waiting", !heard);
        if (!heard)
            message.append("\n  waits for its files");
        return CommandResult.ok(message.toString(), data);
    }

    private static double round(double value) {
        return Math.round(value * 1000) / 1000.0;
    }

    private static String format(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }
}
