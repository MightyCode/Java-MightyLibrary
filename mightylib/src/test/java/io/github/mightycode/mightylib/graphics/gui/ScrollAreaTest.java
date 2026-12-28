package io.github.mightycode.mightylib.graphics.gui;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.MenuActions;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The content of a scroll area: the lines shown, the moves from one to another and out of it, the wheel; no GL
class ScrollAreaTest {
    private static final float LEFT = 100, TOP = 50, WIDTH = 200, HEIGHT = 100, ROW = 20;

    private final FakeActions actions = new FakeActions(MenuActions.UP, MenuActions.DOWN, MenuActions.LEFT,
            MenuActions.RIGHT, MenuActions.VALIDATE, MenuActions.BACK, MenuActions.NEXT, MenuActions.PREVIOUS,
            MenuActions.CLICK);
    private final GUIGroup group = new GUIGroup(actions.inputs, actions.mouse, actions.inputs.focus(), sound -> {})
            .setKeyRepeat(0.5f, 0.1f);
    // Five lines of 20 are shown; no bar, which needs GL
    private final ScrollArea area = group.scrollArea().setBounds(LEFT, TOP, WIDTH, HEIGHT)
            .setBar(0, new Color4f(1, 1, 1, 1), new Color4f(1, 1, 1, 1));

    private final class Element extends GUI {
        final String name;
        float x, y;
        final float width, height;
        boolean holding, takesSides;
        int displayed, ticks, validations, unloads, sides;

        Element(String name, float x, float y, float width, float height) {
            super(null);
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
            if (!takesSides || GUINeighbors.IsVertical(direction))
                return false;
            ++sides;
            return true;
        }

        @Override
        public void tick(GUITick tick) {
            ++ticks;
        }

        @Override
        public boolean holdsMouse() {
            return holding;
        }

        @Override
        public void validated() {
            ++validations;
        }

        @Override
        public void display() {
            ++displayed;
        }

        @Override
        public void unload() {
            ++unloads;
        }

        @Override
        public String toString() {
            return name;
        }
    }

    private Element cell(String name, float left, float top, float width, float height) {
        Element element = new Element(name, left, -1000, width, height);
        return area.add(element, top, height, screenTop -> element.y = screenTop);
    }

    private List<Element> rows(int count) {
        List<Element> rows = new ArrayList<>();
        for (int i = 0; i < count; ++i)
            rows.add(cell("row " + i, LEFT, ROW * i, WIDTH, ROW));
        return rows;
    }

    private Element outside(String name, float y) {
        return group.add(new Element(name, LEFT, y, WIDTH, ROW));
    }

    private void tick() {
        group.update(0);
        actions.endTick();
    }

    private void press(InputAction action) {
        actions.key(action).down();
        tick();
        actions.key(action).up();
        tick();
    }

    private void press(InputAction action, int times) {
        for (int i = 0; i < times; ++i)
            press(action);
    }

    private void wheel(float notches) {
        actions.mouse.wheel = notches;
        tick();
    }

    // The rows from the first to the last one are shown, at their place; no other one
    private void assertShown(List<Element> rows, int first, int last) {
        assertEquals(first, area.first());
        for (int i = 0; i < rows.size(); ++i) {
            assertEquals(i >= first && i <= last, area.isShown(rows.get(i)), "row " + i);
            assertEquals(TOP + ROW * (i - first), rows.get(i).y, 0.001f, "row " + i);
        }
    }

    // ---- What is shown ----

    @Test
    void onlyTheLinesThatFitAreDrawnAndTicked() {
        List<Element> rows = rows(8);
        assertTrue(area.isScrollable());
        assertShown(rows, 0, 4);
        tick();
        group.display();
        for (int i = 0; i < rows.size(); ++i) {
            assertEquals(i <= 4 ? 1 : 0, rows.get(i).displayed, "row " + i);
            assertEquals(i <= 4 ? 1 : 0, rows.get(i).ticks, "row " + i);
        }
        assertEquals(rows, group.elements());
    }

    @Test
    void aContentThatFitsDoesNotScroll() {
        List<Element> rows = rows(5);
        assertFalse(area.isScrollable());
        press(MenuActions.DOWN, 4);
        assertSame(rows.get(4), group.selected());
        actions.mouse.move(LEFT + 10, TOP + 10);
        wheel(-3);
        assertShown(rows, 0, 4);

        // Not whole in a smaller area: the content scrolls, the last lines first
        area.setBounds(LEFT, TOP, WIDTH, HEIGHT - 1);
        assertTrue(area.isScrollable());
        assertShown(rows, 0, 3);
        area.scrollTo(rows.get(4));
        assertShown(rows, 1, 4);
        area.setBounds(LEFT, TOP, WIDTH, 2 * HEIGHT);
        assertShown(rows, 0, 4);
    }

    // The scrolling stops at the top of a line, whatever their heights
    @Test
    void theLinesHaveTheirOwnHeights() {
        List<Element> lines = List.of(cell("a", LEFT, 0, WIDTH, 40), cell("b", LEFT, 40, WIDTH, 10),
                cell("c", LEFT, 60, WIDTH, 60), cell("d", LEFT, 120, WIDTH, 30));
        assertTrue(area.isShown(lines.get(1)));
        assertFalse(area.isShown(lines.get(2)));
        area.scrollTo(lines.get(2));
        assertEquals(1, area.first(), "the third line fits with the second one");
        assertEquals(TOP, lines.get(1).y);
        assertEquals(TOP + 20, lines.get(2).y);
        assertFalse(area.isShown(lines.get(3)));
        area.scrollTo(lines.get(3));
        assertEquals(2, area.first());
        area.scrollTo(lines.get(0));
        assertEquals(0, area.first());

        // Higher than the area: shown all the same, from its top
        Element tall = cell("tall", LEFT, 150, WIDTH, 300);
        area.scrollTo(tall);
        assertTrue(area.isShown(tall));
        assertEquals(TOP, tall.y);
    }

    // ---- The keyboard and the gamepad ----

    @Test
    void theContentFollowsTheSelectionWithALineAhead() {
        List<Element> rows = rows(10);
        press(MenuActions.DOWN, 3);
        assertShown(rows, 0, 4);
        press(MenuActions.DOWN);
        assertSame(rows.get(4), group.selected());
        assertShown(rows, 1, 5);
        press(MenuActions.DOWN, 5);
        assertSame(rows.get(9), group.selected());
        assertShown(rows, 5, 9);
        press(MenuActions.UP, 3);
        assertShown(rows, 5, 9);
        press(MenuActions.UP);
        assertSame(rows.get(5), group.selected());
        assertShown(rows, 4, 8);

        // The group goes round: to the real ends
        press(MenuActions.UP, 6);
        assertSame(rows.get(9), group.selected());
        assertShown(rows, 5, 9);
        press(MenuActions.DOWN);
        assertSame(rows.get(0), group.selected());
        assertShown(rows, 0, 4);
    }

    @Test
    void theElementsBelowAreReachedAfterTheLastLine() {
        Element above = outside("above", 10);
        List<Element> rows = rows(10);
        Element below = outside("below", TOP + HEIGHT + 10);
        assertSame(above, group.selected());
        press(MenuActions.DOWN);
        assertSame(rows.get(0), group.selected());
        press(MenuActions.DOWN, 9);
        assertSame(rows.get(9), group.selected());
        press(MenuActions.DOWN);
        assertSame(below, group.selected());

        // Back to the last line shown, and round the whole screen
        press(MenuActions.UP);
        assertSame(rows.get(9), group.selected());
        press(MenuActions.DOWN, 2);
        assertSame(above, group.selected());
        press(MenuActions.UP);
        assertSame(below, group.selected());

        // From out of it, the lines out of view do not exist
        actions.mouse.move(LEFT + 10, TOP + 10);
        actions.endTick();
        wheel(3);
        assertSame(below, group.selected());
        assertShown(rows, 2, 6);
        press(MenuActions.UP);
        assertSame(rows.get(6), group.selected());
        group.select(above);
        press(MenuActions.DOWN);
        assertSame(rows.get(3), group.selected(), "the first line shown after a line ahead of row 6");
    }

    // With nothing below the area, down goes to what is the highest: an element above it before its first line
    @Test
    void goingRoundReachesWhatIsAtTheOtherSide() {
        Element above = outside("above", 10);
        List<Element> rows = rows(10);
        group.select(rows.get(9));
        press(MenuActions.DOWN);
        assertSame(above, group.selected());
    }

    @Test
    void aGridKeepsItsColumns() {
        Element[][] grid = new Element[8][2];
        for (int row = 0; row < 8; ++row) {
            for (int column = 0; column < 2; ++column)
                grid[row][column] = cell(column + "," + row, LEFT + 100 * column, 30 * row, 80, 20);
        }
        press(MenuActions.RIGHT);
        press(MenuActions.DOWN, 7);
        assertSame(grid[7][1], group.selected());
        press(MenuActions.LEFT);
        assertSame(grid[7][0], group.selected());
        press(MenuActions.UP, 7);
        assertSame(grid[0][0], group.selected());
        assertEquals(0, area.first());
    }

    @Test
    void theHiddenAndDisabledLinesAreSkipped() {
        List<Element> rows = rows(10);
        rows.get(1).setEnabled(false);
        rows.get(2).setVisible(false);
        rows.get(9).setEnabled(false);
        press(MenuActions.DOWN);
        assertSame(rows.get(3), group.selected());
        press(MenuActions.UP, 2);
        assertSame(rows.get(8), group.selected());
        assertShown(rows, 5, 9);

        // The selected one disabled: the next one is brought into view
        group.select(rows.get(0));
        rows.get(0).setEnabled(false);
        assertSame(rows.get(3), group.selected());
        for (int i = 3; i < 8; ++i)
            rows.get(i).setEnabled(false);
        assertSame(rows.get(8), group.selected());
        assertTrue(area.isShown(rows.get(8)));
    }

    // The selection skips them: they are shown when it comes to the last line before them, or back to the first after
    @Test
    void theLinesWithoutAnyElementToSelectAreShownOnTheWay() {
        List<Element> rows = rows(10);
        for (int i : new int[]{ 0, 1, 7, 8, 9 })
            rows.get(i).setEnabled(false);
        press(MenuActions.NEXT, 3);
        assertSame(rows.get(5), group.selected());
        assertShown(rows, 2, 6);
        press(MenuActions.DOWN);
        assertSame(rows.get(6), group.selected());
        assertShown(rows, 5, 9);

        press(MenuActions.UP, 4);
        assertSame(rows.get(2), group.selected());
        assertShown(rows, 0, 4);
    }

    @Test
    void theCodeAndTabBringALineIntoView() {
        List<Element> rows = rows(10);
        group.select(rows.get(7));
        assertShown(rows, 4, 8);
        press(MenuActions.PREVIOUS, 3);
        assertSame(rows.get(4), group.selected());
        assertShown(rows, 3, 7);
        area.scrollTo(rows.get(0));
        assertSame(rows.get(4), group.selected());
        assertShown(rows, 0, 4);
        assertThrows(IllegalArgumentException.class, () -> area.scrollTo(outside("other", 0)));
    }

    @Test
    void theCodeScrollsToALine() {
        List<Element> rows = rows(10);
        area.setFirst(3);
        assertSame(rows.get(0), group.selected());
        assertShown(rows, 3, 7);
        area.setFirst(50);
        assertShown(rows, 5, 9);
        area.setFirst(-1);
        assertShown(rows, 0, 4);
    }

    // ---- The mouse ----

    @Test
    void theWheelScrollsWithoutTheSelection() {
        List<Element> rows = rows(10);
        wheel(-1);
        assertShown(rows, 0, 4);
        actions.mouse.move(LEFT + 10, TOP + 10);
        tick();
        wheel(-1);
        assertShown(rows, 1, 5);
        assertSame(rows.get(0), group.selected());
        wheel(-20);
        assertShown(rows, 5, 9);
        assertSame(rows.get(0), group.selected());

        // A line out of view is not under the mouse, wherever it is; the one that came there is, once the mouse moves
        actions.mouse.move(LEFT + 11, TOP + 10);
        tick();
        assertSame(rows.get(5), group.selected());
        assertShown(rows, 5, 9);
        actions.mouse.move(LEFT + 11, TOP - 30);
        tick();
        assertSame(rows.get(5), group.selected());

        // A touchpad gives pieces of a notch
        actions.mouse.move(LEFT + 11, TOP + 10);
        tick();
        wheel(0.4f);
        wheel(0.4f);
        assertEquals(5, area.first());
        wheel(0.4f);
        assertEquals(4, area.first());
    }

    // The line ahead is for the keyboard: the element clicked must not leave the mouse
    @Test
    void aClickOnTheLastLineShownKeepsTheContentStill() {
        List<Element> rows = rows(10);
        actions.mouse.move(LEFT + 10, TOP + HEIGHT - 10);
        press(MenuActions.CLICK, 2);
        assertEquals(2, rows.get(4).validations);
        assertShown(rows, 0, 4);
    }

    // The direction moves from the element selected, which comes back into view
    @Test
    void aDirectionBringsTheSelectionBackIntoView() {
        List<Element> rows = rows(10);
        rows.get(0).takesSides = true;
        actions.mouse.move(LEFT + 10, TOP + 10);
        tick();
        wheel(-20);
        press(MenuActions.RIGHT);
        assertEquals(1, rows.get(0).sides);
        assertShown(rows, 0, 4);
        wheel(-20);
        press(MenuActions.DOWN);
        assertSame(rows.get(1), group.selected());
        assertShown(rows, 0, 4);
        wheel(-20);
        actions.mouse.move(0, 0);
        press(MenuActions.VALIDATE);
        assertEquals(1, rows.get(1).validations);
        assertShown(rows, 0, 4);
    }

    @Test
    void aDragKeepsTheContentStill() {
        List<Element> rows = rows(10);
        actions.mouse.move(LEFT + 10, TOP + 10);
        rows.get(0).holding = true;
        tick();
        wheel(-2);
        assertShown(rows, 0, 4);
        rows.get(0).holding = false;
        wheel(-2);
        assertShown(rows, 2, 6);
    }

    // ---- The content ----

    @Test
    void theAreaTakesAnotherContent() {
        List<Element> before = rows(10);
        Element below = outside("below", TOP + HEIGHT + 10);
        group.select(before.get(9));
        area.clear();
        assertEquals(List.of(below), group.elements());
        assertSame(below, group.selected());
        assertFalse(area.isScrollable());
        for (Element row : before)
            assertEquals(1, row.unloads);

        List<Element> after = rows(6);
        assertShown(after, 0, 4);
        assertEquals(TOP, after.get(0).y);

        // Taken out: it is the one of the caller again, and its line is no longer there
        group.select(after.get(5));
        assertTrue(group.remove(after.get(5)));
        assertEquals(0, after.get(5).unloads);
        assertFalse(area.isScrollable());
        assertThrows(IllegalArgumentException.class, () -> area.isShown(after.get(5)));
        group.unload();
        assertEquals(1, after.get(0).unloads);
    }

    @Test
    void anElementRefusedLeavesTheAreaAsItWas() {
        List<Element> rows = rows(2);
        assertThrows(IllegalArgumentException.class, () -> area.add(rows.get(0), 40, ROW, top -> {}));
        assertThrows(IllegalArgumentException.class, () -> cell("above", LEFT, -10, WIDTH, ROW));
        assertThrows(IllegalArgumentException.class, () -> cell("nowhere", LEFT, Float.NaN, WIDTH, ROW));
        assertEquals(rows, group.elements());
        assertShown(rows, 0, 1);
    }

    // Its label is where its line would be, out of the area
    @Test
    void theHoverAreaOfALineOutOfViewIsOff() {
        List<Element> rows = rows(6);
        Element below = outside("below", TOP + HEIGHT + 100);
        for (Element row : rows)
            row.setHoverArea(0, TOP + HEIGHT + 10, LEFT, ROW);
        assertShown(rows, 0, 4);
        rows.get(4).removeHoverArea();
        rows.get(5).setHoverArea(0, TOP, 50, ROW);
        group.select(below);
        actions.mouse.move(10, TOP + 5);
        tick();
        assertSame(below, group.selected());

        actions.mouse.move(10, TOP + HEIGHT + 15);
        tick();
        assertSame(rows.get(3), group.selected(), "the last one in view that has one");
    }

    @Test
    void hundredsOfElementsCostNoAllocationPerTick() {
        List<Element> rows = rows(500);
        // The mouse never at rest beside them: each one is asked
        for (Element row : rows)
            row.setHoverArea(0, 0, 1, 1);
        actions.mouse.move(LEFT + 10, TOP + 10);
        tick();
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i)
                group.update(0.01f);
        }, 500);
        actions.mouse.move(2, 2);
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i)
                group.update(0.01f);
        }, 500);
        tick();

        press(MenuActions.UP);
        assertSame(rows.get(499), group.selected());
        assertShown(rows, 495, 499);
    }
}
