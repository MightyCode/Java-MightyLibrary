package io.github.mightycode.mightylib.graphics.gui;

import io.github.mightycode.mightylib.inputs.EInputState;
import io.github.mightycode.mightylib.inputs.IInputs;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.InputFocus;
import io.github.mightycode.mightylib.inputs.KeyRepeat;
import io.github.mightycode.mightylib.inputs.MenuActions;
import io.github.mightycode.mightylib.inputs.MouseManager;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_DOWN;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_TAB;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_UP;

/**
 * The elements of a screen of interface, one of them always selected as long as one is visible and enabled. The mouse
 * moving over an element (or over its {@link GUI#setHoverArea}) selects it and keeps it on leaving; the directions of
 * the keyboard or of a gamepad go to the nearest element that way, found by the rectangles, and Tab to the next one
 * added. The selected element takes a direction first (a slider). The actions are those of {@link MenuActions} unless
 * others are given.
 *
 * <p>The scene calls update once a tick, then display, and unload at its end. Main thread of the engine. Setters
 * return this group.
 */
public final class GUIGroup {
    private static final InputAction[] NO_ACTION = new InputAction[0];
    // In the order they are read; also the indices of their actions, their repeats and their imposed neighbors
    private static final EDirection[] DIRECTIONS = {EDirection.Down, EDirection.Up, EDirection.Right, EDirection.Left};

    // The neighbors of an element given by the code, by direction
    private static final class Links {
        final boolean[] imposed = new boolean[DIRECTIONS.length];
        // null while imposed: closed
        final GUI[] to = new GUI[DIRECTIONS.length];
    }

    private final InputFocus focus;
    private final Consumer<SoundData> sounds;
    private final List<GUI> elements = new ArrayList<>();
    private final List<GUI> elementsView = Collections.unmodifiableList(elements);
    private final List<ScrollArea> areas = new ArrayList<>();
    private final Map<GUI, Links> links = new IdentityHashMap<>();
    private GUI selected;
    // Its place among the elements: the next one takes it when it is removed
    private int selectedIndex = -1;
    // The column and the row the moves keep to: where the last choice made otherwise than along that axis was; NaN:
    // the middle of the selected element
    private float anchorX = Float.NaN, anchorY = Float.NaN;

    // Read by update: the inputs of the window or of a player, the mouse or null
    private IInputs inputs;
    private MouseManager mouse;

    private final InputAction[] directionActions
            = {MenuActions.DOWN, MenuActions.UP, MenuActions.RIGHT, MenuActions.LEFT};
    private final KeyRepeat[] repeats = {new KeyRepeat(), new KeyRepeat(), new KeyRepeat(), new KeyRepeat()};
    private InputAction backAction = MenuActions.BACK;
    private InputAction nextAction = MenuActions.NEXT, previousAction = MenuActions.PREVIOUS;
    private InputAction[] validateActions = {MenuActions.VALIDATE};
    private InputAction[] clickActions = {MenuActions.CLICK};
    // The validation actions then the clicks: those of the selected element while the mouse is on it
    private InputAction[] pointedActions;
    // null: each element keeps its own
    private EInputState trigger;
    private boolean loopsVertically = true, loopsHorizontally;

    private SoundData moveSound, validateSound;
    private Consumer<GUI> selectionListener;
    private Runnable backAnswer;
    // The selection the listener knows, from the first update
    private GUI reportedSelection;
    private boolean updated;
    private GUI activated;
    private boolean active = true;
    private boolean unloaded;
    // Held since before the group could read them (the press that opened the screen, the Enter that ended a typing):
    // nothing of them counts until their release
    private boolean staleValidation, staleClick, staleBack;

    private final GUITick tick = new GUITick();
    // Filled at a move, by index of the elements
    private float[] rects = new float[0];
    private boolean[] candidates = new boolean[0];
    private final GUINeighbors neighbors = new GUINeighbors();
    private final Vector4f rect = new Vector4f();
    private final Vector2f cursor = new Vector2f();

    /** A group that reads the inputs and the mouse of this window. */
    public GUIGroup(WindowContext context) {
        this(context.getInputManager(), context.getMouseManager(), context.getInputManager().focus(),
                sound -> context.getContext().engine().sound().playOnce(sound));
    }

    // For the tests: without window
    GUIGroup(IInputs inputs, MouseManager mouse, InputFocus focus, Consumer<SoundData> sounds) {
        this.inputs = inputs;
        this.mouse = mouse;
        this.focus = focus;
        this.sounds = sounds;
        joinActions();
    }

    // ---- Elements ----

    /**
     * Adds an element after the others and returns it; the first one that can be selected is. The group draws it and
     * unloads it from now on.
     * @throws IllegalArgumentException if it is already in a group, or drawn with another camera than the others (their
     * places could not be compared)
     */
    public <T extends GUI> T add(T element) {
        Objects.requireNonNull(element, "element");
        if (element.group() != null)
            throw new IllegalArgumentException("The element is already in a group");
        if (!elements.isEmpty() && elements.get(0).referenceCamera() != element.referenceCamera())
            throw new IllegalArgumentException("The elements of a group are drawn with the same camera");

        element.setGroup(this);
        if (trigger != null)
            element.setTrigger(trigger);
        elements.add(element);
        usableChanged();
        return element;
    }

    /**
     * A new area of this group, empty, whose content scrolls when it does not fit ({@link ScrollArea}): elements are
     * added to it instead of to the group, and stay elements of the group for everything else. Unloaded with it.
     */
    public ScrollArea scrollArea() {
        ScrollArea area = new ScrollArea(this);
        areas.add(area);
        return area;
    }

    /**
     * Takes the element out of the group, without unloading it: it belongs to the caller again. The selection goes to
     * the next one, else to the previous one. False if it is not in the group.
     */
    public boolean remove(GUI element) {
        int index = indexOf(element);
        if (index < 0)
            return false;

        elements.remove(index);
        element.setGroup(null);
        if (element.cell() != null)
            element.cell().area.forget(element.cell());
        element.interrupted();
        element.clearSelection();
        links.remove(element);
        for (Links others : links.values()) {
            for (int i = 0; i < DIRECTIONS.length; ++i) {
                if (others.to[i] == element) {
                    others.to[i] = null;
                    others.imposed[i] = false;
                }
            }
        }
        if (activated == element)
            activated = null;
        if (index < selectedIndex)
            --selectedIndex;
        usableChanged();
        return true;
    }

    /** The elements in the order they were added, the hidden ones too; unmodifiable. */
    public List<GUI> elements() {
        return elementsView;
    }

    // By identity: an element of the game can have its own equals
    private int indexOf(GUI element) {
        for (int i = 0; i < elements.size(); ++i) {
            if (elements.get(i) == element)
                return i;
        }
        return -1;
    }

    private int checkedIndexOf(GUI element) {
        int index = indexOf(element);
        if (index < 0)
            throw new IllegalArgumentException("The element is not in this group");
        return index;
    }

    // ---- Selection ----

    /** The selected element, null only when none is both visible and enabled. */
    public GUI selected() {
        return selected;
    }

    /**
     * Selects an element of this group, without the sound of a move; false if it is hidden or disabled (the selection
     * stays).
     * @throws IllegalArgumentException if it is not in the group
     */
    public boolean select(GUI element) {
        int index = checkedIndexOf(element);
        if (!element.isUsable())
            return false;

        setSelected(index);
        reveal();
        showSelection();
        return true;
    }

    /** The element validated by the last update, null for none. */
    public GUI activated() {
        return activated;
    }

    // Chosen otherwise than by a direction: the next moves start from its middle
    private void setSelected(int index) {
        selectedIndex = index;
        selected = index < 0 ? null : elements.get(index);
        anchorX = Float.NaN;
        anchorY = Float.NaN;
    }

    // Its scroll area follows the selection, unless the mouse made it: what is under it must not move
    private void reveal() {
        if (selected != null && selected.cell() != null)
            selected.cell().area.reveal(selected.cell());
    }

    // An area moved its elements: the row the moves keep to is no longer at the same height
    void scrolled() {
        anchorY = Float.NaN;
    }

    // An element came, left, or can or can't be selected anymore. The selected one gone: the next one, else the
    // previous one; none was selected: the first one that can be
    void usableChanged() {
        if (selected == null || selected.group() != this || !selected.isUsable()) {
            int from = Math.max(0, selectedIndex);
            int index = -1;
            for (int i = from; i < elements.size() && index < 0; ++i) {
                if (elements.get(i).isUsable())
                    index = i;
            }
            for (int i = Math.min(from, elements.size()) - 1; i >= 0 && index < 0; --i) {
                if (elements.get(i).isUsable())
                    index = i;
            }
            setSelected(index);
            reveal();
        }
        showSelection();
    }

    // The states of the elements after a change of the selection by the code, until the next update
    private void showSelection() {
        for (GUI element : elements)
            element.showSelected(active && element == selected);
    }

    /**
     * Imposes the element a direction (Left, Right, Up or Down) goes to from another one, whatever their places; null
     * closes the direction. One way only. An imposed neighbor that is hidden or disabled is left for the one found by
     * the places.
     * @throws IllegalArgumentException for an element out of the group, or another direction
     */
    public GUIGroup setNeighbor(GUI from, EDirection direction, GUI to) {
        checkedIndexOf(from);
        if (to != null)
            checkedIndexOf(to);

        int index = DirectionIndex(direction);
        Links ofElement = links.computeIfAbsent(from, key -> new Links());
        ofElement.imposed[index] = true;
        ofElement.to[index] = to;
        return this;
    }

    private static int DirectionIndex(EDirection direction) {
        for (int i = 0; i < DIRECTIONS.length; ++i) {
            if (DIRECTIONS[i] == direction)
                return i;
        }
        throw new IllegalArgumentException("A neighbor is at Left, Right, Up or Down, not " + direction);
    }

    /**
     * Whether a direction pressed at the end comes back from the other side: true for up and down, false for left and
     * right by default. A direction held stops at the end. Tab always goes round.
     */
    public GUIGroup setLooping(boolean vertical, boolean horizontal) {
        loopsVertically = vertical;
        loopsHorizontally = horizontal;
        return this;
    }

    /**
     * An inactive group reads no input and shows no element selected, but keeps its selection for its return: a
     * screen under another one. Active by default. What is held when it becomes active (the press that closed the
     * other screen) does nothing in it until its release.
     */
    public GUIGroup setActive(boolean active) {
        if (this.active == active)
            return this;

        this.active = active;
        resetRepeats();
        staleValidation = active && isHeld(validateActions);
        staleClick = active && isHeld(clickActions);
        staleBack = active && backAction != null && inputs.getState(backAction);
        if (!active) {
            activated = null;
            for (GUI element : elements) {
                element.interrupted();
                element.clearSelection();
            }
        }
        showSelection();
        return this;
    }

    public boolean isActive() {
        return active;
    }

    // ---- Inputs ----

    /**
     * The actions read instead of those of {@link MenuActions}, null for none: the four directions (held, they
     * repeat: setKeyRepeat), the one that validates the selected element wherever the mouse is, the one of onBack, and
     * those that go to the next and the previous element added (previous is read first). The clicks are given to
     * setClickActions.
     */
    public GUIGroup setupActions(InputAction up, InputAction down, InputAction left, InputAction right,
                                 InputAction validate, InputAction back, InputAction next, InputAction previous) {
        directionActions[DirectionIndex(EDirection.Up)] = up;
        directionActions[DirectionIndex(EDirection.Down)] = down;
        directionActions[DirectionIndex(EDirection.Left)] = left;
        directionActions[DirectionIndex(EDirection.Right)] = right;
        backAction = back;
        nextAction = next;
        previousAction = previous;
        validateActions = validate == null ? NO_ACTION : new InputAction[]{validate};
        joinActions();
        resetRepeats();
        return this;
    }

    // The menu of texts validates with several actions
    void setValidateActions(InputAction... actions) {
        validateActions = actions.clone();
        joinActions();
    }

    // The menu of texts gives its sides apart
    void setSideActions(InputAction left, InputAction right) {
        directionActions[DirectionIndex(EDirection.Left)] = left;
        directionActions[DirectionIndex(EDirection.Right)] = right;
        resetRepeats();
    }

    /** The actions (left click by default) that validate the element under the mouse, nothing beside the elements. */
    public GUIGroup setClickActions(InputAction... clicks) {
        clickActions = clicks.clone();
        joinActions();
        return this;
    }

    private void joinActions() {
        pointedActions = new InputAction[validateActions.length + clickActions.length];
        System.arraycopy(validateActions, 0, pointedActions, 0, validateActions.length);
        System.arraycopy(clickActions, 0, pointedActions, validateActions.length, clickActions.length);
    }

    /**
     * Moment of the input that validates, given to every element, those to come too: Pressed or Released. Each element
     * keeps its own (GUI.setTrigger) while the group is given none.
     */
    public GUIGroup setTrigger(EInputState trigger) {
        this.trigger = GUI.checkTrigger(trigger);
        for (GUI element : elements)
            element.setTrigger(trigger);
        return this;
    }

    /** Where the actions are read: the inputs of the window by default, or those of one player (IInputManager.player). */
    public GUIGroup setInputs(IInputs inputs) {
        this.inputs = Objects.requireNonNull(inputs, "inputs");
        resetRepeats();
        return this;
    }

    /**
     * The mouse that selects and clicks: the one of the window, by default, or null for a group without mouse. Never the
     * one of another window: each element looks at the mouse of its own.
     */
    public GUIGroup setMouse(MouseManager mouse) {
        this.mouse = mouse;
        return this;
    }

    /**
     * A direction held acts again: after the delay, then at each interval, in seconds; by default as the keyboard of
     * the system types ({@link KeyRepeat}).
     */
    public GUIGroup setKeyRepeat(float delay, float interval) {
        for (KeyRepeat repeat : repeats)
            repeat.setRepeat(delay, interval);
        return this;
    }

    // The menu of texts repeats its sides slower than its moves
    void setKeyRepeat(EDirection direction, float delay, float interval) {
        repeats[DirectionIndex(direction)].setRepeat(delay, interval);
    }

    private void resetRepeats() {
        for (KeyRepeat repeat : repeats)
            repeat.reset();
    }

    // ---- Sounds and listeners ----

    /**
     * The sound played when an action or the mouse moves the selection, null for none (the default). The group does not
     * load it: it belongs to a batch of the scene.
     */
    public GUIGroup setMoveSound(SoundData sound) {
        moveSound = sound;
        return this;
    }

    /** The sound played when an element is validated, null for none (the default); loaded by a batch of the scene. */
    public GUIGroup setValidateSound(SoundData sound) {
        validateSound = sound;
        return this;
    }

    /**
     * Told the selected element when it is no longer the same, whatever changed it (null when none can be selected): a
     * text of help, a vibration. Called at the end of update, before the validation; not for the element selected when
     * the group opens (selected()). One listener, null for none.
     */
    public GUIGroup onSelectionChanged(Consumer<GUI> listener) {
        selectionListener = listener;
        return this;
    }

    /**
     * What the back action does (close the screen), at the end of update: it can unload the group. Null for nothing,
     * the default.
     */
    public GUIGroup onBack(Runnable back) {
        backAnswer = back;
        return this;
    }

    // ---- Tick ----

    /**
     * Updates by the real duration of the last tick of the engine of the current thread
     * ({@link GameTime#RealDeltaTime()}): the interface works in a pause of the game.
     */
    public void update() {
        update(GameTime.RealDeltaTime());
    }

    /**
     * Reads the actions and the mouse, once a tick before display; a direction held repeats over this time, in
     * seconds. The validation comes last (GUI.validated): it can change the scene or unload the group.
     */
    public void update(float seconds) {
        activated = null;
        if (!updated) {
            reportedSelection = selected;
            updated = true;
        }
        if (!active)
            return;

        tick.setGroup(inputs, staleClick ? null : mouse, staleClick ? NO_ACTION : clickActions, seconds);

        // First the one that types: a click elsewhere takes the focus from it before another field takes it
        GUI typing = focusHolder();
        // Its typing was started by the code: the next one is found from it
        if (typing != null && typing != selected) {
            setSelected(indexOf(typing));
            reveal();
        }
        GUI before = selected;
        if (typing != null)
            leave(typing);
        if (!isStopped())
            moveByActions(seconds);
        if (isStopped())
            return;
        scrollByWheel();
        moveByMouse();
        boolean moved = selected != before;

        for (int i = 0; i < elements.size(); ++i) {
            GUI element = elements.get(i);
            // Not even under the mouse: only the selected element is shown so
            if (element == selected)
                element.forceSelect(true);
            else
                element.forceUnselect(true);
            element.refresh(inputs, element == selected ? readActions(element) : NO_ACTION);
        }
        if (selected != null && selected.isActivated()) {
            activated = selected;
            // Left out of view by the wheel: the player sees what they change. In view, it stays under the click
            if (!selected.isInView())
                reveal();
        }
        // After the reading: the tick of the release is still ignored
        staleValidation = staleValidation && isHeld(validateActions);
        staleClick = staleClick && isHeld(clickActions);

        // By index: an element can call the game, which can change the elements
        for (int i = 0; i < elements.size(); ++i) {
            GUI element = elements.get(i);
            if (element != typing && element.isUsable() && (element.isInView() || element.holdsMouse()))
                element.tick(tick.of(element));
            if (isStopped())
                return;
        }

        if (moved)
            play(moveSound);
        if (activated != null)
            play(validateSound);
        tellGame();
    }

    // Each answer of the game can unload the group or stop it: nothing of it is touched then, nor after the last one
    private void tellGame() {
        boolean changed = selected != reportedSelection;
        reportedSelection = selected;
        if (changed && selectionListener != null)
            selectionListener.accept(selected);
        if (isStopped())
            return;

        boolean back = backAction != null && !staleBack && inputs.inputPressed(backAction);
        staleBack = staleBack && backAction != null && inputs.getState(backAction);
        if (back && backAnswer != null)
            backAnswer.run();
        // Disabled or hidden meanwhile by an answer of the game: no longer validated
        if (isStopped() || activated == null || !activated.isUsable())
            return;

        activated.validated();
    }

    private boolean isStopped() {
        return unloaded || !active;
    }

    private boolean isHeld(InputAction[] actions) {
        for (InputAction action : actions) {
            if (inputs.getState(action))
                return true;
        }
        return false;
    }

    // What validates the selected element at this tick
    private InputAction[] readActions(GUI element) {
        boolean pointed = tick.isPointed(element);
        if (staleValidation)
            return pointed ? clickActions : NO_ACTION;
        return pointed ? pointedActions : validateActions;
    }

    // The element that holds the focus of the inputs of the window or waits for it, null for none
    private GUI focusHolder() {
        if (focus == null || !focus.isHeld())
            return null;

        GUI holder = null;
        for (int i = 0; i < elements.size(); ++i) {
            GUI element = elements.get(i);
            if (element.isUsable() && focus.isRequested(element) && (holder == null || focus.isCurrent(element)))
                holder = element;
        }
        if (!focus.isCurrent(holder))
            return holder;

        // A typing started by the code during another one ends it: the focus must not come back to it later
        for (int i = 0; i < elements.size(); ++i) {
            if (elements.get(i) != holder)
                focus.release(elements.get(i));
        }
        return holder;
    }

    // The typing of a field: the key that ends it is hidden from the actions, so it moves the selection here
    private void leave(GUI typing) {
        typing.tick(tick.of(typing));
        if (!(typing instanceof TextField) || typing != selected)
            return;

        TextField field = (TextField) typing;
        switch (field.getLeftWith()) {
            case GLFW_KEY_UP:
                move(DirectionIndex(EDirection.Up), true);
                break;
            case GLFW_KEY_DOWN:
                move(DirectionIndex(EDirection.Down), true);
                break;
            case GLFW_KEY_TAB:
                moveInOrder(field.isLeftBackward() ? -1 : 1);
                break;
            case GLFW_KEY_ENTER:
            case GLFW_KEY_KP_ENTER:
                // Its release must not start the typing again (setTrigger)
                staleValidation = true;
                break;
            default:
                // Escape, a click elsewhere, or still typing: the field stays selected
                break;
        }
    }

    private void moveByActions(float seconds) {
        // During a drag, a single element answers
        if (isMouseHeld()) {
            resetRepeats();
            return;
        }

        for (int i = 0; i < DIRECTIONS.length; ++i) {
            InputAction action = directionActions[i];
            if (action == null)
                continue;

            boolean pressed = inputs.inputPressed(action);
            for (int steps = repeats[i].update(pressed, inputs.getState(action), seconds); steps > 0; --steps) {
                move(i, pressed);
                if (isStopped())
                    return;
                pressed = false;
            }
        }

        // Shift and Tab press both
        if (previousAction != null && inputs.inputPressed(previousAction))
            moveInOrder(-1);
        else if (nextAction != null && inputs.inputPressed(nextAction))
            moveInOrder(1);
    }

    // One step in a direction, the first one of a press or a repeated one, which does not go round
    private void move(int direction, boolean first) {
        // Left out of view by the wheel: what is around it is found from where it comes back
        reveal();
        if (selected == null || selected.navigate(DIRECTIONS[direction]))
            return;
        // The element can have called the game
        if (isStopped() || selected == null)
            return;

        Links imposed = links.get(selected);
        if (imposed != null && imposed.imposed[direction]) {
            GUI to = imposed.to[direction];
            if (to == null)
                return;
            if (to.isUsable()) {
                setSelected(indexOf(to));
                reveal();
                return;
            }
        }

        readRects();
        boolean vertical = GUINeighbors.IsVertical(DIRECTIONS[direction]);
        float anchor = vertical ? anchorX : anchorY;
        if (Float.isNaN(anchor))
            anchor = middle(selectedIndex, vertical ? 0 : 1);
        int target = neighbor(DIRECTIONS[direction], anchor,
                first && (vertical ? loopsVertically : loopsHorizontally));
        if (target < 0)
            return;

        setSelected(target);
        if (vertical)
            anchorX = anchor;
        else
            anchorY = anchor;
        reveal();
    }

    // The rectangles of all the lines of an area are read, those out of view too, over what is above and below it: up
    // and down go to its end first, and what is out of it only sees the lines shown
    private int neighbor(EDirection direction, float anchor, boolean loops) {
        int count = elements.size();
        ScrollArea area = GUINeighbors.IsVertical(direction) && selected.cell() != null ? selected.cell().area : null;
        if (area != null) {
            readCandidates(area, null);
            int inside = neighbors.nearest(rects, candidates, count, selectedIndex, direction, anchor);
            if (inside >= 0)
                return inside;
        }

        readCandidates(null, area);
        int target = neighbors.nearest(rects, candidates, count, selectedIndex, direction, anchor);
        if (target >= 0 || !loops)
            return target;

        readCandidates(null, null);
        target = neighbors.opposite(rects, candidates, count, selectedIndex, direction, anchor);
        if (area == null || (target >= 0 && !IsIn(elements.get(target), area)))
            return target;
        // The area is what is at the other side: its real end, not the one of the lines shown
        readCandidates(area, null);
        return neighbors.opposite(rects, candidates, count, selectedIndex, direction, anchor);
    }

    private static boolean IsIn(GUI element, ScrollArea area) {
        return element.cell() != null && element.cell().area == area;
    }

    // Every element of the area only; without it (null), what is in view, but in the area excepted (null for none)
    private void readCandidates(ScrollArea only, ScrollArea excepted) {
        for (int i = 0; i < elements.size(); ++i) {
            GUI element = elements.get(i);
            boolean candidate = only != null ? IsIn(element, only)
                    : element.isInView() && (excepted == null || !IsIn(element, excepted));
            candidates[i] = candidate && element.isUsable();
        }
    }

    private void readRects() {
        int count = elements.size();
        if (candidates.length < count) {
            candidates = new boolean[count];
            rects = new float[4 * count];
        }
        for (int i = 0; i < count; ++i) {
            GUI element = elements.get(i);
            element.bounds(rect);
            rects[4 * i] = rect.x;
            rects[4 * i + 1] = rect.y;
            rects[4 * i + 2] = rect.z;
            rects[4 * i + 3] = rect.w;
        }
    }

    private float middle(int index, int axis) {
        return (rects[4 * index + axis] + rects[4 * index + axis + 2]) * 0.5f;
    }

    // To the next element added that can be selected (1) or the previous one (-1), round the ends
    private void moveInOrder(int step) {
        int count = elements.size();
        for (int i = 1; i < count && selected != null; ++i) {
            int index = Math.floorMod(selectedIndex + i * step, count);
            if (elements.get(index).isUsable()) {
                setSelected(index);
                reveal();
                return;
            }
        }
    }

    // An element follows the mouse
    private boolean isMouseHeld() {
        if (mouse == null)
            return false;
        for (int i = 0; i < elements.size(); ++i) {
            if (elements.get(i).isUsable() && elements.get(i).holdsMouse())
                return true;
        }
        return false;
    }

    // The area under the mouse, except during a drag or over an element that scrolls by itself
    private void scrollByWheel() {
        if (mouse == null || areas.isEmpty() || isMouseHeld())
            return;
        for (int i = 0; i < elements.size(); ++i) {
            GUI element = elements.get(i);
            if (element.takesWheel() && element.isVisible() && element.isInView() && element.GUIMouseSelected())
                return;
        }
        for (int i = 0; i < areas.size(); ++i)
            areas.get(i).scrollByWheel(mouse);
    }

    // Beside the elements, where one of them is also selected from. It is not under the mouse: the click is not for it
    private void selectByHoverArea(boolean moved) {
        for (int i = elements.size() - 1; i >= 0; --i) {
            GUI element = elements.get(i);
            if (element.isUsable() && element.isInView() && element.isInHoverArea(mouse, cursor)) {
                if (element != selected && (moved || isClicked(element)))
                    setSelected(i);
                return;
            }
        }
    }

    // The mouse moving over an element, or a click on it, selects it
    private void moveByMouse() {
        if (mouse == null || staleClick)
            return;
        if (isMouseHeld()) {
            tick.setPointed(null, true);
            return;
        }

        boolean moved = mouse.posX() != mouse.oldPosX() || mouse.posY() != mouse.oldPosY();
        // At rest, the mouse leaves the selection to the keyboard
        if (!moved && !isClicking())
            return;

        // The last one is drawn over the others
        GUI under = null;
        int index = elements.size();
        while (under == null && --index >= 0) {
            GUI element = elements.get(index);
            if (element.isVisible() && element.isInView() && element.GUIMouseSelected())
                under = element;
        }
        if (under == null) {
            selectByHoverArea(moved);
            return;
        }
        if (!under.isUsable())
            return;
        if (under != selected && (moved || isClicked(under)))
            setSelected(index);
        tick.setPointed(under, false);
    }

    // A click goes down, is held or ends at this tick
    private boolean isClicking() {
        for (InputAction click : clickActions) {
            if (inputs.getState(click) || inputs.inputPressed(click) || inputs.inputReleased(click))
                return true;
        }
        return false;
    }

    private boolean isClicked(GUI element) {
        for (InputAction click : clickActions) {
            if (inputs.inputPressed(click) || inputs.isInput(click, element.getTrigger()))
                return true;
        }
        return false;
    }

    private void play(SoundData sound) {
        if (sound != null)
            sounds.accept(sound);
    }

    /** Draws the visible elements, in the order they were added, then the bars of the scroll areas. */
    public void display() {
        for (int i = 0; i < elements.size(); ++i) {
            if (elements.get(i).isVisible() && elements.get(i).isInView())
                elements.get(i).display();
        }
        for (int i = 0; i < areas.size(); ++i)
            areas.get(i).display();
    }

    /** Unloads its elements; the styles and the sounds stay (their owner unloads them). */
    public void unload() {
        unloaded = true;
        for (GUI element : elements)
            element.unload();
        for (ScrollArea area : areas)
            area.unload();
    }
}
