package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.internal.InputSimulation;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.WindowInfo;
import io.github.mightycode.mightylib.main.internal.MainAccess;
import org.joml.Vector2f;
import org.lwjgl.glfw.GLFWScrollCallback;

import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Objects;
import java.util.Set;

import static org.lwjgl.glfw.GLFW.*;

/**
 * This class is the mouse manager.
 *
 * @author MightyCode
 * @version 1.0
 */
public class MouseManager {

    private final WindowInfo windowInfo;
    // The engine of the window (the manager is created by its context manager): activated around the GLFW callbacks,
    // whichever engine reads the events of the process
    private final Engine engine = Engine.currentOrNull();

    public static final int MOUSE_BUTTONS = GLFW_MOUSE_BUTTON_LAST + 1;
    private final boolean[] state = new boolean[MOUSE_BUTTONS];
    private final boolean[] oldState = new boolean[MOUSE_BUTTONS];

    private final Vector2f pos;
    // In window pixels, simulation included (getRawPos)
    private final Vector2f windowPos = new Vector2f();
    private final double[] cursorX = new double[1];
    private final double[] cursorY = new double[1];
    private final Vector2f oldPos;

    private final Vector2f relativePos;
    // The cursor is on the image of the virtual scene (isInView)
    private boolean inView = true;

    // What the game asked for (setCursor), then those it is shown for whatever the game asked, by identity
    private boolean displayCursor = true;
    private final Set<Object> cursorOwners = Collections.newSetFromMap(new IdentityHashMap<>());
    private boolean cursorShown = true;

    private final Vector2f mouseScroll;

    // Simulated mouse (commands, scripts), applied at the next updateInputs like real inputs
    private final InputSimulation buttonSimulation;
    // Window pixels, origin at the top left
    private Vector2f pendingSimulatedCursor;
    // Kept until the real cursor moves
    private Vector2f simulatedCursor;
    private double lastRealCursorX, lastRealCursorY;
    private final Vector2f pendingScroll;
    // Real scroll events read since the last updateInputs (the events are read at the end of a frame)
    private final Vector2f realScroll = new Vector2f();

    // Cursor movement in window pixels
    private final Vector2f delta = new Vector2f();
    private float lastWindowX = Float.NaN, lastWindowY = Float.NaN;
    private boolean lastWindowSimulated;
    // The cursor is not where it was at the previous tick, a jump between the real and the simulated one included
    private boolean moved;

    /** For the tests only : a mouse without window, whose positions a subclass provides. */
    protected MouseManager() {
        windowInfo = null;
        pos = new Vector2f(0);
        oldPos = new Vector2f(0);
        relativePos = new Vector2f(0);
        mouseScroll = new Vector2f();
        buttonSimulation = new InputSimulation();
        pendingScroll = new Vector2f();
    }

    /**
     * Mouse manager class.
     * Instance the class
     */
    public MouseManager(WindowInfo windowInfo){
        pos = new Vector2f(0);
        oldPos = new Vector2f(0);
        relativePos = new Vector2f(0);

        this.windowInfo = windowInfo;

        Arrays.fill(state, false);
        Arrays.fill(oldState, false);

        mouseScroll = new Vector2f();
        buttonSimulation = new InputSimulation();
        pendingScroll = new Vector2f();
        lastRealCursorX = Double.NaN;
        lastRealCursorY = Double.NaN;

        // Freed with the window (Window.destroyWindow)
        glfwSetScrollCallback(windowInfo.getWindowId(), new GLFWScrollCallback() {
            @Override
            public void invoke(final long window, final double xOffset, final double yOffset) {
                MainAccess.engine().runActivated(engine, () -> {
                    if (RealDevices.isIgnored())
                        return;
                    addRealScroll(xOffset, yOffset);
                });
            }
        });

        mouseUpdate();
        updateInputs();
    }

    public boolean getButton(int buttonId){
        if(!captured && buttonId >= 0 && buttonId < MOUSE_BUTTONS){
            return state[buttonId] && !isHeldBack(buttonId);
        }
        return false;
    }

    // The button now: the real one (GLFW) or a simulated one (simulateButton), hidden by the capture
    public boolean getState(int buttonId){
        // The one of the tick, whose release is told: the real one may be released since
        if (heldBack.isNoting())
            return heldBack.note(buttonId, getRawButton(buttonId));
        if (captured || !isButton(buttonId) || isHeldBack(buttonId))
            return false;
        return replayed != null ? state[buttonId] : realButton(buttonId) || buttonSimulation.getState(buttonId);
    }

    // The button of the real mouse now (GLFW), whatever the capture; never pressed when the real devices are ignored
    protected boolean realButton(int buttonId) {
        if (RealDevices.isIgnored())
            return false;
        return glfwGetMouseButton(windowInfo.getWindowId(), buttonId) == GLFW_PRESS;
    }

    // The position of the real cursor now (GLFW), in window pixels; still at 0, 0 when the real devices are ignored
    protected void realCursor(double[] x, double[] y) {
        if (RealDevices.isIgnored()) {
            x[0] = 0;
            y[0] = 0;
            return;
        }
        glfwGetCursorPos(windowInfo.getWindowId(), x, y);
    }

    public boolean buttonPressed(int buttonID){
        return !captured && !edgesDropped && state[buttonID] && !oldState[buttonID] && !isHeldBack(buttonID);
    }

    public boolean buttonReleased(int buttonID){
        return !captured && !edgesDropped && !state[buttonID] && oldState[buttonID] && !isHeldBack(buttonID);
    }

    // ---- Focus (IInputManager.focus()): an owner (the console, a text field) owns the mouse, the game sees no
    // button, no scroll, no movement and a cursor out of the window ----
    private static final float NOWHERE = -1_000_000f;
    private boolean captured;
    // The focus changed during this tick: its presses, releases and scroll are for nobody (until the next updateInputs)
    private boolean edgesDropped;

    void setCaptured(boolean captured) { this.captured = captured; }

    // The buttons that read released until they are, the raw reads and the engine actions excepted
    // (InputManager.hideHeld)
    private final HeldBack heldBack = new HeldBack(MOUSE_BUTTONS);
    private boolean rawRead;

    HeldBack heldBack() { return heldBack; }

    void setRawRead(boolean rawRead) { this.rawRead = rawRead; }

    private boolean isHeldBack(int buttonId) { return !rawRead && heldBack.hides(buttonId); }

    void dropEdges() {
        edgesDropped = true;
        mouseScroll.set(0);
    }

    public boolean isCaptured() { return captured; }

    // ---- Raw reads, whatever the capture, simulation included: for the owner of the capture only (the console) ----

    // Scroll of the tick
    public Vector2f getRawMouseScroll() { return new Vector2f(mouseScroll); }

    // Position of the cursor in window pixels (origin at the top left, like simulateMove), not the virtual one
    public Vector2f getRawPos() { return new Vector2f(windowPos); }

    // Position of the cursor in virtual coordinates (pos() without the capture): to place it in the GUI of the owner
    public Vector2f getRawVirtualPos() { return new Vector2f(pos); }

    public boolean getRawButton(int buttonId) {
        return isButton(buttonId) && state[buttonId];
    }

    public boolean rawButtonPressed(int buttonId) {
        return !edgesDropped && isButton(buttonId) && state[buttonId] && !oldState[buttonId];
    }

    public boolean rawButtonReleased(int buttonId) {
        return !edgesDropped && isButton(buttonId) && !state[buttonId] && oldState[buttonId];
    }

    private static boolean isButton(int buttonId) {
        return buttonId >= 0 && buttonId < MOUSE_BUTTONS;
    }

    public void mouseUpdate(){
        realCursor(cursorX, cursorY);
        double realX = cursorX[0];
        double realY = cursorY[0];

        if (pendingSimulatedCursor != null) {
            simulatedCursor = pendingSimulatedCursor;
            pendingSimulatedCursor = null;
        } else if (simulatedCursor != null && (realX != lastRealCursorX || realY != lastRealCursorY)) {
            // The real cursor moved: it takes over again
            simulatedCursor = null;
        }
        lastRealCursorX = realX;
        lastRealCursorY = realY;

        boolean simulated = simulatedCursor != null;
        float windowX = simulated ? simulatedCursor.x : (float) realX;
        float windowY = simulated ? simulatedCursor.y : (float) realY;

        moved = !Float.isNaN(lastWindowX) && (windowX != lastWindowX || windowY != lastWindowY);
        // No movement when the source changes (real / simulated) : it would be a jump
        if (!Float.isNaN(lastWindowX) && simulated == lastWindowSimulated)
            delta.set(windowX - lastWindowX, windowY - lastWindowY);
        else
            delta.set(0);
        lastWindowX = windowX;
        lastWindowY = windowY;
        lastWindowSimulated = simulated;

        windowPos.set(windowX, windowY);
        toVirtual(windowX, windowY, pos);
    }

    /**
     * Movement of the cursor during the last tick in window pixels (y positive downward), independent of the
     * virtual size : for a camera look. Unbounded when the cursor is disabled (setCursor(false)).
     */
    public float deltaX() { return captured ? 0 : delta.x; }
    public float deltaY() { return captured ? 0 : delta.y; }

    // Window pixels (origin at the top left) to the virtual coordinates given by pos(), by the image rectangle of the
    // window (the one the final pass draws): unbounded on the borders
    private void toVirtual(float x, float y, Vector2f result) {
        // A mouse without window (tests): the same, always on the image
        if (windowInfo == null) {
            result.set(x, y);
            inView = true;
            return;
        }

        windowInfo.windowToVirtual(x, y, result);
        inView = windowInfo.isOnImage(x, y);
    }

    /**
     * True when the cursor is on the image of the virtual scene, false on the borders around it (pos() is then
     * negative or beyond the virtual size) and when the mouse is captured: a click on the borders stays a click.
     */
    public boolean isInView() { return !captured && !blocked && inView; }

    // isInView whatever the capture: for the owner of the capture only (the console)
    public boolean isRawInView() { return !blocked && inView; }

    /**
     * Move the cursor from the next tick, in window pixels (origin at the top left, like screenshots).
     * The position is kept until the real cursor moves.
     */
    public void simulateMove(float windowX, float windowY) {
        pendingSimulatedCursor = new Vector2f(windowX, windowY);
    }

    public boolean isCursorSimulated() {
        return simulatedCursor != null;
    }

    // Press a button during a number of ticks (or Simulation.UNTIL_RELEASE) from the next tick
    public void simulateButton(int buttonId, int ticks) {
        checkButton(buttonId);
        buttonSimulation.press(buttonId, ticks);
    }

    public void simulateButtonRelease(int buttonId) {
        checkButton(buttonId);
        buttonSimulation.release(buttonId);
    }

    /**
     * Releases every simulated button from the next tick, and drops the simulated scroll not seen yet. The simulated
     * cursor stays where it is, until the real cursor moves or another position is simulated.
     */
    public void simulateReleaseAll() {
        buttonSimulation.releaseAll();
        pendingScroll.set(0, 0);
    }

    // A real scroll event (GLFW callback), seen by the next tick; several can come between two ticks
    void addRealScroll(double x, double y) {
        realScroll.add((float) x, (float) y);
    }

    // Scroll seen by the next tick (positive y : up)
    public void simulateScroll(float x, float y) {
        pendingScroll.add(x, y);
    }

    private void checkButton(int buttonId) {
        if (buttonId < 0 || buttonId >= MOUSE_BUTTONS)
            throw new IllegalArgumentException("Mouse button must be between 0 and " + (MOUSE_BUTTONS - 1));
    }

    public float posX(){
        return captured ? NOWHERE : pos.x;
    }
    public float posY(){
        return captured ? NOWHERE : pos.y;
    }

    public Vector2f pos(){return new Vector2f(posX(), posY());}

    public float oldPosX() { return captured ? NOWHERE : oldPos.x;}
    public float oldPosY() { return captured ? NOWHERE : oldPos.y;}

    public Vector2f oldPos() { return new Vector2f(oldPosX(), oldPosY());}

    // A blocked mouse (the window waits for a modal window) has no button, no scroll and its cursor is nowhere
    private boolean blocked;

    public void setBlocked(boolean blocked) { this.blocked = blocked; }

    public boolean isBlocked() { return blocked; }

    // ---- Replay: the ticks of a recording in place of the mouse ----

    // Null: the real mouse
    private DeviceFrame replayed;

    void replay(DeviceFrame frame) {
        // The real cursor is elsewhere: neither a movement nor the end of a simulated one
        if (frame == null && replayed != null)
            lastWindowX = Float.NaN;
        replayed = frame;
    }

    void capture(DeviceFrame frame) {
        frame.windowX = windowPos.x;
        frame.windowY = windowPos.y;
        frame.virtualX = pos.x;
        frame.virtualY = pos.y;
        frame.deltaX = delta.x;
        frame.deltaY = delta.y;
        frame.moved = moved;
        frame.inView = inView;
        frame.scrollX = mouseScroll.x;
        frame.scrollY = mouseScroll.y;
        int held = 0;
        for (int button = 0; button < MOUSE_BUTTONS; ++button)
            held |= state[button] ? 1 << button : 0;
        frame.buttons = held;
    }

    private void updateReplayed() {
        realScroll.set(0);
        pendingScroll.set(0);
        pendingSimulatedCursor = null;
        simulatedCursor = null;
        buttonSimulation.releaseAll();
        buttonSimulation.update();

        windowPos.set(replayed.windowX, replayed.windowY);
        pos.set(replayed.virtualX, replayed.virtualY);
        delta.set(replayed.deltaX, replayed.deltaY);
        moved = replayed.moved;
        inView = replayed.inView;
        mouseScroll.set(replayed.scrollX, replayed.scrollY);
        if (blocked) {
            pos.set(-1_000_000f);
            delta.set(0);
            mouseScroll.set(0);
        }
        updateRelativePos();
        for (int button = 0; button < MOUSE_BUTTONS; ++button) {
            oldState[button] = state[button];
            state[button] = !blocked && (replayed.buttons & 1 << button) != 0;
        }
        heldBack.update(oldState);
    }

    private void updateRelativePos() {
        if (windowInfo != null) {
            relativePos.x = pos.x / windowInfo.getSizeRef().x;
            relativePos.y = pos.y / windowInfo.getSizeRef().y;
        }
    }

    /**
     * Computes the buttons, the position and the scroll of the tick that starts, from the events read since the
     * previous one and the simulated inputs. Called by the input manager of the window at the start of each tick; an
     * override calls super.updateInputs().
     */
    public void updateInputs(){
        edgesDropped = false;
        oldPos.set(pos);
        if (replayed != null) {
            updateReplayed();
            return;
        }

        mouseUpdate();
        if (blocked) {
            pos.set(-1_000_000f);
            delta.set(0);
        }

        updateRelativePos();

        buttonSimulation.update();
        for(int key = 0; key < state.length; ++key){
            oldState[key] = state[key];
            // Whatever the capture (the reads hide it): the owner of the capture reads it, and a button held when
            // the capture ends is not pressed again
            state[key] = !blocked && (realButton(key) || buttonSimulation.getState(key));
        }
        heldBack.update(oldState);

        // The real scroll read since the previous tick, then the simulated one
        if (blocked)
            mouseScroll.set(0);
        else
            mouseScroll.set(realScroll).add(pendingScroll);
        realScroll.set(0);
        pendingScroll.set(0);
    }

    // Whether a button is held, or the cursor or the wheel moved, whatever the focus (InputManager.idleTime)
    boolean hasInput() {
        if (blocked)
            return false;
        if (moved || mouseScroll.x != 0 || mouseScroll.y != 0)
            return true;
        for (boolean held : state) {
            if (held)
                return true;
        }
        return false;
    }

    public void invertCursorState(){
        setCursor(!displayCursor);
    }

    /**
     * Whether the game shows the cursor (the default), or hides it and keeps it in the window. Hidden, it is still
     * shown while someone asks for it ({@link #requestCursor}).
     */
    public void setCursor(boolean state){
        this.displayCursor = state;
        applyCursor();
    }

    /**
     * Shows the cursor for this owner (any object) until {@link #releaseCursor}, whatever the game asked by
     * {@link #setCursor}: a menu over a game that hides it. Asking twice is asking once.
     */
    public void requestCursor(Object owner) {
        if (cursorOwners.add(Objects.requireNonNull(owner, "owner")))
            applyCursor();
    }

    /** The owner no longer needs the cursor: once nobody does, it is as {@link #setCursor} says. */
    public void releaseCursor(Object owner) {
        if (cursorOwners.remove(owner))
            applyCursor();
    }

    /** Whether the cursor is shown now, for the game or for an owner ({@link #requestCursor}). */
    public boolean isCursorShown() { return cursorShown; }

    private void applyCursor() {
        boolean shown = displayCursor || !cursorOwners.isEmpty();
        if (shown == cursorShown)
            return;

        cursorShown = shown;
        // Without capture (tests run next to the work of the user) : the cursor stays free, the state is kept
        if (windowInfo != null)
            glfwSetInputMode(windowInfo.getWindowId(), GLFW_CURSOR,
                    shown || NO_CAPTURE ? GLFW_CURSOR_NORMAL : GLFW_CURSOR_DISABLED);
        placeRealCursor();
    }

    // GLFW puts the cursor it shows back where it was hidden: neither a movement of the player, which would choose the
    // element of a menu under it, nor the end of a simulated one
    private void placeRealCursor() {
        if (replayed != null)
            return;

        realCursor(cursorX, cursorY);
        lastRealCursorX = cursorX[0];
        lastRealCursorY = cursorY[0];
        if (simulatedCursor != null)
            return;

        lastWindowX = (float) lastRealCursorX;
        lastWindowY = (float) lastRealCursorY;
        windowPos.set(lastWindowX, lastWindowY);
        toVirtual(lastWindowX, lastWindowY, pos);
        oldPos.set(pos);
    }

    // -Dmightylib.input.noCursorCapture=true : setCursor(false) never captures nor hides the cursor (scenario.py)
    public static final String NO_CAPTURE_PROPERTY = "mightylib.input.noCursorCapture";
    private static final boolean NO_CAPTURE = Boolean.getBoolean(NO_CAPTURE_PROPERTY);

    // True when the cursor is never captured (NO_CAPTURE_PROPERTY)
    public static boolean isCaptureDisabled() { return NO_CAPTURE; }

    /** What the game asked by {@link #setCursor}; see {@link #isCursorShown} for the cursor the player sees. */
    public boolean getCursorState(){
        return displayCursor;
    }

    public Vector2f getMouseScroll() { return getMouseScroll(new Vector2f()); }

    /** {@link #getMouseScroll()} written in a vector of the caller, returned: no allocation. */
    public Vector2f getMouseScroll(Vector2f destination) {
        return captured ? destination.set(0) : destination.set(mouseScroll);
    }
}