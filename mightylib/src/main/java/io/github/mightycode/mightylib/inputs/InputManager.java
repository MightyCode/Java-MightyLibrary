package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.internal.InputsAccess;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.main.utils.IClock;
import io.github.mightycode.mightylib.inputs.inputType.ActionBindings;
import io.github.mightycode.mightylib.inputs.inputType.ActionInput;
import io.github.mightycode.mightylib.inputs.inputType.AxisInput;
import io.github.mightycode.mightylib.inputs.inputType.IAction;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Inputs of a window : the bindings of the actions and axes declared in the InputRegistry of the engine, read by key.
 * Using a key that is not declared is an error (IllegalStateException); a declared key without binding is never
 * pressed.
 *
 * @author MightyCode
 * @version 1.0
 */
public final class InputManager implements IInputManager {
    static {
        InputsAccess.setLayers(new InputsAccess.ILayers() {
            @Override
            public void setTop(IInputManager inputs, Object layer) {
                if (inputs instanceof InputManager)
                    ((InputManager) inputs).setTopLayer(layer);
            }

            @Override
            public Object setReader(IInputManager inputs, Object layer) {
                return inputs instanceof InputManager ? ((InputManager) inputs).setReader(layer) : null;
            }

            @Override
            public boolean isReaderOnTop(IInputManager inputs) {
                return !(inputs instanceof InputManager) || ((InputManager) inputs).isReaderOnTop();
            }

            @Override
            public void endFocusWithLayer(IInputManager inputs, Object owner) {
                if (inputs instanceof InputManager)
                    ((InputManager) inputs).endFocusWithLayer(owner);
            }

            @Override
            public void endLayerFocuses(IInputManager inputs) {
                if (inputs instanceof InputManager)
                    ((InputManager) inputs).endLayerFocuses();
            }

            @Override
            public void hideHeld(IInputManager inputs) {
                if (inputs instanceof InputManager)
                    ((InputManager) inputs).hideHeld();
            }

            @Override
            public void hideHeld(IInputManager inputs, InputAction action) {
                if (inputs instanceof InputManager)
                    ((InputManager) inputs).hideHeld(action);
            }

            @Override
            public void hideHeld(IInputManager inputs, IAction entry) {
                if (inputs instanceof InputManager)
                    ((InputManager) inputs).hideHeld(entry);
            }
        });
    }

    static {
        InputsAccess.setDevices(new Devices());
    }

    private static final class Devices implements InputsAccess.IDevicesAccess {
        @Override
        public boolean isRecordable(IInputManager inputs) { return inputs instanceof InputManager; }

        @Override
        public InputsAccess.IDeviceFrame newFrame() { return new DeviceFrame(); }

        @Override
        public void capture(IInputManager inputs, boolean focused, InputsAccess.IDeviceFrame into) {
            DeviceFrame frame = (DeviceFrame) into;
            frame.focused = focused;
            ((InputManager) inputs).capture(frame);
        }

        @Override
        public void start(IInputManager inputs, InputsAccess.IDeviceFrame before) {
            ((InputManager) inputs).startReplay((DeviceFrame) before);
        }

        @Override
        public void replay(IInputManager inputs, InputsAccess.IDeviceFrame frame) {
            ((InputManager) inputs).replay((DeviceFrame) frame);
        }

        @Override
        public boolean isFocused(InputsAccess.IDeviceFrame frame) { return ((DeviceFrame) frame).focused; }

        @Override
        public boolean isRealKeyDown(IInputManager inputs, int key) {
            KeyboardManager keyboard = inputs.getKeyboardManager();
            return keyboard != null && keyboard.isRealKeyDown(key);
        }
    }

    private final KeyboardManager keyManager;

    @Override
    public KeyboardManager getKeyboardManager() { return keyManager; }
    @Override
    public MouseManager getMouseManager() { return mouseManager; }

    private final MouseManager mouseManager;

    // The players and their gamepads, shared by all the contexts (updated by the ContextManager)
    private final InputPlayers players;
    @Override
    public InputPlayers players() { return players; }
    @Override
    public GamepadManager getGamepadManager() { return players.gamepads(); }

    // The declared actions and axes, shared by all the windows of the engine
    private final InputRegistry registry;
    @Override
    public InputRegistry registry() { return registry; }

    // The inputs the player chose; null: the defaults of the registry
    private final Controls controls;
    // Bound by the code (init), whatever the player chooses
    private final Set<InputAction> boundByCode = new HashSet<>();
    // The window has the inputs of the game
    private boolean pluginInputs;

    private final Map<InputAction, ActionInput> actionConfigurations;
    // The entries of each of them, made with the binding
    private final Map<InputAction, ActionBindings> actionBindings;
    // Signed values, not bounded, their meaning is given by their bindings (AxisBinding)
    private final Map<InputAxis, AxisInput> axisConfigurations;

    // The players asked so far, a few: each with its simulation (combined with the real inputs) and its memory of the
    // presses, kept from the first time it is asked
    private final List<PlayerInputs> playerInputs;
    private final List<IPlayerInputs> playerViews;
    // The last use of each device, and the changes of the bindings: the texts of the actions
    private final DeviceUses uses;
    private int bindingsVersion;
    // The readings without player
    private final EveryoneReader everyone;
    // One device without player after the other (joining)
    private final DeviceReader alone;

    // The ticks counted by updateInputs, for the memory of the presses of every reader; the ticks of the game counted
    // along (each tick weighs the ticks of the game its press clock moved, GameTime.ticksMoved: 0 in a pause or a
    // freeze, the speed in a slow motion, 1 after a long tick capped)
    private long tick;
    private double gameTicks;
    // Null: those of the engine of the thread (none: every tick weighs 1)
    private IClock pressClock;
    private GameTime pressTime;


    /**
     * Without binding: bindDefaults or init binds the actions and axes. The keyboard, the mouse and the gamepads of the
     * players are null in an engine without window: a binding never sees an absent device pressed, only the simulated
     * actions and axes answer.
     * @throws IllegalArgumentException if the players are not those of the schemes of the registry
     */
    public InputManager(KeyboardManager keyManager, MouseManager mouseManager, InputPlayers players,
                        InputRegistry registry){
        this(keyManager, mouseManager, players, registry, null);
    }

    /**
     * {@link #InputManager(KeyboardManager, MouseManager, InputPlayers, InputRegistry)} with the inputs the player chose
     * for the actions (Engine.controls) in place of their defaults; null for the defaults alone.
     * @throws IllegalArgumentException if the players are not those of the schemes of the registry
     */
    public InputManager(KeyboardManager keyManager, MouseManager mouseManager, InputPlayers players,
                        InputRegistry registry, Controls controls){
        this.keyManager = keyManager;
        this.mouseManager = mouseManager;
        this.players = Objects.requireNonNull(players, "players");
        this.registry = Objects.requireNonNull(registry, "registry");
        if (players.registry() != registry)
            throw new IllegalArgumentException("The players are those of another registry of inputs");
        this.controls = controls;

        actionConfigurations = new HashMap<>();
        actionBindings = new HashMap<>();
        axisConfigurations = new HashMap<>();
        uses = new DeviceUses(registry);
        playerInputs = new ArrayList<>();
        playerViews = Collections.unmodifiableList(playerInputs);
        everyone = new EveryoneReader(this, playerInputs);
        alone = new DeviceReader(this);
    }


    @Override
    public void bindDefaults(boolean pluginInputs) {
        this.pluginInputs = pluginInputs;
        boundByCode.clear();
        actionConfigurations.clear();
        actionBindings.clear();
        axisConfigurations.clear();
        // The time of an action held by its former binding is not that of the new one
        everyone.forgetHolds();
        for (PlayerInputs player : playerInputs)
            player.forgetHolds();
        for (InputAction action : registry.declaredActions()) {
            if (InputRegistry.IsBoundIn(action.identifier(), pluginInputs))
                bind(action, registered(action));
        }
        for (AxisInput axisInput : registry.defaultAxes(pluginInputs))
            axisConfigurations.put(axisInput.axis(), axisInput);
        bindingsChanged();
    }

    private void bindingsChanged() {
        uses.setBindings(actionBindings.values(), axisConfigurations.values());
        ++bindingsVersion;
    }

    // What the registry binds the action to: the choice of the player, else its default
    private ActionBindings registered(InputAction action) {
        return controls == null ? registry.defaults(action) : controls.bindings(action);
    }

    // Not bound without any entry
    private void bind(InputAction action, ActionBindings bindings) {
        if (bindings.binding() == null) {
            actionConfigurations.remove(action);
            actionBindings.remove(action);
        } else {
            actionConfigurations.put(action, new ActionInput(action, bindings.binding()));
            actionBindings.put(action, bindings);
        }
    }

    // A key that starts an action it did not start before is still held from the choice: it is not a press, nor a hold
    @Override
    public void rebind(Collection<InputAction> actions) {
        List<InputAction> changed = new ArrayList<>();
        for (InputAction action : actions) {
            registry.index(action);
            if (boundByCode.contains(action) || !InputRegistry.IsBoundIn(action.identifier(), pluginInputs))
                continue;
            ActionBindings bindings = registered(action);
            if (bindings.binding() != bindings(action).binding()) {
                bind(action, bindings);
                changed.add(action);
            }
        }
        if (changed.isEmpty())
            return;

        bindingsChanged();
        for (InputAction action : changed) {
            hideHolders(action);
            everyone.forgetHold(action);
            for (PlayerInputs player : playerInputs)
                player.forgetHold(action);
        }
        if (keyManager != null)
            keyManager.dropHeldBackEvents();
        forgetPresses();
    }

    @Override
    public void init(ActionInput[] actionInputs){
        init(actionInputs, new AxisInput[0]);
    }

    /**
     * The default bindings of the engine, then the given ones (they replace a default one of the same key).
     * @throws IllegalStateException if a key is not declared in the registry
     */
    @Override
    public void init(ActionInput[] actionInputs, AxisInput[] axisInputs){
        bindDefaults(false);

        for (ActionInput actionInput : actionInputs) {
            registry.index(actionInput.action());
            boundByCode.add(actionInput.action());
            bind(actionInput.action(), ActionBindings.Of(actionInput.actionInput()));
        }

        for (AxisInput axisInput : axisInputs) {
            registry.index(axisInput.axis());
            this.axisConfigurations.put(axisInput.axis(), axisInput);
        }
        bindingsChanged();
    }

    // ---- What hides the inputs ----

    // A blocked manager (its window waits for a modal window) answers nothing pressed, no value, no axis
    private boolean blocked;

    @Override
    public void setBlocked(boolean blocked) {
        this.blocked = blocked;
        if (keyManager != null)
            keyManager.setBlocked(blocked);
        if (mouseManager != null)
            mouseManager.setBlocked(blocked);
    }

    @Override
    public boolean isBlocked() { return blocked; }

    /*
     * The focus: while an owner holds it (the console is typing in this window, a text field), the scene sees
     * neither the keyboard, nor the mouse, nor any action, except the ones of EngineActions (open the console...).
     * Read at each query, so it applies at once; the owner reads the raw values
     * (getRawKeyEvents, getRawTypedText...).
     * A change of the holder drops what was pressed during the current tick for everyone: the key that gives the
     * focus back is not a press for the next holder.
     */
    private final InputFocus focus = new InputFocus(this::focusChanged);
    // Keys, text and actions only: a click that gives the focus up is for the scene (InputFocus.releaseForClick)
    // The presses and releases of this tick are not seen (a focus change happened during it)
    private boolean edgesDropped;

    @Override
    public InputFocus focus() { return focus; }

    private void focusChanged(boolean mousePressPasses) {
        // The actions bound to the mouse button would be lost with the others: the managers drop their own edges
        if (!mousePressPasses)
            edgesDropped = true;
        refreshCapture();
        if (keyManager != null)
            keyManager.dropEdges();
        if (mouseManager != null && !mousePressPasses)
            mouseManager.dropEdges();

        for (InputAction action : actionConfigurations.keySet()) {
            everyone.forgetHiddenPress(action);
            for (PlayerInputs player : playerInputs)
                player.forgetHiddenPress(action);
        }
    }

    /*
     * The layers: the scene (null) and the screens open over it. The one on top has the inputs; the others, and the
     * code that runs outside any of them, see nothing but the engine actions, as under a focus. A focus comes first:
     * under it the layer on top sees nothing either.
     */
    private Object topLayer;
    // The layer whose code runs
    private Object reader;
    // The owners of the focus that belong to the layer on top
    private final List<Object> layerOwners = new ArrayList<>();

    Object setReader(Object layer) {
        Object previous = reader;
        reader = layer;
        refreshCapture();
        return previous;
    }

    void endFocusWithLayer(Object owner) {
        for (int i = layerOwners.size() - 1; i >= 0; --i) {
            if (!focus.isRequested(layerOwners.get(i)))
                layerOwners.remove(i);
        }
        if (focus.isRequested(owner) && !layerOwners.contains(owner))
            layerOwners.add(owner);
    }

    void endLayerFocuses() {
        for (int i = 0; i < layerOwners.size(); ++i)
            focus.release(layerOwners.get(i));
        layerOwners.clear();
    }

    // Unlike a change of the focus, nothing of before is kept: the press that closes a menu is not a jump remembered
    // for the scene. A key still held is read held, except the ones that closed it (hideHeld).
    void setTopLayer(Object layer) {
        if (topLayer == layer)
            return;

        topLayer = layer;
        endLayerFocuses();
        refreshCapture();
        edgesDropped = true;
        if (keyManager != null)
            keyManager.dropEdges();
        if (mouseManager != null)
            mouseManager.dropEdges();
        everyone.forgetPresses();
        everyone.forgetHolds();
        for (PlayerInputs player : playerInputs) {
            player.forgetPresses();
            player.forgetHolds();
        }
    }

    /*
     * What validates, goes back or pauses, still held when a screen closes or when the scene changes: the same button
     * may be an action of what comes next (fire), so it reads released there, for every action, until it is. The
     * directions held go on. By device: the button of another gamepad is seen. The raw reads and the engine actions
     * hide nothing.
     */
    private static final InputAction[] LEAVING_ACTIONS =
            {MenuActions.VALIDATE, MenuActions.BACK, MenuActions.PAUSE, MenuActions.CLICK};
    private final HeldGamepads heldGamepads = new HeldGamepads(GamepadManager.SLOTS);
    private final HeldScan heldScan = new HeldScan(this, heldGamepads);
    // An engine action is being read
    private boolean rawRead;

    // The gamepads as the bindings read them
    HeldGamepads heldGamepads() { return rawRead ? HeldGamepads.NONE : heldGamepads; }

    void hideHeld() {
        for (InputAction action : LEAVING_ACTIONS)
            hideHolders(action);
        forgetPresses();
    }

    void hideHeld(InputAction action) {
        hideHolders(action);
        dropHeld();
    }

    void hideHeld(IAction entry) {
        hideDevices(entry);
        dropHeld();
    }

    private void dropHeld() {
        if (keyManager != null)
            keyManager.dropHeldBackEvents();
        forgetPresses();
    }

    private void hideHolders(InputAction action) {
        ActionInput binding = actionConfigurations.get(action);
        // Not bound, or not declared (a registry without the plugin of the engine)
        if (binding == null)
            return;

        hideDevices(binding);
        for (PlayerInputs player : playerInputs)
            player.simulation().hideHeld(registry.index(action));
    }

    private void hideDevices(IAction binding) {
        hideHeld(binding, null);
        if (players.gamepads() != null) {
            for (Gamepad gamepad : players.gamepads().getConnectedGamepads())
                hideHeld(binding, gamepad);
        }
    }

    // Those of a button just hidden, made just before
    private void forgetPresses() {
        everyone.forgetPresses();
        for (PlayerInputs player : playerInputs)
            player.forgetPresses();
    }

    // Read again without what is hidden so far until it is released: two of its keys may be held
    private void hideHeld(IAction binding, Gamepad gamepad) {
        boolean added = true;
        while (added) {
            heldGamepads.startNotes();
            if (keyManager != null)
                keyManager.heldBack().startNotes();
            if (mouseManager != null)
                mouseManager.heldBack().startNotes();

            boolean held = false;
            try {
                held = binding.getState(heldScan.of(gamepad));
            } finally {
                added = heldGamepads.endNotes(held);
                if (keyManager != null)
                    added |= keyManager.heldBack().endNotes(held);
                if (mouseManager != null)
                    added |= mouseManager.heldBack().endNotes(held);
            }
        }
    }

    // The code that runs reads neither the devices nor the actions of the game
    private boolean isCaptured() { return focus.isHeld() || !isReaderOnTop(); }

    private boolean isReaderOnTop() { return topLayer == reader; }

    private void refreshCapture() {
        boolean captured = isCaptured();
        if (keyManager != null)
            keyManager.setCaptured(captured);
        if (mouseManager != null)
            mouseManager.setCaptured(captured);
    }

    boolean areEdgesDropped() { return edgesDropped; }

    // The action is not seen at all
    boolean hides(InputAction action) {
        return blocked || (isCaptured() && !EngineActions.isSeenUnderFocus(action));
    }

    // The binding to read, null if the action is hidden or not bound
    ActionInput shownBinding(InputAction action) {
        return hides(action) ? null : actionConfigurations.get(action);
    }

    // No axis is seen under the focus, nor under another layer
    AxisInput shownBinding(InputAxis axis) {
        return blocked || isCaptured() ? null : axisConfigurations.get(axis);
    }

    boolean isBound(InputAction action) { return actionConfigurations.containsKey(action); }

    boolean isBound(InputAxis axis) { return axisConfigurations.containsKey(axis); }

    // An engine action read whatever is hidden: the devices answer for it
    boolean beginRead(InputAction action) {
        boolean raw = EngineActions.isSeenUnderFocus(action);
        if (raw)
            setRawRead(true);
        return raw;
    }

    void endRead(boolean raw) {
        if (raw)
            setRawRead(false);
    }

    private void setRawRead(boolean rawRead) {
        this.rawRead = rawRead;
        if (keyManager != null)
            keyManager.setRawRead(rawRead);
        if (mouseManager != null) {
            mouseManager.setRawRead(rawRead);
            mouseManager.setCaptured(!rawRead && isCaptured());
        }
    }

    DeviceUses uses() { return uses; }

    int bindingsVersion() { return bindingsVersion; }

    // ---- Readings ----

    @Override
    public IPlayerInputs player(int player) {
        if (player < 0)
            throw new IllegalArgumentException("A player is numbered from 0, not " + player);

        // By index: no iterator per call
        for (int i = 0; i < playerInputs.size(); ++i) {
            if (playerInputs.get(i).player() == player)
                return playerInputs.get(i);
        }

        PlayerInputs created = new PlayerInputs(this, player);
        playerInputs.add(created);
        return created;
    }

    @Override
    public List<IPlayerInputs> playerViews() { return playerViews; }

    @Override
    public IInputDevice joining(InputAction action) {
        registry.index(action);
        List<InputScheme> schemes = registry.getSchemes();
        for (int scheme = 0; scheme < schemes.size(); ++scheme) {
            if (players.playerOfScheme(scheme) == InputPlayers.NO_PLAYER && alone.ofScheme(scheme).inputPressed(action))
                return schemes.get(scheme);
        }

        if (players.gamepads() == null)
            return null;
        List<Gamepad> connected = players.gamepads().getConnectedGamepads();
        // By index: no iterator per tick of a join screen
        for (int i = 0; i < connected.size(); ++i) {
            Gamepad gamepad = connected.get(i);
            // A joystick without mapping reads nothing and can have no player
            if (gamepad.isMapped() && gamepad.getPlayer() == Gamepad.NO_PLAYER
                    && alone.ofGamepad(gamepad).inputPressed(action))
                return gamepad;
        }
        return null;
    }

    @Override
    public boolean getState(InputAction action) { return everyone.getState(action); }

    @Override
    public float getValue(InputAction action) { return everyone.getValue(action); }

    @Override
    public boolean inputPressed(InputAction action) { return everyone.inputPressed(action); }

    @Override
    public boolean inputReleased(InputAction action) { return everyone.inputReleased(action); }

    @Override
    public boolean isInput(InputAction action, EInputState state) { return everyone.isInput(action, state); }

    @Override
    public float getAxis(InputAxis axis) { return everyone.getAxis(axis); }

    @Override
    public boolean pressedWithin(InputAction action, int ticks) { return everyone.pressedWithin(action, ticks); }

    @Override
    public boolean consumePressed(InputAction action, int ticks) { return everyone.consumePressed(action, ticks); }

    @Override
    public float heldTime(InputAction action) { return everyone.heldTime(action); }

    @Override
    public IInputDevice lastDevice() { return everyone.lastDevice(); }

    @Override
    public String text(InputAction action) { return everyone.text(action); }

    @Override
    public String text(InputAction action, IInputDevice device) { return everyone.text(action, device); }

    @Override
    public List<String> texts(InputAction action) { return everyone.texts(action); }

    @Override
    public List<String> texts(InputAction action, IInputDevice device) { return everyone.texts(action, device); }

    @Override
    public IInputNames names() { return everyone.names(); }

    @Override
    public int textsVersion() { return everyone.textsVersion(); }

    // Bound axes matching the name (full identifier, or path alone case-insensitive) : one = found, several = ambiguous
    @Override
    public List<AxisInput> matchAxes(String name) {
        List<AxisInput> result = new ArrayList<>();
        for (InputAxis axis : registry.matchAxes(name)) {
            AxisInput axisInput = axisConfigurations.get(axis);
            if (axisInput != null)
                result.add(axisInput);
        }
        return result;
    }

    // The only bound axis matching the name, null if unknown or ambiguous
    @Override
    public AxisInput findAxis(String name) {
        List<AxisInput> axes = matchAxes(name);
        return axes.size() == 1 ? axes.get(0) : null;
    }

    @Override
    public Collection<AxisInput> getAxes() {
        return axisConfigurations.values();
    }

    // Bound actions matching the name (full identifier, or path alone case-insensitive) : one = found, several = ambiguous
    @Override
    public List<ActionInput> matchActions(String name) {
        List<ActionInput> result = new ArrayList<>();
        for (InputAction action : registry.matchActions(name)) {
            ActionInput actionInput = actionConfigurations.get(action);
            if (actionInput != null)
                result.add(actionInput);
        }
        return result;
    }

    // The only bound action matching the name, null if unknown or ambiguous
    @Override
    public ActionInput findAction(String name) {
        List<ActionInput> actions = matchActions(name);
        return actions.size() == 1 ? actions.get(0) : null;
    }

    @Override
    public Collection<ActionInput> getActions() {
        return actionConfigurations.values();
    }

    @Override
    public ActionBindings bindings(InputAction action) {
        registry.index(action);
        return actionBindings.getOrDefault(action, ActionBindings.NONE);
    }

    // ---- Memory of the presses ----

    long tick() { return tick; }

    double gameTicks() { return gameTicks; }

    @Override
    public void setPressClock(IClock clock) {
        setPressClock(Objects.requireNonNull(clock, "clock"), Engine.current().time());
    }

    // Package-private for the tests: the time whose ticks weigh those of the press clock (GameTime.ticksMoved)
    void setPressClock(IClock clock, GameTime time) {
        pressClock = clock;
        pressTime = time;
    }

    // The presses of the tick that starts, remembered by each reader for pressedWithin
    private void rememberPresses(GameTime time) {
        ++tick;
        IClock clock = pressClock == null && time != null ? time.game() : pressClock;
        // Without engine every tick weighs 1
        double moved = clock != null ? time.ticksMoved(clock) : 1.0;
        gameTicks += moved;
        // A press made while the game is paused (a key of the pause menu) is not kept for its return, but one at a
        // tick a step of the pause moves (Clock.step) is: the game sees that tick
        if (clock != null && clock.isPaused() && !(moved > 0.0))
            return;

        for (InputAction action : actionConfigurations.keySet()) {
            everyone.rememberPress(action);
            for (int i = 0; i < playerInputs.size(); ++i)
                playerInputs.get(i).rememberPress(action);
        }
    }

    // The time of the engine, null without engine
    private GameTime time() {
        if (pressTime != null)
            return pressTime;
        Engine engine = Engine.currentOrNull();
        return engine == null ? null : engine.time();
    }

    // ---- Real time: how long an action is held, since when nothing happens ----

    // A double: left alone for days, it still counts each tick
    private double idleSeconds;

    @Override
    public float idleTime() { return (float) idleSeconds; }

    @Override
    public void resetIdleTime() { idleSeconds = 0; }

    // Whatever the clock of the presses, the pause included
    private void updateHolds(float realSeconds) {
        for (InputAction action : actionConfigurations.keySet()) {
            everyone.updateHold(action, realSeconds);
            for (int i = 0; i < playerInputs.size(); ++i)
                playerInputs.get(i).updateHold(action, realSeconds);
        }
    }

    private void updateIdleTime(float realSeconds) {
        // The player is in the modal window that blocks this one: nothing to say of them here
        if (blocked)
            return;
        if (hasInput())
            idleSeconds = 0;
        else
            idleSeconds += realSeconds;
    }

    // Whether any device or simulation acts at this tick, whatever the focus
    private boolean hasInput() {
        if ((keyManager != null && keyManager.hasInput()) || (mouseManager != null && mouseManager.hasInput()))
            return true;
        for (int i = 0; i < playerInputs.size(); ++i) {
            if (playerInputs.get(i).simulation().hasInput())
                return true;
        }

        if (players.gamepads() == null)
            return false;
        List<Gamepad> connected = players.gamepads().getConnectedGamepads();
        for (int i = 0; i < connected.size(); ++i) {
            if (connected.get(i).hasInput())
                return true;
        }
        return false;
    }

    // ---- Replay: the ticks of a recording in place of the devices and of the simulations ----

    // Null: the devices
    private DeviceFrame replayed;

    private void capture(DeviceFrame frame) {
        if (keyManager != null) {
            keyManager.capture(frame);
            keyManager.heldBack().copyTo(frame.hiddenKeys);
        }
        if (mouseManager != null) {
            mouseManager.capture(frame);
            mouseManager.heldBack().copyTo(frame.hiddenButtons);
        }
        if (players.gamepads() != null)
            players.gamepads().capture(frame);
        frame.padsHidden = !heldGamepads.isEmpty();
        frame.idleSeconds = idleSeconds;
        captureSimulations(frame);
    }

    private void captureSimulations(DeviceFrame frame) {
        List<DeviceFrame.Simulated> held = null;
        for (int i = 0; i < playerInputs.size(); ++i) {
            PlayerSimulation simulation = playerInputs.get(i).simulation();
            if (!simulation.actions.isActive() && !simulation.axes.isActive())
                continue;

            DeviceFrame.Simulated ofPlayer = new DeviceFrame.Simulated();
            ofPlayer.player = playerInputs.get(i).player();
            // In the order of the registry: the same content gives the same frame
            for (InputAction action : registry.getActions()) {
                if (simulation.actions.getState(registry.index(action)))
                    ofPlayer.actions.add(action.identifier().toString());
            }
            for (InputAxis axis : registry.getAxes()) {
                if (simulation.axes.getState(registry.index(axis))) {
                    ofPlayer.axes.add(axis.identifier().toString());
                    ofPlayer.values.add(simulation.axisValue(registry.index(axis)));
                }
            }
            if (held == null)
                held = new ArrayList<>();
            held.add(ofPlayer);
        }
        frame.simulated = held == null ? List.of() : held;
    }

    private void replay(DeviceFrame frame) {
        replayed = frame;
        if (keyManager != null)
            keyManager.replay(frame);
        if (mouseManager != null)
            mouseManager.replay(frame);
        if (players.gamepads() != null)
            players.gamepads().replay(frame);
    }

    // The devices as they were at the tick before the take, and what was hidden then
    private void startReplay(DeviceFrame before) {
        replay(before);
        if (keyManager != null) {
            keyManager.updateInputs();
            keyManager.heldBack().set(before.hiddenKeys);
        }
        if (mouseManager != null) {
            mouseManager.updateInputs();
            mouseManager.heldBack().set(before.hiddenButtons);
        }
        if (players.gamepads() != null) {
            players.gamepads().updateInputs(0, false);
            players.gamepads().startReplay();
        }
        replaySimulations();

        if (before.padsHidden)
            hideHeld();
        forgetPresses();
        everyone.forgetHolds();
        for (PlayerInputs player : playerInputs)
            player.forgetHolds();
        idleSeconds = before.idleSeconds;
    }

    // Every player, those the recording does not know included: nothing is simulated for them
    private void replaySimulations() {
        for (DeviceFrame.Simulated recorded : replayed.simulated)
            player(recorded.player);
        for (int i = 0; i < playerInputs.size(); ++i) {
            DeviceFrame.Simulated recorded = replayed.simulated(playerInputs.get(i).player());
            Set<Integer> actions = new HashSet<>();
            Map<Integer, Float> axes = new HashMap<>();
            if (recorded != null) {
                for (String name : recorded.actions) {
                    InputAction action = InputAction.of(name);
                    if (registry.declaredActions().contains(action))
                        actions.add(registry.index(action));
                }
                for (int axis = 0; axis < recorded.axes.size(); ++axis) {
                    InputAxis key = InputAxis.of(recorded.axes.get(axis));
                    if (registry.declaredAxes().contains(key))
                        axes.put(registry.index(key), recorded.values.get(axis));
                }
            }
            playerInputs.get(i).simulation().replay(actions, axes);
        }
    }

    // ---- Simulation: that of the player 0 ----

    @Override
    public void simulateAxis(InputAxis axis, float value, int ticks) { player(0).simulateAxis(axis, value, ticks); }

    @Override
    public void simulateAxisRelease(InputAxis axis) { player(0).simulateAxisRelease(axis); }

    @Override
    public void simulatePress(InputAction action, int ticks) { player(0).simulatePress(action, ticks); }

    @Override
    public void simulateRelease(InputAction action) { player(0).simulateRelease(action); }

    @Override
    public boolean isSimulated(InputAction action) { return player(0).isSimulated(action); }

    @Override
    public void simulateReleaseAll() {
        resetIdleTime();
        everyone.forgetPresses();
        for (PlayerInputs player : playerInputs) {
            player.simulation().releaseAll();
            player.forgetPresses();
        }
        if (keyManager != null)
            keyManager.simulateReleaseAll();
        if (mouseManager != null)
            mouseManager.simulateReleaseAll();
        if (players.gamepads() != null)
            players.gamepads().simulateReleaseAll();
    }


    // The inputs of the tick that starts (without window: the simulation only)
    @Override
    public void updateInputs(){
        resetDroppedEdges();
        if (keyManager != null)
            keyManager.updateInputs();
        if (mouseManager != null)
            mouseManager.updateInputs();
        // Those of the engine, updated before its windows
        if (players.gamepads() != null)
            heldGamepads.update(players.gamepads());
        if (replayed != null) {
            replaySimulations();
        } else {
            updateActionSimulation();
            updateAxisSimulation();
        }
        GameTime time = time();
        // Without engine no time passes
        float realSeconds = time == null ? 0 : time.realDeltaTime();
        // For the layer that has the inputs, the only one that can read them
        Object previous = setReader(topLayer);
        try {
            rememberPresses(time);
            updateHolds(realSeconds);
        } finally {
            setReader(previous);
        }
        updateIdleTime(realSeconds);
        updateUses();
    }

    private void updateUses() {
        if (players.gamepads() != null)
            uses.forgetLeft(players.gamepads());
        // The player is in the modal window that blocks this one
        if (!blocked)
            uses.update(tick, keyManager, mouseManager, players);
    }

    // Package-private for the tests (no keyboard nor mouse there)
    void resetDroppedEdges(){
        edgesDropped = false;
    }

    // Package-private for the tests (no keyboard nor mouse there)
    void updateAxisSimulation(){
        for (int i = 0; i < playerInputs.size(); ++i)
            playerInputs.get(i).simulation().updateAxes();
    }

    // Package-private for the tests (no keyboard nor mouse there)
    void updateActionSimulation(){
        for (int i = 0; i < playerInputs.size(); ++i)
            playerInputs.get(i).simulation().updateActions();
    }
}
