package io.github.mightycode.mightylib.resources.map.tiled;

import io.github.mightycode.mightylib.resources.FileMethods;
import io.github.mightycode.mightylib.resources.IResourceReader;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.map.MapWorld;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.utils.Logger;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Reads the worlds of Tiled (.world): the maps placed by their file (relative to the world) and their rectangle, then
 * the maps found by the patterns (a regular expression on the names of the map files of the folder of the world, its
 * two groups the x and y of the map, multiplied then offset). A map of the world must be a registered TileMap: a
 * missing one, an invalid pattern are left out with a warning, a map placed twice keeps its first placement. The
 * world does not depend on its maps: reading it loads none of them. onlyShowAdjacentMaps (a setting of the editor)
 * is ignored.
 */
public final class TiledWorldReader implements IResourceReader<MapWorld> {

    @Override
    public Class<MapWorld> type() {
        return MapWorld.class;
    }

    @Override
    public List<String> extensions() {
        return List.of(".world");
    }

    @Override
    public void read(MapWorld world, Resources resources) {
        String file = world.path();
        JSONObject json = FileMethods.readJSONObject(resources.sources(), file);

        String type = json.optString("type", "world");
        if (!"world".equals(type))
            throw TiledFormat.error(file, "a file of type " + type + ", not a world");

        List<MapWorld.Placement> placements = new ArrayList<>();
        JSONArray maps = json.optJSONArray("maps");
        if (maps != null) {
            for (int i = 0; i < maps.length(); ++i)
                readMap(maps.getJSONObject(i), i, file, resources, placements);
        }

        JSONArray patterns = json.optJSONArray("patterns");
        if (patterns != null) {
            for (int i = 0; i < patterns.length(); ++i)
                readPattern(patterns.getJSONObject(i), i, file, resources, placements);
        }

        world.setPlacements(onceEach(placements, file));
    }

    // A map placed twice (by its file twice, or by its file and a pattern) keeps its first placement
    private static List<MapWorld.Placement> onceEach(List<MapWorld.Placement> placements, String file) {
        List<MapWorld.Placement> once = new ArrayList<>(placements.size());
        Set<String> named = new HashSet<>();
        for (MapWorld.Placement placement : placements) {
            if (named.add(placement.mapName()))
                once.add(placement);
            else
                Logger.Warn(Logger.CATEGORY_RESOURCES, file + ": the map " + placement.path()
                        + " is placed twice: its first placement is kept");
        }

        return once;
    }

    private static void readMap(JSONObject map, int index, String file, Resources resources,
                                List<MapWorld.Placement> placements) {
        String what = "the map " + index;
        if (!map.has("fileName"))
            throw TiledFormat.error(file, what + " has no fileName");

        String reference = map.getString("fileName");
        int x = TiledFormat.requiredInt(map, "x", file, what);
        int y = TiledFormat.requiredInt(map, "y", file, what);
        int width = TiledFormat.requiredInt(map, "width", file, what);
        int height = TiledFormat.requiredInt(map, "height", file, what);
        if (width < 0 || height < 0)
            throw TiledFormat.error(file, what + " has a negative size " + width + " x " + height);

        String logical;
        try {
            logical = TiledFormat.path(file, reference);
        } catch (ResourceException e) {
            Logger.Warn(Logger.CATEGORY_RESOURCES, e.getMessage() + ": the map is left out of the world");
            return;
        }

        TileMap tileMap = tileMap(resources, file, logical);
        if (tileMap == null) {
            Logger.Warn(Logger.CATEGORY_RESOURCES, file + ": the map " + reference + " (" + logical
                    + ") is not a registered tile map: left out of the world");
            return;
        }

        placements.add(new MapWorld.Placement(tileMap.getDataName(), logical, x, y, width, height));
    }

    private static void readPattern(JSONObject pattern, int index, String file, Resources resources,
                                    List<MapWorld.Placement> placements) {
        String what = "the pattern " + index;
        String regexp = pattern.optString("regexp", "");
        Pattern compiled;
        try {
            compiled = Pattern.compile(regexp);
        } catch (PatternSyntaxException e) {
            Logger.Warn(Logger.CATEGORY_RESOURCES, file + ": " + what + " has an invalid regexp " + regexp + " ("
                    + e.getDescription() + "): left out");
            return;
        }
        if (compiled.matcher("").groupCount() < 2) {
            Logger.Warn(Logger.CATEGORY_RESOURCES, file + ": " + what + " " + regexp
                    + " has fewer than two groups (the x and y of the map): left out");
            return;
        }

        int multiplierX = intOr(pattern, "multiplierX", 1, file, what);
        int multiplierY = intOr(pattern, "multiplierY", 1, file, what);
        int offsetX = intOr(pattern, "offsetX", 0, file, what);
        int offsetY = intOr(pattern, "offsetY", 0, file, what);
        int width = intOr(pattern, "mapWidth", multiplierX, file, what);
        int height = intOr(pattern, "mapHeight", multiplierY, file, what);
        if (width < 0 || height < 0)
            throw TiledFormat.error(file, what + " has a negative size " + width + " x " + height);

        for (Map.Entry<String, TileMap> entry : mapsOfFolder(resources, folderOf(file)).entrySet()) {
            String logical = entry.getKey();
            Matcher matcher = compiled.matcher(new BoundedName(logical.substring(logical.lastIndexOf('/') + 1)));
            try {
                if (!matcher.matches())
                    continue;
            } catch (TooManyReadsException e) {
                Logger.Warn(Logger.CATEGORY_RESOURCES, file + ": " + what + " " + regexp + " takes too long on "
                        + logical + " (nested repetitions?): it is not read further");
                return;
            }

            int column;
            int row;
            try {
                column = Integer.parseInt(matcher.group(1));
                row = Integer.parseInt(matcher.group(2));
            } catch (NumberFormatException e) {
                Logger.Warn(Logger.CATEGORY_RESOURCES, file + ": " + what + " matches " + logical
                        + " but its groups are not integers (" + matcher.group(1) + ", " + matcher.group(2)
                        + "): left out");
                continue;
            }

            placements.add(new MapWorld.Placement(entry.getValue().getDataName(), logical,
                    column * multiplierX + offsetX, row * multiplierY + offsetY, width, height));
        }
    }

    // A name of file whose reads are counted: the regexp comes from a file (a mod) and one with nested repetitions would
    // hold its worker for years on a name of a few dozen characters. The same answer on every machine, unlike a delay
    private static final class BoundedName implements CharSequence {
        private static final int MAX_READS = 1_000_000;

        private final String name;
        private int reads;

        private BoundedName(String name) {
            this.name = name;
        }

        @Override
        public int length() { return name.length(); }

        @Override
        public char charAt(int index) {
            if (++reads > MAX_READS)
                throw new TooManyReadsException();
            return name.charAt(index);
        }

        @Override
        public CharSequence subSequence(int start, int end) { return name.substring(start, end); }

        @Override
        public String toString() { return name; }
    }

    private static final class TooManyReadsException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        private TooManyReadsException() {
            super(null, null, false, false);
        }
    }

    // The registered tile map read from this file, null if none
    private static TileMap tileMap(Resources resources, String file, String logical) {
        try {
            return resources.getResourceByPath(TileMap.class, logical);
        } catch (IllegalStateException e) {
            throw TiledFormat.error(file, "the maps of a world need the loader of the tile maps (" + e.getMessage()
                    + ")");
        }
    }

    // The registered tile maps whose file is right in this folder, by logical path in alphabetical order
    private static Map<String, TileMap> mapsOfFolder(Resources resources, String folder) {
        Map<String, TileMap> found = new TreeMap<>();
        for (String name : resources.getResourceNames(TileMap.class)) {
            TileMap map = resources.getResource(TileMap.class, name);
            if (map == null)
                continue;

            for (String path : map.sourcePaths()) {
                if (folderOf(path).equals(folder))
                    found.put(path, map);
            }
        }

        return found;
    }

    // The folder of a logical path, "" at the root
    private static String folderOf(String path) {
        int slash = path.lastIndexOf('/');
        return slash < 0 ? "" : path.substring(0, slash);
    }

    private static int intOr(JSONObject json, String key, int defaultValue, String file, String what) {
        return json.has(key) ? TiledFormat.requiredInt(json, key, file, what) : defaultValue;
    }
}
