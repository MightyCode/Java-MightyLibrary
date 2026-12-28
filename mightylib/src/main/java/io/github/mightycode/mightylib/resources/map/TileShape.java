package io.github.mightycode.mightylib.resources.map;

import org.apiguardian.api.API;

import java.util.Objects;

import static org.apiguardian.api.API.Status.EXPERIMENTAL;

/**
 * A zone of a tile of a tile set (a collision box drawn in the editor), read only: in pixels of the tile, y down, its
 * box (top left corner, size) whatever its shape, the points of a polygon or a polyline relative to the top left of
 * the box. {@link TileMap#tileShapes} gives them oriented like the tile placed in the map.
 */
@API(status = EXPERIMENTAL)
public final class TileShape {
    private final EMapObjectShape shape;
    private final float x, y, width, height;
    private final float[] points;
    private final String name;
    private final MapProperties properties;

    private TileShape(EMapObjectShape shape, float x, float y, float width, float height, float[] points,
                      String name, MapProperties properties) {
        if (shape == EMapObjectShape.TILE)
            throw new IllegalArgumentException("A zone of a tile can't be a tile");

        this.shape = Objects.requireNonNull(shape, "shape");
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.points = points;
        this.name = name == null ? "" : name;
        this.properties = Objects.requireNonNull(properties, "properties");
    }

    // A rectangle, an ellipse (its box) or a point (a box of size 0)
    public static TileShape box(EMapObjectShape shape, float x, float y, float width, float height, String name,
                                MapProperties properties) {
        if (shape == EMapObjectShape.POLYGON || shape == EMapObjectShape.POLYLINE)
            throw new IllegalArgumentException("A " + shape + " is made of points: TileShape.path");

        return new TileShape(shape, x, y, width, height, new float[0], name, properties);
    }

    // A polygon or a polyline, its points (x0, y0, x1, y1...) relative to the origin (x, y)
    public static TileShape path(EMapObjectShape shape, float x, float y, float[] points, String name,
                                 MapProperties properties) {
        if (shape != EMapObjectShape.POLYGON && shape != EMapObjectShape.POLYLINE)
            throw new IllegalArgumentException("Only a polygon or a polyline is made of points, not a " + shape);

        float[] copy = points.clone();
        float[] box = ShapeGeometry.boxOf(x, y, copy);
        return new TileShape(shape, box[0], box[1], box[2], box[3], copy, name, properties);
    }

    public EMapObjectShape shape() {
        return shape;
    }

    // Left side of the box, in pixels of the tile
    public float x() {
        return x;
    }

    // Top side of the box, in pixels of the tile (y down)
    public float y() {
        return y;
    }

    public float width() {
        return width;
    }

    public float height() {
        return height;
    }

    public int pointCount() {
        return points.length / 2;
    }

    // Relative to the left side of the box
    public float pointX(int point) {
        return points[point * 2];
    }

    // Relative to the top side of the box
    public float pointY(int point) {
        return points[point * 2 + 1];
    }

    public String name() {
        return name;
    }

    public MapProperties properties() {
        return properties;
    }

    /**
     * This zone where a tile of this size drawn with this orientation (flip * 4 + rotation, TileSet) shows it: itself
     * for orientation 0, a new zone otherwise.
     */
    public TileShape oriented(int orientation, float tileWidth, float tileHeight) {
        if (orientation % 16 == 0)
            return this;

        float[] corners = new float[4];
        ShapeGeometry.orient(x, y, orientation, tileWidth, tileHeight, corners, 0);
        ShapeGeometry.orient(x + width, y + height, orientation, tileWidth, tileHeight, corners, 2);
        float left = Math.min(corners[0], corners[2]), top = Math.min(corners[1], corners[3]);
        float boxWidth = Math.abs(corners[2] - corners[0]), boxHeight = Math.abs(corners[3] - corners[1]);

        if (points.length == 0)
            return new TileShape(shape, left, top, boxWidth, boxHeight, points, name, properties);

        float[] moved = new float[points.length];
        for (int i = 0; i < points.length; i += 2) {
            ShapeGeometry.orient(x + points[i], y + points[i + 1], orientation, tileWidth, tileHeight, moved, i);
            moved[i] -= left;
            moved[i + 1] -= top;
        }

        return new TileShape(shape, left, top, boxWidth, boxHeight, moved, name, properties);
    }

    // This zone of a tile drawn larger or smaller, from its top left corner
    TileShape scaled(float scaleX, float scaleY) {
        if (scaleX == 1 && scaleY == 1)
            return this;

        float[] moved = points.clone();
        for (int i = 0; i < moved.length; i += 2) {
            moved[i] *= scaleX;
            moved[i + 1] *= scaleY;
        }
        return new TileShape(shape, x * scaleX, y * scaleY, width * scaleX, height * scaleY, moved, name, properties);
    }

    @Override
    public String toString() {
        return "TileShape " + shape + " " + x + ", " + y + " " + width + " x " + height;
    }
}
