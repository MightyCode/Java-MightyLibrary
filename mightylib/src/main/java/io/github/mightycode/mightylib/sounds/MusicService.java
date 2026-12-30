package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.main.utils.IClock;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.sound.Music;
import io.github.mightycode.mightylib.resources.sound.MusicData;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.sounds.internal.SoundAccess;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.math.KeyTreeNode;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * The music of an engine, played by its sound service, whichever it is: each music is a group of sounds
 * ({@link ISoundService#playTogether}). Without node of its own, a music is under the node {@code music} of the gain tree
 * if there is one.
 */
public final class MusicService implements IMusicService {
    /** The node of the gain tree of a music that names none, if the project has it. */
    public static final String DEFAULT_NODE = "music";

    // A music that leaves while two others are heard after it ends within this time, in seconds
    private static final float SHORT_FADE = 0.1f;
    // How far the position may be from the one of the sound before it jumps to it, in seconds, and the part of a smaller
    // gap corrected at each tick
    private static final double MAX_GAP = 0.05;
    private static final double CORRECTION = 0.1;
    // The fade of the description
    private static final float OWN_FADE = -1;

    static {
        SoundAccess.setMusic(music -> music instanceof MusicService ? ((MusicService) music).describe()
                : null);
    }

    // A music asked for, not started: its files are not loaded, or failed (read again, it starts)
    private static final class Request {
        final String name;
        final MusicData data;
        final String owner;
        String mix;
        float fade;
        boolean failed;

        Request(String name, MusicData data, String owner) {
            this.name = name;
            this.data = data;
            this.owner = owner;
        }
    }

    // A music heard: the current one, or one that leaves
    private static final class Piece {
        final String name;
        final MusicData data;
        // It holds the data under this name
        final String owner;
        // What it plays, and the version of the data it comes from
        Music music;
        int version;
        ISoundGroup group;
        String mix;
        // From 0 to 1, and its change in a second
        float level;
        float rate;
        boolean leaving;
        // Of each layer: heard now, asked for, and the seconds left between the two
        float[] volumes;
        float[] targets;
        float[] left;
        double position;

        Piece(Request request) {
            name = request.name;
            data = request.data;
            owner = request.owner;
        }

        // Two musics that replace each other keep the same power: the sum of the squares of their gains is 1
        float volume(int layer) {
            return volumes[layer] * music.volume() * (float) Math.sin(level * Math.PI / 2);
        }

        void setTarget(int layer, float volume, float fade) {
            targets[layer] = volume;
            left[layer] = fade;
            if (fade == 0)
                volumes[layer] = volume;
        }

        void advance(float seconds) {
            level = Math.min(1, Math.max(0, level + (leaving ? -rate : rate) * seconds));
            for (int i = 0; i < volumes.length; ++i) {
                if (left[i] <= seconds) {
                    volumes[i] = targets[i];
                    left[i] = 0;
                } else {
                    volumes[i] += (targets[i] - volumes[i]) * seconds / left[i];
                    left[i] -= seconds;
                }
            }
        }

        // The sound tells its position by steps of its mixing: the real time runs between them
        void follow(float seconds) {
            double heard = group.playedSeconds();
            if (group.state() != ESoundState.PLAYING) {
                position = heard;
                return;
            }
            SoundData leader = group.sounds().get(0);
            double start = leader.loopStart();
            double end = leader.loopEnd();
            boolean loops = group.isLooping() && end < Double.POSITIVE_INFINITY && end > start;
            double gap = heard - position;
            // One of the two is already back to the start of the loop
            if (loops && Math.abs(gap) > (end - start) / 2)
                gap -= Math.signum(gap) * (end - start);
            position = Math.abs(gap) > MAX_GAP ? heard : position + gap * CORRECTION;
            position += seconds * group.pitch();
            if (loops)
                position = SoundLoop.Inside(Math.max(0, position), start, end);
            else
                position = Math.min(position, leader.duration());
        }
    }

    private final ISoundService sounds;
    private final Resources resources;
    // From the oldest; the current one, null for none, is one of them
    private final List<Piece> pieces = new ArrayList<>();
    private Piece current;
    // In place of the current one once it is loaded; null for none
    private Request request;
    private boolean paused;
    // Null for the time of the game
    private IClock clock;
    private long holds;
    // The names that are no music and those that failed, each reported once
    private final Set<String> reported = new HashSet<>();

    public MusicService(ISoundService sounds, Resources resources) {
        this.sounds = Objects.requireNonNull(sounds, "The sound service");
        this.resources = Objects.requireNonNull(resources, "The resources");
    }

    // ---- What is asked for ----

    @Override
    public void play(String name) {
        ask(name, null, OWN_FADE);
    }

    @Override
    public void play(String name, float fade) {
        ask(name, null, CheckFade(fade));
    }

    @Override
    public void play(String name, String mix) {
        ask(name, mix, OWN_FADE);
    }

    @Override
    public void play(String name, String mix, float fade) {
        ask(name, mix, CheckFade(fade));
    }

    private static float CheckFade(float seconds) {
        if (!(seconds >= 0) || Float.isInfinite(seconds))
            throw new IllegalArgumentException("A fade lasts a number of seconds from 0, not " + seconds);
        return seconds;
    }

    // Without mix: null, the first one, or the one it has
    private void ask(String name, String mix, float fade) {
        Objects.requireNonNull(name, "The name of the music");
        MusicData data = find(name);
        resume();
        if (request != null && request.data == data) {
            if (mix != null)
                request.mix = mix;
            if (fade != OWN_FADE)
                request.fade = fade;
            return;
        }
        forgetRequest();
        if (data == null) {
            report(name, "The music " + name + " is unknown: no music and no sound of this name");
            leave(current, fade);
            return;
        }

        for (Piece piece : pieces) {
            if (piece.data != data)
                continue;
            if (piece.leaving)
                comeBack(piece, fade);
            if (mix != null)
                changeMix(piece, mix, fade);
            return;
        }

        request = new Request(name, data, holder());
        request.mix = mix;
        request.fade = fade;
        resources.reference(MusicData.class, name, request.owner);
        startRequest();
    }

    private String holder() {
        return Identifier.ENGINE_NAMESPACE + ":music " + ++holds;
    }

    // The music of this name; an audio file alone becomes one. Null if there is neither
    private MusicData find(String name) {
        MusicData data = resources.getResource(MusicData.class, name);
        if (data != null || !resources.isExistingResource(SoundData.class, name))
            return data;
        // Registered without being kept loaded: what asked for it holds it
        String owner = holder();
        data = resources.addOwnedResource(MusicData.class,
                new MusicData(name, Music.builder().layer(name, name).build()), owner);
        resources.releaseOwnedResource(data, owner);
        return data;
    }

    private void report(String name, String message) {
        if (reported.add(name))
            Logger.Error(Logger.CATEGORY_SOUND, message);
    }

    private void forgetRequest() {
        if (request != null)
            resources.releaseAll(request.owner);
        request = null;
    }

    @Override
    public void mix(String mix) {
        askMix(mix, OWN_FADE);
    }

    @Override
    public void mix(String mix, float fade) {
        askMix(mix, CheckFade(fade));
    }

    private void askMix(String mix, float fade) {
        Objects.requireNonNull(mix, "The name of the mix");
        if (request != null)
            request.mix = mix;
        else if (current != null)
            changeMix(current, mix, fade);
        else
            Logger.Warn(Logger.CATEGORY_SOUND, "No music plays: the mix " + mix + " changes nothing");
    }

    private void changeMix(Piece piece, String mix, float fade) {
        if (!knows(piece.name, piece.music, mix))
            return;
        piece.mix = mix;
        for (int i = 0; i < piece.volumes.length; ++i)
            piece.setTarget(i, piece.music.mixVolume(mix, i), fade == OWN_FADE ? piece.music.mixFade() : fade);
        send(piece);
    }

    private static boolean knows(String name, Music music, String mix) {
        if (music.hasMix(mix))
            return true;
        Logger.Error(Logger.CATEGORY_SOUND, "The music " + name + " has no mix " + mix + " (known: "
                + String.join(", ", music.mixes()) + ")");
        return false;
    }

    @Override
    public void setLayerVolume(String layer, float volume, float fade) {
        Objects.requireNonNull(layer, "The name of the layer");
        SoundSettings.CheckVolume(volume);
        CheckFade(fade);
        if (request != null || current == null) {
            Logger.Warn(Logger.CATEGORY_SOUND, (request != null ? "The music " + request.name + " has not started"
                    : "No music plays") + ": the volume of the layer " + layer + " does not change");
            return;
        }
        int index = current.music.layerIndex(layer);
        if (index < 0) {
            Logger.Error(Logger.CATEGORY_SOUND, "The music " + current.name + " has no layer " + layer);
            return;
        }
        current.setTarget(index, volume, fade);
        send(current);
    }

    @Override
    public float layerVolume(String layer) {
        int index = request != null || current == null ? -1 : current.music.layerIndex(layer);
        return index < 0 ? 0 : current.volumes[index];
    }

    @Override
    public void pause() {
        if (paused)
            return;
        paused = true;
        for (Piece piece : pieces)
            piece.group.pause();
    }

    @Override
    public void resume() {
        if (!paused)
            return;
        paused = false;
        for (Piece piece : pieces) {
            // Ended by itself, it would start again
            if (piece.group.state() == ESoundState.PAUSED)
                piece.group.play();
        }
    }

    @Override
    public boolean isPaused() { return paused; }

    @Override
    public void setClock(IClock clock) {
        this.clock = clock;
        for (Piece piece : pieces)
            piece.group.setClock(clock);
    }

    @Override
    public void stop() {
        leaveAll(OWN_FADE);
    }

    @Override
    public void stop(float fade) {
        leaveAll(CheckFade(fade));
    }

    private void leaveAll(float fade) {
        forgetRequest();
        leave(current, paused ? 0 : fade);
        if (paused || fade == 0) {
            while (!pieces.isEmpty())
                end(pieces.get(pieces.size() - 1));
        }
        paused = false;
    }

    @Override
    public String current() {
        if (request != null)
            return request.failed ? null : request.name;
        return current == null ? null : current.name;
    }

    @Override
    public String currentMix() {
        if (request != null)
            return request.failed ? null : request.mix;
        return current == null ? null : current.mix;
    }

    @Override
    public double position() {
        return request != null || current == null ? 0 : current.position;
    }

    @Override
    public double beat() {
        if (request != null || current == null || current.music.bpm() == 0
                || current.group.state() == ESoundState.WAITING)
            return Double.NaN;
        return (current.position - current.music.firstBeat()) * current.music.bpm() / 60;
    }

    // ---- The musics heard ----

    // Once its files are loaded; the current one goes on until then
    private void startRequest() {
        if (request == null || paused)
            return;
        if (request.data.isLoaded()) {
            Request started = request;
            request = null;
            start(started);
        } else if (request.data.hasFailed() && !request.failed) {
            request.failed = true;
            report(request.name, "The music " + request.name + " failed to load: nothing plays instead");
            leave(current, request.fade);
        }
    }

    private void start(Request started) {
        // Asked for at this tick, and already replaced: never heard
        if (current != null && current.group.state() == ESoundState.WAITING)
            end(current);
        Piece piece = new Piece(started);
        piece.music = started.data.music();
        float fade = started.fade;
        if (fade == OWN_FADE)
            fade = pieces.isEmpty() ? 0 : piece.music.fade();
        leave(current, fade);
        hurry(fade);

        piece.mix = started.mix != null && knows(piece.name, piece.music, started.mix) ? started.mix
                : piece.music.startMix();
        enter(piece, fade);
        if (!launch(piece, 0)) {
            resources.releaseAll(piece.owner);
            return;
        }
        pieces.add(piece);
        current = piece;
    }

    private static void enter(Piece piece, float fade) {
        piece.leaving = false;
        if (fade == 0)
            piece.level = 1;
        else
            piece.rate = 1 / fade;
    }

    // The sounds of its music, at the volumes of its mix; false when they can't be played
    private boolean launch(Piece piece, double position) {
        Music music = piece.music;
        List<SoundData> layers = piece.data.layers();
        piece.version = piece.data.getVersion();
        piece.volumes = new float[layers.size()];
        piece.targets = new float[layers.size()];
        piece.left = new float[layers.size()];
        piece.position = position;
        SoundGroupSettings settings = new SoundGroupSettings().node(node(music)).loop(music.isLooping())
                .startAt((float) position).acrossScenes().clock(clock);
        for (int i = 0; i < layers.size(); ++i) {
            piece.setTarget(i, music.mixVolume(piece.mix, i), 0);
            settings.sound(layers.get(i), piece.volume(i));
        }
        try {
            piece.group = sounds.playTogether(settings);
        } catch (IllegalArgumentException e) {
            // A sound service of the game that plays less than the one of the engine
            if (reported.add(piece.name))
                Logger.Error(Logger.CATEGORY_SOUND, "The music " + piece.name + " can't be played", e);
            return false;
        }
        if (paused)
            piece.group.pause();
        return true;
    }

    private String node(Music music) {
        if (music.node() != null)
            return music.node();
        for (KeyTreeNode<String, Float> node : sounds.getGainNodes()) {
            if (node.getKey().equals(DEFAULT_NODE))
                return DEFAULT_NODE;
        }
        return null;
    }

    // Asked for again while it leaves: from its level and its position
    private void comeBack(Piece piece, float fade) {
        float seconds = fade == OWN_FADE ? piece.music.fade() : fade;
        // Before the others leave: it is no longer one of them
        enter(piece, seconds);
        leave(current, seconds);
        hurry(seconds);
        pieces.remove(piece);
        pieces.add(piece);
        current = piece;
        send(piece);
    }

    // The current one (null: none) goes out, those that were already leaving hurry
    private void leave(Piece piece, float fade) {
        if (piece == null)
            return;
        float seconds = fade == OWN_FADE ? piece.music.fade() : fade;
        hurry(SHORT_FADE);
        current = null;
        piece.leaving = true;
        // Not heard now: waiting, or silenced by the pause of the game, it would be heard again after it
        if (seconds == 0 || piece.level == 0 || piece.group.state() != ESoundState.PLAYING)
            end(piece);
        else
            piece.rate = 1 / seconds;
    }

    // Those that are leaving end within this time; the ones not heard now, at once
    private void hurry(float seconds) {
        for (int i = pieces.size() - 1; i >= 0; --i) {
            Piece piece = pieces.get(i);
            if (!piece.leaving)
                continue;
            if (seconds == 0 || piece.group.state() != ESoundState.PLAYING)
                end(piece);
            else
                piece.rate = Math.max(piece.rate, piece.level / seconds);
        }
    }

    private void end(Piece piece) {
        piece.group.stop();
        pieces.remove(piece);
        if (piece == current)
            current = null;
        resources.releaseAll(piece.owner);
    }

    private static void send(Piece piece) {
        for (int i = 0; i < piece.volumes.length; ++i)
            piece.group.setVolume(i, piece.volume(i));
    }

    // Its file, or the one of a layer, was read again: the same sounds go on, others start again
    private void readAgain(Piece piece) {
        piece.version = piece.data.getVersion();
        Music music = piece.data.music();
        if (music == piece.music)
            return;
        piece.music = music;
        if (piece.mix == null || !music.hasMix(piece.mix))
            piece.mix = music.startMix();
        boolean same = piece.group.sounds().equals(piece.data.layers());
        if (same && piece.group.isLooping() == music.isLooping() && Objects.equals(piece.group.node(),
                node(music) == null ? piece.group.node() : node(music))) {
            for (int i = 0; i < piece.volumes.length; ++i)
                piece.setTarget(i, music.mixVolume(piece.mix, i), 0);
            return;
        }
        piece.group.stop();
        if (!launch(piece, same ? piece.position : 0))
            end(piece);
    }

    // ---- The ticks ----

    // Before the scenes, and before the tick of the sounds, that hears these volumes at once
    @Override
    public void update() {
        tick(GameTime.RealDeltaTime());
    }

    /** @param seconds the real duration of the last tick */
    void tick(float seconds) {
        // The others leave with its first tick
        boolean starting = current != null && current.group.state() == ESoundState.WAITING;
        for (int i = pieces.size() - 1; i >= 0; --i) {
            Piece piece = pieces.get(i);
            if (piece.group.state() == ESoundState.ENDED) {
                end(piece);
                continue;
            }
            if (piece.data.isLoaded() && piece.data.getVersion() != piece.version) {
                readAgain(piece);
                // It can no longer be played
                if (piece.group.state() == ESoundState.ENDED)
                    continue;
            }
            piece.follow(seconds);
            if (starting || piece.group.state() != ESoundState.PLAYING)
                continue;
            piece.advance(seconds);
            if (piece.leaving && piece.level == 0)
                end(piece);
            else
                send(piece);
        }
        startRequest();
    }

    // For the command music
    private JSONArray describe() {
        JSONArray described = new JSONArray();
        for (Piece piece : pieces) {
            JSONArray layers = new JSONArray();
            for (int i = 0; i < piece.volumes.length; ++i)
                layers.put(new JSONObject().put("name", piece.music.layers().get(i).name())
                        .put("volume", piece.volumes[i]).put("target", piece.targets[i])
                        .put("finalVolume", piece.group.finalVolume(i)));
            described.put(new JSONObject().put("name", piece.name).put("level", piece.level)
                    .put("leaving", piece.leaving).put("mix", piece.mix == null ? JSONObject.NULL : piece.mix)
                    .put("state", piece.group.state().name().toLowerCase(Locale.ROOT))
                    .put("virtual", piece.group.isVirtual()).put("seconds", piece.position).put("layers", layers));
        }
        return described;
    }

    // Before the sound service: it was created after it
    @Override
    public void unload() {
        leaveAll(0);
    }
}
