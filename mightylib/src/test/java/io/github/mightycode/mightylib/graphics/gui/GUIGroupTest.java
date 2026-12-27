package io.github.mightycode.mightylib.graphics.gui;

import io.github.mightycode.mightylib.inputs.EInputState;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.InputFocus;
import io.github.mightycode.mightylib.inputs.MenuActions;
import io.github.mightycode.mightylib.main.WindowInfoTestAccess;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The selection of GUIGroup and the elements it drives, without window nor GL
class GUIGroupTest {
    private static final InputAction OTHER_DOWN = InputAction.of("test_gui_group:down");
    private static final SoundData MOVE = new SoundData("move", "move.wav");
    private static final SoundData VALIDATE = new SoundData("validate", "validate.wav");

    private final FakeActions actions = new FakeActions(MenuActions.UP, MenuActions.DOWN, MenuActions.LEFT,
            MenuActions.RIGHT, MenuActions.VALIDATE, MenuActions.BACK, MenuActions.NEXT, MenuActions.PREVIOUS,
            MenuActions.CLICK, OTHER_DOWN);
    private final List<SoundData> played = new ArrayList<>();
    private final List<String> log = new ArrayList<>();
    private final GUIGroup group = newGroup();

    private GUIGroup newGroup() {
        return new GUIGroup(actions.inputs, actions.mouse, actions.inputs.focus(), played::add)
                .setMoveSound(MOVE).setValidateSound(VALIDATE).setKeyRepeat(0.5f, 0.1f);
    }

    private final class Element extends GUI {
        final String name;
        final float x, y, width, height;
        EDirection taken;
        boolean holding;
        Runnable onValidated, onTick;
        int displayed;

        Element(String name, float x, float y, float width, float height) {
            this(name, x, y, width, height, null);
        }

        Element(String name, float x, float y, float width, float height, Camera2D camera) {
            super(camera);
            this.name = name;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
        }

        @Override
        public boolean GUIMouseSelected() {
            return Button.Contains(x, y, width, height, actions.mouse.posX(), actions.mouse.posY());
        }

        @Override
        public void bounds(Vector4f destination) {
            destination.set(x, y, x + width, y + height);
        }

        @Override
        public boolean navigate(EDirection direction) {
            if (direction != taken)
                return false;
            log.add(name + " " + direction);
            return true;
        }

        @Override
        public void tick(GUITick tick) {
            if (tick.isClicked())
                log.add(name + " clicked");
            if (onTick != null)
                onTick.run();
        }

        @Override
        public boolean holdsMouse() {
            return holding;
        }

        @Override
        public void interrupted() {
            log.add(name + " interrupted");
        }

        @Override
        public void validated() {
            log.add(name + " validated");
            if (onValidated != null)
                onValidated.run();
        }

        @Override
        public void display() {
            ++displayed;
        }

        @Override
        public void unload() {
            log.add(name + " unloaded");
        }

        @Override
        public String toString() {
            return name;
        }
    }

    // An element of 100 x 20 in a grid of cells of 120 x 30
    private Element cell(GUIGroup group, int column, int row) {
        return group.add(new Element(column + "," + row, 120 * column, 30 * row, 100, 20));
    }

    private Element cell(int column, int row) {
        return cell(group, column, row);
    }

    private void tick(GUIGroup... groups) {
        for (GUIGroup each : groups)
            each.update(0);
        actions.endTick();
    }

    private void tick() {
        tick(group);
    }

    private void press(InputAction action) {
        actions.key(action).down();
        tick();
        actions.key(action).up();
        tick();
    }

    private void pointAt(Element element) {
        actions.mouse.move(element.x + element.width / 2, element.y + element.height / 2);
    }

    private void assertSelected(Element element) {
        assertSame(element, group.selected());
        for (GUI other : group.elements()) {
            if (other.isEnabled())
                assertEquals(other == element, other.state() != EGUIState.NORMAL, other + " shown selected");
        }
    }

    // ---- The selection ----

    @Test
    void theFirstElementIsSelectedAtOnce() {
        tick();
        assertNull(group.selected());
        press(MenuActions.DOWN);
        press(MenuActions.NEXT);
        press(MenuActions.VALIDATE);
        assertNull(group.activated(), "an empty group");

        Element first = cell(0, 0);
        assertSelected(first);
        Element second = cell(0, 1);
        assertSelected(first);
        assertEquals(List.of(first, second), group.elements());
        assertThrows(UnsupportedOperationException.class, () -> group.elements().clear());
        assertEquals(List.of(), played);
    }

    @Test
    void theDirectionsFollowTheGrid() {
        Element[][] grid = new Element[3][3];
        for (int row = 0; row < 3; ++row) {
            for (int column = 0; column < 3; ++column) {
                // A hole in the middle
                if (row != 1 || column != 1)
                    grid[row][column] = cell(column, row);
            }
        }
        press(MenuActions.RIGHT);
        assertSelected(grid[0][1]);
        press(MenuActions.DOWN);
        assertSelected(grid[2][1]);
        press(MenuActions.LEFT);
        assertSelected(grid[2][0]);
        press(MenuActions.UP);
        assertSelected(grid[1][0]);
        press(MenuActions.RIGHT);
        assertSelected(grid[1][2]);
        press(MenuActions.RIGHT);
        assertSelected(grid[1][2]);
        assertEquals(5, played.size(), "not at the end");

        // Up and down go round, left and right too if asked
        press(MenuActions.DOWN);
        press(MenuActions.DOWN);
        assertSelected(grid[0][2]);
        press(MenuActions.UP);
        assertSelected(grid[2][2]);
        group.setLooping(false, true);
        press(MenuActions.DOWN);
        assertSelected(grid[2][2]);
        press(MenuActions.RIGHT);
        assertSelected(grid[2][0]);
    }

    @Test
    void aColumnIsFoundAgainAcrossAWideLine() {
        Element left = cell(0, 0);
        Element right = cell(1, 0);
        Element wide = group.add(new Element("wide", 0, 30, 220, 20));
        Element leftBelow = cell(0, 2);
        Element rightBelow = cell(1, 2);

        group.select(right);
        press(MenuActions.DOWN);
        assertSelected(wide);
        press(MenuActions.DOWN);
        assertSelected(rightBelow);
        press(MenuActions.LEFT);
        assertSelected(leftBelow);
        press(MenuActions.UP);
        press(MenuActions.UP);
        assertSelected(left);

        // Chosen by the mouse: its middle is the new column, the first of the two at the same distance
        pointAt(wide);
        tick();
        press(MenuActions.DOWN);
        assertSelected(leftBelow);
    }

    @Test
    void twoPanelsSideBySide() {
        Element first = cell(0, 0);
        Element second = cell(0, 1);
        Element third = cell(0, 2);
        Element list = group.add(new Element("list", 300, 0, 100, 200));

        press(MenuActions.DOWN);
        press(MenuActions.RIGHT);
        assertSelected(list);
        press(MenuActions.LEFT);
        assertSelected(second);
        press(MenuActions.DOWN);
        assertSelected(third);
        press(MenuActions.DOWN);
        assertSelected(first);
    }

    @Test
    void aNeighborIsImposedOrClosed() {
        Element first = cell(0, 0);
        Element second = cell(0, 1);
        Element third = cell(0, 2);
        group.setNeighbor(first, EDirection.Down, third).setNeighbor(third, EDirection.Down, null)
                .setNeighbor(first, EDirection.Left, second);
        press(MenuActions.DOWN);
        assertSelected(third);
        press(MenuActions.DOWN);
        assertSelected(third);
        press(MenuActions.UP);
        assertSelected(second);
        press(MenuActions.UP);
        press(MenuActions.LEFT);
        assertSelected(second);

        // Out of reach: by the places
        group.select(first);
        third.setEnabled(false);
        press(MenuActions.DOWN);
        assertSelected(second);
        group.select(first);
        group.remove(third);
        press(MenuActions.DOWN);
        assertSelected(second);

        assertThrows(IllegalArgumentException.class, () -> group.setNeighbor(third, EDirection.Up, first));
        assertThrows(IllegalArgumentException.class, () -> group.setNeighbor(first, EDirection.Up, third));
        assertThrows(IllegalArgumentException.class, () -> group.setNeighbor(first, EDirection.LeftUp, second));
    }

    @Test
    void aDirectionHeldRepeatsAndStopsAtTheEnd() {
        Element first = cell(0, 0);
        cell(0, 1);
        Element third = cell(0, 2);
        actions.key(MenuActions.DOWN).down();
        tick();
        actions.key(MenuActions.DOWN).held = true;
        group.update(0.55f);
        assertSelected(third);
        group.update(1f);
        assertSelected(third);
        actions.key(MenuActions.DOWN).up();
        tick();

        press(MenuActions.DOWN);
        assertSelected(first);
    }

    @Test
    void tabFollowsTheOrderAdded() {
        Element first = cell(1, 1);
        Element second = cell(0, 0);
        Element third = cell(5, 0);
        second.setEnabled(false);
        press(MenuActions.NEXT);
        assertSelected(third);
        press(MenuActions.NEXT);
        assertSelected(first);

        // Shift and Tab: both are pressed
        second.setEnabled(true);
        actions.key(MenuActions.PREVIOUS).down();
        press(MenuActions.NEXT);
        assertSelected(third);
    }

    @Test
    void theHiddenAndDisabledElementsAreSkipped() {
        Element first = cell(0, 0);
        first.setEnabled(false);
        assertNull(group.selected());
        Element second = cell(0, 1);
        assertSelected(second);
        cell(0, 2).setEnabled(false);
        cell(0, 3).setVisible(false);
        press(MenuActions.DOWN);
        press(MenuActions.UP);
        assertSelected(second);

        Element fifth = cell(0, 4);
        cell(0, 5).setVisible(false);
        press(MenuActions.DOWN);
        assertSelected(fifth);
        press(MenuActions.DOWN);
        assertSelected(second);
        press(MenuActions.UP);
        assertSelected(fifth);

        // Enabled but hidden: still not
        first.setVisible(false).setEnabled(true);
        press(MenuActions.DOWN);
        assertSelected(second);
    }

    @Test
    void theSelectionLeavesWhatCannotBeSelected() {
        Element first = cell(0, 0);
        Element second = cell(0, 1);
        Element third = cell(0, 2);
        group.select(second);
        second.setVisible(false);
        assertSelected(third);
        assertFalse(group.select(second));
        third.setEnabled(false);
        assertSelected(first);
        press(MenuActions.DOWN);
        assertSelected(first);

        first.setEnabled(false);
        assertNull(group.selected());
        pointAt(first);
        actions.key(MenuActions.CLICK).down();
        press(MenuActions.VALIDATE);
        press(MenuActions.UP);
        press(MenuActions.NEXT);
        assertNull(group.selected());
        assertEquals(EGUIState.DISABLED, first.state());

        third.setEnabled(true);
        assertSelected(third);
        second.setVisible(true);
        assertSelected(third);

        // Removed: the one that takes its place, else the previous one
        group.select(second);
        assertTrue(group.remove(second));
        assertSelected(third);
        assertEquals(EGUIState.NORMAL, second.state());
        first.setEnabled(true);
        assertTrue(group.remove(third));
        assertSelected(first);
        assertFalse(group.remove(third));
        assertThrows(IllegalArgumentException.class, () -> group.select(third));

        // An element before the selected one
        Element last = group.add(third);
        group.select(last);
        group.remove(first);
        assertSelected(last);
    }

    @Test
    void theListenerHearsEveryChangeAndTheSoundsTheMoves() {
        Element first = cell(0, 0);
        Element second = cell(0, 1);
        group.onSelectionChanged(element -> log.add("selected " + element));
        tick();
        assertEquals(List.of(), log, "not the one the group opens with");
        press(MenuActions.DOWN);
        assertEquals(List.of("selected 0,1"), log);
        assertEquals(List.of(MOVE), played);

        log.clear();
        group.select(first);
        tick();
        first.setEnabled(false);
        second.setEnabled(false);
        tick();
        tick();
        log.removeIf(line -> line.contains("interrupted"));
        assertEquals(List.of("selected 0,0", "selected null"), log);
        assertEquals(List.of(MOVE), played);
    }

    // ---- The mouse ----

    @Test
    void theMouseSelectsAndNeverUnselects() {
        Element first = cell(0, 0);
        Element second = cell(0, 1);
        pointAt(second);
        tick();
        assertSelected(second);
        assertEquals(List.of(MOVE), played);

        actions.mouse.move(-50, -50);
        tick();
        assertSelected(second);

        // At rest on an element, it leaves the selection to the keyboard
        pointAt(second);
        tick();
        press(MenuActions.UP);
        tick();
        assertSelected(first);

        second.setEnabled(false);
        actions.mouse.move(second.x + 1, second.y + 1);
        tick();
        assertSelected(first);
        second.setEnabled(true);

        group.setMouse(null);
        pointAt(second);
        tick();
        assertSelected(first);
    }

    @Test
    void aClickValidatesTheElementUnderTheMouseOnly() {
        Element first = cell(0, 0);
        Element second = cell(0, 1);
        actions.mouse.move(-50, -50);
        press(MenuActions.CLICK);
        assertEquals(List.of(), log);
        assertEquals(EGUIState.HOVERED, first.state());

        pointAt(second);
        actions.key(MenuActions.CLICK).down();
        tick();
        assertSame(second, group.activated());
        assertEquals(EGUIState.PRESSED, second.state());
        assertEquals(List.of("0,1 clicked", "0,1 validated"), log);
        actions.key(MenuActions.CLICK).up();
        tick();
        assertNull(group.activated());

        // The mouse left on it: a click takes the selection back from the keyboard
        press(MenuActions.UP);
        assertSelected(first);
        press(MenuActions.CLICK);
        assertSelected(second);

        // The validation, wherever the mouse is
        log.clear();
        press(MenuActions.UP);
        press(MenuActions.VALIDATE);
        assertEquals(List.of("0,0 validated"), log);
    }

    @Test
    void theElementDrawnLastIsUnderTheMouse() {
        Element under = cell(0, 0);
        Element over = group.add(new Element("over", 50, 0, 100, 20));
        pointAt(under);
        actions.mouse.move(75, 10);
        tick();
        assertSelected(over);
        over.setVisible(false);
        actions.mouse.move(76, 10);
        tick();
        assertSelected(under);
    }

    // A label at the left of its element: 50 wide, at the same height
    private void giveLabel(Element element) {
        element.setHoverArea(element.x - 50, element.y, 50, element.height);
    }

    private void pointAtLabel(Element element) {
        actions.mouse.move(element.x - 25, element.y + element.height / 2);
    }

    @Test
    void theMouseSelectsFromTheHoverAreaWithoutBeingOnTheElement() {
        Element first = group.add(new Element("first", 100, 0, 100, 20));
        Element second = group.add(new Element("second", 100, 30, 100, 20));
        giveLabel(first);
        giveLabel(second);
        pointAtLabel(second);
        tick();
        assertSelected(second);
        assertEquals(List.of(MOVE), played);

        // A click there does nothing to it, and does not show it pressed
        actions.key(MenuActions.CLICK).down();
        tick();
        assertNull(group.activated());
        assertEquals(EGUIState.HOVERED, second.state());
        actions.key(MenuActions.CLICK).up();
        tick();
        assertEquals(List.of(), log);
        assertEquals(List.of(MOVE), played);

        // At rest, the selection is left to the keyboard, until a click
        press(MenuActions.UP);
        tick();
        assertSelected(first);
        press(MenuActions.CLICK);
        assertSelected(second);
        assertEquals(List.of(), log);

        second.removeHoverArea();
        press(MenuActions.UP);
        actions.mouse.move(second.x - 20, second.y + 5);
        tick();
        assertSelected(first);
    }

    @Test
    void whatIsUnderTheMouseGoesBeforeAHoverArea() {
        Element button = group.add(new Element("button", 0, 0, 50, 20));
        Element row = group.add(new Element("row", 100, 0, 100, 20));
        row.setHoverArea(0, 0, 200, 20);
        assertSelected(button);
        actions.mouse.move(75, 10);
        tick();
        assertSelected(row);
        pointAt(button);
        tick();
        assertSelected(button);

        // Off: nothing behind it is selected through it
        button.setEnabled(false);
        Element other = group.add(new Element("other", 0, 50, 50, 20));
        group.select(other);
        actions.mouse.move(button.x + 1, button.y + 1);
        tick();
        assertSelected(other);
    }

    @Test
    void theHoverAreaOfWhatCannotBeSelectedIsOff() {
        Element first = group.add(new Element("first", 100, 0, 100, 20));
        Element second = group.add(new Element("second", 100, 30, 100, 20));
        giveLabel(second);
        second.setEnabled(false);
        pointAtLabel(second);
        tick();
        assertSelected(first);
        second.setEnabled(true).setVisible(false);
        actions.mouse.move(60, 35);
        tick();
        assertSelected(first);
        second.setVisible(true);
        actions.mouse.move(61, 35);
        tick();
        assertSelected(second);
        assertThrows(IllegalArgumentException.class, () -> first.setHoverArea(0, 0, -1, 10));
    }

    @Test
    void theHoverAreaIsInUnitsOfTheCamera() {
        Camera2D camera = new Camera2D(WindowInfoTestAccess.create(100, 100), new Vector2f(500, 300));
        Vector2f place = new Vector2f();
        camera.screenToWorld(10, 10, place);
        assertNotEquals(10, place.x);
        Element first = group.add(new Element("first", 1000, 1000, 10, 10, camera));
        Element second = group.add(new Element("second", 1000, 1100, 10, 10, camera));
        first.setHoverArea(5, 5, 10, 10);
        second.setHoverArea(place.x - 5, place.y - 5, 10, 10);
        actions.mouse.move(10, 10);
        tick();
        assertSelected(second);
    }

    @Test
    void anElementThatFollowsTheMouseKeepsIt() {
        Element first = cell(0, 0);
        Element second = cell(0, 1);
        first.holding = true;
        pointAt(second);
        actions.key(MenuActions.CLICK).down();
        tick();
        assertSelected(first);
        assertEquals(List.of(), log);

        // Hidden in the middle of it: the mouse is free again
        first.setVisible(false);
        assertSelected(second);
        assertEquals(List.of("0,0 interrupted"), log);
        first.setVisible(true);
        first.holding = false;
        group.select(first);
        actions.mouse.move(second.x + 1, second.y + 1);
        tick();
        assertSelected(second);
    }

    @Test
    void theTriggerIsGivenToEveryElement() {
        Element first = cell(0, 0);
        group.setTrigger(EInputState.Released);
        Element second = cell(0, 1);
        assertEquals(EInputState.Released, second.getTrigger());
        actions.key(MenuActions.VALIDATE).down();
        tick();
        assertNull(group.activated());
        actions.key(MenuActions.VALIDATE).up();
        tick();
        assertSame(first, group.activated());
        assertThrows(IllegalArgumentException.class, () -> group.setTrigger(EInputState.Press));
    }

    // ---- What the elements and the game do ----

    @Test
    void anElementTakesADirectionFirst() {
        Element slider = cell(0, 0);
        Element beside = cell(1, 0);
        Element below = cell(0, 1);
        slider.taken = EDirection.Right;
        actions.key(MenuActions.RIGHT).down();
        tick();
        group.update(0.65f);
        actions.key(MenuActions.RIGHT).up();
        tick();
        assertEquals(List.of("0,0 Right", "0,0 Right", "0,0 Right"), log, "repeated");
        assertSelected(slider);
        assertEquals(List.of(), played);

        press(MenuActions.DOWN);
        assertSelected(below);
        press(MenuActions.UP);
        slider.taken = null;
        press(MenuActions.RIGHT);
        assertSelected(beside);
    }

    @Test
    void anInactiveGroupReadsNothingAndKeepsItsSelection() {
        cell(0, 0);
        Element second = cell(0, 1);
        press(MenuActions.DOWN);
        group.setActive(false);
        assertFalse(group.isActive());
        assertEquals(List.of("0,0 interrupted", "0,1 interrupted"), log);
        assertEquals(EGUIState.NORMAL, second.state());

        pointAt(second);
        press(MenuActions.CLICK);
        press(MenuActions.UP);
        assertSame(second, group.selected());
        assertEquals(EGUIState.NORMAL, second.state());
        assertNull(group.activated());

        group.setActive(true);
        assertSelected(second);
    }

    @Test
    void theValidationCanUnloadTheGroup() {
        Element first = cell(0, 0);
        Element second = cell(0, 1);
        second.onValidated = group::unload;
        group.onSelectionChanged(element -> log.add("selected " + element));
        actions.key(MenuActions.VALIDATE).down();
        press(MenuActions.DOWN);
        assertEquals(List.of("selected 0,1", "0,1 validated", "0,0 unloaded", "0,1 unloaded"), log.subList(0, 4));
        assertEquals(List.of(MOVE, VALIDATE), played);
        assertSame(second, group.selected());
        assertSame(first, group.elements().get(0));
    }

    @Test
    void anElementDisabledByTheGameMeanwhileIsNotValidated() {
        Element first = cell(0, 0);
        Element second = cell(0, 1);
        first.onTick = () -> first.setEnabled(false);
        actions.key(MenuActions.VALIDATE).down();
        tick();
        assertEquals(List.of("0,0 interrupted"), log);
        assertSame(second, group.selected());

        // Removed by the listener of the selection, before its validation
        log.clear();
        Element third = cell(0, 2);
        group.onSelectionChanged(element -> group.remove(third));
        actions.key(MenuActions.VALIDATE).down();
        press(MenuActions.DOWN);
        assertEquals(List.of("0,2 interrupted"), log);
        assertNull(group.activated());
        assertSame(second, group.selected());
    }

    @Test
    void whatOpenedTheGroupDoesNothingInItUntilItsRelease() {
        Element first = cell(0, 0);
        group.onBack(() -> log.add("back"));
        for (InputAction action : List.of(MenuActions.VALIDATE, MenuActions.CLICK, MenuActions.BACK)) {
            for (EInputState trigger : List.of(EInputState.Pressed, EInputState.Released)) {
                String when = action + " " + trigger;
                group.setTrigger(trigger).setActive(false);
                pointAt(first);
                log.clear();

                // Opened by the press, updated in the same tick, then released
                actions.key(action).down();
                group.setActive(true);
                tick();
                tick();
                actions.key(action).up();
                tick();
                assertEquals(List.of(), log, when);

                press(action);
                assertFalse(log.isEmpty(), when + ", the next press");
            }
        }
    }

    @Test
    void theKeysDoNothingDuringADrag() {
        Element first = cell(0, 0);
        Element second = cell(0, 1);
        first.taken = EDirection.Right;
        first.holding = true;
        press(MenuActions.DOWN);
        press(MenuActions.RIGHT);
        press(MenuActions.NEXT);
        assertSelected(first);
        assertEquals(List.of(), log);

        first.holding = false;
        press(MenuActions.DOWN);
        assertSelected(second);
    }

    @Test
    void theElementThatTypesIsTheSelectedOne() {
        cell(0, 0);
        Element second = cell(0, 1);
        Element third = cell(0, 2);
        InputFocus focus = actions.inputs.focus();

        focus.request(second);
        tick();
        assertSelected(second);
        assertEquals(List.of(), played, "started by the code: no sound");

        // Started by the code during another typing, which ends: the focus does not come back to it
        focus.request(third);
        tick();
        assertSelected(third);
        assertFalse(focus.isRequested(second));
        focus.release(third);
        assertFalse(focus.isHeld());
    }

    @Test
    void backCanCloseTheGroupBeforeTheValidation() {
        cell(0, 0);
        press(MenuActions.BACK);
        group.onBack(() -> log.add("back"));
        press(MenuActions.BACK);
        assertEquals(List.of("back"), log);

        log.clear();
        group.onBack(() -> {
            log.add("back");
            group.setActive(false);
        });
        actions.key(MenuActions.VALIDATE).down();
        press(MenuActions.BACK);
        assertEquals(List.of("back", "0,0 interrupted"), log);
    }

    @Test
    void theActionsOfTheGameReplaceThoseOfTheEngine() {
        cell(0, 0);
        Element second = cell(0, 1);
        group.setupActions(null, OTHER_DOWN, null, null, null, null, null, null).setClickActions();
        press(MenuActions.DOWN);
        press(MenuActions.VALIDATE);
        press(MenuActions.NEXT);
        assertSame(group.elements().get(0), group.selected());
        press(OTHER_DOWN);
        assertSelected(second);
        assertEquals(List.of(), log);
    }

    @Test
    void twoPlayersEachWithTheirGroup() {
        GUIGroup other = newGroup();
        group.setInputs(actions.inputs.player(0)).setMouse(null);
        other.setInputs(actions.inputs.player(1)).setMouse(null);
        Element first = cell(0, 0);
        cell(0, 1);
        cell(other, 0, 0);
        Element otherSecond = cell(other, 0, 1);

        actions.inputs.simulateReleaseAll();
        actions.inputs.player(1).simulatePress(MenuActions.DOWN, 1);
        actions.inputs.updateInputs();
        tick(group, other);
        assertSame(first, group.selected());
        assertSame(otherSecond, other.selected());
    }

    @Test
    void theHiddenElementsAreNotDrawn() {
        Element first = cell(0, 0);
        Element second = cell(0, 1);
        second.setVisible(false);
        group.display();
        assertEquals(1, first.displayed);
        assertEquals(0, second.displayed);
    }

    @Test
    void anElementBelongsToOneGroupAndOneCamera() {
        Element first = cell(0, 0);
        assertThrows(IllegalArgumentException.class, () -> group.add(first));
        GUIGroup other = newGroup();
        assertThrows(IllegalArgumentException.class, () -> other.add(first));

        Element elsewhere = new Element("elsewhere", 0, 0, 1, 1,
                new Camera2D(WindowInfoTestAccess.create(100, 100), new Vector2f()));
        assertThrows(IllegalArgumentException.class, () -> group.add(elsewhere));
        assertEquals(List.of(first), group.elements());

        group.remove(first);
        assertSame(first, other.add(first));
    }
}
