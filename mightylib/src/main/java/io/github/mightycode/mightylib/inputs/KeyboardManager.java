package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.internal.InputSimulation;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.WindowInfo;
import io.github.mightycode.mightylib.main.internal.MainAccess;

import org.lwjgl.glfw.GLFWCharCallback;
import org.lwjgl.glfw.GLFWKeyCallback;
import org.lwjgl.system.MemoryUtil;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.List;
import java.util.function.IntUnaryOperator;

import static org.lwjgl.glfw.GLFW.*;

/**
 * This class is the keyboard manager.
 *
 * @author MightyCode
 * @version 1.0
 */
public final class KeyboardManager {

    // Up to GLFW_KEY_LAST (GLFW_KEY_MENU) included
    static final int KEYS = GLFW_KEY_LAST + 1;
    static final int BEGIN_KEYS = 32;

    private final WindowInfo windowInfo;
    // The engine of the window (the manager is created by its context manager): activated around the GLFW callbacks,
    // whichever engine reads the events of the process
    private final Engine engine = Engine.currentOrNull();
    private final boolean[] state = new boolean[KEYS];
    private final boolean[] oldState = new boolean[KEYS];

    // Text typed during the tick, given by the system (keyboard layout, dead keys and IME already applied)
    private final StringBuilder incomingText = new StringBuilder();
    private String typedText = "";

    // Keys pressed or repeated during the tick, in order (text editing)
    private final ArrayList<KeyEvent> incomingKeyEvents = new ArrayList<>();
    private List<KeyEvent> keyEvents = Collections.emptyList();

    // Simulated keys and text (commands, scripts), applied at the next updateInputs like real inputs
    private final InputSimulation keySimulation = new InputSimulation();
    private final StringBuilder pendingSimulatedText = new StringBuilder();
    private final boolean[] oldSimulated = new boolean[KEYS];

    // The first bytes of the name the layout of the system gives to a key, 0 for none; null without window
    private final IntUnaryOperator layoutNames;
    // What the letters were when layoutVersion was last asked
    private final int[] layoutLetters = new int[GLFW_KEY_Z - GLFW_KEY_A + 1];
    private int layoutVersion;

    // Without window: the simulated keys only (tests)
    KeyboardManager() {
        this((IntUnaryOperator) null);
    }

    // The same with a layout (tests)
    KeyboardManager(IntUnaryOperator layoutNames) {
        windowInfo = null;
        this.layoutNames = layoutNames;
    }

    /**
     * Keyboard manager class.
     * Instance the class.
     */
    public KeyboardManager(WindowInfo info){
        this.windowInfo = info;
        layoutNames = KeyboardManager::NameBytes;

        // Freed with the window (Window.destroyWindow)
        glfwSetCharCallback(info.getWindowId(), new GLFWCharCallback() {
            @Override
            public void invoke(long window, int codepoint) {
                MainAccess.engine().runActivated(engine, () -> {
                    if (!RealDevices.isIgnored())
                        incomingText.appendCodePoint(codepoint);
                });
            }
        });

        glfwSetKeyCallback(info.getWindowId(), new GLFWKeyCallback() {
            @Override
            public void invoke(long window, int key, int scancode, int action, int mods) {
                if (action == GLFW_RELEASE || key == GLFW_KEY_UNKNOWN)
                    return;
                MainAccess.engine().runActivated(engine, () -> {
                    if (!RealDevices.isIgnored())
                        // The text that came before it in this tick: the editors put them back in order
                        incomingKeyEvents.add(new KeyEvent(key, scancode, mods, action == GLFW_REPEAT,
                                letterOf(key, scancode, mods), incomingText.length()));
                });
            }
        });
    }

    // The letter of a key in the layout of the system, asked only when a shortcut can read it (KeyEvent.NeedsLetter)
    private static char letterOf(int key, int scancode, int mods) {
        return KeyEvent.NeedsLetter(mods) ? KeyEvent.LetterOf(glfwGetKeyName(key, scancode)) : 0;
    }

    public boolean getKeyState(int keyID){
        if (heldBack.isNoting())
            return heldBack.note(keyID, getRawKeyState(keyID));
        if (hidden())
            return false;

        return getRawKeyState(keyID) && !isHeldBack(keyID);
    }

    // Text typed during this tick, empty if none : the way to read text (text fields, terminal)
    public String getTypedText() {
        return hidden() ? "" : typedText;
    }

    // Keys pressed or repeated during this tick, in order: for text editing (cursor, deletions, shortcuts)
    public List<KeyEvent> getKeyEvents() {
        return hidden() ? Collections.emptyList() : keyEvents;
    }

    // ---- Focus: the owner of the keyboard (the console, a text field) reads it, the game sees nothing ----

    // Set by IInputManager when its focus is held
    private boolean captured;
    // Engine actions are read while the keyboard is captured (IInputManager)
    private boolean rawRead;
    // The focus changed during this tick: what was typed or pressed in it is for nobody (until the next updateInputs)
    private boolean edgesDropped;

    void setCaptured(boolean captured) { this.captured = captured; }

    void dropEdges() {
        edgesDropped = true;
        typedText = "";
        keyEvents = Collections.emptyList();
    }

    public boolean isCaptured() { return captured; }

    void setRawRead(boolean rawRead) { this.rawRead = rawRead; }

    // The keys that read released until they are, the raw reads excepted (InputManager.hideHeld)
    private final HeldBack heldBack = new HeldBack(KEYS);

    HeldBack heldBack() { return heldBack; }

    // Neither the press that hid them nor its repetitions reach a text field or the console
    void dropHeldBackEvents() {
        if (heldBack.isEmpty() || keyEvents.isEmpty())
            return;
        List<KeyEvent> kept = new ArrayList<>(keyEvents);
        kept.removeIf(event -> event.key() < KEYS && heldBack.hides(event.key()));
        keyEvents = Collections.unmodifiableList(kept);
    }

    private boolean isHeldBack(int keyID) { return !rawRead && heldBack.hides(keyID); }

    private boolean hidden() { return captured && !rawRead; }

    // What the game would see without capture: for the owner of the capture only
    public boolean getRawKeyState(int keyID) {
        if(keyID >= BEGIN_KEYS && keyID < KEYS) return state[keyID];
        return false;
    }

    // Whether the key goes down at this tick, whatever is hidden (DeviceUses)
    boolean rawKeyPressed(int key) { return state[key] && !oldState[key]; }

    public String getRawTypedText() { return typedText; }

    public List<KeyEvent> getRawKeyEvents() { return keyEvents; }

    // Press a key (GLFW_KEY_...) during a number of ticks (or Simulation.UNTIL_RELEASE) from the next tick
    public void simulateKey(int keyId, int ticks) {
        CheckKey(keyId);
        keySimulation.press(keyId, ticks);
    }

    public void simulateKeyRelease(int keyId) {
        CheckKey(keyId);
        keySimulation.release(keyId);
    }

    /** Releases every simulated key from the next tick, and drops the simulated text not seen yet. */
    public void simulateReleaseAll() {
        keySimulation.releaseAll();
        pendingSimulatedText.setLength(0);
    }

    // Text seen by getTypedText() at the next tick
    public void simulateText(String text) {
        pendingSimulatedText.append(text);
    }

    static void CheckKey(int keyId) {
        if (keyId < BEGIN_KEYS || keyId >= KEYS)
            throw new IllegalArgumentException("Key must be between " + BEGIN_KEYS + " and " + (KEYS - 1));
    }

    /**
     * The name of a key in a text (a command, a file): the end of its GLFW_KEY_ constant ("LEFT_SHIFT", "W"), a
     * position whatever the layout. The code itself for a code no constant names. {@link #keyLabel} is for the player.
     * @throws IllegalArgumentException for a code that is not one of a key
     */
    public static String keyName(int key) { return KeyNames.IdOf(key); }

    /**
     * The key of a name of {@link #keyName}, in any case, or of a code written as a number ("1" is the key of the
     * digit).
     * @throws IllegalArgumentException for an unknown name, or a number that is not the code of a key
     */
    public static int parseKey(String text) { return KeyNames.Parse(text); }

    /** Every name {@link #parseKey} accepts, in the order of the codes; unmodifiable. */
    public static List<String> keyNames() { return KeyNames.Ids(); }

    /**
     * The label of a key (GLFW_KEY_..., a physical position) in the layout of the system, in upper case: "Z" for
     * GLFW_KEY_W on an AZERTY keyboard. A key of the row of the digits is named by its digit, printed on it in every
     * layout ("1", not the "&amp;" an AZERTY one types without Shift). A key the layout does not name, and the keypad,
     * have a fixed English name ("Escape", "Left Shift", "Keypad 1"). For help texts and the binding screens; the
     * actions read positions. Main thread.
     */
    public String keyLabel(int key) {
        CheckKey(key);
        // Without window GLFW may not be started: no layout to ask
        return KeyNames.Label(key, windowInfo == null ? null : glfwGetKeyName(key, 0));
    }

    /*
     * A number that changes when the player changes the layout of the system, which GLFW does not tell: the letters are
     * compared when it is asked. The letters only: on Wayland, GLFW reports an error for a key without character (a
     * dead key), and a layout that keeps all of them in place changes few labels. Main thread, allocates nothing.
     */
    int layoutVersion() {
        if (layoutNames == null)
            return layoutVersion;
        boolean changed = false;
        for (int i = 0; i < layoutLetters.length; ++i) {
            int name = layoutNames.applyAsInt(GLFW_KEY_A + i);
            changed |= name != layoutLetters[i];
            layoutLetters[i] = name;
        }
        if (changed)
            ++layoutVersion;
        return layoutVersion;
    }

    // The four first bytes (UTF-8) of the name of a key, read where GLFW keeps it: glfwGetKeyName makes a String
    private static int NameBytes(int key) {
        long name = nglfwGetKeyName(key, 0);
        int bytes = 0;
        for (int i = 0; i < Integer.BYTES && name != MemoryUtil.NULL; ++i) {
            int next = MemoryUtil.memGetByte(name + i) & 0xFF;
            if (next == 0)
                break;
            bytes = bytes << 8 | next;
        }
        return bytes;
    }

    // The real key now (GLFW); never pressed when the real devices are ignored
    private boolean testState(int keyID){
        if (windowInfo == null || RealDevices.isIgnored())
            return false;
        return glfwGetKey(windowInfo.getWindowId(), keyID) == 1;
    }

    /**
     * Test if the key has just been pressed.
     *
     * @param keyID Key's ID.
     * @return boolean
     */
    public boolean keyPressed(int keyID){
        if (hidden() || edgesDropped)
            return false;

        return state[keyID] && !oldState[keyID] && !isHeldBack(keyID);
    }

    /**
     * Test if the key has just been released.
     *
     * @param keyID Key's ID.
     * @return boolean
     */
    public boolean keyReleased(int keyID){
        if (hidden() || edgesDropped)
            return false;

        return !state[keyID] && oldState[keyID] && !isHeldBack(keyID);
    }

    // A blocked keyboard (the window waits for a modal window) sees no key and no text
    private boolean blocked;

    public void setBlocked(boolean blocked) { this.blocked = blocked; }

    public boolean isBlocked() { return blocked; }

    // ---- Replay: the ticks of a recording in place of the keyboard ----

    // Null: the real keyboard
    private DeviceFrame replayed;
    // The real keys down when the replay ended, not heard until their release
    private final BitSet heldAtEnd = new BitSet();

    void replay(DeviceFrame frame) {
        // What the player holds at the end (the Escape that stopped it) is not pressed for the game
        if (frame == null && replayed != null) {
            incomingKeyEvents.clear();
            for (int key = BEGIN_KEYS; key < KEYS; ++key)
                heldAtEnd.set(key, testState(key));
        }
        replayed = frame;
    }

    private boolean isHeldAtEnd(int key) {
        if (heldAtEnd.isEmpty() || !heldAtEnd.get(key))
            return false;
        heldAtEnd.set(key, testState(key));
        return heldAtEnd.get(key);
    }

    void capture(DeviceFrame frame) {
        frame.keys.clear();
        for (int key = BEGIN_KEYS; key < KEYS; ++key) {
            if (state[key])
                frame.keys.set(key);
        }
        frame.text = typedText;
        frame.keyEvents = keyEvents;
    }

    // The real key now, a replay or not
    boolean isRealKeyDown(int key) { return testState(key); }

    private void updateReplayed() {
        // What the player types meanwhile, and what was simulated, is for nobody
        incomingText.setLength(0);
        incomingKeyEvents.clear();
        pendingSimulatedText.setLength(0);
        keySimulation.releaseAll();
        keySimulation.update();

        typedText = blocked ? "" : replayed.text;
        for (int key = BEGIN_KEYS; key < KEYS; ++key) {
            oldState[key] = state[key];
            state[key] = !blocked && replayed.keys.get(key);
            oldSimulated[key] = false;
        }
        heldBack.update(oldState);
        keyEvents = blocked ? Collections.emptyList() : replayed.keyEvents;
        dropHeldBackEvents();
    }

    // The keys of the tick that starts (InputManager.updateInputs)
    public void updateInputs(){
        edgesDropped = false;
        if (replayed != null) {
            updateReplayed();
            return;
        }

        // Text typed since the last updateInputs, then the simulated one
        incomingText.append(pendingSimulatedText);
        pendingSimulatedText.setLength(0);
        typedText = blocked ? "" : incomingText.toString();
        incomingText.setLength(0);

        keySimulation.update();
        ArrayList<KeyEvent> events = new ArrayList<>(incomingKeyEvents);
        incomingKeyEvents.clear();
        for(int key = BEGIN_KEYS; key < state.length; ++key){
            oldState[key] = state[key];
            boolean simulated = keySimulation.getState(key);
            state[key] = !blocked && ((testState(key) && !isHeldAtEnd(key)) || simulated);

            // A simulated key is typed like a real one
            if (simulated && !oldSimulated[key]) {
                int mods = simulatedMods();
                events.add(new KeyEvent(key, 0, mods, false, letterOf(key, 0, mods)));
            }
            oldSimulated[key] = simulated;
        }
        // Its repetitions
        if (!heldAtEnd.isEmpty())
            events.removeIf(event -> event.isRepeat() && heldAtEnd.get(event.key()));
        heldBack.update(oldState);

        keyEvents = blocked ? Collections.emptyList() : Collections.unmodifiableList(events);
        dropHeldBackEvents();
    }

    // Whether a key is held, or was typed since the previous tick, whatever the focus (InputManager.idleTime)
    boolean hasInput() {
        if (!typedText.isEmpty() || !keyEvents.isEmpty())
            return true;
        for (boolean held : state) {
            if (held)
                return true;
        }
        return false;
    }

    // Modifiers of a simulated key: the simulated or real modifier keys held
    private int simulatedMods() {
        int mods = 0;
        if (keySimulation.getState(GLFW_KEY_LEFT_CONTROL) || keySimulation.getState(GLFW_KEY_RIGHT_CONTROL)
                || testState(GLFW_KEY_LEFT_CONTROL) || testState(GLFW_KEY_RIGHT_CONTROL))
            mods |= GLFW_MOD_CONTROL;
        if (keySimulation.getState(GLFW_KEY_LEFT_SHIFT) || keySimulation.getState(GLFW_KEY_RIGHT_SHIFT)
                || testState(GLFW_KEY_LEFT_SHIFT) || testState(GLFW_KEY_RIGHT_SHIFT))
            mods |= GLFW_MOD_SHIFT;
        return mods;
    }
}