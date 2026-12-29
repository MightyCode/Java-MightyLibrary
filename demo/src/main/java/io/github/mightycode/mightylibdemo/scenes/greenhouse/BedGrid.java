package io.github.mightycode.mightylibdemo.scenes.greenhouse;

import io.github.mightycode.mightylib.graphics.gui.ColorDrawable;
import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.gui.GUI;
import io.github.mightycode.mightylib.graphics.gui.GUIGroup;
import io.github.mightycode.mightylib.graphics.gui.ScrollArea;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.MouseManager;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.color.ColorList;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;

import java.util.HashMap;
import java.util.Map;
import java.util.function.IntConsumer;

/**
 * The beds on the screen: all of them in the group of the scene, in an area that scrolls, with a frame around the
 * selected one and the name of its obvious action.
 */
public final class BedGrid {
    static final int X = 8, Y = 16, HEIGHT = 688, BAR = 8;
    // On each side of the hint
    private static final int MARGIN = 6;
    /** The right side of the grid. */
    public static final int RIGHT = X + EBedSize.LINE + BAR;

    private final GUIGroup group;
    private final GreenhouseLevel level;
    private final MouseManager mouse;
    private final IntConsumer onValidated;
    private final BedDrawings drawings;
    private final ScrollArea area;
    private final BedElement[] beds = new BedElement[GreenhouseLevel.BEDS];
    private EBedSize size;

    // By seed: made once, the hint is asked at each frame
    private final Map<Seed, String> plant = new HashMap<>(), tooDear = new HashMap<>();
    private final Text hint;
    private final ColorDrawable plate = new ColorDrawable(GreenhouseLook.PANEL);
    private final Camera2D screen;
    private final Vector2f place = new Vector2f();

    /** Empty until {@link #setSize}. The validation of a bed is told by its number. */
    public BedGrid(GUIGroup group, GreenhouseLevel level, Camera2D screen, MouseManager mouse, IntConsumer onValidated) {
        this.group = group;
        this.screen = screen;
        this.level = level;
        this.mouse = mouse;
        this.onValidated = onValidated;
        drawings = new BedDrawings(screen);
        area = group.scrollArea().setBounds(X, Y, RIGHT - X, HEIGHT)
                .setBar(BAR - 2, new Color4f(0, 0, 0, 0.3f), new Color4f(1, 1, 1, 0.5f));

        for (Seed seed : level.catalog().seeds()) {
            plant.put(seed, "Plant: " + seed.label() + " -" + seed.price());
            tooDear.put(seed, seed.label() + " costs " + seed.price());
        }
        hint = new Text();
        hint.setReferenceCamera(screen);
        hint.setFont(EngineResources.PIXEL_FONT).setFontSize(GreenhouseLook.SMALL).setColor(ColorList.White())
                .setReference(EDirection.LeftUp).setAlignment(ETextAlignment.Left);
    }

    // ---- Look ----

    public EBedSize size() { return size; }

    /** Makes the beds again at this size, after the other elements of the group. The caller selects one. */
    public void setSize(EBedSize size) {
        this.size = size;
        area.clear();
        int columns = size.columns(), side = size.side();
        for (int bed = 0; bed < beds.length; ++bed) {
            BedElement element = new BedElement(bed, level, drawings, mouse, X + (float) (bed % columns * side), side,
                    onValidated);
            beds[bed] = element;
            // The beds of a line are at the same top: the area scrolls by lines
            area.add(element, (float) (bed / columns * side), side, element::placeAt);
        }
    }

    public void setPalette(EPalette palette) { drawings.setPalette(palette); }

    public void setMarker(Color4f color) { drawings.setMarker(color); }

    // ---- Selection ----

    /** The bed selected in the group; -1 when it is something else. */
    public int selectedBed() {
        GUI selected = group.selected();
        return selected instanceof BedElement ? ((BedElement) selected).bed() : -1;
    }

    public void select(int bed) { group.select(beds[bed]); }

    /** Whether the mouse is on the selected bed, where it is drawn. */
    public boolean isMouseOnSelection() {
        int bed = selectedBed();
        return bed >= 0 && area.isShown(beds[bed]) && beds[bed].GUIMouseSelected();
    }

    /** The lines of beds seen at once. */
    public int linesShown() { return HEIGHT / size.side(); }

    /** A view further (1) or back (-1) in the same column, until the last line; nothing when no bed is selected. */
    public void turnPage(int way) {
        int bed = selectedBed();
        if (bed < 0)
            return;
        int columns = size.columns(), lines = beds.length / columns;
        int line = Math.max(0, Math.min(bed / columns + way * linesShown(), lines - 1));
        select(line * columns + bed % columns);
    }

    // ---- Drawing ----

    /** Over the beds, which the group draws: the frame of the selected one, and what a validation does there. */
    public void displaySelection(boolean showsHint) {
        int bed = selectedBed();
        if (bed < 0 || !area.isShown(beds[bed]))
            return;

        BedElement element = beds[bed];
        drawings.drawFrame(element.x(), element.y(), element.side());
        if (!showsHint)
            return;
        hint.setText(hint(bed));
        Vector2f taken = hint.size();
        float width = taken.x + 2 * MARGIN, below = element.y() + element.side();
        // Under the bed, over it in the last line; never past the sides of the grid
        float top = Math.round(below + taken.y > Y + HEIGHT ? element.y() - taken.y : below);
        float middle = element.x() + element.side() * 0.5f;
        float left = Math.round(Math.max(X, Math.min(middle - width * 0.5f, RIGHT - width)));
        plate.draw(screen, left, top, width, taken.y, EGUIState.NORMAL);
        hint.setPosition(place.set(left + MARGIN, top));
        hint.display();
    }

    /** What a validation of this bed does, in a few words. */
    public String hint(int bed) {
        switch (level.state(bed)) {
            case EMPTY:
                return (level.coins() < level.hand().price() ? tooDear : plant).get(level.hand());
            case GROWING:
                return "Growing";
            case RIPE:
                return "Harvest";
            case UNKNOWN:
                return "Unknown plant";
            default:
                return "Clear";
        }
    }

    /** The beds drawn since the last call. */
    public int takeDrawnBeds() { return drawings.takeDrawn(); }

    /** The group unloaded the elements. */
    public void unload() {
        drawings.unload();
        hint.unload();
        plate.unload();
    }
}
