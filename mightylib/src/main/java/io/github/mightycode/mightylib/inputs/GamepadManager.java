package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.utils.Logger;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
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

    private final IGamepadSource source;
    private final Gamepad[] gamepads;
    // Gamepad of each player, null if free
    private final List<Gamepad> players;
    private final Queue<ConnectionEvent> pendingEvents;

    private final List<Gamepad> connected;
    private final List<Gamepad> connectedView;

    private boolean autoAssign;
    private boolean initialized;

    private final boolean[] rawButtons = new boolean[Gamepad.BUTTONS];
    private final float[] rawAxes = new float[Gamepad.AXES];

    // The real gamepads read as the configuration of the current engine says (SDL by default, GLFW when SDL cannot
    // start); none for an engine of the test kit
    public GamepadManager() {
        this(CreateSource());
    }

    private static IGamepadSource CreateSource() {
        if (RealDevices.isIgnored())
            return new NoGamepadSource();

        Engine engine = Engine.currentOrNull();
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
        this.source = source;

        gamepads = new Gamepad[REAL_SLOTS + VIRTUAL_SLOTS];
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

    // The gamepads of the tick that starts: connections, then buttons and axes (ContextManager.updateInputs)
    public void updateInputs() {
        for (Gamepad gamepad : gamepads)
            gamepad.clearConnectionFlags();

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
    }

    private void onConnected(Gamepad gamepad, EGamepadType virtualType) {
        if (gamepad.isConnected())
            return;

        int id = gamepad.getId();
        if (gamepad.isVirtual()) {
            gamepad.connect("Virtual gamepad " + (id - REAL_SLOTS), "virtual", true, virtualType);
        } else {
            gamepad.connect(source.getName(id), source.getGuid(id), source.isGamepad(id), source.getType(id));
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
        if (player != Gamepad.NO_PLAYER && player < players.size() && players.get(player) == gamepad)
            players.set(player, null);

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

    // When disabled, new gamepads get no player : the game assigns them (join screen)
    public void setAutoAssign(boolean autoAssign) {
        this.autoAssign = autoAssign;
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

        for (Gamepad gamepad : connected) {
            if (gamepad.getButton(button))
                return true;
        }

        return false;
    }

    public boolean buttonPressed(int button, int player) {
        if (player != ANY_PLAYER) {
            Gamepad gamepad = getPlayerGamepad(player);
            return gamepad != null && gamepad.buttonPressed(button);
        }

        // Pressed only if no other gamepad already held it
        boolean pressed = false;
        for (Gamepad gamepad : connected) {
            if (gamepad.buttonPressed(button))
                pressed = true;
            else if (gamepad.getButton(button))
                return false;
        }

        return pressed;
    }

    public boolean buttonReleased(int button, int player) {
        if (player != ANY_PLAYER) {
            Gamepad gamepad = getPlayerGamepad(player);
            return gamepad != null && gamepad.buttonReleased(button);
        }

        // Released by the last gamepad that held it (a disconnected one releases everything)
        boolean released = false;
        for (Gamepad gamepad : gamepads) {
            if (!isUpdated(gamepad))
                continue;
            if (gamepad.getButton(button))
                return false;
            if (gamepad.buttonReleased(button))
                released = true;
        }

        return released;
    }

    // Value of the axis, for ANY_PLAYER the one farthest from 0
    public float getAxis(int axis, int player) {
        return axisValue(axis, player, false);
    }

    // Value of the axis at the previous tick, for ANY_PLAYER the one farthest from 0
    public float getOldAxis(int axis, int player) {
        return axisValue(axis, player, true);
    }

    private float axisValue(int axis, int player, boolean old) {
        if (player != ANY_PLAYER) {
            Gamepad gamepad = getPlayerGamepad(player);
            if (gamepad == null)
                return 0;
            return old ? gamepad.getOldAxis(axis) : gamepad.getAxis(axis);
        }

        float result = 0;
        for (Gamepad gamepad : gamepads) {
            if (!isUpdated(gamepad))
                continue;
            float value = old ? gamepad.getOldAxis(axis) : gamepad.getAxis(axis);
            if (Math.abs(value) > Math.abs(result))
                result = value;
        }

        return result;
    }

    // State computed for the current tick : connected, or released by its disconnection
    private static boolean isUpdated(Gamepad gamepad) {
        return gamepad.isConnected() || gamepad.disconnectedThisTick();
    }

    public void unload() {
        if (initialized)
            source.free();

        initialized = false;
    }
}
