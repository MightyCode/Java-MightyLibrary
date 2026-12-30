package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.resources.map.EMapObjectShape;
import io.github.mightycode.mightylib.resources.map.MapObject;

// The points of an object of a map in units of the world: pixels of the map over its pixels per unit, plus the offset
// of its group, turned by the rotation of the object around the point the editor placed it at (as Tiled)
final class MapObjectPoints {
    private MapObjectPoints() {
    }

    // The point of a polygon or a polyline, out = {x, y}
    static void point(MapObject object, int index, float pixelsPerUnit, float offsetX, float offsetY, float[] out) {
        turned(object, object.x() + object.pointX(index), object.y() + object.pointY(index), pixelsPerUnit, offsetX,
                offsetY, out);
    }

    // Where an object stands on a route: a point at its position, any other shape at the center of its box
    static void anchor(MapObject object, float pixelsPerUnit, float offsetX, float offsetY, float[] out) {
        if (object.shape() == EMapObjectShape.POINT)
            turned(object, object.x(), object.y(), pixelsPerUnit, offsetX, offsetY, out);
        else
            turned(object, object.x() + object.width() / 2, object.y() + object.height() / 2, pixelsPerUnit, offsetX,
                    offsetY, out);
    }

    // The editor turns a box around the point it is placed at, an occluder or a zone turns around its center:
    // the offset from the corner of the entity to the corner of its box not turned, moved to that center, out = {x, y}
    static void turnedOffset(MapObject object, EntitySpawnContext context, float[] out) {
        anchor(object, context.map().pixelsPerUnit(), context.group().offsetX(), context.group().offsetY(), out);
        out[0] -= context.width() / 2 + context.x();
        out[1] -= context.height() / 2 + context.y();
    }

    // A point given in pixels of the map, turned around the pivot of the object, in units of the world
    static void turned(MapObject object, float pixelX, float pixelY, float pixelsPerUnit, float offsetX,
                       float offsetY, float[] out) {
        float pivotX = object.pivotX();
        float pivotY = object.pivotY();
        // Clockwise with y down; no rotation leaves the point as it is (cos 1, sin 0)
        double radians = Math.toRadians(object.rotation());
        double cos = Math.cos(radians);
        double sin = Math.sin(radians);
        double dx = pixelX - pivotX;
        double dy = pixelY - pivotY;
        float x = (float) (pivotX + dx * cos - dy * sin);
        float y = (float) (pivotY + dx * sin + dy * cos);
        out[0] = x / pixelsPerUnit + offsetX;
        out[1] = y / pixelsPerUnit + offsetY;
    }
}
