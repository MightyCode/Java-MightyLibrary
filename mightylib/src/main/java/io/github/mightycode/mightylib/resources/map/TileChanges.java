package io.github.mightycode.mightylib.resources.map;

import org.apiguardian.api.API;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * The tiles a game has changed in a map (a wall broken, a ground dug), kept apart from the map: only the cells that
 * differ from it, written with the save ({@code EntityStates.tiles}). Changed and read through a {@link TileMapInstance}.
 * <p>
 * A tile is named by its tile set, its place in it and its orientation, a layer by the id its editor gives (by its
 * number among the tile layers without one): the map may be edited after the save was written. What the map no longer
 * has is kept, and not shown.
 * <p>
 * JSON, the cells in a flat list ({@code x, y, tile, orientation}, or {@code x, y} for the cells emptied):
 * {@code [{"layer": 3, "tileset": "walls", "cells": [4, 2, 17, 0]}, {"layer": 3, "cells": [5, 2]}]}, with
 * {@code "tileLayer": 0} (its number) for a layer without id. One thread, the one of the world.
 */
@API(status = API.Status.EXPERIMENTAL)
public final class TileChanges {
    private static final int ORIENTATIONS = 16;
    // Layers with an id first, then those named by their number
    private static final Comparator<Integer> LAYER_ORDER = Comparator.<Integer, Boolean>comparing(key -> key < 0)
            .thenComparing(key -> key < 0 ? ~key : key);

    // A tile by its names, or the empty one (no tile set)
    static final class Tile {
        static final Tile EMPTY = new Tile(null, -1, 0);

        final String tileset;
        final int id;
        final int orientation;

        Tile(String tileset, int id, int orientation) {
            this.tileset = tileset;
            this.id = id;
            this.orientation = orientation;
        }

        @Override
        public boolean equals(Object object) {
            if (!(object instanceof Tile))
                return false;
            Tile other = (Tile) object;
            return id == other.id && orientation == other.orientation && Objects.equals(tileset, other.tileset);
        }

        @Override
        public int hashCode() {
            return 31 * (31 * id + orientation) + Objects.hashCode(tileset);
        }
    }

    // The cells of each layer (LayerKey, then CellKey); no layer without cell
    private final Map<Integer, Map<Long, Tile>> layers = new TreeMap<>(LAYER_ORDER);
    private int count;
    // Increased at each change: an instance compares it to the one it has applied
    private int version;
    // The sum of the hashes of the cells, followed at each change: read at each tick of a replay
    private int hash;

    /** No change. */
    public TileChanges() {}

    // The id of a layer, or ~number for a layer without id (always negative)
    static int LayerKey(TileLayer layer) {
        return layer.id() > 0 ? layer.id() : ~layer.tileLayerNumber();
    }

    // Row then column: the natural order of the keys is the one of the file
    static long CellKey(int x, int y) {
        return ((long) y << 32) | x;
    }

    static int CellX(long cell) {
        return (int) cell;
    }

    static int CellY(long cell) {
        return (int) (cell >> 32);
    }

    /** True when every tile is the one of the map. */
    public boolean isEmpty() {
        return count == 0;
    }

    /** The cells changed, in all the layers. */
    public int count() {
        return count;
    }

    /** Forgets every change: the map as its file gives it, seen at once by its instances. */
    public void clear() {
        if (count == 0)
            return;
        layers.clear();
        count = 0;
        hash = 0;
        ++version;
    }

    /**
     * Gives the tiles of a tile set to another name: in the conversion of a save (ISaveUpgrade), for a tile set whose
     * resource was renamed. Nothing for a tile set no change names.
     */
    public void renameTileset(String from, String to) {
        CheckTileset(to);
        if (to.equals(from))
            return;

        boolean renamed = false;
        for (Map.Entry<Integer, Map<Long, Tile>> layer : layers.entrySet()) {
            for (Map.Entry<Long, Tile> cell : layer.getValue().entrySet()) {
                Tile tile = cell.getValue();
                if (tile.tileset != null && tile.tileset.equals(from)) {
                    Tile named = new Tile(to, tile.id, tile.orientation);
                    cell.setValue(named);
                    hash += CellHash(layer.getKey(), cell.getKey(), named)
                            - CellHash(layer.getKey(), cell.getKey(), tile);
                    renamed = true;
                }
            }
        }
        if (renamed)
            ++version;
    }

    /**
     * Gives the changes of a layer to another one, both by the id of their editor: in the conversion of a save
     * (ISaveUpgrade), for a layer made again in its map. Nothing for a layer without change.
     *
     * @throws IllegalArgumentException for an id that is not more than 0
     * @throws IllegalStateException    if the other layer has changes: nothing is moved
     */
    public void moveLayer(int from, int to) {
        if (from <= 0 || to <= 0)
            throw new IllegalArgumentException("Not the id of a layer: " + Math.min(from, to));
        if (from == to || !layers.containsKey(from))
            return;
        if (layers.containsKey(to))
            throw new IllegalStateException("The changes of the layer " + from + " can't be moved to the layer " + to
                    + ", which has some");
        Map<Long, Tile> cells = layers.remove(from);
        layers.put(to, cells);
        for (Map.Entry<Long, Tile> cell : cells.entrySet())
            hash += CellHash(to, cell.getKey(), cell.getValue()) - CellHash(from, cell.getKey(), cell.getValue());
        ++version;
    }

    int version() {
        return version;
    }

    // The cells of each layer, by LayerKey then CellKey: read only
    Map<Integer, Map<Long, Tile>> layers() {
        return layers;
    }

    void put(int layerKey, int x, int y, Tile tile) {
        long cell = CellKey(x, y);
        Tile previous = layers.computeIfAbsent(layerKey, ignored -> new HashMap<>()).put(cell, tile);
        if (previous == null)
            ++count;
        else if (previous.equals(tile))
            return;
        else
            hash -= CellHash(layerKey, cell, previous);
        hash += CellHash(layerKey, cell, tile);
        ++version;
    }

    void remove(int layerKey, int x, int y) {
        Map<Long, Tile> cells = layers.get(layerKey);
        Tile previous = cells == null ? null : cells.remove(CellKey(x, y));
        if (previous == null)
            return;
        hash -= CellHash(layerKey, CellKey(x, y), previous);
        if (cells.isEmpty())
            layers.remove(layerKey);
        --count;
        ++version;
    }

    // JSON

    /** The changes in JSON (see the class), always in the same order: layer, tile set, row, column. */
    public JSONArray toJson() {
        JSONArray json = new JSONArray();
        for (Map.Entry<Integer, Map<Long, Tile>> layer : layers.entrySet()) {
            Map<Long, Tile> cells = layer.getValue();
            long[] order = new long[cells.size()];
            int size = 0;
            for (long cell : cells.keySet())
                order[size++] = cell;
            Arrays.sort(order);

            Map<String, JSONArray> byTileset = new TreeMap<>(Comparator.nullsLast(Comparator.naturalOrder()));
            for (long cell : order) {
                Tile tile = cells.get(cell);
                JSONArray list = byTileset.computeIfAbsent(tile.tileset, ignored -> new JSONArray());
                list.put(CellX(cell)).put(CellY(cell));
                if (tile.tileset != null)
                    list.put(tile.id).put(tile.orientation);
            }

            int key = layer.getKey();
            for (Map.Entry<String, JSONArray> tileset : byTileset.entrySet()) {
                // A null tile set puts nothing
                json.put(new JSONObject().put(key < 0 ? "tileLayer" : "layer", key < 0 ? ~key : key)
                        .putOpt("tileset", tileset.getKey()).put("cells", tileset.getValue()));
            }
        }
        return json;
    }

    /**
     * The changes written by {@link #toJson}.
     *
     * @throws IllegalArgumentException when the JSON is not a list of changes (a part missing, a number out of its
     *                                  range, a cell twice in a layer)
     */
    public static TileChanges FromJson(JSONArray json) {
        TileChanges changes = new TileChanges();
        try {
            for (int i = 0; i < json.length(); ++i)
                changes.read(json.getJSONObject(i));
        } catch (JSONException e) {
            throw new IllegalArgumentException("Not a list of tile changes: " + e.getMessage(), e);
        }
        return changes;
    }

    private void read(JSONObject json) {
        if (json.has("layer") == json.has("tileLayer"))
            throw new IllegalArgumentException("Tile changes need either a layer or a tileLayer: " + json.keySet());
        int layerKey = json.has("layer") ? Number(json.get("layer"), 1, "layer")
                : ~Number(json.get("tileLayer"), 0, "tileLayer");

        String tileset = null;
        if (json.has("tileset"))
            tileset = CheckTileset(json.getString("tileset"));

        JSONArray cells = json.getJSONArray("cells");
        int length = tileset == null ? 2 : 4;
        if (cells.length() % length != 0)
            throw new IllegalArgumentException("Tile changes whose cells are not made of " + length + " numbers each: "
                    + cells.length() + " numbers");

        Iterator<Object> numbers = cells.iterator();
        while (numbers.hasNext()) {
            int x = Number(numbers.next(), 0, "column"), y = Number(numbers.next(), 0, "row");
            Tile tile = Tile.EMPTY;
            if (tileset != null) {
                int id = Number(numbers.next(), 0, "tile"), orientation = Number(numbers.next(), 0, "orientation");
                if (orientation >= ORIENTATIONS)
                    throw new IllegalArgumentException("The orientation of a tile changed is not less than "
                            + ORIENTATIONS + ": " + orientation);
                tile = new Tile(tileset, id, orientation);
            }

            int before = count;
            put(layerKey, x, y, tile);
            if (count == before)
                throw new IllegalArgumentException("The cell (" + x + ", " + y + ") is changed twice in a layer");
        }
    }

    // Strict: a text or a decimal number is not converted
    private static int Number(Object value, int min, String what) {
        if (!(value instanceof Integer) || (Integer) value < min)
            throw new IllegalArgumentException("The " + what + " of a tile change is not an integer of at least " + min
                    + ": " + value);
        return (Integer) value;
    }

    private static String CheckTileset(String name) {
        if (Objects.requireNonNull(name, "tileset").isEmpty())
            throw new IllegalArgumentException("A tile set of tile changes without name");
        return name;
    }

    // Spread over the 32 bits: the cells are summed, and close ones would compensate each other
    private static int CellHash(int layerKey, long cell, Tile tile) {
        long mixed = (cell * 31 + layerKey) * 0x9E3779B97F4A7C15L + tile.hashCode();
        mixed = (mixed ^ (mixed >>> 32)) * 0xD6E8FEB86659FD93L;
        return (int) (mixed ^ (mixed >>> 32));
    }

    /** True for the same tiles changed at the same cells. */
    @Override
    public boolean equals(Object object) {
        if (!(object instanceof TileChanges))
            return false;
        TileChanges other = (TileChanges) object;
        return hash == other.hash && count == other.count && layers.equals(other.layers);
    }

    /** Follows the changes, as the one of a list; at no cost, whatever their number. */
    @Override
    public int hashCode() {
        return hash;
    }

    @Override
    public String toString() {
        return "TileChanges (" + count + " cells, " + layers.size() + " layers)";
    }
}
