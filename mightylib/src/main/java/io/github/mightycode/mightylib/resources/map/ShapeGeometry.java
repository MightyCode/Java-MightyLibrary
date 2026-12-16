package io.github.mightycode.mightylib.resources.map;

// The box of points given relative to an origin, and the points made relative to the top left of the box; the
// orientation of a point in a tile, as TileMapRenderer draws the tile
final class ShapeGeometry {
    private ShapeGeometry() {}

    // {x, y, width, height} of the points (x0, y0, x1, y1...) placed at the origin; the points made relative to it
    static float[] boxOf(float originX, float originY, float[] points) {
        if (points.length == 0 || points.length % 2 != 0)
            throw new IllegalArgumentException("A polygon or a polyline needs pairs of coordinates, got "
                    + points.length + " values");

        float minX = Float.POSITIVE_INFINITY, minY = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;
        for (int i = 0; i < points.length; i += 2) {
            minX = Math.min(minX, points[i]);
            maxX = Math.max(maxX, points[i]);
            minY = Math.min(minY, points[i + 1]);
            maxY = Math.max(maxY, points[i + 1]);
        }
        for (int i = 0; i < points.length; i += 2) {
            points[i] -= minX;
            points[i + 1] -= minY;
        }

        return new float[]{originX + minX, originY + minY, maxX - minX, maxY - minY};
    }

    /**
     * A point of a tile of this size (pixels of the tile, y down) where the tile drawn with this orientation
     * (flip * 4 + rotation, TileSet) shows it: the flips first (1 horizontal, 2 vertical, 3 both), then the quarter
     * turns, each moving the top left corner to the top right one. Written in out[index], out[index + 1].
     */
    static void orient(float x, float y, int orientation, float width, float height, float[] out, int index) {
        float nx = width == 0 ? 0 : x / width;
        float ny = height == 0 ? 0 : y / height;
        int flip = (orientation / 4) % 4;
        if (flip == 1 || flip == 3)
            nx = 1 - nx;
        if (flip == 2 || flip == 3)
            ny = 1 - ny;

        for (int turn = orientation % 4; turn > 0; --turn) {
            float previousX = nx;
            nx = 1 - ny;
            ny = previousX;
        }

        out[index] = nx * width;
        out[index + 1] = ny * height;
    }
}
