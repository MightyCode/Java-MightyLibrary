package io.github.mightycode.mightylibdemo.scenes.greenhouse;

import io.github.mightycode.mightylib.graphics.gui.GUI;
import io.github.mightycode.mightylib.inputs.MouseManager;
import org.joml.Vector2f;
import org.joml.Vector4f;

import java.util.function.IntConsumer;

/**
 * A bed of the greenhouse, an element of interface written by the game with the hooks of GUI alone: the group selects
 * it, a validation does its obvious action. It holds a place and a number, the drawings are those of all the beds.
 */
final class BedElement extends GUI {
    private final int bed;
    private final GreenhouseLevel level;
    private final BedDrawings drawings;
    private final MouseManager mouse;
    private final IntConsumer onValidated;
    private final Vector2f cursor = new Vector2f();
    private final float x, side;
    // Moved by the area that scrolls
    private float y;

    BedElement(int bed, GreenhouseLevel level, BedDrawings drawings, MouseManager mouse, float x, float side,
               IntConsumer onValidated) {
        this.bed = bed;
        this.level = level;
        this.drawings = drawings;
        this.mouse = mouse;
        this.x = x;
        this.side = side;
        this.onValidated = onValidated;
    }

    void placeAt(float top) { y = top; }

    int bed() { return bed; }

    float x() { return x; }

    float y() { return y; }

    float side() { return side; }

    @Override
    public boolean GUIMouseSelected() {
        referenceCamera().screenToWorld(mouse.posX(), mouse.posY(), cursor);
        return cursor.x >= x && cursor.x < x + side && cursor.y >= y && cursor.y < y + side;
    }

    @Override
    public void bounds(Vector4f destination) { destination.set(x, y, x + side, y + side); }

    @Override
    public void validated() { onValidated.accept(bed); }

    @Override
    public void display() { drawings.draw(level, bed, x, y, side); }

    @Override
    public void unload() {
        // The drawings are those of all the beds: unloaded by the grid
    }
}
