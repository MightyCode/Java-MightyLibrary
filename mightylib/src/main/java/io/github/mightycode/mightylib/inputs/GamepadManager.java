package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.internal.MainAccess;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.utils.Logger;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Queue;

/**
 * All the gamepads, shared by every context (gamepads don't belong to a window).
 *
 * <p>Slots : the real gamepads (0 to REAL_SLOTS - 1), then the virtual gamepads (commands, tests, several players
 * with a single real gamepad).
 * Players : a connected mapped gamepad takes the lowest free player (auto assignment, can be disabled for a
 * "press a button to join" screen, then assignPlayer). A gamepad that reconnects takes back its player if it
 * is still free. A disconnected gamepad keeps its last player in getPlayer() but frees the player slot.
 *
 * <p>Connections are applied in updateInputs, at the start of a tick, with its state : a tick sees a stable set of
 * gamepads.
 * Main thread only.
 */
public final class GamepadManager {
    // Any connected gamepad, assigned or not
    public static final int ANY_PLAYER = -1;

    /**
     * SDL_GameControllerDB file, a logical path at the root of the sources of the resources, read at startup (the
     * highest source that has it: not merged, the SDL format is already a whole base). The engine provides one.
     */
    public static final String MAPPINGS_FILE = EngineResources.GAMEPAD_MAPPINGS;
    /** Slots of the real gamepads (ids 0 to REAL_SLOTS - 1); the virtual ones come after. */
    public static final int REAL_SLOTS = 16;
    public static final int VIRTUAL_SLOTS = 8;
    static final int SLOTS = REAL_SLOTS + VIRTUAL_SLOTS;

    // A virtual gamepad has one touchpad of two fingers
    private static final int[] VIRTUAL_TOUCHPAD = {2, 0};
    // Seconds between two sendings of an unchanged rumble: the pad stops by itself a little after (frozen loop)
    static final float RUMBLE_RESEND = 0.5f;

    private static class ConnectionEvent {
        private final int id;
        private final boolean connected;
        // Model of a virtual gamepad
        private final EGamepadType type;

        private ConnectionEvent(int id, boolean connected) {
            this(id, connected, EGamepadType.VIRTUAL);
        }

        private ConnectionEvent(int id, boolean connected, EGamepadType type) {
            this.id = id;
            this.connected = connected;
            this.type = type;
        }
    }

    private final IGamepadSource devices;
    // The devices, or none during a replay
    private IGamepadSource source;
    // Null: the devices
    private DeviceFrame replayed;
    private final Gamepad[] gamepads;
    // Gamepad of each player, null if free
    private final List<Gamepad> players;
    // Whose gamepad left while they had it, until one is given to them
    private final BitSet lostPlayers = new BitSet();
    private final Queue<ConnectionEvent> pendingEvents;

    private final List<Gamepad> connected;
    private final List<Gamepad> connectedView;

    private boolean autoAssign;
    private boolean initialized;

    private final boolean[] rawButtons = new boolean[Gamepad.BUTTONS];
    private final float[] rawAxes = new float[Gamepad.AXES];

    private float rumbleScale = 1;
    // By player, 1 for an absent one
    private final Map<Integer, Float> playerRumbleScales = new HashMap<>();
    private boolean rumblePaused;
    // Paused with the time of the game, apart from the pause asked by the game (pauseRumble)
    private boolean rumblePausedByGame;
    // The sensors of every pad, present and future
    private boolean sensorsForAll;

    // The real gamepads read as the configuration of the current engine says (see GamepadManager(Engine))
    public GamepadManager() {
        this(Engine.currentOrNull());
    }

    /**
     * The real gamepads read as the configuration of this engine says (SDL by default, GLFW when SDL cannot start);
     * none for an engine of the test kit nor for an engine without window, which keeps its virtual gamepads (SDL and
     * GLFW belong to the main thread). Without engine (null), SDL.
     */
    public GamepadManager(Engine engine) {
        this(CreateSource(engine));
    }

    private static IGamepadSource CreateSource(Engine engine) {
        if (engine != null && MainAccess.engine().isRealDevicesIgnored(engine))
            return new NoGamepadSource();

        if (engine != null && engine.isHeadless()) {
            Logger.Info(Logger.CATEGORY_INPUT, "No real gamepad: the engine has no window");
            return new NoGamepadSource();
        }

        EGamepadBackend backend = engine == null ? EGamepadBackend.SDL : engine.config().getGamepadBackend();
        switch (backend) {
            case NONE:
                Logger.Info(Logger.CATEGORY_INPUT, "No real gamepad (" + EngineConfig.GAMEPADS_PROPERTY + "=none)");
                return new NoGamepadSource();
            case GLFW:
                return new GlfwGamepadSource();
            case SDL:
            default:
                IGamepadSource sdl = SdlGamepadSource.TryCreate();
                if (sdl != null)
                    return sdl;
                Logger.Warn(Logger.CATEGORY_INPUT, "The gamepads are read through GLFW: no rumble, sensors nor LEDs");
                return new GlfwGamepadSource();
        }
    }

    GamepadManager(IGamepadSource source) {
        devices = source;
        this.source = source;

        gamepads = new Gamepad[SLOTS];
        for (int id = 0; id < gamepads.length; ++id)
            gamepads[id] = new Gamepad(id, id >= REAL_SLOTS);

        players = new ArrayList<>();
        pendingEvents = new ArrayDeque<>();
        connected = new ArrayList<>();
        connectedView = Collections.unmodifiableList(connected);
        autoAssign = true;
    }

    // Listen to the connections and find the gamepads already connected (seen from the next tick)
    public void init() {
        if (initialized)
            return;

        initialized = true;
        source.setConnectionCallback((id, isConnected) -> {
            if (id >= 0 && id < REAL_SLOTS)
                pendingEvents.add(new ConnectionEvent(id, isConnected));
        });

        for (int id = 0; id < REAL_SLOTS; ++id) {
            if (source.isPresent(id))
                pendingEvents.add(new ConnectionEvent(id, true));
        }
    }

    /**
     * The gamepads of the tick that starts: connections, then buttons and axes, then the rumble moved on by the last
     * tick of the engine (run by the engine at the start of each tick).
     */
    public void updateInputs() {
        Engine engine = Engine.currentOrNull();
        if (engine == null)
            updateInputs(0, true);
        else {
            followGameTime(engine.time().game().isPaused());
            updateInputs(engine.time().realDeltaTime(), MainAccess.engine().hasFocusedWindow(engine));
        }
    }

    // The same with the duration of the last tick, and whether a window of the engine has the focus (tests)
    void updateInputs(float deltaSeconds, boolean focused) {
        for (Gamepad gamepad : gamepads)
            gamepad.clearConnectionFlags();

        if (replayed != null)
            pollReplay();
        else
            // Connections of the source told now (SDL), applied just below
            source.poll();

        ConnectionEvent event;
        while ((event = pendingEvents.poll()) != null) {
            if (event.connected)
                onConnected(gamepads[event.id], event.type);
            else
                onDisconnected(gamepads[event.id]);
        }

        for (Gamepad gamepad : gamepads) {
            DeviceFrame.Pad recorded = replayed == null ? null : replayed.pad(gamepad.getId());
            if (recorded != null) {
                gamepad.replay(recorded);
                continue;
            }
            if (!gamepad.isConnected()) {
                // Last update after a disconnection : everything is released
                if (gamepad.disconnectedThisTick())
                    gamepad.update(null, null);
                continue;
            }

            if (gamepad.isVirtual() || !gamepad.isMapped()) {
                gamepad.update(null, null);
            } else if (source.read(gamepad.getId(), rawButtons, rawAxes)) {
                gamepad.update(rawButtons, rawAxes);
            } else {
                // Lost without callback (yet) : seen as disconnected
                onDisconnected(gamepad);
                gamepad.update(null, null);
            }
        }

        updateRumble(deltaSeconds, focused);
        // The recorded values are those of the end of its tick
        if (replayed != null)
            return;
        updateSensors(deltaSeconds);
        updateLightsAndTouchpads();
    }

    // ---- Replay: the gamepads of a recording in place of the devices ----

    // Null: the devices again
    void replay(DeviceFrame frame) {
        boolean wasReplaying = replayed != null;
        replayed = frame;
        if (wasReplaying == (frame != null))
            return;

        pendingEvents.clear();
        if (frame != null) {
            // The rumble of the game stays silent on the pads plugged now, they may be others
            silenceRumble();
            source = new NoGamepadSource();
            return;
        }

        source = devices;
        for (Gamepad gamepad : gamepads) {
            boolean present = !gamepad.isVirtual() && source.isPresent(gamepad.getId());
            // Connected again even in the same slot: it is not the pad of the recording
            if (gamepad.isConnected())
                pendingEvents.add(new ConnectionEvent(gamepad.getId(), false));
            if (present)
                pendingEvents.add(new ConnectionEvent(gamepad.getId(), true));
        }
    }

    private void pollReplay() {
        pendingEvents.clear();
        for (Gamepad gamepad : gamepads) {
            boolean recorded = replayed.pad(gamepad.getId()) != null;
            if (recorded != gamepad.isConnected())
                pendingEvents.add(new ConnectionEvent(gamepad.getId(), recorded));
        }
    }

    // The gamepads and their players before a take, once its frame is read (updateInputs)
    void startReplay() {
        for (Gamepad gamepad : connected)
            unassignPlayer(gamepad);
        for (Gamepad gamepad : connected) {
            DeviceFrame.Pad pad = replayed.pad(gamepad.getId());
            if (pad.player != Gamepad.NO_PLAYER)
                assignPlayer(gamepad, pad.player);
        }
        lostPlayers.clear();
    }

    void capture(DeviceFrame frame) {
        if (connected.isEmpty()) {
            frame.pads = List.of();
            return;
        }

        List<DeviceFrame.Pad> pads = new ArrayList<>(connected.size());
        for (Gamepad gamepad : gamepads) {
            if (!gamepad.isConnected())
                continue;
            DeviceFrame.Pad pad = new DeviceFrame.Pad();
            gamepad.capture(pad);
            pads.add(pad);
        }
        frame.pads = pads;
    }

    // The colors asked sent, the fingers read, then the simulated ones over them
    private void updateLightsAndTouchpads() {
        for (int i = 0; i < connected.size(); ++i) {
            Gamepad gamepad = connected.get(i);
            int id = gamepad.getId();
            boolean real = !gamepad.isVirtual();
            if (gamepad.lightToSend) {
                gamepad.lightToSend = false;
                if (real && gamepad.hasLight())
                    source.setLight(id, gamepad.light[0], gamepad.light[1], gamepad.light[2]);
            }

            gamepad.clearFingers();
            if (real) {
                for (int pad = 0; pad < gamepad.touchpads; ++pad) {
                    for (int finger = 0; finger < gamepad.touchpadFingers[pad]; ++finger)
                        source.readFinger(id, pad, finger, gamepad.fingers[pad][finger]);
                }
            }
            gamepad.applyTouchSimulation();
        }
    }

    // Sensors turned on or off at the source as asked, read when on, then the simulated values over them
    void updateSensors(float deltaSeconds) {
        for (int i = 0; i < connected.size(); ++i) {
            Gamepad gamepad = connected.get(i);
            if (!gamepad.isVirtual()) {
                int id = gamepad.getId();
                boolean wanted = gamepad.sensorsRequested && (gamepad.hasSensor(EGamepadSensor.GYRO)
                        || gamepad.hasSensor(EGamepadSensor.ACCEL));
                if (wanted != gamepad.sensorsApplied) {
                    source.setSensorsEnabled(id, wanted);
                    gamepad.sensorsApplied = wanted;
                }
                if (!wanted || !source.readSensors(id, gamepad.gyro, gamepad.gyroDelta, gamepad.accel))
                    gamepad.clearSensors();
            } else {
                gamepad.clearSensors();
            }
            gamepad.applySensorSimulation(deltaSeconds);
        }
    }

    /**
     * Turns the gyroscope and accelerometer of every pad on or off, the ones connected later included (off by default).
     * A pad can be set alone afterwards ({@link Gamepad#setSensorsEnabled}).
     */
    public void setSensorsEnabled(boolean enabled) {
        sensorsForAll = enabled;
        for (Gamepad gamepad : gamepads)
            gamepad.setSensorsEnabled(enabled);
    }

    public boolean isSensorsEnabled() { return sensorsForAll; }

    /**
     * The angle the pad of a player turned during the last tick around an axis, in radians
     * ({@link Gamepad#getGyroDelta(EGyroAxis)}); for {@link #ANY_PLAYER} the one farthest from 0. 0 without pad.
     */
    public float getGyroDelta(EGyroAxis axis, int player) {
        if (player != ANY_PLAYER) {
            Gamepad gamepad = getPlayerGamepad(player);
            return gamepad == null ? 0 : gamepad.getGyroDelta(axis);
        }
        float result = 0;
        for (int i = 0; i < connected.size(); ++i) {
            float value = connected.get(i).getGyroDelta(axis);
            if (Math.abs(value) > Math.abs(result))
                result = value;
        }
        return result;
    }

    // The effects moved on, each output the strongest one scaled (0 without focus or while paused), sent when it
    // changes and every RUMBLE_RESEND seconds while it is not 0
    void updateRumble(float deltaSeconds, boolean focused) {
        boolean paused = rumblePaused || rumblePausedByGame;
        float scale = focused && !paused ? rumbleScale : 0;
        // A frozen loop stops the rumble a little after the next sending that does not come
        int milliseconds = Math.round((RUMBLE_RESEND + deltaSeconds) * 1000);
        // By index: no iterator per tick
        for (int i = 0; i < connected.size(); ++i) {
            Gamepad gamepad = connected.get(i);
            gamepad.rumble.advance(paused ? 0 : deltaSeconds);
            gamepad.rumble.output(gamepad.rumbleOutput);
            float ofPlayer = scale * getRumbleScale(gamepad.getPlayer());
            for (int output = 0; output < GamepadRumble.OUTPUTS; ++output)
                gamepad.rumbleOutput[output] = Math.min(1, gamepad.rumbleOutput[output] * ofPlayer);

            if (gamepad.isVirtual())
                continue;

            gamepad.motorsSentAgo += deltaSeconds;
            gamepad.triggersSentAgo += deltaSeconds;
            if (gamepad.canRumble() && mustSend(gamepad, GamepadRumble.LOW, gamepad.motorsSentAgo)) {
                source.rumble(gamepad.getId(), gamepad.rumbleOutput[GamepadRumble.LOW],
                        gamepad.rumbleOutput[GamepadRumble.HIGH], milliseconds);
                markSent(gamepad, GamepadRumble.LOW);
                gamepad.motorsSentAgo = 0;
            }
            if (gamepad.canRumbleTriggers() && mustSend(gamepad, GamepadRumble.LEFT_TRIGGER, gamepad.triggersSentAgo)) {
                source.rumbleTriggers(gamepad.getId(), gamepad.rumbleOutput[GamepadRumble.LEFT_TRIGGER],
                        gamepad.rumbleOutput[GamepadRumble.RIGHT_TRIGGER], milliseconds);
                markSent(gamepad, GamepadRumble.LEFT_TRIGGER);
                gamepad.triggersSentAgo = 0;
            }
        }
    }

    // The pair of outputs from first (LOW or LEFT_TRIGGER) changed, or is still on and due to be sent again
    private static boolean mustSend(Gamepad gamepad, int first, float sentAgo) {
        float a = gamepad.rumbleOutput[first];
        float b = gamepad.rumbleOutput[first + 1];
        boolean changed = a != gamepad.rumbleSent[first] || b != gamepad.rumbleSent[first + 1];
        return changed || ((a > 0 || b > 0) && sentAgo >= RUMBLE_RESEND);
    }

    private static void markSent(Gamepad gamepad, int first) {
        gamepad.rumbleSent[first] = gamepad.rumbleOutput[first];
        gamepad.rumbleSent[first + 1] = gamepad.rumbleOutput[first + 1];
    }

    // Every real pad still rumbling is stopped (unload, shutdown)
    private void silenceRumble() {
        for (Gamepad gamepad : connected) {
            gamepad.rumble.clear();
            if (gamepad.isVirtual())
                continue;
            if (gamepad.rumbleSent[GamepadRumble.LOW] > 0 || gamepad.rumbleSent[GamepadRumble.HIGH] > 0)
                source.rumble(gamepad.getId(), 0, 0, 1);
            if (gamepad.rumbleSent[GamepadRumble.LEFT_TRIGGER] > 0 || gamepad.rumbleSent[GamepadRumble.RIGHT_TRIGGER] > 0)
                source.rumbleTriggers(gamepad.getId(), 0, 0, 1);
            Arrays.fill(gamepad.rumbleSent, 0);
            Arrays.fill(gamepad.rumbleOutput, 0);
        }
    }

    // ---- Rumble of the manager ----

    /**
     * Scale of every rumble, 0 (none) to 1 (as asked). The option of the player EngineOptionKeys.RUMBLE sets it at the
     * start and at each change, and is kept: a game changes the option rather than this value.
     * @throws IllegalArgumentException outside 0 to 1
     */
    public void setRumbleScale(float scale) {
        CheckRumbleScale(scale);
        rumbleScale = scale;
    }

    /**
     * Scale of the rumbles of one player, 0 to 1, multiplied by the one of every rumble; kept when their gamepad
     * changes. A game for two players sets it from an option of each one.
     * @throws IllegalArgumentException outside 0 to 1, or for a negative player
     */
    public void setRumbleScale(int player, float scale) {
        if (player < 0)
            throw new IllegalArgumentException("A player is numbered from 0, not " + player
                    + " (setRumbleScale(scale): every rumble)");
        CheckRumbleScale(scale);
        playerRumbleScales.put(player, scale);
    }

    /** The scale of the rumbles of this player alone, 1 unless set. */
    public float getRumbleScale(int player) {
        return playerRumbleScales.isEmpty() ? 1 : playerRumbleScales.getOrDefault(player, 1f);
    }

    private static void CheckRumbleScale(float scale) {
        if (!(scale >= 0 && scale <= 1))
            throw new IllegalArgumentException("Rumble scale must be between 0 and 1 : " + scale);
    }

    public float getRumbleScale() { return rumbleScale; }

    /**
     * Pause asked by the game: every pad stops rumbling from the next tick and the time of the effects stops until
     * {@link #resumeRumble()}, which plays them on from where they were. The pause of the time of the game
     * ({@code GameTime.game()}) does the same by itself ({@link #isRumblePausedByGame()}), without lifting this one.
     */
    public void pauseRumble() {
        rumblePaused = true;
    }

    public void resumeRumble() {
        rumblePaused = false;
    }

    public boolean isRumblePaused() { return rumblePaused; }

    /** Whether the rumble is paused with the time of the game (its pause, not a freeze), apart from pauseRumble. */
    public boolean isRumblePausedByGame() { return rumblePausedByGame; }

    // The pause of the time of the game at this tick (tests)
    void followGameTime(boolean gamePaused) {
        rumblePausedByGame = gamePaused;
    }

    /**
     * Rumbles the pad of a player ({@link Gamepad#rumble(float, float, float, float)}), or the pads of every player
     * with {@link #ANY_PLAYER}; false when no pad took it.
     */
    public boolean rumble(int player, float low, float high, float seconds, float fade) {
        GamepadRumble.Check(low, high, seconds, fade);
        boolean taken = false;
        for (Gamepad gamepad : playerGamepads(player)) {
            if (gamepad.rumble(low, high, seconds, fade) != 0)
                taken = true;
        }
        return taken;
    }

    public boolean rumble(int player, float low, float high, float seconds) {
        return rumble(player, low, high, seconds, 0);
    }

    /** Rumbles the triggers of the pad of a player, or of every player with {@link #ANY_PLAYER}; false when none took it. */
    public boolean rumbleTriggers(int player, float left, float right, float seconds, float fade) {
        GamepadRumble.Check(left, right, seconds, fade);
        boolean taken = false;
        for (Gamepad gamepad : playerGamepads(player)) {
            if (gamepad.rumbleTriggers(left, right, seconds, fade) != 0)
                taken = true;
        }
        return taken;
    }

    public boolean rumbleTriggers(int player, float left, float right, float seconds) {
        return rumbleTriggers(player, left, right, seconds, 0);
    }

    /** Stops every effect of the pad of a player, or of every pad with {@link #ANY_PLAYER}. */
    public void stopRumble(int player) {
        if (player == ANY_PLAYER) {
            for (Gamepad gamepad : connected)
                gamepad.stopRumble();
            return;
        }
        Gamepad gamepad = getPlayerGamepad(player);
        if (gamepad != null)
            gamepad.stopRumble();
    }

    // The pad of the player, or the pads that have a player for ANY_PLAYER (a view, no copy for one player)
    private List<Gamepad> playerGamepads(int player) {
        if (player != ANY_PLAYER) {
            Gamepad gamepad = getPlayerGamepad(player);
            return gamepad == null ? Collections.emptyList() : Collections.singletonList(gamepad);
        }
        List<Gamepad> withPlayer = new ArrayList<>();
        for (Gamepad gamepad : connected) {
            if (gamepad.getPlayer() != Gamepad.NO_PLAYER)
                withPlayer.add(gamepad);
        }
        return withPlayer;
    }

    private void onConnected(Gamepad gamepad, EGamepadType virtualType) {
        if (gamepad.isConnected())
            return;

        int id = gamepad.getId();
        if (replayed != null) {
            DeviceFrame.Pad pad = replayed.pad(id);
            gamepad.connect(pad.name, pad.guid, pad.mapped, pad.type);
            gamepad.setTouchpads(pad.touchpads.length, Arrays.copyOf(pad.touchpads, Gamepad.MAX_TOUCHPADS));
        } else if (gamepad.isVirtual()) {
            gamepad.connect("Virtual gamepad " + (id - REAL_SLOTS), "virtual", true, virtualType);
            gamepad.setTouchpads(1, VIRTUAL_TOUCHPAD);
        } else {
            gamepad.connect(source.getName(id), source.getGuid(id), source.isGamepad(id), source.getType(id));
            gamepad.setCapabilities(source.capabilities(id));
            int touchpads = Math.min(Gamepad.MAX_TOUCHPADS, source.touchpads(id));
            int[] fingers = new int[Gamepad.MAX_TOUCHPADS];
            for (int pad = 0; pad < touchpads; ++pad)
                fingers[pad] = source.touchpadFingers(id, pad);
            gamepad.setTouchpads(touchpads, fingers);
            // Turned on at the source at the next update when asked (sensorsRequested kept from the last connection)
            gamepad.sensorsApplied = false;
            if (sensorsForAll)
                gamepad.setSensorsEnabled(true);
            for (int button = 0; button < Gamepad.BUTTONS; ++button)
                gamepad.setButtonLabel(button, source.getButtonLabel(id, button));
        }

        connected.add(gamepad);

        if (gamepad.isMapped() && autoAssign) {
            int lastPlayer = gamepad.getPlayer();
            if (lastPlayer != Gamepad.NO_PLAYER && getPlayerGamepad(lastPlayer) == null)
                assignPlayer(gamepad, lastPlayer);
            else
                assignPlayer(gamepad, firstFreePlayer());
        } else {
            gamepad.player = Gamepad.NO_PLAYER;
            showPlayer(gamepad);
        }

        if (gamepad.isMapped()) {
            Logger.Info(Logger.CATEGORY_INPUT, "Gamepad connected : " + gamepad);
        } else {
            Logger.Info(Logger.CATEGORY_INPUT, "Joystick " + gamepad.getId() + " connected without gamepad mapping : " + gamepad.getName()
                    + ", GUID " + gamepad.getGuid() + " (add an SDL_GameControllerDB line with GamepadManager.addMappings)");
        }
    }

    private void onDisconnected(Gamepad gamepad) {
        if (!gamepad.isConnected())
            return;

        gamepad.disconnect();
        connected.remove(gamepad);

        int player = gamepad.getPlayer();
        if (player != Gamepad.NO_PLAYER && player < players.size() && players.get(player) == gamepad) {
            players.set(player, null);
            lostPlayers.set(player);
        }

        Logger.Info(Logger.CATEGORY_INPUT, "Gamepad disconnected : " + gamepad);
    }

    private int firstFreePlayer() {
        for (int player = 0; player < players.size(); ++player) {
            if (players.get(player) == null)
                return player;
        }

        return players.size();
    }

    /**
     * Give a player to a connected mapped gamepad. A gamepad already on this player loses it (it takes the
     * former player of the given gamepad if any, else none).
     */
    public void assignPlayer(Gamepad gamepad, int player) {
        if (player < 0)
            throw new IllegalArgumentException("Player must be positive : " + player);
        if (!gamepad.isConnected() || !gamepad.isMapped())
            throw new IllegalArgumentException("Only a connected gamepad with a mapping can be assigned : " + gamepad);

        while (players.size() <= player)
            players.add(null);

        int formerPlayer = players.contains(gamepad) ? gamepad.getPlayer() : Gamepad.NO_PLAYER;
        Gamepad current = players.get(player);
        if (current == gamepad)
            return;

        if (formerPlayer != Gamepad.NO_PLAYER)
            players.set(formerPlayer, current);

        if (current != null) {
            current.player = formerPlayer;
            showPlayer(current);
        }

        players.set(player, gamepad);
        gamepad.player = player;
        lostPlayers.clear(player);
        showPlayer(gamepad);
    }

    // The player LED of a real gamepad follows its player (SDL), none lit without player
    private void showPlayer(Gamepad gamepad) {
        if (!gamepad.isVirtual() && gamepad.isConnected())
            source.setPlayerIndex(gamepad.getId(), gamepad.getPlayer());
    }

    public void unassignPlayer(Gamepad gamepad) {
        int player = gamepad.getPlayer();
        if (player != Gamepad.NO_PLAYER && player < players.size() && players.get(player) == gamepad)
            players.set(player, null);

        gamepad.player = Gamepad.NO_PLAYER;
        showPlayer(gamepad);
    }

    // ---- Lost gamepads ----

    /**
     * Whether the gamepad of this player was disconnected (unplugged, out of battery) and none was given to them since:
     * a game pauses while it is true ({@code ScreenStack.openPause}). It ends when the gamepad comes back, when the
     * player takes another one, or with {@link #forgetLostGamepad}. Without automatic assignment
     * ({@link #setAutoAssign}), a gamepad that comes back has no player: it ends when the game calls
     * {@link #assignPlayer}. {@link #unassignPlayer} is not a loss.
     * @throws IllegalArgumentException for a negative player
     */
    public boolean isGamepadLost(int player) {
        CheckPlayer(player);
        return lostPlayers.get(player);
    }

    /**
     * The player goes on without the gamepad they lost, on the keyboard for example: {@link #isGamepadLost} is false
     * until they lose another one. Their place stays free: the gamepad takes it back if it returns, with the
     * automatic assignment ({@link #setAutoAssign}).
     * @throws IllegalArgumentException for a negative player
     */
    public void forgetLostGamepad(int player) {
        CheckPlayer(player);
        lostPlayers.clear(player);
    }

    /**
     * Moves the gamepads to the players 0, 1, 2... in the order they have, without a hole: when the players change
     * between two games. What was lost is forgotten, and a gamepad that returns takes the lowest free place rather than
     * its former one. The schemes of the keyboard keep their players.
     */
    public void compactPlayers() {
        int count = 0;
        for (int player = 0; player < players.size(); ++player) {
            Gamepad gamepad = players.get(player);
            if (gamepad == null)
                continue;
            players.set(count, gamepad);
            if (gamepad.player != count) {
                gamepad.player = count;
                showPlayer(gamepad);
            }
            ++count;
        }
        players.subList(count, players.size()).clear();

        lostPlayers.clear();
        for (Gamepad gamepad : gamepads) {
            if (!gamepad.isConnected())
                gamepad.player = Gamepad.NO_PLAYER;
        }
    }

    private static void CheckPlayer(int player) {
        if (player < 0)
            throw new IllegalArgumentException("A player is numbered from 0, not " + player);
    }

    // Gamepad of a player, null if none is connected for it
    public Gamepad getPlayerGamepad(int player) {
        if (player < 0 || player >= players.size())
            return null;

        return players.get(player);
    }

    // Number of player slots (the highest assigned player + 1), some can be free
    public int getPlayerSlots() {
        return players.size();
    }

    public boolean isAutoAssign() { return autoAssign; }

    /**
     * Whether a gamepad gets a player by itself (true at the start). With false, for a "press a button to join" screen,
     * the ones that connect get none until {@link #assignPlayer}; those that have a player keep it. With true, each
     * connected gamepad with a mapping and without player takes the lowest free one at once, in their connection order:
     * call it when leaving that screen, with {@link InputPlayers#reset()} for the schemes of the keyboard.
     */
    public void setAutoAssign(boolean autoAssign) {
        this.autoAssign = autoAssign;
        if (!autoAssign)
            return;

        for (Gamepad gamepad : connected) {
            if (gamepad.isMapped() && gamepad.getPlayer() == Gamepad.NO_PLAYER)
                assignPlayer(gamepad, firstFreePlayer());
        }
    }

    // Slot by id, connected or not, null if the id is out of range
    public Gamepad getGamepad(int id) {
        if (id < 0 || id >= gamepads.length)
            return null;

        return gamepads[id];
    }

    /**
     * Releases the simulated buttons and axes of every gamepad, connected or not, from the next tick. The virtual
     * gamepads stay connected.
     */
    public void simulateReleaseAll() {
        for (Gamepad gamepad : gamepads)
            gamepad.simulateReleaseAll();
    }

    // Connected gamepads (with or without mapping) in their connection order, not to be modified
    public List<Gamepad> getConnectedGamepads() {
        return connectedView;
    }

    // Connect a virtual gamepad from the next tick, null if all the virtual slots are used
    public Gamepad connectVirtual() {
        return connectVirtual(EGamepadType.VIRTUAL);
    }

    /**
     * Connect a virtual gamepad of a model from the next tick (its labels are the ones of the model: a SWITCH_PRO one
     * has A on {@code BUTTON_EAST}), null if all the virtual slots are used.
     */
    public Gamepad connectVirtual(EGamepadType type) {
        Objects.requireNonNull(type, "type");
        for (int id = REAL_SLOTS; id < gamepads.length; ++id) {
            Gamepad gamepad = gamepads[id];
            if (!gamepad.isConnected() && !isPending(id)) {
                pendingEvents.add(new ConnectionEvent(id, true, type));
                return gamepad;
            }
        }

        return null;
    }

    public void disconnectVirtual(Gamepad gamepad) {
        if (!gamepad.isVirtual())
            throw new IllegalArgumentException("Only a virtual gamepad can be disconnected : " + gamepad);

        pendingEvents.add(new ConnectionEvent(gamepad.getId(), false));
    }

    private boolean isPending(int id) {
        for (ConnectionEvent event : pendingEvents) {
            if (event.id == id)
                return true;
        }

        return false;
    }

    /** What reads the real gamepads (SDL, GLFW when SDL could not start, or none). */
    public EGamepadBackend getBackend() {
        return source.backend();
    }

    // Add SDL_GameControllerDB mappings (lines of gamecontrollerdb.txt), for gamepads unknown to the source
    public boolean addMappings(String mappings) {
        boolean added = source.addMappings(mappings);
        if (!added)
            Logger.Warn(Logger.CATEGORY_INPUT, "Invalid gamepad mappings");

        return added;
    }


    /// Queries by player, used by the actions. ANY_PLAYER : any connected gamepad.

    public boolean getButton(int button, int player) {
        if (player != ANY_PLAYER) {
            Gamepad gamepad = getPlayerGamepad(player);
            return gamepad != null && gamepad.getButton(button);
        }

        return getButton(button, HeldGamepads.NONE);
    }

    // Any gamepad, without what is held back in the window that reads
    boolean getButton(int button, HeldGamepads held) {
        // By index: no iterator per reading
        for (int i = 0; i < connected.size(); ++i) {
            if (held.button(connected.get(i), button))
                return true;
        }

        return false;
    }

    public boolean buttonPressed(int button, int player) {
        if (player != ANY_PLAYER) {
            Gamepad gamepad = getPlayerGamepad(player);
            return gamepad != null && gamepad.buttonPressed(button);
        }

        return buttonPressed(button, HeldGamepads.NONE);
    }

    boolean buttonPressed(int button, HeldGamepads held) {
        // Pressed only if no other gamepad already held it
        boolean pressed = false;
        for (int i = 0; i < connected.size(); ++i) {
            Gamepad gamepad = connected.get(i);
            if (held.pressed(gamepad, button))
                pressed = true;
            else if (held.button(gamepad, button))
                return false;
        }

        return pressed;
    }

    public boolean buttonReleased(int button, int player) {
        if (player != ANY_PLAYER) {
            Gamepad gamepad = getPlayerGamepad(player);
            return gamepad != null && gamepad.buttonReleased(button);
        }

        return buttonReleased(button, HeldGamepads.NONE);
    }

    boolean buttonReleased(int button, HeldGamepads held) {
        // Released by the last gamepad that held it (a disconnected one releases everything)
        boolean released = false;
        for (Gamepad gamepad : gamepads) {
            if (!isUpdated(gamepad))
                continue;
            if (held.button(gamepad, button))
                return false;
            if (held.released(gamepad, button))
                released = true;
        }

        return released;
    }

    // Value of the axis, for ANY_PLAYER the one farthest from 0
    public float getAxis(int axis, int player) {
        if (player != ANY_PLAYER) {
            Gamepad gamepad = getPlayerGamepad(player);
            return gamepad == null ? 0 : gamepad.getAxis(axis);
        }
        return getAxis(axis, HeldGamepads.NONE);
    }

    // Value of the axis at the previous tick, for ANY_PLAYER the one farthest from 0
    public float getOldAxis(int axis, int player) {
        if (player != ANY_PLAYER) {
            Gamepad gamepad = getPlayerGamepad(player);
            return gamepad == null ? 0 : gamepad.getOldAxis(axis);
        }
        return getOldAxis(axis, HeldGamepads.NONE);
    }

    float getAxis(int axis, HeldGamepads held) { return axisValue(axis, held, false); }

    float getOldAxis(int axis, HeldGamepads held) { return axisValue(axis, held, true); }

    private float axisValue(int axis, HeldGamepads held, boolean old) {
        float result = 0;
        for (Gamepad gamepad : gamepads) {
            if (!isUpdated(gamepad))
                continue;
            float value = old ? held.oldAxis(gamepad, axis) : held.axis(gamepad, axis);
            if (Math.abs(value) > Math.abs(result))
                result = value;
        }

        return result;
    }

    // State computed for the current tick : connected, or released by its disconnection
    static boolean isUpdated(Gamepad gamepad) {
        return gamepad.isConnected() || gamepad.disconnectedThisTick();
    }

    public void unload() {
        silenceRumble();
        if (initialized)
            source.free();

        initialized = false;
    }
}
