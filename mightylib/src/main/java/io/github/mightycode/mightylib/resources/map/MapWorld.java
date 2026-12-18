package io.github.mightycode.mightylib.resources.map;

import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.SingleSourceDataType;
import org.apiguardian.api.API;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static org.apiguardian.api.API.Status.EXPERIMENTAL;

/**
 * A world of tile maps as a resource: the rectangle of each map in the world, in pixels, read from a file of a level
 * editor (a reader per format, Tiled's .world by Tiled.register). The world names its maps by their resource name
 * and path only: reading it loads no map. The game uses the positions (spawning a map at its offset) or keeps every
 * map at (0, 0) and asks the world for the neighbours of the current one (MapWorldPreloader).
 */
@API(status = EXPERIMENTAL)
public final class MapWorld extends SingleSourceDataType {
    /**
     * A map placed in the world: the name and logical path of its TileMap and its rectangle in pixels of the world
     * (x to the right, y downwards, like the maps of Tiled). Immutable.
     */
    @API(status = EXPERIMENTAL)
    public static final class Placement {
        private final String mapName;
        private final String path;
        private final int x;
        private final int y;
        private final int width;
        private final int height;

        /**
         * @param mapName the name of the TileMap resource
         * @param path    the logical path of the file of the map
         * @throws IllegalArgumentException if the width or the height is negative
         */
        public Placement(String mapName, String path, int x, int y, int width, int height) {
            if (width < 0 || height < 0)
                throw new IllegalArgumentException("The map " + mapName + " has a negative size " + width + " x "
                        + height);

            this.mapName = Objects.requireNonNull(mapName, "mapName");
            this.path = Objects.requireNonNull(path, "path");
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
        }

        public String mapName() {
            return mapName;
        }

        public String path() {
            return path;
        }

        public int x() {
            return x;
        }

        public int y() {
            return y;
        }

        public int width() {
            return width;
        }

        public int height() {
            return height;
        }

        // Left and top edges inside, right and bottom edges outside
        public boolean contains(float pointX, float pointY) {
            return pointX >= x && pointX < x + width && pointY >= y && pointY < y + height;
        }

        /**
         * True if the other map faces this one along an edge, at most margin pixels away (0: touching), or overlaps
         * it. Two maps that share only a corner, or face each other only diagonally, are not neighbours.
         */
        public boolean isNeighbour(Placement other, float margin) {
            float overlapX = Math.min(x + width, other.x + other.width) - (float) Math.max(x, other.x);
            float overlapY = Math.min(y + height, other.y + other.height) - (float) Math.max(y, other.y);

            return (overlapX > 0 && overlapY >= -margin) || (overlapY > 0 && overlapX >= -margin);
        }

        @Override
        public String toString() {
            return mapName + " (" + x + ", " + y + ", " + width + " x " + height + ")";
        }
    }

    // Immutable snapshot, replaced as a whole: written by the reader (maybe on a worker) or a reload, read by any thread
    private static final class Content {
        static final Content EMPTY = new Content(Collections.emptyList());

        final List<Placement> placements;
        final Map<String, Integer> indexByName;

        // A map named twice keeps its first placement only
        Content(List<Placement> placements) {
            List<Placement> kept = new ArrayList<>(placements.size());
            Map<String, Integer> index = new HashMap<>();
            for (Placement placement : placements) {
                if (index.putIfAbsent(placement.mapName, kept.size()) == null)
                    kept.add(placement);
            }
            this.placements = Collections.unmodifiableList(kept);
            this.indexByName = index;
        }
    }

    private volatile Content content = Content.EMPTY;

    public MapWorld(String dataName, String path) {
        super(TYPE_SET_UP.THREAD_CONTEXT, dataName, path);
    }

    /**
     * Sets the maps of the world, in the order of its file (the reader, maybe on a worker). A map named twice keeps
     * its first placement only: the others are left out of every query.
     */
    public void setPlacements(List<Placement> placements) {
        content = new Content(placements);
    }

    /**
     * The maps of the world in the order of its file, each named once; unmodifiable, replaced as a whole when the
     * world is read again.
     */
    public List<Placement> placements() {
        return content.placements;
    }

    /**
     * The placement of this map in the world.
     * @return null if the world does not have this map
     */
    public Placement placement(String mapName) {
        Content current = content;
        Integer index = current.indexByName.get(mapName);
        return index == null ? null : current.placements.get(index);
    }

    /** True if the world places this map (a TileMap name). */
    public boolean contains(String mapName) {
        return content.indexByName.containsKey(mapName);
    }

    /**
     * The first map, in the order of the file, whose rectangle contains this point of the world, null if none. No
     * allocation.
     */
    public Placement mapAt(float x, float y) {
        List<Placement> placements = content.placements;
        for (int i = 0; i < placements.size(); ++i) {
            Placement placement = placements.get(i);
            if (placement.contains(x, y))
                return placement;
        }

        return null;
    }

    /**
     * Fills out (cleared first) with the maps reached from this one by at most depth steps from a map to a neighbour
     * of it (Placement.isNeighbour), without the map itself: the closest first, then in the order of the file.
     * @param margin pixels between two maps that still makes them neighbours, 0 for touching maps only
     * @param depth  0 for none, 1 for the neighbours of the map, 2 for their neighbours too...
     * @return false if the world does not have this map (out stays empty)
     */
    public boolean neighbours(String mapName, float margin, int depth, List<Placement> out) {
        out.clear();
        Content current = content;
        Integer start = current.indexByName.get(mapName);
        if (start == null)
            return false;

        List<Placement> placements = current.placements;
        boolean[] reached = new boolean[placements.size()];
        reached[start] = true;
        // Breadth first: out holds the maps found so far, the last ring is the one to expand
        int ringStart = -1;
        int ringEnd = -1;
        for (int step = 0; step < depth; ++step) {
            int added = 0;
            for (int i = 0; i < placements.size(); ++i) {
                if (reached[i])
                    continue;

                if (touchesRing(placements.get(i), placements, start, out, ringStart, ringEnd, margin)) {
                    reached[i] = true;
                    out.add(placements.get(i));
                    ++added;
                }
            }
            if (added == 0)
                break;

            ringStart = ringEnd == -1 ? 0 : ringEnd;
            ringEnd = out.size();
        }

        return true;
    }

    // True if the candidate is a neighbour of a map of the last ring (the start map before the first ring)
    private static boolean touchesRing(Placement candidate, List<Placement> placements, int start,
                                       List<Placement> out, int ringStart, int ringEnd, float margin) {
        if (ringStart == -1)
            return placements.get(start).isNeighbour(candidate, margin);

        for (int i = ringStart; i < ringEnd; ++i) {
            if (out.get(i).isNeighbour(candidate, margin))
                return true;
        }

        return false;
    }

    @Override
    protected DataType createReloadCopy() {
        return new MapWorld(getDataName(), path());
    }

    @Override
    protected void swapContent(DataType copy) {
        MapWorld other = (MapWorld) copy;
        Content previous = content;
        content = other.content;
        other.content = previous;
    }

    @Override
    protected boolean internLoad() {
        return true;
    }

    @Override
    protected void internUnload() {
        content = Content.EMPTY;
    }

    @Override
    protected void describeDetails(JSONObject details) {
        JSONArray maps = new JSONArray();
        for (Placement placement : content.placements) {
            maps.put(new JSONObject()
                    .put("map", placement.mapName)
                    .put("path", placement.path)
                    .put("x", placement.x)
                    .put("y", placement.y)
                    .put("width", placement.width)
                    .put("height", placement.height));
        }
        details.put("maps", maps);
    }
}
