package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.renderer._2D.light.EOccluderLight2D;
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
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoCamera;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;

/**
 * Reference scene of the image tests (ReferenceImagesGLTest): the 2D light and its shadows. Three times the same room
 * side by side, its light faded in the occluders, then dark, then lit whole: an oval lamp, a bar turned by 5 degrees
 * and one by 20, a stair of pixel art, a thin platform, tiles. Still: no help text, no counter. Do not change it
 * without generating its references again (tools/references.py --update).
 */
public class ReferenceLighting2D extends Scene {
    // The rooms, on whole tiles: the lamp of one never reaches the next
    private static final int TILE = 16;
    private static final int ROOM_TILES = 13;
    private static final float ROOM = ROOM_TILES * TILE;
    private static final float LEFT = TILE;
    private static final int ROWS = 22;
    private static final float DEPTH = 10;
    private static final Color4f WALL = new Color4f(0.75f, 0.6f, 0.45f, 1f);

    private final List<RectangleRenderer> rectangles = new ArrayList<>();
    private Lighting2D lighting;

    @Override
    public void launch(String[] args) {
        DemoCamera.free(this);
        setClearColor(0f, 0f, 0f, 1f);
        lighting = enableLighting2D().setAmbient(new Color4f(0.03f, 0.03f, 0.06f, 1f)).setShadowDepth(DEPTH);
        rectangle(320, 180, 640, 360, 0f, new Color4f(0.6f, 0.6f, 0.62f, 1f));

        ArrayArcadeGrid tiles = new ArrayArcadeGrid(1 + 3 * ROOM_TILES, ROWS, TILE);
        lighting.addOccluderGrid(OccluderGrids.of(tiles, 1f));
        for (EOccluderLight2D look : EOccluderLight2D.values())
            room(tiles, look);
        for (int row = 0; row < tiles.rows(); ++row) {
            for (int column = 0; column < tiles.columns(); ++column) {
                if (tiles.cell(column, row) == EArcadeCell.SOLID)
                    rectangle((column + 0.5f) * TILE, (row + 0.5f) * TILE, TILE, TILE, 0f, WALL);
            }
        }
    }

    private void room(ArrayArcadeGrid tiles, EOccluderLight2D look) {
        int firstTile = 1 + look.ordinal() * ROOM_TILES;
        float x = LEFT + look.ordinal() * ROOM;
        lighting.add(new PointLight2D(ROOM, 380).setFalloff(1f).setSource(26, 10).setIntensity(1.5f)
                .setColor(new Color4f(1f, 0.92f, 0.75f, 1f)).setShadows(true).setOccluderLight(look)
                .setPosition(x + ROOM * 0.5f, 130));

        // The bars, over the lamp and at its right
        occluder(x + 70, 62, 84, 12, 5);
        occluder(x + 168, 96, 60, 12, 20);
        // A thin platform, at its left
        occluder(x + 38, 150.5f, 44, 3, 0);
        // The stair: one pixel down every three
        for (int i = 0; i < 20; ++i)
            occluder(x + 73.5f + i * 3, 205 + i * 0.5f, 3, 30 - i, 0);
        // Tiles: a wall with a notch at the right, a step at the left, a block alone under the stair
        tiles.fill(firstTile + 10, 9, 2, 5, EArcadeCell.SOLID).set(firstTile + 10, 11, EArcadeCell.EMPTY);
        tiles.fill(firstTile + 1, 13, 3, 1, EArcadeCell.SOLID).set(firstTile + 1, 12, EArcadeCell.SOLID);
        tiles.fill(firstTile + 8, 15, 2, 1, EArcadeCell.SOLID);
    }

    // An occluder of the engine and its drawing, by their center
    private void occluder(float x, float y, float width, float height, float degrees) {
        float radians = (float) Math.toRadians(degrees);
        lighting.addOccluder(new Occluder2D(width, height).setPosition(x, y).setRotation(radians));
        rectangle(x, y, width, height, radians, WALL);
    }

    private void rectangle(float x, float y, float width, float height, float radians, Color4f color) {
        RectangleRenderer rectangle = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
        rectangle.setColorMode(color);
        rectangle.setReferenceDirection(EDirection.None);
        rectangle.setSizePix(width, height);
        rectangle.setPosition(new Vector2f(x, y));
        rectangle.setRotationZ(radians);
        rectangles.add(rectangle);
    }

    @Override
    public void update() {
        super.update();

        if (context().getInputManager().inputPressed(ActionId.ESCAPE))
            DemoScenes.OpenMenu(sceneManager());
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();
        for (RectangleRenderer rectangle : rectangles)
            rectangle.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();
        for (RectangleRenderer rectangle : rectangles)
            rectangle.unload();
        rectangles.clear();
    }
}
