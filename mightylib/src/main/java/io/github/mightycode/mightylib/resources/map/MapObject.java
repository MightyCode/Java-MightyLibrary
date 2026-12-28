package io.github.mightycode.mightylib.resources.map;

import org.apiguardian.api.API;
import org.joml.Vector2i;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import static org.apiguardian.api.API.Status.EXPERIMENTAL;

/**
 * An object of an {@link ObjectLayer}, read only: in pixels of the map, y down. Whatever its shape it gives its box,
 * top left corner and size (a tile object too, wherever the editor places it from: its pivot); the points of a
 * polygon or a polyline are relative to the top left of the box. The game decides what each object means (its class,
 * its properties).
 */
@API(status = EXPERIMENTAL)
public final class MapObject {
    private final int id;
    private final String name;
    private final String className;
    private final EMapObjectShape shape;
    private final float x, y, width, height;
    private final float rotation;
    private final float pivotX, pivotY;
    private final float[] points;
    private final TileSet tileSet;
    private final int tileId;
    private final int tileOrientation;
    private final boolean visible;
    private final MapProperties properties;

    private MapObject(Builder builder) {
        id = builder.id;
        name = builder.name;
        className = builder.className;
        shape = builder.shape;
        x = builder.x;
        y = builder.y;
        width = builder.width;
        height = builder.height;
        rotation = builder.rotation;
        pivotX = builder.pivotX;
        pivotY = builder.pivotY;
        points = builder.points;
        tileSet = builder.tileSet;
        tileId = builder.tileId;
        tileOrientation = builder.tileOrientation;
        visible = builder.visible;
        properties = builder.properties;
    }

    // The id is unique in its map (TileMap.object), more than 0
    public static Builder builder(int id) {
        return new Builder(id);
    }

    /**
     * Fills an object: its shape (one of rectangle, ellipse, point, polygon, polyline, tile; a rectangle of size 0
     * by default), its name, class and properties.
     */
    public static final class Builder {
        private final int id;
        private String name = "";
        private String className = "";
        private EMapObjectShape shape = EMapObjectShape.RECTANGLE;
        private float x, y, width, height;
        private float rotation;
        private float pivotX, pivotY;
        private float[] points = new float[0];
        private TileSet tileSet;
        private int tileId = -1;
        private int tileOrientation;
        private boolean visible = true;
        private MapProperties properties = MapProperties.EMPTY;

        private Builder(int id) {
            if (id <= 0)
                throw new IllegalArgumentException("The id of an object is more than 0, got " + id);
            this.id = id;
        }

        public Builder name(String name) {
            this.name = name == null ? "" : name;
            return this;
        }

        public Builder className(String className) {
            this.className = className == null ? "" : className;
            return this;
        }

        public Builder visible(boolean visible) {
            this.visible = visible;
            return this;
        }

        // In degrees, clockwise, around the point the editor placed the object at (see rotation())
        public Builder rotation(float degrees) {
            rotation = degrees;
            return this;
        }

        public Builder properties(MapProperties properties) {
            this.properties = Objects.requireNonNull(properties, "properties");
            return this;
        }

        public Builder rectangle(float x, float y, float width, float height) {
            return box(EMapObjectShape.RECTANGLE, x, y, width, height);
        }

        public Builder ellipse(float x, float y, float width, float height) {
            return box(EMapObjectShape.ELLIPSE, x, y, width, height);
        }

        public Builder point(float x, float y) {
            return box(EMapObjectShape.POINT, x, y, 0, 0);
        }

        // Points (x0, y0, x1, y1...) relative to the origin (x, y): the box is theirs
        public Builder polygon(float x, float y, float[] points) {
            return path(EMapObjectShape.POLYGON, x, y, points);
        }

        public Builder polyline(float x, float y, float[] points) {
            return path(EMapObjectShape.POLYLINE, x, y, points);
        }

        /**
         * A tile drawn in the box (top left corner, size).
         * @param tileId      the tile in its tile set, without orientation (TileSet.getConvertedId)
         * @param orientation flip * 4 + rotation, as the tile sets of the engine encode them
         */
        public Builder tile(float x, float y, float width, float height, TileSet tileSet, int tileId, int orientation) {
            box(EMapObjectShape.TILE, x, y, width, height);
            this.tileSet = Objects.requireNonNull(tileSet, "tileSet");
            this.tileId = tileId;
            this.tileOrientation = orientation;
            return this;
        }

        /**
         * The point the editor placed the object at, which it turns around, in pixels of the map; after the shape,
         * which sets the usual one (the bottom left corner of a tile, the top left one of a box).
         */
        public Builder pivot(float x, float y) {
            pivotX = x;
            pivotY = y;
            return this;
        }

        private Builder box(EMapObjectShape shape, float x, float y, float width, float height) {
            this.shape = shape;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.points = new float[0];
            this.tileSet = null;
            this.tileId = -1;
            this.tileOrientation = 0;
            // A tile is usually placed by its bottom left corner, the others by their top left one
            this.pivotX = x;
            this.pivotY = shape == EMapObjectShape.TILE ? y + height : y;
            return this;
        }

        private Builder path(EMapObjectShape shape, float x, float y, float[] points) {
            float[] copy = points.clone();
            float[] box = ShapeGeometry.boxOf(x, y, copy);
            box(shape, box[0], box[1], box[2], box[3]);
            // The origin of the points, wherever they are around it
            this.pivotX = x;
            this.pivotY = y;
            this.points = copy;
            return this;
        }

        public MapObject build() {
            return new MapObject(this);
        }
    }

    public int id() {
        return id;
    }

    public String name() {
        return name;
    }

    // The class of the editor, "" if none (also properties().className())
    public String className() {
        return className;
    }

    public EMapObjectShape shape() {
        return shape;
    }

    // Left side of the box, in pixels of the map
    public float x() {
        return x;
    }

    // Top side of the box, in pixels of the map (y down)
    public float y() {
        return y;
    }

    public float width() {
        return width;
    }

    public float height() {
        return height;
    }

    /**
     * In degrees, clockwise, around the point the editor placed the object at ({@link #pivotX()}, {@link #pivotY()}).
     * The box is the one before the rotation.
     */
    public float rotation() {
        return rotation;
    }

    /**
     * X of the point the editor placed the object at, which it turns around, in pixels of the map: the left of the box
     * for a box, and for a tile unless its tile set aligns its objects otherwise; the origin of the points of a polygon
     * or a polyline (written in the file, wherever the points are around it).
     */
    public float pivotX() {
        return pivotX;
    }

    /**
     * Y of the point the editor placed the object at, which it turns around, in pixels of the map: the top of the box
     * for a box, its bottom for a tile unless its tile set aligns its objects otherwise, the origin of the points of a
     * polygon or a polyline.
     */
    public float pivotY() {
        return pivotY;
    }

    // Points of a polygon or a polyline, 0 for the other shapes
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

    // The tile set of a tile object, null otherwise
    public TileSet tileSet() {
        return tileSet;
    }

    // The tile of a tile object in its tile set (without orientation), -1 otherwise
    public int tileId() {
        return tileId;
    }

    /**
     * The zones drawn on a tile of the tile set of a tile object (its collision boxes), as the object shows them: in
     * pixels of the map from the top left corner of its box, at its size, with its orientation. For the tile of the
     * object ({@link #tileId()}) or another one of its tile set (the closed tile of a door placed open).
     * @return an empty list for a tile without zone
     * @throws IllegalStateException for an object that is not a tile object
     * @throws IllegalArgumentException for a tile that is not in the tile set
     */
    public List<TileShape> tileShapes(int tile) {
        if (tileSet == null)
            throw new IllegalStateException(this + " is not a tile object: no tile set to read the zones of a tile in");
        Vector2i tiles = tileSet.tilesNumberAxis();
        int count = tiles.x * tiles.y;
        if (tile < 0 || tile >= count)
            throw new IllegalArgumentException("0 to " + (count - 1) + " in the tile set " + tileSet.getDataName()
                    + ", got " + tile);

        List<TileShape> drawn = tileSet.tileShapes(tile);
        Vector2i size = tileSet.tileSize();
        if (drawn.isEmpty() || size.x <= 0 || size.y <= 0)
            return List.of();
        List<TileShape> shapes = new ArrayList<>(drawn.size());
        for (TileShape shape : drawn)
            shapes.add(shape.oriented(tileOrientation, size.x, size.y).scaled(width / size.x, height / size.y));
        return Collections.unmodifiableList(shapes);
    }

    // flip * 4 + rotation of a tile object (TileSet), 0 otherwise
    public int tileOrientation() {
        return tileOrientation;
    }

    public boolean isVisible() {
        return visible;
    }

    public MapProperties properties() {
        return properties;
    }

    /**
     * The box in units of the world (x, y, width, height = the pixels divided by pixelsPerUnit), written in out.
     */
    public Vector4f boxInUnits(float pixelsPerUnit, Vector4f out) {
        return out.set(x / pixelsPerUnit, y / pixelsPerUnit, width / pixelsPerUnit, height / pixelsPerUnit);
    }

    /** The box in units of the world, by the pixels per unit of its map (TileMap.pixelsPerUnit), written in out. */
    public Vector4f boxInUnits(TileMap map, Vector4f out) {
        return boxInUnits(map.pixelsPerUnit(), out);
    }

    @Override
    public String toString() {
        return "MapObject " + id + (name.isEmpty() ? "" : " " + name) + (className.isEmpty() ? "" : " (" + className + ")")
                + " " + shape + " " + x + ", " + y + " " + width + " x " + height;
    }
}
