package io.github.mightycode.mightylib.entities.internal;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.resources.map.EMapObjectShape;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.resources.map.TileShape;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.utils.Logger;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.List;

/** The collision boxes drawn on a tile of the tile set of a tile object, for the entity made from it. */
public final class TileBoxes {
    private TileBoxes() {}

    /**
     * The boxes of a tile (x, y, width, height) in units from the top left corner of the entity, at its size; the
     * whole entity for a tile without box, as in the grids of the tiles. A zone that is not a rectangle gives its box,
     * a turned object gives its boxes not turned (a WARNING).
     * @return one box at least
     * @throws IllegalArgumentException for a tile that is not in the tile set
     */
    public static List<Vector4f> Of(Entity entity, MapObject object, int tile) {
        List<TileShape> shapes = object.tileShapes(tile);
        if (object.rotation() != 0)
            Logger.Warn(Logger.CATEGORY_ENTITIES, entity + ": its tile object is rotated, its boxes are not");
        List<Vector4f> boxes = new ArrayList<>(Math.max(1, shapes.size()));
        float unitsX = object.width() > 0 ? entity.width() / object.width() : 0;
        float unitsY = object.height() > 0 ? entity.height() / object.height() : 0;
        for (TileShape shape : shapes) {
            // A point, a flat line: nothing to stop with
            if (!(shape.width() * unitsX > 0) || !(shape.height() * unitsY > 0))
                continue;
            if (shape.shape() != EMapObjectShape.RECTANGLE)
                Logger.Warn(Logger.CATEGORY_ENTITIES, entity + ": the zone " + shape.name() + " (" + shape.shape()
                        + ") of the tile " + tile + " of " + object.tileSet().getDataName()
                        + " is not a rectangle, its box is used");
            boxes.add(new Vector4f(shape.x() * unitsX, shape.y() * unitsY, shape.width() * unitsX,
                    shape.height() * unitsY));
        }
        if (boxes.isEmpty())
            boxes.add(new Vector4f(0, 0, entity.width(), entity.height()));
        return boxes;
    }

    /**
     * The boxes of the field {@code tile} of a declaration, for the entity of a tile object.
     * @throws ScriptException for another entity, or a tile that is not in the tile set
     */
    static List<Vector4f> Declared(Entity entity, long tile) {
        MapObject object = entity.mapObject();
        if (object == null || object.tileSet() == null)
            throw new ScriptException("tile: only an entity of a tile object of a map has a tile set");
        try {
            return Of(entity, object, Math.toIntExact(tile));
        } catch (IllegalArgumentException | ArithmeticException e) {
            throw new ScriptException("tile: " + e.getMessage());
        }
    }
}
