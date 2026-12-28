package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Occluder2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.OccluderGrids;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.PointLight2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.physics.arcade.ArrayArcadeGrid;
import io.github.mightycode.mightylib.physics.arcade.EArcadeCell;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;

/**
 * Shadows of the 2D lighting: a torch with shadows in a room, a wall of cells that stops its light (an arcade grid
 * used as an occluder grid) and a door (an occluder) that opens.
 */
// @start region=scene
public class ShadowedRoom extends Scene {
    static final int CELL = 16;

    private Occluder2D door;

    @Override
    public void launch(String[] args) {
        setClearColor(0.5f, 0.5f, 0.55f);

        Lighting2D lighting = enableLighting2D();
        lighting.setAmbient(new Color4f(0.05f, 0.05f, 0.1f, 1f));
        // The face of the walls lit, faded over one cell
        lighting.setShadowDepth(CELL);

        // A wall in the column 12, rows 0 to 14, with a doorway in the rows 6 to 8
        ArrayArcadeGrid walls = new ArrayArcadeGrid(25, 15, CELL).fill(12, 0, 1, 15, EArcadeCell.SOLID)
                .fill(12, 6, 1, 3, EArcadeCell.EMPTY);
        // The camera of the scene has 1 pixel per unit: the grid too
        lighting.addOccluderGrid(OccluderGrids.of(walls, 1f));
        wall(12 * CELL, 0, CELL, 6 * CELL);
        wall(12 * CELL, 9 * CELL, CELL, 6 * CELL);

        // The door in the doorway, closed: an occluder of the size of the doorway
        door = new Occluder2D(CELL, 3 * CELL).setPosition(12 * CELL + CELL / 2f, 7.5f * CELL);
        lighting.addOccluder(door);

        // Only the lights with shadows are stopped by the walls
        PointLight2D torch = new PointLight2D(360, 360);
        torch.setColor(new Color4f(1f, 0.75f, 0.4f, 1f)).setIntensity(1.5f).setShadows(true).setPosition(100, 120);
        lighting.add(torch);
    }

    private void wall(float x, float y, float width, float height) {
        RectangleRenderer wall = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
        wall.setColorMode(new Color4f(0.6f, 0.55f, 0.5f, 1f));
        wall.setSizePix(width, height);
        wall.setPosition(new Vector2f(x, y));
        addDisplayable(wall);
    }

    /** Opens or closes the door: an occluder turned off stops nothing. */
    public void setDoorOpen(boolean open) {
        door.setEnabled(!open);
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();
        super.display();
        setAndDisplayRealScene();
    }
}
// @end
