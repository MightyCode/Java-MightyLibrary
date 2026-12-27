package io.github.mightycode.mightylibdemo.scenes.gui;

import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.gui.GUI;
import io.github.mightycode.mightylib.graphics.gui.GUITick;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.inputs.MouseManager;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;
import org.joml.Vector4f;

import java.util.List;
import java.util.function.IntConsumer;

/**
 * A choice of color written by the demo over the hooks of GUI alone, as a game would: a row of swatches, the chosen one
 * bigger. In a group, Left and Right change the color (navigate) until the ends, then leave the row; a click chooses
 * the swatch under the mouse (tick), a validation the next one (validated).
 */
public final class ColorSwatches extends GUI {
    private static final Color4f SELECTED = new Color4f(1f, 1f, 1f, 1f);
    private static final Color4f IDLE = new Color4f(0.2f, 0.22f, 0.28f, 1f);
    private static final float FRAME = 2f, GAP = 4f;

    private final MouseManager mouse;
    private final List<Color4f> colors;
    private final IntConsumer onChange;
    private float x, y, width, height;
    private final RectangleRenderer rectangle;
    private final Vector2f cursor = new Vector2f(), place = new Vector2f();

    private int chosen;
    // The click of this tick chose a swatch: its validation goes no further
    private boolean clicked;

    /** On the screen camera of the view, from this left top corner; onChange is told the index of the color chosen. */
    public ColorSwatches(WindowContext context, List<Color4f> colors, float x, float y, float width, float height,
                  IntConsumer onChange) {
        mouse = context.getMouseManager();
        this.colors = List.copyOf(colors);
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.onChange = onChange;
        rectangle = new RectangleRenderer("colorShape2D");
        rectangle.setReferenceCamera(referenceCamera());
    }

    public void place(float x, float y, float width, float height) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
    }

    /** Chooses this color without telling it. */
    public void show(int index) { chosen = index; }

    private void choose(int index) {
        if (index == chosen)
            return;
        chosen = index;
        onChange.accept(index);
    }

    @Override
    public boolean navigate(EDirection direction) {
        int index = chosen + (direction == EDirection.Right ? 1 : direction == EDirection.Left ? -1 : 0);
        if (index == chosen || index < 0 || index >= colors.size())
            return false;
        choose(index);
        return true;
    }

    @Override
    public void tick(GUITick tick) {
        clicked = tick.isClicked();
        if (clicked) {
            referenceCamera().screenToWorld(tick.mouse().posX(), tick.mouse().posY(), cursor);
            choose(Math.min(colors.size() - 1, (int) ((cursor.x - x) / width * colors.size())));
        }
    }

    @Override
    public void validated() {
        if (!clicked)
            choose((chosen + 1) % colors.size());
    }

    @Override
    public boolean GUIMouseSelected() {
        referenceCamera().screenToWorld(mouse.posX(), mouse.posY(), cursor);
        return cursor.x >= x && cursor.x < x + width && cursor.y >= y && cursor.y < y + height;
    }

    @Override
    public void bounds(Vector4f destination) {
        destination.set(x, y, x + width, y + height);
    }

    @Override
    public void display() {
        boolean selected = state() == EGUIState.HOVERED || state() == EGUIState.PRESSED;
        draw(selected ? SELECTED : IDLE, x, y, width, height);
        draw(IDLE, x + FRAME, y + FRAME, width - 2 * FRAME, height - 2 * FRAME);

        float cell = (width - 2 * GAP) / colors.size();
        for (int i = 0; i < colors.size(); ++i) {
            float margin = i == chosen ? GAP / 2 : GAP * 2;
            draw(colors.get(i), x + GAP + i * cell + margin, y + GAP + margin, cell - 2 * margin,
                    height - 2 * GAP - 2 * margin);
        }
    }

    private void draw(Color4f color, float left, float top, float ofWidth, float ofHeight) {
        rectangle.setColorMode(color);
        rectangle.setPosition(place.set(left, top));
        rectangle.setSizePix(ofWidth, ofHeight);
        rectangle.display();
    }

    @Override
    public void unload() {
        rectangle.unload();
    }
}
