package io.github.mightycode.mightylib.replay;

import io.github.mightycode.mightylib.achievements.internal.AchievementsAccess;
import io.github.mightycode.mightylib.console.IConsoleService;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.inputs.InputScheme;
import io.github.mightycode.mightylib.inputs.internal.InputsAccess;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.services.EngineServices;
import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.main.internal.BuildVersions;
import io.github.mightycode.mightylib.main.internal.MainAccess;
import io.github.mightycode.mightylib.main.utils.internal.MainUtilsAccess;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.options.Option;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.replay.internal.ReplaysAccess;
import io.github.mightycode.mightylib.saves.internal.SavesAccess;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.SceneRegistry;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.ICommandListener;
import io.github.mightycode.mightylib.utils.enginecommand.ICommandSource;
import org.json.JSONObject;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE;

/**
 * The replays of an engine ({@code Engine.replays()}). In debug mode each scene of the main window is recorded as it is
 * played ({@code EngineConfig.setReplayRecording}); {@link #save} keeps it in a file, and a run that ends in an
 * exception is kept by itself ({@code replays/crash-<date>.replay}). {@link #play} makes the scene again and gives it
 * what it received, in the same ticks: it does the same thing, and the first tick whose state differs is told.
 *
 * <p>What a scene must do to be replayed: draw its random values from {@code Engine.random()}, read the time of
 * {@code Engine.time()} and never the one of the machine, and take nothing from a thread at a moment of its own choice.
 *
 * <p>A scene replayed writes nothing in the folder of the player, and plays the save of the recording; the one of the
 * player comes back with the next scene. At the end of the replay the game goes on from there, played for real. Main
 * thread.
 */
public final class Replays {
    /** The folder of the files, in the one of the player. */
    public static final String FOLDER = "replays";
    /** The speed of a replay that lasts as little as the machine can ({@link #setSpeed}). */
    public static final int FASTEST = Integer.MAX_VALUE;

    private static final String CRASH = "crash-";
    private static final int KEPT_CRASHES = 10;
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,79}");
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss");
    // The time left to the drawing when a replay is played faster
    private static final long FAST_NANOS = 12_000_000;
    // The console over the window: what the player types there is typed again
    private static final String CONSOLE_SOURCE = "game";
    private static final ICommandSource[] SOURCES = Sources();

    static {
        ReplaysAccess.setReplays(new Access());
    }

    private final Engine engine;
    private boolean recording;
    private boolean listening;
    private boolean unknownInputsTold;

    // Of the scene in progress, in the order they were added
    private final Map<Identifier, IReplayCheck> checks = new LinkedHashMap<>();
    // Null when the scene in progress is not recorded
    private Take take;
    // The one of the scene before, null without any
    private Take previousTake;

    // Asked, its scene not set yet
    private Playback asked;
    // Its scene loads or plays
    private Playback playback;
    // The ticks of the playback go on: its scene is displayed
    private boolean playing;
    private boolean escapeHeld;
    private int speed = 1;
    private int ticksOfTurn;
    // What the player had before the scene replayed, until the next scene
    private Real real;
    private ReplayReport report;

    // Of the player, put aside while a replay takes its place
    private static final class Real {
        private final Moment moment;
        private Object save;
        private final List<Runnable> options = new ArrayList<>();
        private JSONObject achievements;
        private final Map<InputScheme, Integer> schemes = new LinkedHashMap<>();

        private Real(Moment moment) { this.moment = moment; }
    }

    private Replays(Engine engine, boolean recording) {
        this.engine = engine;
        this.recording = recording;
    }

    private static ICommandSource[] Sources() {
        ICommandSource[] sources = new ICommandSource[ECommandLevel.values().length];
        for (ECommandLevel level : ECommandLevel.values())
            sources[level.ordinal()] = ICommandSource.Named("replay", level);
        return sources;
    }

    // ---- Recording ----

    /** The scenes are recorded, from their start. */
    public boolean isRecording() { return recording; }

    /** From the next scene on: the one in progress goes on as it began. */
    public void setRecording(boolean recording) { this.recording = recording; }

    /**
     * The scene in progress, from its start to the last tick; null when it is not recorded (recording off, or a scene
     * that is itself a replay).
     */
    public Replay take() { return take == null ? null : take.replay(); }

    /** The scene before the one in progress, whole; null when there was none, or it was not recorded. */
    public Replay previousTake() { return previousTake == null ? null : previousTake.replay(); }

    /**
     * Writes a replay in the folder {@link #FOLDER} of the player, at once.
     * @param name of the file, without its extension: letters, digits, {@code . _ -}; one that exists is replaced
     * @return the file
     */
    public Path save(Replay replay, String name) throws IOException {
        Path file = file(name);
        replay.write(file);
        return file;
    }

    /** The names of the files of the folder, sorted. */
    public List<String> list() throws IOException {
        Path folder = folder();
        if (!Files.isDirectory(folder))
            return List.of();
        try (Stream<Path> files = Files.list(folder)) {
            return files.map(file -> file.getFileName().toString()).filter(name -> name.endsWith(Replay.EXTENSION))
                    .map(name -> name.substring(0, name.length() - Replay.EXTENSION.length())).sorted()
                    .collect(Collectors.toList());
        }
    }

    /** Reads a file of the folder, by its name ({@link #list}). */
    public Replay read(String name) throws IOException { return Replay.Read(file(name)); }

    private Path folder() { return engine.playerData().resolve(FOLDER); }

    private Path file(String name) {
        if (!NAME.matcher(name).matches())
            throw new IllegalArgumentException("The name of a replay has letters, digits, '.', '_' and '-' only ->"
                    + name + "<-");
        return folder().resolve(name + Replay.EXTENSION);
    }

    /**
     * Compares these values too at each tick of the scene in progress: to call from its {@code init} or its
     * {@code launch}, where the replay calls it too. Forgotten with the scene.
     */
    public void addCheck(Identifier name, IReplayCheck check) {
        checks.put(Objects.requireNonNull(name, "name"), Objects.requireNonNull(check, "check"));
    }

    // ---- Playing ----

    /** {@link #play(Replay, int)} to its end. */
    public void play(Replay replay) { play(replay, Integer.MAX_VALUE); }

    /**
     * Sets the scene of the replay again, at the next tick as any change of scene, and plays it there until this tick;
     * stopped before its end, the clock of the game is then paused, to look at it.
     * @throws IllegalStateException when a replay is played already, the engine has no window, or the scene can't be
     *                               made again: it is not registered, and is not the start scene of the game
     */
    public void play(Replay replay, int until) { play(replay, until, () -> create(replay)); }

    /** The same, for a scene the engine can't make alone: a new one, as the recorded one was. */
    public void play(Replay replay, int until, Supplier<? extends Scene> scene) {
        if (isPlaying())
            throw new IllegalStateException("A replay is played already (stop)");
        if (engine.isHeadless())
            throw new IllegalStateException("A replay is the one of a scene: this engine has no window");
        if (until < 1)
            throw new IllegalArgumentException("A replay plays at least one tick: " + until);
        if (!InputsAccess.devices().isRecordable(inputs()))
            throw new IllegalStateException("The input manager of the game is its own: its devices can't be replayed");
        Scene made = scene.get();
        asked = new Playback(replay, made, until);
        report = null;
        engine.sceneManager().requestSceneChange(made, replay.header.args.clone());
    }

    private Scene create(Replay replay) {
        ReplayHeader header = replay.header;
        SceneRegistry.Entry entry = header.sceneId == null ? null : engine.scenes().find(header.sceneId);
        if (entry != null)
            return entry.create();
        Scene start = engine.config().getStartScene().get();
        if (start.getClass().getName().equals(header.sceneClass))
            return start;
        throw new IllegalStateException("The scene " + replay.scene() + " of the replay can't be made: it is not "
                + "registered (registry.scenes()), nor the start scene of this game");
    }

    /** A replay is played, or its scene loads. */
    public boolean isPlaying() { return asked != null || playback != null; }

    /**
     * Ends the replay: the game goes on from there, played for real. The key Escape does it too. Nothing without
     * replay.
     */
    public void stop() {
        if (playback != null)
            finish("stopped");
        // Its scene is set all the same, for real
        asked = null;
    }

    /**
     * How many ticks are played for each one that is due: 1 at the pace of the recording, {@link #FASTEST} for as many
     * as the time between two frames allows. Kept for the next replays.
     */
    public void setSpeed(int speed) {
        if (speed < 1)
            throw new IllegalArgumentException("The speed of a replay is at least 1: " + speed);
        this.speed = speed;
    }

    public int speed() { return speed; }

    /** Of the replay in progress so far, else of the last one; null without any. */
    public ReplayReport report() { return playback != null ? playback.report() : report; }

    // ---- Called by the engine ----

    private static final class Access implements ReplaysAccess.IReplaysAccess {
        @Override
        public Replays create(Engine engine, boolean recording) { return new Replays(engine, recording); }

        @Override
        public long beginTick(Replays replays) { return replays.beginTick(); }

        @Override
        public void inputsRead(Replays replays) { replays.inputsRead(); }

        @Override
        public void endTick(Replays replays) { replays.endTick(); }

        @Override
        public boolean isTickDue(Replays replays, long workNanos) { return replays.isTickDue(workNanos); }

        @Override
        public void sceneChanging(Replays replays, Scene next, String[] args) { replays.sceneChanging(next, args); }

        @Override
        public void sceneLaunching(Replays replays, Scene scene) { replays.sceneLaunching(); }

        @Override
        public void sceneShown(Replays replays, Scene scene) { replays.sceneShown(); }

        @Override
        public boolean isReplaying(Replays replays) { return replays.playing; }

        @Override
        public boolean isReplayFocused(Replays replays) { return replays.isReplayFocused(); }

        @Override
        public Path failed(Replays replays, Throwable error) { return replays.failed(error); }

        @Override
        public boolean stopping(Replays replays) { return replays.stopping(); }

        @Override
        public boolean isLastTick(Replays replays) {
            return replays.playing && replays.playback.played() + 1 >= replays.playback.until;
        }

        @Override
        public String title(Replays replays) { return replays.title(); }

        @Override
        public JSONObject describe(Replay replay) { return replay.describe(); }
    }

    private IInputManager inputs() { return mainWindow().getInputManager(); }

    private WindowContext mainWindow() { return engine.contexts().requireMainWindow(); }

    private long beginTick() {
        if (!playing)
            return -1;

        boolean escape = InputsAccess.devices().isRealKeyDown(inputs(), GLFW_KEY_ESCAPE);
        boolean pressed = escape && !escapeHeld;
        escapeHeld = escape;
        if (pressed) {
            finish("stopped by the player");
            return -1;
        }

        TapeTick tick;
        try {
            tick = playback.read();
            InputsAccess.devices().replay(inputs(), playback.frame());
        } catch (IOException | RuntimeException e) {
            Logger.Warn(Logger.CATEGORY_ENGINE, "Replays: damaged at the tick " + (playback.played() + 1) + ": " + e);
            finish("damaged");
            return -1;
        }
        CompletableFuture<CommandResult> ignored;
        for (TapeTick.Command command : tick.commands)
            // Its answer was for the tool that sent it
            ignored = engine.commands().submit(command.line, SOURCES[command.level.ordinal()]);
        return tick.nanos;
    }

    private void inputsRead() {
        if (take != null)
            take.beginTick(inputs(), isFocused(), MainUtilsAccess.time().lastTickNanos(engine.time()));
    }

    private boolean isFocused() { return engine.contexts().isFocusedMainWindow(); }

    private void endTick() {
        if (take != null)
            take.endTick();
        if (!playing)
            return;

        if (playback.check()) {
            ReplayReport found = playback.report();
            Logger.Warn(Logger.CATEGORY_ENGINE, "Replays: " + found);
        }
        if (!playback.isOver())
            return;
        boolean cut = playback.until < playback.replay.ticks();
        finish(cut ? "stopped at the tick asked" : "over");
        if (cut)
            engine.time().game().pause();
    }

    private boolean isTickDue(long workNanos) {
        if (playing && ++ticksOfTurn < speed && workNanos < FAST_NANOS)
            return true;
        ticksOfTurn = 0;
        return false;
    }

    private boolean isReplayFocused() { return InputsAccess.devices().isFocused(playback.frame()); }

    private String title() {
        if (!playing)
            return "";
        ReplayReport now = playback.report();
        return "Replay " + now.ticks() + "/" + now.replay().ticks()
                + (now.isIdentical() ? "" : " (differs from the tick " + now.firstDifference() + ")");
    }

    // ---- The start and the end of a scene ----

    private void sceneChanging(Scene next, String[] args) {
        previousTake = take;
        if (take != null)
            take.end();
        take = null;
        MainAccess.playerData().note(engine.playerData(), null);
        // A command, or a run that differs: the recording had more ticks
        if (playback != null)
            finish("its scene was left");
        if (real != null)
            restoreReal();
        checks.clear();

        if (asked != null && asked.scene == next) {
            startPlayback();
            return;
        }
        if (asked != null) {
            Logger.Warn(Logger.CATEGORY_ENGINE, "Replays: another scene was asked, " + asked.replay + " is not played");
            asked = null;
        }
        if (recording)
            startTake(next, args);
    }

    private void startTake(Scene scene, String[] args) {
        if (!InputsAccess.devices().isRecordable(inputs())) {
            if (!unknownInputsTold)
                Logger.Warn(Logger.CATEGORY_ENGINE, "Replays: the input manager of the game is its own, nothing is "
                        + "recorded");
            unknownInputsTold = true;
            return;
        }
        listen();

        ReplayHeader header = new ReplayHeader();
        header.project = engine.config().getProjectName();
        header.gameVersion = gameVersion();
        header.engineVersion = engineVersion();
        header.date = Instant.now();
        SceneRegistry.Entry entry = engine.scenes().entryOf(scene.getClass());
        header.sceneId = entry == null ? null : entry.identifier().toString();
        header.sceneClass = scene.getClass().getName();
        header.args = args == null ? new String[0] : args.clone();
        header.tick = engine.time().fixedDeltaTime();
        header.maxGameDelta = engine.time().maxGameDelta();
        try {
            header.save = SavesAccess.saves().playedText(engine.saves());
        } catch (IllegalStateException e) {
            // One of its objects can't be written: told again by the write of the save
            Logger.Warn(Logger.CATEGORY_ENGINE, "Replays: recorded without its save, " + e.getMessage());
        }
        header.saveSlot = header.save == null ? null : engine.saves().currentSlot();
        header.options = optionValues();
        header.achievements = AchievementsAccess.achievements().state(engine.achievements());
        for (InputScheme scheme : engine.inputRegistry().getSchemes())
            header.schemes.put(scheme.toString(), inputs().players().playerOf(scheme));
        MainAccess.playerData().note(engine.playerData(), header.files);
        header.beforeInit = Moment.Of(engine);
        take = new Take(header, new StateProbe(engine, scene, checks));
    }

    private String gameVersion() {
        return engine.projectVersion().isKnown() ? engine.projectVersion().full() : "";
    }

    private static String engineVersion() {
        String version = BuildVersions.Engine().version();
        return version == null ? "" : version;
    }

    // The commands given from outside the game: those of the game and of its console come again by themselves
    private void listen() {
        if (listening)
            return;
        listening = true;
        engine.commands().addListener(new ICommandListener() {
            @Override
            public void executed(ICommandSource source, ECommandLevel level, String line) {
                if (take == null || source == ICommandSource.API)
                    return;
                if (!source.name().equals(CONSOLE_SOURCE) || consoleMode() == IConsoleService.EMode.DETACHED)
                    take.command(level, line);
            }

            @Override
            public void answered(ICommandSource source, ECommandLevel level, String line, CommandResult result) {}
        });
    }

    private IConsoleService.EMode consoleMode() {
        return engine.hasService(EngineServices.CONSOLE) ? engine.console().getMode() : IConsoleService.EMode.CLOSED;
    }

    private void sceneLaunching() {
        if (take != null)
            take.header.beforeLaunch = Moment.Of(engine);
        if (playback != null && playback.replay.header.beforeLaunch != null)
            playback.replay.header.beforeLaunch.restore(engine);
    }

    private void sceneShown() {
        if (take != null) {
            take.header.beforeTicks = Moment.Of(engine);
            take.header.consoleOpen = consoleMode() == IConsoleService.EMode.OVERLAY;
            take.show(inputs(), isFocused());
        }
        if (playback == null)
            return;

        ReplayHeader header = playback.replay.header;
        if (playback.isOver() || header.beforeTicks == null) {
            finish("over");
            return;
        }
        try {
            InputsAccess.devices().start(inputs(), playback.readStart());
        } catch (IOException | RuntimeException e) {
            Logger.Warn(Logger.CATEGORY_ENGINE, "Replays: damaged before its first tick: " + e);
            finish("damaged");
            return;
        }
        if (engine.hasService(EngineServices.CONSOLE) && consoleMode() != IConsoleService.EMode.DETACHED) {
            if (header.consoleOpen)
                engine.console().open();
            else
                engine.console().close();
        }
        header.beforeTicks.restore(engine);
        escapeHeld = true;
        playing = true;
    }

    private void startPlayback() {
        playback = asked;
        asked = null;
        Logger.Info(Logger.CATEGORY_ENGINE, "Replays: " + playback.replay + " starts (Escape stops it)");
        ReplayHeader header = playback.replay.header;
        warnOfVersions(header);

        // From here on, nothing is written in the folder of the player until the next scene
        real = new Real(Moment.Of(engine));
        // First: the counters of the player not written yet are
        real.achievements = AchievementsAccess.achievements().replace(engine.achievements(), header.achievements);
        if (header.achievements == null && hasAchievements())
            warn("it was made before the achievements were recorded, none is unlocked in it");
        PlayerData playerData = engine.playerData();
        MainAccess.playerData().detach(playerData, header.files);
        try {
            real.save = SavesAccess.saves().replace(engine.saves(), header.saveSlot, header.save);
        } catch (RuntimeException e) {
            real.save = SavesAccess.saves().replace(engine.saves(), null, null);
            warn("its save can't be read: " + e.getMessage());
        }
        applyOptions(header.options);
        for (InputScheme scheme : engine.inputRegistry().getSchemes()) {
            real.schemes.put(scheme, inputs().players().playerOf(scheme));
            assign(scheme, header.schemes.optInt(scheme.toString(), inputs().players().playerOf(scheme)));
        }
        // Nothing pressed while it loads: neither what the player holds, nor what they held then
        InputsAccess.devices().replay(inputs(), InputsAccess.devices().newFrame());
        playback.setProbe(new StateProbe(engine, playback.scene, checks));
        header.beforeInit.restore(engine);
    }

    private boolean hasAchievements() {
        return !engine.achievements().list().isEmpty()
                || !AchievementsAccess.achievements().counters(engine.achievements()).isEmpty();
    }

    private void assign(InputScheme scheme, int player) {
        if (player >= 0)
            inputs().players().assign(scheme, player);
        else
            inputs().players().unassign(scheme);
    }

    private void warnOfVersions(ReplayHeader header) {
        if (!header.project.equals(engine.config().getProjectName()))
            warn("it is the one of another game, " + header.project);
        if (!header.gameVersion.equals(gameVersion()))
            warn("the version of the game was " + Version(header.gameVersion) + ", it is " + Version(gameVersion()));
        if (!header.engineVersion.equals(engineVersion()))
            warn("the version of the engine was " + Version(header.engineVersion) + ", it is "
                    + Version(engineVersion()));
        if (header.tick != engine.time().fixedDeltaTime() || header.maxGameDelta != engine.time().maxGameDelta())
            warn("the ticks of the game do not last the same time any more (EngineConfig.setTps, setMaxGameDelta)");
    }

    private static String Version(String version) { return version.isEmpty() ? "unknown" : version; }

    private void warn(String warning) {
        playback.warnings.add(warning);
        Logger.Warn(Logger.CATEGORY_ENGINE, "Replays: " + warning);
    }

    private void finish(String reason) {
        report = playback.report();
        Logger.Info(Logger.CATEGORY_ENGINE, "Replays: " + reason + ", " + report);
        playback = null;
        playing = false;
        InputsAccess.devices().replay(inputs(), null);
    }

    // ---- The options and the save of the player ----

    private JSONObject optionValues() {
        JSONObject values = new JSONObject();
        for (Option<?> option : engine.options().list())
            values.put(option.toString(), Written(engine.options(), option));
        return values;
    }

    private static <T> Object Written(EngineOptions options, Option<T> option) {
        return option.type().write(options.get(option));
    }

    private void applyOptions(JSONObject recorded) {
        // All of them: the scene may change any, the display too
        for (Option<?> option : engine.options().list())
            real.options.add(kept(option));
        for (Option<?> option : engine.options().list()) {
            Object value = recorded.opt(option.toString());
            // Its window stays the one of the player
            if (!MainAccess.engine().isDisplayOption(option) && value != null)
                apply(option, value);
        }
    }

    private <T> void apply(Option<T> option, Object recorded) {
        EngineOptions options = engine.options();
        T before = options.get(option);
        // The texts: a number may be read as another type than the one written
        if (JSONObject.valueToString(option.type().write(before)).equals(JSONObject.valueToString(recorded)))
            return;
        try {
            options.set(option, option.type().read(recorded));
        } catch (IllegalArgumentException e) {
            warn("the option " + option + " no longer takes the value " + recorded);
        }
    }

    // Gives the option its value of now again
    private <T> Runnable kept(Option<T> option) {
        EngineOptions options = engine.options();
        T value = options.get(option);
        boolean isDefault = options.isDefault(option);
        return () -> {
            if (options.isDefault(option) == isDefault && options.get(option).equals(value))
                return;
            try {
                if (isDefault)
                    options.reset(option);
                else
                    options.set(option, value);
            } catch (IllegalArgumentException e) {
                Logger.Warn(Logger.CATEGORY_ENGINE, "Replays: the option " + option + " can't have its value "
                        + value + " again: " + e.getMessage());
            }
        };
    }

    // Detached until the end: what the options write now is what their files already hold
    private void restoreReal() {
        for (Runnable option : real.options)
            option.run();
        // Their values of before: nothing to ask the player
        if (!engine.options().unconfirmed().isEmpty())
            engine.options().confirm();
        for (Map.Entry<InputScheme, Integer> scheme : real.schemes.entrySet())
            assign(scheme.getKey(), scheme.getValue());
        SavesAccess.saves().restore(engine.saves(), real.save);
        AchievementsAccess.achievements().restore(engine.achievements(), real.achievements);
        // Neither its pause, its scale nor its seed stay for the next scene
        real.moment.restore(engine);
        MainAccess.playerData().detach(engine.playerData(), null);
        real = null;
    }

    private boolean stopping() {
        if (playback != null)
            finish("the engine stops");
        if (real == null)
            return false;
        restoreReal();
        return true;
    }

    // ---- The crashes ----

    private Path failed(Throwable error) {
        if (playback != null)
            Logger.Info(Logger.CATEGORY_ENGINE, "Replays: failed in the tick " + (playback.played() + 1) + " of "
                    + playback.replay);
        // Too long, stopped before: the run it holds is not the one that failed
        if (take == null || take.isEnded())
            return null;

        try {
            take.fail(error);
            Path file = save(take.replay(), CRASH + LocalDateTime.now(ZoneId.systemDefault()).format(STAMP));
            Logger.Info(Logger.CATEGORY_ENGINE, "Replays: the run that failed is in " + file);
            deleteOldCrashes();
            return file;
        // An OutOfMemoryError too: the engine still has to stop properly
        } catch (IOException | RuntimeException | Error e) {
            Logger.Warn(Logger.CATEGORY_ENGINE, "Replays: the run that failed can't be written: " + e);
            return null;
        }
    }

    private void deleteOldCrashes() throws IOException {
        List<String> crashes = list().stream().filter(name -> name.startsWith(CRASH)).collect(Collectors.toList());
        // Sorted by date
        for (int i = 0; i < crashes.size() - KEPT_CRASHES; ++i)
            Files.deleteIfExists(file(crashes.get(i)));
    }
}
