package io.github.mightycode.mightylib.graphics.gui;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.inputs.MouseManager;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Elements of a group that do not all fit in a rectangle of the screen ({@link GUIGroup#scrollArea}): their content
 * scrolls by whole lines, those at the same height making one. A line that does not fit whole is neither drawn nor
 * under the mouse, but the keyboard and the gamepad go through all of them: the content follows the selection, with a
 * line ahead. The wheel over the rectangle scrolls a line at each notch and leaves the selection. Units of the camera
 * of the elements, y downwards; main thread. Setters return this area.
 */
public final class ScrollArea {
    /** The width of the bar, unless another one is given ({@link #setBar}). */
    public static final float DEFAULT_BAR_WIDTH = 6;

    // The heights are sums of floats
    private static final float TOLERANCE = 0.01f;

    /** Moves an element of the area, and what the game draws beside it (a label). */
    @FunctionalInterface
    public interface IPlacement {
        /** @param top where the top of the element is now on the screen, out of the area for a line not shown */
        void place(float top);
    }

    // An element and its place in the content
    static final class Cell {
        final ScrollArea area;
        final GUI element;
        final float top, height;
        private final IPlacement placement;
        // The one of its top among the lines
        private int line;
        // Fits in the area where it is scrolled: drawn and under the mouse
        private boolean shown;
        private float placedTop = Float.NaN;

        Cell(ScrollArea area, GUI element, float top, float height, IPlacement placement) {
            this.area = area;
            this.element = element;
            this.top = top;
            this.height = height;
            this.placement = placement;
        }

        // An element added or a line scrolled may not be placed yet
        boolean isShown() {
            area.layout();
            return shown;
        }

        void placeAt(float screenTop) {
            // The placement can be costly: a text set again
            if (screenTop == placedTop)
                return;
            placedTop = screenTop;
            placement.place(screenTop);
        }
    }

    private final GUIGroup group;
    private final List<Cell> cells = new ArrayList<>();
    private float x, y, width, height;

    // The lines, by their top in the content: the first lineCount of each array
    private float[] tops = new float[0];
    private float[] bottoms = new float[0];
    private int lineCount;
    private int first;
    // The content can't scroll further: its end is shown
    private int last;
    // Something to place again, or lines to find again
    private boolean dirty;

    // The part of a notch not scrolled yet (a touchpad gives them in small pieces)
    private float wheelLeft;
    private final Vector2f cursor = new Vector2f();

    private float barWidth = DEFAULT_BAR_WIDTH;
    private Color4f trackColor = new Color4f(0.5f, 0.5f, 0.5f, 0.25f);
    private Color4f thumbColor = new Color4f(0.5f, 0.5f, 0.5f, 0.8f);
    // Created at their first display
    private RectangleRenderer track, thumb;
    private final Vector2f place = new Vector2f();

    ScrollArea(GUIGroup group) {
        this.group = group;
    }

    // ---- Content ----

    /**
     * The rectangle of the area on the screen. The bar takes its right side when the content does not fit: the elements
     * leave it free.
     */
    public ScrollArea setBounds(float x, float y, float width, float height) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        dirty = true;
        return this;
    }

    /**
     * Adds an element to the group ({@link GUIGroup#add}) and to this area, and returns it.
     * @param top       its place in the content, from 0 at the top; elements at the same one make a line
     * @param height    the one it takes in the content
     * @param placement called at once, then each time the element moves: it gives it its position
     * @throws IllegalArgumentException if the top or the height is below 0, or as {@link GUIGroup#add}
     */
    public <T extends GUI> T add(T element, float top, float height, IPlacement placement) {
        Objects.requireNonNull(element, "element");
        Objects.requireNonNull(placement, "placement");
        if (!(top >= 0 && height >= 0) || Float.isInfinite(top + height))
            throw new IllegalArgumentException("An element from " + top + ", " + height + " high: from 0");
        if (element.group() != null)
            throw new IllegalArgumentException("The element is already in a group");

        Cell cell = new Cell(this, element, top, height, placement);
        cells.add(cell);
        element.setCell(cell);
        dirty = true;
        try {
            group.add(element);
        } catch (RuntimeException e) {
            forget(cell);
            throw e;
        }
        cell.placeAt(y + top - offset(first));
        return element;
    }

    /**
     * Takes every element of the area out of the group and unloads them: the area is empty and at its start, for
     * another content. An element to keep is taken out before ({@link GUIGroup#remove}).
     */
    public void clear() {
        // From the last one: the selection does not go through each of them
        for (int i = cells.size() - 1; i >= 0; --i) {
            GUI element = cells.get(i).element;
            group.remove(element);
            element.unload();
        }
        first = 0;
        wheelLeft = 0;
    }

    // The element leaves the group
    void forget(Cell cell) {
        cells.remove(cell);
        cell.element.setCell(null);
        dirty = true;
    }

    // ---- Scrolling ----

    /**
     * Scrolls just enough to show the element, with a line more on each side when it fits, and the lines that can't be
     * selected until the next one that can. The selection stays.
     * @throws IllegalArgumentException if the element is not in this area
     */
    public ScrollArea scrollTo(GUI element) {
        Cell cell = element.cell();
        if (cell == null || cell.area != this)
            throw new IllegalArgumentException("The element is not in this area");
        reveal(cell);
        return this;
    }

    /** The first line shown, from 0. */
    public int first() {
        layout();
        return first;
    }

    /** Scrolls for this line, from 0, to be the first one shown, or as near as the content allows. The selection stays. */
    public ScrollArea setFirst(int line) {
        layout();
        scroll(line);
        return this;
    }

    /** The content does not fit in the area: the bar is shown. */
    public boolean isScrollable() {
        layout();
        return last > 0;
    }

    /**
     * Whether the element is shown where the area is scrolled now: what the game draws beside it goes with it. An
     * element shown may still be hidden by itself ({@link GUI#setVisible}).
     * @throws IllegalArgumentException if the element is not in this area
     */
    public boolean isShown(GUI element) {
        Cell cell = element.cell();
        if (cell == null || cell.area != this)
            throw new IllegalArgumentException("The element is not in this area");
        return cell.isShown();
    }

    void reveal(Cell cell) {
        layout();
        int line = cell.line;
        int target = first;
        // Down to show the next line, but not past this one
        int next = Math.min(line + 1, lineCount - 1);
        while (target < line && !fits(next, target))
            ++target;
        // Up to show the previous line, if this one still fits
        int previous = Math.max(line - 1, 0);
        if (target > previous)
            target = fits(line, previous) ? previous : line;

        // The lines the selection skips are read on the way: those after this one first, then those before it, while
        // the lines just beside stay shown
        int ahead = usableFrom(line, 1), behind = usableFrom(line, -1);
        while (target < previous && !fits(ahead, target))
            ++target;
        while (target > behind && fits(ahead, target - 1))
            --target;
        scroll(target);
    }

    // The next line in this way (1 or -1) with an element to select, else the last one in this way
    private int usableFrom(int line, int way) {
        int found = line + way;
        while (found > 0 && found < lineCount - 1 && !isUsable(found))
            found += way;
        return Math.max(0, Math.min(found, lineCount - 1));
    }

    private boolean isUsable(int line) {
        for (int i = 0; i < cells.size(); ++i) {
            if (cells.get(i).line == line && cells.get(i).element.isUsable())
                return true;
        }
        return false;
    }

    private void scroll(int line) {
        int target = Math.max(0, Math.min(line, last));
        if (target == first)
            return;
        first = target;
        place();
        group.scrolled();
    }

    // The mouse is one of the group; a line at each notch, towards the start for a wheel turned up
    void scrollByWheel(MouseManager mouse) {
        layout();
        if (last == 0 || !isOver(mouse)) {
            wheelLeft = 0;
            return;
        }

        float wheel = mouse.getMouseScroll(cursor).y;
        if (wheel == 0)
            return;
        // Turned back: what was left the other way does not delay it
        wheelLeft = wheelLeft * wheel < 0 ? wheel : wheelLeft + wheel;
        int notches = (int) wheelLeft;
        wheelLeft -= notches;
        scroll(first - notches);
    }

    private boolean isOver(MouseManager mouse) {
        GUI.PlaceOf(mouse, cells.get(0).element.referenceCamera(), cursor);
        return Button.Contains(x, y, width, height, cursor.x, cursor.y);
    }

    // ---- Places ----

    // The lines of the content, then the elements where it is scrolled; nothing if nothing changed
    void layout() {
        if (!dirty)
            return;
        dirty = false;
        findLines();
        last = 0;
        while (last < lineCount - 1 && !fits(lineCount - 1, last))
            ++last;
        first = Math.min(first, last);
        place();
    }

    private void findLines() {
        int count = cells.size();
        if (tops.length < count) {
            tops = new float[count];
            bottoms = new float[count];
        }
        for (int i = 0; i < count; ++i)
            tops[i] = cells.get(i).top;
        Arrays.sort(tops, 0, count);
        lineCount = 0;
        for (int i = 0; i < count; ++i) {
            if (lineCount == 0 || tops[i] > tops[lineCount - 1])
                tops[lineCount++] = tops[i];
        }

        Arrays.fill(bottoms, 0, lineCount, 0);
        for (Cell cell : cells) {
            cell.line = Arrays.binarySearch(tops, 0, lineCount, cell.top);
            bottoms[cell.line] = Math.max(bottoms[cell.line], cell.top + cell.height);
        }
        // A tall line may end below the next ones: what is shown until a line holds those before it
        for (int i = 1; i < lineCount; ++i)
            bottoms[i] = Math.max(bottoms[i], bottoms[i - 1]);
    }

    // What the content is scrolled by when this line is the first one: the space above the first line is part of it
    private float offset(int line) {
        return line == 0 ? 0 : tops[line];
    }

    private boolean fits(int line, int firstLine) {
        return bottoms[line] <= offset(firstLine) + height + TOLERANCE;
    }

    private void place() {
        float offset = offset(first);
        for (int i = 0; i < cells.size(); ++i) {
            Cell cell = cells.get(i);
            // The first line is shown even higher than the area: nothing would be otherwise
            cell.shown = cell.line == first
                    || (cell.line > first && cell.top + cell.height <= offset + height + TOLERANCE);
            cell.placeAt(y + cell.top - offset);
        }
    }

    // ---- Bar ----

    /** The width and the colors (copied) of the bar shown when the content does not fit; a width of 0 for no bar. */
    public ScrollArea setBar(float width, Color4f track, Color4f thumb) {
        barWidth = width;
        trackColor = track.copy();
        thumbColor = thumb.copy();
        if (this.track != null) {
            this.track.setColorMode(trackColor);
            this.thumb.setColorMode(thumbColor);
        }
        return this;
    }

    void display() {
        layout();
        if (last == 0 || barWidth <= 0)
            return;

        if (track == null) {
            Camera2D camera = cells.get(0).element.referenceCamera();
            track = Bar(camera, trackColor);
            thumb = Bar(camera, thumbColor);
        }
        float left = x + width - barWidth;
        track.setPosition(place.set(left, y));
        track.setSizePix(barWidth, height);
        track.display();

        float content = bottoms[lineCount - 1];
        float thumbHeight = Math.max(barWidth, height * Math.min(1, height / content));
        thumb.setPosition(place.set(left, y + (height - thumbHeight) * first / last));
        thumb.setSizePix(barWidth, thumbHeight);
        thumb.display();
    }

    private static RectangleRenderer Bar(Camera2D camera, Color4f color) {
        RectangleRenderer bar = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
        bar.setReferenceCamera(camera);
        bar.setColorMode(color);
        return bar;
    }

    // With the group: its elements unload themselves
    void unload() {
        if (track == null)
            return;
        track.unload();
        thumb.unload();
        track = null;
        thumb = null;
    }
}
