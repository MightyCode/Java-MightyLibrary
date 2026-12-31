package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.console.internal.ConsoleLog;
import io.github.mightycode.mightylib.graphics.color.ERenderColorSpace;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.EBatch2DMode;
import io.github.mightycode.mightylib.inputs.EGamepadBackend;
import io.github.mightycode.mightylib.inputs.text.CommandLineEditor;
import io.github.mightycode.mightylib.main.internal.BuildVersions;
import io.github.mightycode.mightylib.main.internal.PlayerFolders;
import io.github.mightycode.mightylib.main.monitors.IMonitorSelector;
import io.github.mightycode.mightylib.main.monitors.MonitorSelectors;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.internal.LogFile;
import io.github.mightycode.mightylib.utils.internal.LogLevels;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.ResourceWatcher;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.texture.ETextureUpload;
import io.github.mightycode.mightylib.scenes.DefaultLoadingScene;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.TemplateSceneLoading;
import io.github.mightycode.mightylib.sounds.ISoundService;
import org.joml.Vector2i;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.function.Supplier;

/**
 * Startup configuration of the engine, filled by the project and given to MainLoop.run.
 * Only the start scene is required, every other value has a default.
 */
public final class EngineConfig {
    public static final int DEFAULT_DEBUG_SERVER_PORT = 7777;
    // First port tried by the HTTP debug server (command web), the next ones when taken
    public static final int DEFAULT_DEBUG_HTTP_PORT = 7780;
    /** {@link #setFps} at the refresh rate of the screen of the main window. */
    public static final int SCREEN_RATE = 0;

    private Supplier<Scene> startScene;
    private Supplier<TemplateSceneLoading> loadingScene = DefaultLoadingScene::new;
    // In seconds
    private float loadingScreenDelay = 0.25f;
    private float loadingScreenMinimumTime = 0.3f;

    // Display of the main window; its screen is the one of the monitor selector
    private DisplaySettings display = new DisplaySettings();
    private boolean playerDisplay = true;
    // Null: the size of the window when it is created
    private Vector2i virtualSize;
    private EScaleMode scaleMode = EScaleMode.FIT;
    private ESurfaceResolution surfaceResolution = ESurfaceResolution.VIRTUAL;
    private float pixelsPerUnit = 1f;

    private static final String DEFAULT_PROJECT_NAME = "MightyLibrary";
    private String projectName = DEFAULT_PROJECT_NAME;
    // Null: the version the build wrote
    private ProjectVersion projectVersion;
    // What the build wrote for the game; replaced in the tests
    private BuildVersions.Found buildVersion;
    // Null: the project name
    private String name;
    private int fps = 60;
    private int tps = 60;
    // Longest delta of the game for one tick, in seconds; 0 = 4 ticks
    private float maxGameDelta;
    private boolean interpolation = true;
    // One per size, empty for the icon of the system
    private List<String> iconNames = List.of();
    private IMonitorSelector monitorSelector = MonitorSelectors.Primary();

    // Null: no gain tree, every sound keeps a gain of 1
    private String gainTreePath;
    private int soundVoices = ISoundService.DEFAULT_VOICES;
    private float soundStreamSeconds = Resources.DEFAULT_SOUND_STREAM_SECONDS;

    private EEngineMode mode = EEngineMode.RELEASE;
    private boolean strictResources;
    private ResourceWatcher.Mode watchResources;
    // setWatchResources called: its value wins over the default of the mode
    private boolean watchResourcesSet;
    private long watchResourcesInterval = ResourceWatcher.DEFAULT_INTERVAL_MS;
    // Null: drawn at each start
    private Long randomSeed;
    private boolean openGLErrorCheck;
    private EGamepadBackend gamepadBackend = EGamepadBackend.SDL;
    private ERenderColorSpace colorSpace = ERenderColorSpace.GAMMA;
    private EBatch2DMode batch2DMode = EBatch2DMode.ORPHAN;
    private boolean debugDraw = true;
    private boolean viewCulling2D = true;
    private int debugServerPort = DEFAULT_DEBUG_SERVER_PORT;
    private int debugHttpPort = DEFAULT_DEBUG_HTTP_PORT;
    // Commands of the player: unset (null) gives DEV in debug mode, none in release
    private boolean commandAccessSet;
    private ECommandLevel commandAccess;
    // Unset: DEV in debug mode, USER in release; set to null: no access at all
    private boolean maxCommandAccessSet;
    private ECommandLevel maxCommandAccess;
    private boolean cheatCommand;
    private String defaultFont = EngineResources.DEFAULT_FONT;
    private String consoleFont = EngineResources.CONSOLE_FONT;
    private int consoleLogCapacity = ConsoleLog.DEFAULT_CAPACITY;
    private int consoleHistorySize = CommandLineEditor.DEFAULT_HISTORY_SIZE;
    private boolean consoleLogsShown = true;
    private boolean consoleDataShown;
    // Null when not set: the default depends on the engine, see getLogLevel(boolean)
    private ELogLevel logLevel;
    private final Map<String, ELogLevel> categoryLogLevels = new LinkedHashMap<>();
    private String parsedLogLevelProperty;
    private LogLevels parsedLogLevels;
    // Unset: on, except in a test engine of the kit
    private boolean logFile = true;
    private boolean logFileSet;
    private boolean replayRecording;
    private boolean replayRecordingSet;
    private int logFileCount = LogFile.DEFAULT_COUNT;
    private long logFileMaxBytes = LogFile.DEFAULT_MAX_BYTES;

    private final List<IPlugin> plugins = new ArrayList<>();

    private Resources.LoadingMethod resourcesLoadingMethod = new Resources.AllResourcesMethod();
    private String resourcesFolder = Resources.DEFAULT_FOLDER;
    // Null until the game gives one: the folder then depends on whether the game is packaged
    private String playerDataFolder;
    // Null: made from the name of the project
    private String playerFolderName;
    private IFailureHandler failureHandler = new FailureDialog();
    // Null: the classpath source of the engine
    private String engineResourcesFolder;
    private int maxThreads = Math.max(1, Runtime.getRuntime().availableProcessors() - 2);
    private int maxGLUploadMillisecondsPerFrame = -1;
    private long svgGeometryBudget = 64L << 20;
    private long svgTextureBudget = 64L << 20;
    private long svgTextureRasterBudget = 1L << 20;
    private float inGameLoadingShare = 0.3f;
    private ETextureUpload textureUpload = ETextureUpload.DIRECT;

    // Called once, when the engine is ready
    public EngineConfig setStartScene(Supplier<Scene> startScene) {
        this.startScene = startScene;
        return this;
    }

    // Displayed while a scene loads (setLoadingScreenDelay), unless the scene overrides Scene.createLoadingScene
    public EngineConfig setLoadingScene(Supplier<TemplateSceneLoading> loadingScene) {
        this.loadingScene = loadingScene;
        return this;
    }

    /**
     * The seconds of loading before the loading scene is displayed, 0.25 by default: a shorter loading goes from the
     * last image of the previous scene to the new scene, nothing between them. 0 to display it at once. In real time;
     * a loading scene may set its own (TemplateSceneLoading.setLoadingScreenDelay).
     * @throws IllegalArgumentException for a negative time
     */
    public EngineConfig setLoadingScreenDelay(float seconds) {
        loadingScreenDelay = CheckedLoadingTime("delay", seconds);
        return this;
    }

    /**
     * The seconds the loading scene stays at least once displayed, 0.3 by default: it never appears for a few images,
     * even if the new scene is ready. In real time; a loading scene may set its own.
     * @throws IllegalArgumentException for a negative time
     */
    public EngineConfig setLoadingScreenMinimumTime(float seconds) {
        loadingScreenMinimumTime = CheckedLoadingTime("minimum time", seconds);
        return this;
    }

    /**
     * Mode and fine settings of the display of the main window (a copy is kept): replaces all of them, also those given
     * before by the shortcuts (setWindowSize, setWindowMode).
     */
    public EngineConfig setDisplay(DisplaySettings display) {
        this.display = display.copy();
        return this;
    }

    /**
     * The player chooses the display of the main window (true by default): the options of the page Display
     * ({@code EngineOptionKeys}), whose defaults are {@link #setDisplay}. False for a game whose display is fixed (an
     * arcade cabinet, a tool): these options do not exist.
     */
    public EngineConfig setPlayerDisplay(boolean playerDisplay) {
        this.playerDisplay = playerDisplay;
        return this;
    }

    // Shortcut of DisplaySettings.setMode
    public EngineConfig setWindowMode(EWindowMode mode) {
        display.setMode(mode);
        return this;
    }

    // Shortcut of DisplaySettings.setWindowedSize: the size in WINDOWED mode
    public EngineConfig setWindowSize(int width, int height) {
        display.setWindowedSize(width, height);
        return this;
    }

    public EngineConfig setVirtualSize(int width, int height) {
        virtualSize = new Vector2i(width, height);
        return this;
    }

    /**
     * How the virtual scene of a window is scaled to it, for every window whose configuration gives none
     * (WindowConfig.setScaleMode); FIT by default.
     */
    public EngineConfig setScaleMode(EScaleMode scaleMode) {
        this.scaleMode = Objects.requireNonNull(scaleMode, "scale mode");
        return this;
    }

    /**
     * How fine the surface of the virtual scene is, for every window whose configuration gives none
     * (WindowConfig.setSurfaceResolution); VIRTUAL by default. WINDOW scrolls a pixel art game by window pixels; it only
     * acts with {@link EScaleMode#INTEGER}.
     */
    public EngineConfig setSurfaceResolution(ESurfaceResolution surfaceResolution) {
        this.surfaceResolution = Objects.requireNonNull(surfaceResolution, "surface resolution");
        return this;
    }

    /**
     * The unit of the game in virtual pixels (strictly positive, 1 by default: a unit is a pixel): given to the world
     * camera (camera2D) of each scene and window view when it is made, and to each new ArcadeWorld2D. The screen
     * cameras (screenCamera2D) stay at 1.
     */
    public EngineConfig setPixelsPerUnit(float pixelsPerUnit) {
        if (!(pixelsPerUnit > 0f) || Float.isInfinite(pixelsPerUnit))
            throw new IllegalArgumentException("The pixels per unit must be positive: " + pixelsPerUnit);

        this.pixelsPerUnit = pixelsPerUnit;
        return this;
    }

    public EngineConfig setProjectName(String projectName) {
        this.projectName = projectName;
        return this;
    }

    /**
     * The version of the game, instead of the one its build wrote in {@code META-INF/mightylib/game.properties}; null
     * (the default) reads that file.
     * @throws IllegalArgumentException when blank
     */
    public EngineConfig setProjectVersion(String version) {
        projectVersion = version == null ? null : ProjectVersion.of(version);
        return this;
    }

    /**
     * The name of the engine in the logs and the command engines; null (the default) uses the project name. When a
     * running engine already has this name, the engine started gets the first free {@code name#2}, {@code name#3}...
     */
    public EngineConfig setName(String name) {
        if (name != null && name.trim().isEmpty())
            throw new IllegalArgumentException("EngineConfig: the name of an engine is not blank");
        this.name = name;
        return this;
    }

    /**
     * Frames drawn per second, 60 by default; {@link #SCREEN_RATE}: the refresh rate of the screen of the main window
     * (read again each second: a window moved to another screen, a screen that changes its mode), with or without
     * vsync; the ticks per second without window or when the screen gives none.
     * @throws IllegalArgumentException when negative
     */
    public EngineConfig setFps(int fps) {
        if (fps < 0)
            throw new IllegalArgumentException("EngineConfig: the frames per second are positive, or SCREEN_RATE: " + fps);
        this.fps = fps;
        return this;
    }

    /**
     * Ticks per second, 60 by default: the size of a fixed step ({@code GameTime.fixedDeltaTime}), set at the setup.
     * @throws IllegalArgumentException when not positive
     */
    public EngineConfig setTps(int tps) {
        if (tps <= 0)
            throw new IllegalArgumentException("EngineConfig: the ticks per second are positive: " + tps);
        this.tps = tps;
        return this;
    }

    /**
     * Whether each frame draws what moves at each tick between its two last states (the arcade bodies, the entities,
     * the camera that follows), smooth whatever the frames per second and the speed of the game, one tick late; true
     * by default. Off: the state of the tick is drawn. The tweak {@code mightylib:render.interpolation} turns it off
     * while the game runs.
     */
    public EngineConfig setInterpolation(boolean interpolation) {
        this.interpolation = interpolation;
        return this;
    }

    /**
     * Longest time the game moves in one tick, in seconds ({@code GameTime.maxGameDelta}): after a long tick (a
     * hitch, a window dragged), the game moves this much at most instead of jumping; the real time stays exact.
     * 0 (default) = 4 ticks (4 / TPS).
     * @throws IllegalArgumentException when negative or not finite
     */
    public EngineConfig setMaxGameDelta(float seconds) {
        if (!(seconds >= 0) || Float.isInfinite(seconds))
            throw new IllegalArgumentException("EngineConfig: the max delta of the game must be positive or 0: " + seconds);
        this.maxGameDelta = seconds;
        return this;
    }

    /**
     * The icon of the windows, by its name in the resources: {@code "icon"} for {@code icon/icon.png}; none (by
     * default) for the one of the system. Several names give the same icon in several sizes ({@code "icon16", "icon"}):
     * the system takes the closest one to the size it shows. The engine loads them before its window opens: no batch
     * has to hold them. A window can have its own ({@link WindowConfig#setIcon}).
     */
    public EngineConfig setIconName(String... iconNames) {
        this.iconNames = List.of(iconNames);
        return this;
    }

    /**
     * Screen on which the window opens, decided before its creation (MonitorSelectors: Primary, Secondary, Index...).
     * It replaces the screen of the display settings.
     * The system property MonitorSelectors.PROPERTY (-Dmightylib.window.monitor=secondary) overrides it.
     */
    public EngineConfig setMonitorSelector(IMonitorSelector monitorSelector) {
        this.monitorSelector = monitorSelector;
        return this;
    }

    public EngineConfig setGainTreePath(String gainTreePath) {
        this.gainTreePath = gainTreePath;
        return this;
    }

    /**
     * The sounds heard at once at most, whoever plays them (the game, the scripts, a music): beyond, the most important
     * ones ({@code ESoundPriority}, then the loudest). {@code ISoundService.DEFAULT_VOICES} by default; the device may
     * give fewer.
     */
    public EngineConfig setSoundVoices(int voices) {
        if (voices < 1)
            throw new IllegalArgumentException("One voice at least, not " + voices);
        soundVoices = voices;
        return this;
    }

    /**
     * From this duration, in seconds, a sound is decoded while it plays and its file stays compressed in memory: a
     * music takes 3 MB, not 30. 10 by default; {@code Float.POSITIVE_INFINITY} for none. Only for the formats that can
     * be (Ogg); a file with loop points always is, whatever its duration.
     */
    public EngineConfig setSoundStreamSeconds(float seconds) {
        if (!(seconds > 0))
            throw new IllegalArgumentException("The duration of the streamed sounds is above 0, not " + seconds);
        soundStreamSeconds = seconds;
        return this;
    }

    /**
     * The master seed of the random draws of the engine ({@link Engine#random()}): the same one at each start. Without
     * it, a seed is drawn at each start and written in the log. The system property RANDOM_SEED_PROPERTY
     * (-Dmightylib.random.seed=number) overrides it, to replay a run.
     */
    public EngineConfig setRandomSeed(long seed) {
        randomSeed = seed;
        return this;
    }

    public static final String RANDOM_SEED_PROPERTY = "mightylib.random.seed";

    // DEBUG enables the console, the commands and the debug server
    public EngineConfig setMode(EEngineMode mode) {
        this.mode = mode;
        return this;
    }

    /**
     * Debug only: a resource that fails throws an exception instead of being replaced by its fallback,
     * so that no fallback goes unnoticed (tests, tools/scenario.py --strict).
     * The system property STRICT_RESOURCES_PROPERTY (-Dmightylib.resources.strict=true) overrides it.
     */
    public EngineConfig setStrictResources(boolean strictResources) {
        this.strictResources = strictResources;
        return this;
    }

    public static final String STRICT_RESOURCES_PROPERTY = "mightylib.resources.strict";

    /**
     * System property of a game delivered to its players ({@code -Dmightylib.packaged=true}), written in its executable
     * by the build of its folder: the data of the player go to the folder the system keeps for them.
     */
    public static final String PACKAGED_PROPERTY = "mightylib.packaged";

    /** Whether this program is a game delivered to its players (PACKAGED_PROPERTY), and not one being developed. */
    public boolean isPackaged() {
        return Boolean.getBoolean(PACKAGED_PROPERTY);
    }

    /** The folder of the data of the player of a game being developed, relative to the working folder. */
    public static final String DEFAULT_PLAYER_DATA_FOLDER = "data/";

    /**
     * The folder of the data of the player, instead of the default one: DEFAULT_PLAYER_DATA_FOLDER while the game is
     * developed, a folder of the user of the computer once it is packaged (see setPlayerFolderName). Its "configs"
     * folder is the highest source of the resources, where ConfigData writes what the player changes.
     */
    public EngineConfig setPlayerDataFolder(String playerDataFolder) {
        this.playerDataFolder = Objects.requireNonNull(playerDataFolder, "playerDataFolder");
        return this;
    }

    /** The folder given by the game, else the default one (see setPlayerDataFolder). */
    public String getPlayerDataFolder() {
        if (playerDataFolder != null)
            return playerDataFolder;
        return isPackaged() ? PlayerFolders.current(getPlayerFolderName()).toString() : DEFAULT_PLAYER_DATA_FOLDER;
    }

    // Whether the game chose its folder: the test kit replaces the default one only
    boolean isPlayerDataFolderGiven() {
        return playerDataFolder != null && !playerDataFolder.equals(DEFAULT_PLAYER_DATA_FOLDER);
    }

    /**
     * The name of the folder of the player of a packaged game: {@code %APPDATA%\<name>} on Windows,
     * {@code $XDG_DATA_HOME/<name>} (by default {@code ~/.local/share/<name>}) on Linux,
     * {@code ~/Library/Application Support/<name>} on macOS. Without it, the name of the project, where a character a
     * system refuses becomes {@code -}. Once the game is released, another name hides the saves of its players: give
     * it when the project may be renamed.
     * @throws IllegalArgumentException when a system refuses this name: blank, a separator or another forbidden
     * character, a dot or a space at the end, a name reserved by Windows (CON, NUL...)
     */
    public EngineConfig setPlayerFolderName(String name) {
        playerFolderName = PlayerFolders.checked(Objects.requireNonNull(name, "name"));
        return this;
    }

    /** The name given, else the one made from the name of the project (see setPlayerFolderName). */
    public String getPlayerFolderName() {
        return playerFolderName != null ? playerFolderName : PlayerFolders.from(projectName, DEFAULT_PROJECT_NAME);
    }

    // true or false: the failure of the game told to the player (see setFailureHandler)
    public static final String ERROR_DIALOG_PROPERTY = "mightylib.errorDialog";

    /**
     * What tells the player that the game failed (its start, or an exception that stops it), in place of the message
     * box of the engine, in English: a translated one, a report... Called for the engine of MainLoop.run only, and only
     * in a packaged game: nothing waits for an answer during the development and the tests. The system property
     * ERROR_DIALOG_PROPERTY (-Dmightylib.errorDialog=true or false) overrides this choice, to try the handler.
     */
    public EngineConfig setFailureHandler(IFailureHandler handler) {
        failureHandler = Objects.requireNonNull(handler, "handler");
        return this;
    }

    public IFailureHandler getFailureHandler() {
        return failureHandler;
    }

    // The launch option, else whether the game is packaged; an unknown value is ignored, with a line in the log
    public boolean isErrorDialog() {
        String property = System.getProperty(ERROR_DIALOG_PROPERTY);
        if (property == null)
            return isPackaged();

        switch (property.trim().toLowerCase(Locale.ROOT)) {
            case "true":
                return true;
            case "false":
                return false;
            default:
                Logger.Warn(Logger.CATEGORY_CONFIG, ERROR_DIALOG_PROPERTY + " : unknown value ->" + property
                        + "<-, expected true or false");
                return isPackaged();
        }
    }

    /**
     * The color space of the draws at the start (IColorService, then changed by the code or the commands): GAMMA by
     * default (the 2D of most games), LINEAR for a lit scene; a view or a renderer overrides it. The system property
     * COLOR_SPACE_PROPERTY (-Dmightylib.colorSpace=linear|gamma) overrides it.
     *
     * @throws IllegalArgumentException if the mode is INHERIT or null
     */
    public EngineConfig setColorSpace(ERenderColorSpace colorSpace) {
        this.colorSpace = ERenderColorSpace.CheckEngine(colorSpace);
        return this;
    }

    public static final String COLOR_SPACE_PROPERTY = "mightylib.colorSpace";

    /**
     * How the 2D draws are sent at the start (then changed by the command batch mode): ORPHAN by default, OFF draws
     * each renderer alone. The system property BATCH_2D_PROPERTY (-Dmightylib.batch2D=off|orphan|ring|instanced)
     * overrides it.
     */
    public EngineConfig setBatch2DMode(EBatch2DMode batch2DMode) {
        this.batch2DMode = Objects.requireNonNull(batch2DMode, "batch2DMode");
        return this;
    }

    public static final String BATCH_2D_PROPERTY = "mightylib.batch2D";

    /**
     * The batched 2D draws wholly outside the view are culled before they are written (true by default, in release
     * too), then changed by Engine.setViewCulling2D or the command batch cull; a renderer opts out with
     * Renderer.setViewCulling(false). The system property VIEW_CULLING_2D_PROPERTY (-Dmightylib.viewCulling2D=on|off)
     * overrides it.
     */
    public EngineConfig setViewCulling2D(boolean viewCulling2D) {
        this.viewCulling2D = viewCulling2D;
        return this;
    }

    public static final String VIEW_CULLING_2D_PROPERTY = "mightylib.viewCulling2D";

    /**
     * The debug drawings (IView.debugDraw) recorded and drawn at the start (true by default, in release too), then
     * changed by the command debugdraw. The system property DEBUG_DRAW_PROPERTY (-Dmightylib.debugDraw=on|off)
     * overrides it.
     */
    public EngineConfig setDebugDraw(boolean debugDraw) {
        this.debugDraw = debugDraw;
        return this;
    }

    public static final String DEBUG_DRAW_PROPERTY = "mightylib.debugDraw";

    /**
     * Development: a folder on the disk replaces the classpath source of the engine (its files in the jar, under
     * "assets/mightylib/"), so that they can be edited and reloaded from the repository (ex.
     * "mightylib/src/main/resources/assets/mightylib"). Null (the default): the classpath. The system property
     * ENGINE_RESOURCES_PROPERTY (-Dmightylib.resources.engine=folder) overrides it.
     */
    public EngineConfig setEngineResourcesFolder(String engineResourcesFolder) {
        this.engineResourcesFolder = engineResourcesFolder;
        return this;
    }

    public static final String ENGINE_RESOURCES_PROPERTY = "mightylib.resources.engine";

    /**
     * Hot reload of all the resources when their files change, from the start (null = off; it can still be started
     * later by the code or the command watch). Not set, it is on (polling) in debug mode and off in release. The
     * system property WATCH_RESOURCES_PROPERTY (-Dmightylib.resources.watch=poll|service|off) overrides it,
     * WATCH_INTERVAL_PROPERTY the interval in ms.
     */
    public EngineConfig setWatchResources(ResourceWatcher.Mode watchMode) {
        this.watchResources = watchMode;
        watchResourcesSet = true;
        return this;
    }

    public EngineConfig setWatchResourcesInterval(long milliseconds) {
        this.watchResourcesInterval = milliseconds;
        return this;
    }

    public static final String WATCH_RESOURCES_PROPERTY = "mightylib.resources.watch";
    public static final String WATCH_INTERVAL_PROPERTY = "mightylib.resources.watch.interval";
    // none, user, cheat or dev: the access to the commands at the start (see setCommandAccess)
    public static final String COMMAND_ACCESS_PROPERTY = "mightylib.commands.access";
    // shown or hidden: the program output in the console at the start (see setConsoleLogsShown)
    public static final String CONSOLE_LOGS_PROPERTY = "mightylib.console.logs";
    // shown or hidden: the data of the command results in the console at the start (see setConsoleDataShown)
    public static final String CONSOLE_DATA_PROPERTY = "mightylib.console.data";
    // <level>[,<category>=<level>...]: the thresholds of the Logger channel (see setLogLevel)
    public static final String LOG_LEVEL_PROPERTY = "mightylib.logs.level";
    // true or false: the log file of the session (see setLogFile)
    public static final String LOG_FILE_PROPERTY = "mightylib.logs.file";
    // true or false: the scenes are recorded to be replayed (see setReplayRecording)
    public static final String REPLAYS_PROPERTY = "mightylib.replays";
    // off: the display options start from the display of the project, nothing of them is kept (see setPlayerDisplay)
    public static final String PLAYER_DISPLAY_PROPERTY = "mightylib.window.player_display";
    // silent: the silent sound service, whatever plugin provides the sound (see isSoundForcedSilent)
    public static final String SOUND_PROPERTY = "mightylib.sound";
    // off: no script state, whatever plugin provides the scripts (see isScriptingOff)
    public static final String SCRIPTING_PROPERTY = "mightylib.scripting";
    // sdl, glfw or none: what reads the real gamepads, over setGamepadBackend (see getGamepadBackend)
    public static final String GAMEPADS_PROPERTY = "mightylib.gamepads";

    // Check OpenGL errors after each call (glGetError): helps to locate an error, but slows down rendering
    public EngineConfig setOpenGLErrorCheck(boolean openGLErrorCheck) {
        this.openGLErrorCheck = openGLErrorCheck;
        return this;
    }

    // Port of the local debug server receiving commands from other processes, -1 to disable it.
    // The server only starts in debug mode.
    public EngineConfig setDebugServerPort(int debugServerPort) {
        this.debugServerPort = debugServerPort;
        return this;
    }

    /**
     * The first port tried by the HTTP debug server, started by the command {@code web} to show the debug pages (the
     * tweaks...) in a browser of this computer: {@value #DEFAULT_DEBUG_HTTP_PORT} by default, the next free one when
     * it is taken. Zero or less (-1) disables the server. It only runs in debug mode, never in a released game.
     */
    public EngineConfig setDebugHttpPort(int debugHttpPort) {
        this.debugHttpPort = debugHttpPort;
        return this;
    }

    /**
     * Level of the player at the start, bounded by setMaxCommandAccess; null: no access, no in-game console.
     * By default, DEV in debug mode, none in release: a released game opens the access itself (USER for a chat or
     * the options, CHEAT...). The console opens with ², F2 puts it in a window of its own.
     * The option -Dmightylib.commands.access=none|user|cheat|dev overrides it (a developer mode for the modders),
     * still bounded by the maximum.
     */
    public EngineConfig setCommandAccess(ECommandLevel level) {
        this.commandAccessSet = true;
        this.commandAccess = level;
        return this;
    }

    /**
     * Highest level of the build: the session never goes above it (Commands.setSessionLevel). By default, DEV in debug
     * mode, USER in release: a game raises it to CHEAT for cheats, to DEV for a developer mode; a competitive game
     * keeps USER. Null: no access at all, whatever the access and the launch option (no console in the game).
     */
    public EngineConfig setMaxCommandAccess(ECommandLevel level) {
        this.maxCommandAccessSet = true;
        this.maxCommandAccess = level;
        return this;
    }

    /**
     * Add the command "cheats on|off" (level USER) letting the player switch between USER and CHEAT. Not added when
     * the maximum is below CHEAT. Off by default: a game can also call Commands.setSessionLevel from its own settings.
     */
    public EngineConfig setCheatCommand(boolean cheatCommand) {
        this.cheatCommand = cheatCommand;
        return this;
    }

    // Font of a Text that has no setFont, among the fonts loaded at start (the fallback font otherwise)
    public EngineConfig setDefaultFont(String defaultFont) {
        this.defaultFont = defaultFont;
        return this;
    }

    // Font of the console, among the fonts loaded at start (the fallback font otherwise)
    public EngineConfig setConsoleFont(String consoleFont) {
        this.consoleFont = consoleFont;
        return this;
    }

    // Lines kept by the console (program output and commands), the oldest are forgotten
    public EngineConfig setConsoleLogCapacity(int consoleLogCapacity) {
        this.consoleLogCapacity = consoleLogCapacity;
        return this;
    }

    /**
     * The most lines the history of the in-game console keeps (1000 by default): the lines typed in the console, recalled
     * by up and down, kept between the sessions in {@code console-history.txt} of the player folder. 0 keeps no history,
     * neither in memory nor in the file (an existing file is left as it is).
     * @throws IllegalArgumentException if the size is negative
     */
    public EngineConfig setConsoleHistorySize(int consoleHistorySize) {
        if (consoleHistorySize < 0)
            throw new IllegalArgumentException("Negative console history size: " + consoleHistorySize);
        this.consoleHistorySize = consoleHistorySize;
        return this;
    }

    /**
     * The program output (stdout, stderr) shown in the console at the start (true by default; seen in DEV only), the
     * command "console logs on|off" changes it. The option -Dmightylib.console.logs=shown|hidden overrides it.
     */
    public EngineConfig setConsoleLogsShown(boolean consoleLogsShown) {
        this.consoleLogsShown = consoleLogsShown;
        return this;
    }

    /**
     * The data of the command results (JSON) shown in the console at the start (false by default; seen in DEV only),
     * the command "console data on|off" changes it. The option -Dmightylib.console.data=shown|hidden overrides it.
     */
    public EngineConfig setConsoleDataShown(boolean consoleDataShown) {
        this.consoleDataShown = consoleDataShown;
        return this;
    }

    /**
     * Global threshold of the {@link Logger} channel ({@link Logger#DEFAULT_LEVEL} by default, WARNING in a test
     * engine of the kit unless set here): the messages under it are dropped, in the categories without a threshold of
     * their own. Applied when the engine starts, the command "log level" changes it. The option
     * -Dmightylib.logs.level=&lt;level&gt;[,&lt;category&gt;=&lt;level&gt;...] overrides it (info,resources=debug).
     */
    public EngineConfig setLogLevel(ELogLevel level) {
        this.logLevel = Objects.requireNonNull(level, "level");
        return this;
    }

    /**
     * The log file of the session, logs/latest.log of the folder of the player (true by default; off in a test engine
     * of the kit unless set here): each message of the Logger channel that passes its threshold, the previous
     * sessions kept beside it (setLogFileCount). The option -Dmightylib.logs.file=true|false overrides it.
     */
    public EngineConfig setLogFile(boolean logFile) {
        this.logFile = logFile;
        this.logFileSet = true;
        return this;
    }

    /**
     * Records each scene of the main window as it is played ({@code Engine.replays()}), a few kilobytes per second in
     * memory: to replay it, and to keep the run of a crash in the folder of the player. True by default in debug mode,
     * false in release; false in a test engine of the kit unless set here. A replay holds what the player types in the
     * game: tell them before you record a release. The option -Dmightylib.replays=true|false overrides it.
     */
    public EngineConfig setReplayRecording(boolean replayRecording) {
        this.replayRecording = replayRecording;
        this.replayRecordingSet = true;
        return this;
    }

    /** The sessions kept in the folder logs/, this one included (5 by default, at least 1). */
    public EngineConfig setLogFileCount(int logFileCount) {
        this.logFileCount = logFileCount;
        return this;
    }

    /** The size of the log file at most (10 MB by default): past it, a last line says so and nothing more is written. */
    public EngineConfig setLogFileMaxBytes(long logFileMaxBytes) {
        this.logFileMaxBytes = logFileMaxBytes;
        return this;
    }

    /** Threshold of one category of the {@link Logger} channel; null: the global one (see setLogLevel). */
    public EngineConfig setLogLevel(String category, ELogLevel level) {
        Objects.requireNonNull(category, "category");
        if (level == null)
            categoryLogLevels.remove(category);
        else
            categoryLogLevels.put(category, level);
        return this;
    }

    /**
     * What the game (or a mod) adds to the engine: loaders, commands... registered at the start, in the order of the
     * calls, after the content of the engine. One plugin per namespace.
     */
    public EngineConfig addPlugin(IPlugin plugin) {
        plugins.add(Objects.requireNonNull(plugin, "plugin"));
        return this;
    }

    public EngineConfig setResourcesLoadingMethod(Resources.LoadingMethod resourcesLoadingMethod) {
        this.resourcesLoadingMethod = resourcesLoadingMethod;
        return this;
    }

    /**
     * Folder of the files of the game, relative to the working directory ("resources/" by default): a source of
     * resources above the engine's, below those of the plugins (EngineRegistry.resources().source).
     */
    public EngineConfig setResourcesFolder(String resourcesFolder) {
        this.resourcesFolder = Objects.requireNonNull(resourcesFolder, "resourcesFolder");
        return this;
    }

    public EngineConfig setMaxThreads(int maxThreads) {
        this.maxThreads = maxThreads;
        return this;
    }

    /**
     * The memory, in bytes, of the geometries of the SVG files kept for the renderers (64 MiB by default): beyond it,
     * the levels of detail drawn the longest ago are dropped, built again on the workers when drawn again (never one
     * drawn during the current frame). Changed while running by the command {@code svg cache budget}.
     *
     * @throws IllegalArgumentException for a negative budget
     */
    public EngineConfig setSVGGeometryBudget(long bytes) {
        if (bytes < 0)
            throw new IllegalArgumentException("The budget of the SVG geometries can't be negative: " + bytes);
        this.svgGeometryBudget = bytes;
        return this;
    }

    /**
     * The memory, in bytes, of the images of the SVG files drawn into textures (SVGRenderer in texture mode), 4 bytes
     * per texel (64 MiB by default): beyond it, the shared images drawn the longest ago are dropped, made again when
     * drawn again (never one drawn during the current or the last frame, never the image of a renderer whose handles
     * are changed).
     *
     * @throws IllegalArgumentException for a negative budget
     */
    public EngineConfig setSVGTextureBudget(long bytes) {
        if (bytes < 0)
            throw new IllegalArgumentException("The budget of the SVG textures can't be negative: " + bytes);
        this.svgTextureBudget = bytes;
        return this;
    }

    /**
     * The pixels of SVG images made into textures per frame, at the start of its rendering (about one million by
     * default): the images asked beyond it wait for the next frame, drawn in vector meanwhile. At least one image is
     * made per frame, even larger.
     *
     * @throws IllegalArgumentException for a budget under 1
     */
    public EngineConfig setSVGTextureRasterBudget(long pixels) {
        if (pixels < 1)
            throw new IllegalArgumentException("The budget of the SVG rasterizations is at least 1 pixel: " + pixels);
        this.svgTextureRasterBudget = pixels;
        return this;
    }

    // GL elements (textures...) are sent with the time left in each frame, at least one step per frame.
    // This caps that time, for instance to keep a margin while streaming in game. -1: no cap (default).
    public EngineConfig setMaxGLUploadMillisecondsPerFrame(int maxGLUploadMillisecondsPerFrame) {
        this.maxGLUploadMillisecondsPerFrame = maxGLUploadMillisecondsPerFrame;
        return this;
    }

    /**
     * Share of a frame (0 to 1) that the loading (resources, GL elements) may use while the scene is displayed.
     * Under a loading screen it uses all the time left in the frame. At least one step is done per frame either way.
     * Default 0.3: a scene that streams resources keeps most of its frame.
     */
    public EngineConfig setInGameLoadingShare(float inGameLoadingShare) {
        if (inGameLoadingShare < 0f || inGameLoadingShare > 1f)
            throw new IllegalArgumentException("EngineConfig: the loading share must be between 0 and 1");

        this.inGameLoadingShare = inGameLoadingShare;
        return this;
    }

    /**
     * How the big textures are sent to the card. PBO is faster or not depending on the card and the driver:
     * measure with the command "textureupload bench". The system property ETextureUpload.PROPERTY
     * (-Dmightylib.texture.upload=pbo) overrides it.
     */
    public EngineConfig setTextureUpload(ETextureUpload textureUpload) {
        this.textureUpload = textureUpload == null ? ETextureUpload.DIRECT : textureUpload;
        return this;
    }

    private static float CheckedLoadingTime(String what, float seconds) {
        if (!(seconds >= 0))
            throw new IllegalArgumentException("EngineConfig: the " + what + " of the loading screen can't be negative: "
                    + seconds);
        return seconds;
    }

    // Without window (headless engine), there are no scenes to start
    void validate(boolean withScenes) {
        if (withScenes && startScene == null)
            throw new IllegalStateException("EngineConfig: no start scene, call setStartScene");
        if (withScenes && loadingScene == null)
            throw new IllegalStateException("EngineConfig: no loading scene, keep the default one or call setLoadingScene");
        if (consoleLogCapacity < 1)
            throw new IllegalStateException("EngineConfig: the console log capacity must be positive");
        if (fps < 0 || tps <= 0)
            throw new IllegalStateException("EngineConfig: fps (or SCREEN_RATE) and tps must be positive");
        if (logFileCount < 1 || logFileMaxBytes < 1)
            throw new IllegalStateException("EngineConfig: the log file keeps at least 1 session of at least 1 byte");
    }

    public Supplier<Scene> getStartScene() { return startScene; }
    public Supplier<TemplateSceneLoading> getLoadingScene() { return loadingScene; }
    public float getLoadingScreenDelay() { return loadingScreenDelay; }
    public float getLoadingScreenMinimumTime() { return loadingScreenMinimumTime; }
    // A copy
    public DisplaySettings getDisplay() { return display.copy(); }
    public boolean isPlayerDisplay() { return playerDisplay; }
    // Null when not given: the size of the window when it is created
    public Vector2i getVirtualSize() { return virtualSize != null ? new Vector2i(virtualSize) : null; }
    public EScaleMode getScaleMode() { return scaleMode; }
    public ESurfaceResolution getSurfaceResolution() { return surfaceResolution; }
    public float getPixelsPerUnit() { return pixelsPerUnit; }
    public String getProjectName() { return projectName; }

    /**
     * The version of the game: the one given by {@link #setProjectVersion}, else the one its build wrote in
     * {@code META-INF/mightylib/game.properties}, else unknown ({@link ProjectVersion#isKnown}); never null.
     */
    public ProjectVersion getProjectVersion() {
        if (projectVersion != null)
            return projectVersion;
        String version = buildVersion().version();
        return version == null ? ProjectVersion.unknown() : ProjectVersion.of(version);
    }

    // What the file of the version of the game has wrong, null when nothing or when the game gives its version itself
    String projectVersionProblem() {
        return projectVersion != null ? null : buildVersion().problem();
    }

    private BuildVersions.Found buildVersion() {
        return buildVersion != null ? buildVersion : BuildVersions.Game();
    }

    // For the tests: the file of the version of a game, read by them
    void setBuildVersion(BuildVersions.Found found) { buildVersion = found; }

    // The name asked: the one given by setName, else the project name
    public String getName() { return name != null ? name : projectName; }
    // SCREEN_RATE (0): the refresh rate of the screen of the main window
    public int getFps() { return fps; }
    public int getTps() { return tps; }
    /** Whether the frames are drawn between the last two ticks ({@link #setInterpolation}). */
    public boolean isInterpolation() { return interpolation; }
    /** Longest time the game moves in one tick, in seconds: the one given, else 4 / TPS. */
    public float getMaxGameDelta() { return maxGameDelta > 0 ? maxGameDelta : 4f / tps; }
    /** The names given to {@link #setIconName}, empty for the icon of the system. */
    public List<String> getIconNames() { return iconNames; }
    public IMonitorSelector getMonitorSelector() { return monitorSelector; }
    public String getGainTreePath() { return gainTreePath; }

    /** The sounds heard at once at most ({@link #setSoundVoices}). */
    public int getSoundVoices() { return soundVoices; }

    /** The duration from which a sound is decoded while it plays, in seconds ({@link #setSoundStreamSeconds}). */
    public float getSoundStreamSeconds() { return soundStreamSeconds; }
    public EEngineMode getMode() { return mode; }

    public ETextureUpload getTextureUpload() {
        ETextureUpload fromProperty = ETextureUpload.parse(System.getProperty(ETextureUpload.PROPERTY));
        return fromProperty != null ? fromProperty : textureUpload;
    }

    // Null: the classpath source of the engine; the system property wins over the configuration
    public String getEngineResourcesFolder() {
        String property = System.getProperty(ENGINE_RESOURCES_PROPERTY);
        return property != null && !property.isBlank() ? property.trim() : engineResourcesFolder;
    }

    // Strict only in debug mode, the system property wins over the configuration
    public boolean isStrictResources() {
        if (mode != EEngineMode.DEBUG)
            return false;

        String property = System.getProperty(STRICT_RESOURCES_PROPERTY);
        return property != null ? Boolean.parseBoolean(property) : strictResources;
    }
    // Null when the hot reload is not started with the engine: the property, else the configuration, else on
    // (polling) in debug mode only
    public ResourceWatcher.Mode getWatchResources() {
        String property = System.getProperty(WATCH_RESOURCES_PROPERTY);
        if (property == null) {
            if (watchResourcesSet)
                return watchResources;
            return mode == EEngineMode.DEBUG ? ResourceWatcher.Mode.POLLING : null;
        }

        switch (property.trim().toLowerCase(Locale.ROOT)) {
            case "poll": case "polling": case "true":
                return ResourceWatcher.Mode.POLLING;
            case "service":
                return ResourceWatcher.Mode.SERVICE;
            case "off": case "false": case "none":
                return null;
            default:
                Logger.Warn(Logger.CATEGORY_CONFIG, WATCH_RESOURCES_PROPERTY + " : unknown value ->" + property
                        + "<- (poll, service or off), the hot reload is off");
                return null;
        }
    }

    public long getWatchResourcesInterval() {
        String property = System.getProperty(WATCH_INTERVAL_PROPERTY);
        if (property != null) {
            try {
                return Long.parseLong(property.trim());
            } catch (NumberFormatException e) {
                Logger.Warn(Logger.CATEGORY_CONFIG, WATCH_INTERVAL_PROPERTY + " : not a number ->" + property + "<-, the configured interval is kept");
            }
        }
        return watchResourcesInterval;
    }

    /** The master seed asked by the launch option, else by {@link #setRandomSeed}; empty: drawn at the start. */
    public OptionalLong getRandomSeed() {
        OptionalLong option = randomSeedOption();
        if (option.isPresent())
            return option;
        return randomSeed != null ? OptionalLong.of(randomSeed) : OptionalLong.empty();
    }

    // The launch option alone; not a number: ignored, said once by the start of the engine
    OptionalLong randomSeedOption() {
        String property = System.getProperty(RANDOM_SEED_PROPERTY);
        if (property == null)
            return OptionalLong.empty();

        try {
            return OptionalLong.of(Long.parseLong(property.trim()));
        } catch (NumberFormatException e) {
            return OptionalLong.empty();
        }
    }

    public boolean isOpenGLErrorCheck() { return openGLErrorCheck; }
    public int getDebugServerPort() { return debugServerPort; }
    public int getDebugHttpPort() { return debugHttpPort; }
    // Null: no access at all (setMaxCommandAccess(null)), the launch option is ignored
    public ECommandLevel getMaxCommandAccess() {
        if (maxCommandAccessSet)
            return maxCommandAccess;

        return mode == EEngineMode.DEBUG ? ECommandLevel.DEV : ECommandLevel.USER;
    }

    // Level of the player at the start, bounded by the maximum; null: no access (no console)
    public ECommandLevel getCommandAccess() {
        if (getMaxCommandAccess() == null)
            return null;

        ECommandLevel access;
        String property = System.getProperty(COMMAND_ACCESS_PROPERTY);
        if (property != null && property.trim().equalsIgnoreCase("none")) {
            access = null;
        } else if (property != null) {
            try {
                access = ECommandLevel.Parse(property);
            } catch (IllegalArgumentException e) {
                Logger.Warn(Logger.CATEGORY_CONFIG, COMMAND_ACCESS_PROPERTY + " : " + e.getMessage());
                access = defaultCommandAccess();
            }
        } else {
            access = defaultCommandAccess();
        }

        return access == null ? null : ECommandLevel.Min(access, getMaxCommandAccess());
    }

    private ECommandLevel defaultCommandAccess() {
        if (commandAccessSet)
            return commandAccess;

        return mode == EEngineMode.DEBUG ? ECommandLevel.DEV : null;
    }

    // The in-game console exists when the player has access to the commands
    public boolean isConsoleEnabled() { return getCommandAccess() != null; }

    public boolean isCheatCommand() { return cheatCommand; }
    public String getDefaultFont() { return defaultFont; }
    public String getConsoleFont() { return consoleFont; }
    public int getConsoleLogCapacity() { return consoleLogCapacity; }
    /** The most lines kept by the history of the console, 0 for none. */
    public int getConsoleHistorySize() { return consoleHistorySize; }

    // The launch option wins; an unknown value keeps the configuration, with a line in the log
    public boolean isConsoleLogsShown() {
        return ShownOption(CONSOLE_LOGS_PROPERTY, consoleLogsShown);
    }

    // The launch option wins; an unknown value keeps the configuration, with a line in the log
    public boolean isConsoleDataShown() {
        return ShownOption(CONSOLE_DATA_PROPERTY, consoleDataShown);
    }

    // The global threshold of the launch option wins
    public ELogLevel getLogLevel() {
        return getLogLevel(false);
    }

    // A test engine of the kit logs its problems only unless the configuration or the launch option asks for more: the
    // line of a failed test is not lost among those of the engine
    ELogLevel getLogLevel(boolean underTest) {
        LogLevels option = logLevelOption();
        if (option != null && option.global() != null)
            return option.global();
        if (logLevel != null)
            return logLevel;
        return underTest ? ELogLevel.WARNING : Logger.DEFAULT_LEVEL;
    }

    // The configured category thresholds, then the ones of the launch option over them
    public Map<String, ELogLevel> getCategoryLogLevels() {
        Map<String, ELogLevel> levels = new LinkedHashMap<>(categoryLogLevels);
        LogLevels option = logLevelOption();
        if (option != null)
            levels.putAll(option.categories());
        return levels;
    }

    // The launch option wins; an unknown value keeps the configuration, with a line in the log
    public boolean isLogFile() {
        return isLogFile(false);
    }

    // A test engine of the kit writes no log file unless the configuration asks for one
    boolean isLogFile(boolean underTest) {
        boolean configured = logFileSet ? logFile : !underTest;
        return Switched(LOG_FILE_PROPERTY, configured);
    }

    // The launch option wins; an unknown value keeps the configuration, with a line in the log
    private static boolean Switched(String option, boolean configured) {
        String property = System.getProperty(option);
        if (property == null)
            return configured;

        switch (property.trim().toLowerCase(Locale.ROOT)) {
            case "true":
                return true;
            case "false":
                return false;
            default:
                Logger.Warn(Logger.CATEGORY_CONFIG, option + " : unknown value ->" + property
                        + "<-, expected true or false");
                return configured;
        }
    }

    /** Whether the scenes are recorded from the start ({@link #setReplayRecording}, the launch option included). */
    public boolean isReplayRecording() { return isReplayRecording(false); }

    boolean isReplayRecording(boolean underTest) {
        return Switched(REPLAYS_PROPERTY, replayRecordingSet ? replayRecording
                : mode == EEngineMode.DEBUG && !underTest);
    }

    public int getLogFileCount() { return logFileCount; }
    public long getLogFileMaxBytes() { return logFileMaxBytes; }

    // The launch option read once per value: its invalid items are reported once
    private LogLevels logLevelOption() {
        String property = System.getProperty(LOG_LEVEL_PROPERTY);
        if (property == null)
            return null;
        if (!property.equals(parsedLogLevelProperty)) {
            parsedLogLevels = LogLevels.Parse(LOG_LEVEL_PROPERTY, property);
            parsedLogLevelProperty = property;
        }
        return parsedLogLevels;
    }

    // A launch option shown|hidden, or the configured value when it is absent or unknown (with a line in the log)
    private static boolean ShownOption(String name, boolean configured) {
        String property = System.getProperty(name);
        if (property == null)
            return configured;

        Optional<Boolean> shown = ParseShown(property);
        if (shown.isEmpty()) {
            Logger.Warn(Logger.CATEGORY_CONFIG, name + " : unknown value ->" + property + "<-, expected shown or hidden");
            return configured;
        }

        return shown.get();
    }

    // shown: true, hidden: false, anything else: empty
    static Optional<Boolean> ParseShown(String value) {
        switch (value.trim().toLowerCase(Locale.ROOT)) {
            case "shown":
                return Optional.of(true);
            case "hidden":
                return Optional.of(false);
            default:
                return Optional.empty();
        }
    }

    // The property wins over the configuration; an unknown value is ignored, with a line in the log
    public ERenderColorSpace getColorSpace() {
        String property = System.getProperty(COLOR_SPACE_PROPERTY);
        if (property == null)
            return colorSpace;

        ERenderColorSpace value = ERenderColorSpace.parse(property);
        if (value == ERenderColorSpace.LINEAR || value == ERenderColorSpace.GAMMA)
            return value;

        Logger.Warn(Logger.CATEGORY_CONFIG, COLOR_SPACE_PROPERTY + " : unknown value ->" + property + "<-, expected linear or gamma");
        return colorSpace;
    }

    // The property wins over the configuration; an unknown value is ignored, with a line in the log
    public EBatch2DMode getBatch2DMode() {
        String property = System.getProperty(BATCH_2D_PROPERTY);
        if (property == null)
            return batch2DMode;

        EBatch2DMode value = EBatch2DMode.parse(property);
        if (value != null)
            return value;

        Logger.Warn(Logger.CATEGORY_CONFIG, BATCH_2D_PROPERTY + " : unknown value ->" + property
                + "<-, expected off, orphan, ring or instanced");
        return batch2DMode;
    }

    // The property wins over the configuration; an unknown value is ignored, with a line in the log
    public boolean isViewCulling2D() {
        String property = System.getProperty(VIEW_CULLING_2D_PROPERTY);
        if (property == null)
            return viewCulling2D;

        switch (property.trim().toLowerCase(Locale.ROOT)) {
            case "on":
                return true;
            case "off":
                return false;
            default:
                Logger.Warn(Logger.CATEGORY_CONFIG, VIEW_CULLING_2D_PROPERTY + " : unknown value ->" + property
                        + "<-, expected on or off");
                return viewCulling2D;
        }
    }

    // The property wins over the configuration; an unknown value is ignored, with a line in the log
    public boolean isDebugDraw() {
        String property = System.getProperty(DEBUG_DRAW_PROPERTY);
        if (property == null)
            return debugDraw;

        switch (property.trim().toLowerCase(Locale.ROOT)) {
            case "on":
                return true;
            case "off":
                return false;
            default:
                Logger.Warn(Logger.CATEGORY_CONFIG, DEBUG_DRAW_PROPERTY + " : unknown value ->" + property
                        + "<-, expected on or off");
                return debugDraw;
        }
    }

    // Launch option -Dmightylib.window.player_display=off, for a run that does not depend on what the player chose
    // (screenshots, scripts); another value is ignored, with a line in the log
    public boolean isPlayerDisplayForgotten() {
        String property = System.getProperty(PLAYER_DISPLAY_PROPERTY);
        if (property == null)
            return false;

        if (property.trim().equalsIgnoreCase("off"))
            return true;

        Logger.Warn(Logger.CATEGORY_CONFIG, PLAYER_DISPLAY_PROPERTY + " : unknown value ->" + property
                + "<-, expected off");
        return false;
    }

    // Launch option -Dmightylib.sound=silent: no device is opened; another value is ignored, with a line in the log
    public boolean isSoundForcedSilent() {
        String property = System.getProperty(SOUND_PROPERTY);
        if (property == null)
            return false;

        if (property.trim().equalsIgnoreCase("silent"))
            return true;

        Logger.Warn(Logger.CATEGORY_CONFIG, SOUND_PROPERTY + " : unknown value ->" + property + "<-, expected silent");
        return false;
    }

    /**
     * What reads the real gamepads: SDL by default (rumble, sensors, LEDs, labels), GLFW (buttons and axes only), or
     * none. The launch option {@code -Dmightylib.gamepads=sdl|glfw|none} wins over it.
     */
    public EngineConfig setGamepadBackend(EGamepadBackend backend) {
        this.gamepadBackend = Objects.requireNonNull(backend, "backend");
        return this;
    }

    // The launch option -Dmightylib.gamepads when valid, else setGamepadBackend; another value is ignored, with a line
    // in the log
    public EGamepadBackend getGamepadBackend() {
        String property = System.getProperty(GAMEPADS_PROPERTY);
        if (property == null)
            return gamepadBackend;

        for (EGamepadBackend backend : EGamepadBackend.values()) {
            if (backend.name().equalsIgnoreCase(property.trim()))
                return backend;
        }

        Logger.Warn(Logger.CATEGORY_CONFIG, GAMEPADS_PROPERTY + " : unknown value ->" + property
                + "<-, expected sdl, glfw or none");
        return gamepadBackend;
    }

    // Launch option -Dmightylib.scripting=off: no script runs; another value is ignored, with a line in the log
    public boolean isScriptingOff() {
        String property = System.getProperty(SCRIPTING_PROPERTY);
        if (property == null)
            return false;

        if (property.trim().equalsIgnoreCase("off"))
            return true;

        Logger.Warn(Logger.CATEGORY_CONFIG, SCRIPTING_PROPERTY + " : unknown value ->" + property + "<-, expected off");
        return false;
    }

    // In the order of addPlugin, read only
    public List<IPlugin> getPlugins() { return Collections.unmodifiableList(plugins); }
    public Resources.LoadingMethod getResourcesLoadingMethod() { return resourcesLoadingMethod; }
    public String getResourcesFolder() { return resourcesFolder; }
    public int getMaxThreads() { return maxThreads; }
    public int getMaxGLUploadMillisecondsPerFrame() { return maxGLUploadMillisecondsPerFrame; }
    public long getSVGGeometryBudget() { return svgGeometryBudget; }
    public long getSVGTextureBudget() { return svgTextureBudget; }
    public long getSVGTextureRasterBudget() { return svgTextureRasterBudget; }
    public float getInGameLoadingShare() { return inGameLoadingShare; }
}
