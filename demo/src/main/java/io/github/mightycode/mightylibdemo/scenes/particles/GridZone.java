package io.github.mightycode.mightylibdemo.scenes.particles;

import io.github.mightycode.mightylib.graphics.particles.Particles2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.physics.arcade.ArrayArcadeGrid;
import io.github.mightycode.mightylib.physics.arcade.EArcadeCell;
import io.github.mightycode.mightylib.resources.particles.ParticleEffectData;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;

/**
 * Particles against the grid of the physics: drops that die on it and splash, balls that bounce. The grid has a floor
 * and walls, a slab one way (crossed from below, landed on from above) and steps made of half cells (boxes).
 */
public final class GridZone {
    // World units, one pixel each
    private static final int CELL = 20;
    private static final Color4f SOLID = new Color4f(0.36f, 0.4f, 0.46f, 1f);
    private static final Color4f ONE_WAY = new Color4f(0.5f, 0.42f, 0.28f, 1f);

    private final DemoZoneArea area;
    private final List<RectangleRenderer> cells = new ArrayList<>();
    private ArrayArcadeGrid grid;

    public GridZone(float[] rect) {
        area = new DemoZoneArea(rect);
    }

    public void launch(Particles2D particles, ParticleEffectData rain) {
        area.launch();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 18)
                .setText("Drops die on the grid and splash, balls bounce; a one-way slab, steps of half cells");
        int columns = (int) area.width() / CELL;
        int rows = (int) area.height() / CELL;
        grid = new ArrayArcadeGrid(columns, rows, CELL).setOrigin((int) area.x(), (int) area.y());
        solid(0, rows - 1, columns, 1);
        solid(0, 5, 1, rows - 6);
        solid(columns - 1, 5, 1, rows - 6);
        solid(4, rows - 5, 5, 1);
        grid.fill(12, rows - 7, 6, 1, EArcadeCell.ONE_WAY);
        cell(12, rows - 7, 6 * CELL, 5, 0, ONE_WAY);
        for (int i = 0; i < 4; ++i) {
            // Each step: the lower half of a cell
            grid.setBoxes(21 + i, rows - 3 - i, EArcadeCell.SOLID, 0, CELL / 2, CELL, CELL / 2);
            cell(21 + i, rows - 3 - i, CELL, CELL / 2f, CELL / 2f, SOLID);
        }
        particles.setGrid(grid, 1);
        particles.stream(rain, area.centerX(), area.y() + 70);
    }

    private void solid(int column, int row, int width, int height) {
        grid.fill(column, row, width, height, EArcadeCell.SOLID);
        cell(column, row, width * CELL, height * CELL, 0, SOLID);
    }

    private void cell(int column, int row, float width, float height, float top, Color4f color) {
        RectangleRenderer rectangle = new RectangleRenderer("colorShape2D");
        rectangle.setColorMode(color);
        rectangle.setSizePix(width, height);
        rectangle.setPosition(new Vector2f(area.x() + column * CELL, area.y() + row * CELL + top));
        cells.add(rectangle);
    }

    public void display() {
        area.display();
        for (RectangleRenderer cell : cells)
            cell.display();
    }

    public void unload() {
        area.unload();
        for (RectangleRenderer cell : cells)
            cell.unload();
        cells.clear();
    }
}
