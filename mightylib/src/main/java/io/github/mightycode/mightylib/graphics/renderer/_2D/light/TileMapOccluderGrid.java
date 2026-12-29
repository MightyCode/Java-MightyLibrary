package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import io.github.mightycode.mightylib.resources.map.EMapObjectShape;
import io.github.mightycode.mightylib.resources.map.EPropertyType;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapInstance;
import io.github.mightycode.mightylib.resources.map.TileSetAtlas;
import io.github.mightycode.mightylib.resources.map.TileShape;
import io.github.mightycode.mightylib.utils.Logger;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

/**
 * An {@link IOccluderGrid2D} over tile layers of a map in play, read at each drawing of the occlusion image: a tile
 * changed by {@link TileMapInstance#setTileType} stops the light from the next frame on, nothing to rebuild. The kind of
 * a tile comes from its properties (TileMap.tilePropertiesOfType), by a rule ({@link #ofTileRule}) or a boolean property
 * ({@link #ofProperty}); a cell is the one of the first of the layers whose tile is not CLEAR. The kinds and boxes are
 * built once per tile type after each load or reload of the map. Until the map is loaded the grid has no cell.
 * <p>
 * The pixels of the grid are those of its cells: a tile is {@code cellSize} of them, and a world unit as many as the
 * tiles of the map in one unit (TileMap.pixelsPerUnit) make. A map of 16 pixel tiles at 16 pixels per unit with a
 * cellSize of 16 has the pixels of the occlusion image of a camera at 16 pixels per unit.
 */
public final class TileMapOccluderGrid implements IOccluderGrid2D {
    // The map in play, its tiles, and its map
    private final TileMapInstance tiles;
    private final TileMap map;
    private final int cellSize;
    private final int[] tileLayers;
    private final Function<MapProperties, EOccluderCell> rule;
    // The boolean property of ofProperty (null: a rule of the game), warned about when a tile gives it another type
    private final String boolProperty;
    // Built from the rule for the version resolvedVersion of the map (-1: not yet): kind and boxes of each tile type
    // (null boxes: the whole cell)
    private EOccluderCell[] typeKinds = new EOccluderCell[0];
    private int[][] typeBoxes = new int[0][];
    private int resolvedVersion = -1;
    // The tiles (tile set, tile) whose zones were not rectangles or whose property was not a boolean, warned once
    private final Set<String> warnedTiles = new HashSet<>();

    private int originX;
    private int originY;

    private TileMapOccluderGrid(TileMapInstance tiles, int cellSize, Function<MapProperties, EOccluderCell> rule,
                                String boolProperty, int[] tileLayers) {
        this.tiles = Objects.requireNonNull(tiles, "tiles");
        this.map = tiles.map();
        this.rule = Objects.requireNonNull(rule, "rule");
        this.boolProperty = boolProperty;
        if (cellSize <= 0)
            throw new IllegalArgumentException("The size of a cell must be more than 0, got " + cellSize);
        if (tileLayers.length == 0)
            throw new IllegalArgumentException("No tile layer");
        for (int tileLayer : tileLayers) {
            if (tileLayer < 0)
                throw new IllegalArgumentException("Negative tile layer: " + tileLayer);
        }
        this.cellSize = cellSize;
        this.tileLayers = tileLayers.clone();
    }

    /**
     * A grid whose kind of a tile is the rule applied to its properties (an empty property list for a tile without
     * properties). {@link EOccluderCell#BOXES}: the zones of the tile (oriented like it) stop the light, the whole cell
     * for a tile without zones; a zone that is not a rectangle stops it by its bounding box (a warning once per tile).
     * @param cellSize   size of a tile in pixels of the grid (more than 0); the zones are scaled from the tiles
     * @param rule       kind of a tile from its properties ({@code null} is {@link EOccluderCell#CLEAR}), applied once
     *                   per tile type after each load or reload of the map
     * @param tileLayers the tile layers read, by their numbers among the tile layers (TileMap.tileLayer), the first one
     *                   first
     */
    public static TileMapOccluderGrid ofTileRule(TileMapInstance tiles, int cellSize,
                                                 Function<MapProperties, EOccluderCell> rule, int... tileLayers) {
        return new TileMapOccluderGrid(tiles, cellSize, rule, null, tileLayers);
    }

    /**
     * A grid whose opaque tiles have the boolean property {@code property} true ({@link EOccluderCell#OPAQUE}, the
     * whole cell); the others are clear, a tile whose property is not a boolean too (a warning once per tile).
     * Otherwise like {@link #ofTileRule}.
     */
    public static TileMapOccluderGrid ofProperty(TileMapInstance tiles, int cellSize, String property,
                                                 int... tileLayers) {
        Objects.requireNonNull(property, "property");
        return new TileMapOccluderGrid(tiles, cellSize,
                properties -> properties.getBool(property, false) ? EOccluderCell.OPAQUE : EOccluderCell.CLEAR,
                property, tileLayers);
    }

    /** Places the left side of the column 0 and the top side of the row 0, in pixels of the grid. */
    public TileMapOccluderGrid setOrigin(int x, int y) {
        originX = x;
        originY = y;
        return this;
    }

    /** The map in play whose tiles are read. */
    public TileMapInstance tiles() {
        return tiles;
    }

    @Override
    public int cellSize() {
        return cellSize;
    }

    /** {@code cellSize} pixels per tile, TileMap.pixelsPerUnit / TileMap.tileWidth tiles per unit. */
    @Override
    public float pixelsPerUnit() {
        int tileWidth = map.tileWidth();
        float mapPixels = map.pixelsPerUnit();
        if (tileWidth <= 0 || !(mapPixels > 0f))
            return cellSize;
        return cellSize * mapPixels / tileWidth;
    }

    @Override
    public int originX() {
        return originX;
    }

    @Override
    public int originY() {
        return originY;
    }

    @Override
    public int columns() {
        return map.mapWidth();
    }

    @Override
    public int rows() {
        return map.mapHeight();
    }

    @Override
    public EOccluderCell cell(int column, int row) {
        if (column < 0 || row < 0 || column >= map.mapWidth() || row >= map.mapHeight())
            return EOccluderCell.CLEAR;
        resolve();

        int type = ruleType(column, row);
        return type < 0 ? EOccluderCell.CLEAR : typeKinds[type];
    }

    @Override
    public int boxCount(int column, int row) {
        if (column < 0 || row < 0 || column >= map.mapWidth() || row >= map.mapHeight())
            return 0;
        resolve();

        int type = ruleType(column, row);
        if (type < 0 || typeKinds[type] != EOccluderCell.BOXES)
            return 0;
        // A tile without zones: one box, the whole cell
        return typeBoxes[type] == null ? 1 : typeBoxes[type].length / 4;
    }

    @Override
    public void box(int column, int row, int index, int[] out) {
        resolve();
        int type = ruleType(column, row);
        if (type < 0 || typeBoxes[type] == null) {
            IOccluderGrid2D.super.box(column, row, index, out);
            return;
        }
        System.arraycopy(typeBoxes[type], index * 4, out, 0, 4);
    }

    // The tile type of the first layer whose tile is not CLEAR, -1 if none
    private int ruleType(int column, int row) {
        for (int tileLayer : tileLayers) {
            if (tileLayer >= map.tileLayerCount())
                continue;
            int type = tiles.getTileType(tileLayer, column, row);
            if (type >= 0 && type < typeKinds.length && typeKinds[type] != EOccluderCell.CLEAR)
                return type;
        }
        return -1;
    }

    // The kinds of the tile types change with the content of the map only (its load and reload)
    private void resolve() {
        int version = map.getVersion();
        if (version != resolvedVersion) {
            buildTypes();
            resolvedVersion = version;
        }
    }

    private void buildTypes() {
        TileSetAtlas atlas = map.tileSetAtlas();
        int types = 0;
        for (int i = 0; i < atlas.getNumberTileset(); ++i)
            types = Math.max(types, atlas.getStartId(i) + atlas.getTileSet(i).getTotalNumberTile());

        EOccluderCell[] newKinds = new EOccluderCell[types];
        int[][] newBoxes = new int[types][];
        int tileWidth = map.tileWidth() > 0 ? map.tileWidth() : atlas.getTileSize().x;
        int tileHeight = map.tileHeight() > 0 ? map.tileHeight() : atlas.getTileSize().y;
        for (int type = 0; type < types; ++type) {
            MapProperties properties = map.tilePropertiesOfType(type);
            if (boolProperty != null && properties.has(boolProperty)
                    && properties.type(boolProperty) != EPropertyType.BOOL)
                warnProperty(type, properties.type(boolProperty));
            EOccluderCell kind = rule.apply(properties);
            newKinds[type] = kind == null ? EOccluderCell.CLEAR : kind;
            if (newKinds[type] != EOccluderCell.BOXES)
                continue;

            List<TileShape> shapes = map.tileShapesOfType(type);
            if (shapes.isEmpty() || tileWidth <= 0 || tileHeight <= 0)
                continue;

            int[] cellBoxes = new int[shapes.size() * 4];
            for (int i = 0; i < shapes.size(); ++i) {
                TileShape shape = shapes.get(i);
                if (shape.shape() != EMapObjectShape.RECTANGLE)
                    warnShape(type, shape);
                cellBox(shape, tileWidth, tileHeight, cellBoxes, i * 4);
            }
            newBoxes[type] = cellBoxes;
        }

        typeKinds = newKinds;
        typeBoxes = newBoxes;
    }

    // The bounding box of a zone in pixels of the tile, scaled to the cell, at least one pixel, inside the cell
    private void cellBox(TileShape shape, int tileWidth, int tileHeight, int[] out, int at) {
        float scaleX = cellSize / (float) tileWidth;
        float scaleY = cellSize / (float) tileHeight;
        int left = Clamp(Math.round(shape.x() * scaleX), 0, cellSize - 1);
        int top = Clamp(Math.round(shape.y() * scaleY), 0, cellSize - 1);
        int right = Clamp(Math.round((shape.x() + shape.width()) * scaleX), left + 1, cellSize);
        int bottom = Clamp(Math.round((shape.y() + shape.height()) * scaleY), top + 1, cellSize);
        out[at] = left;
        out[at + 1] = top;
        out[at + 2] = right - left;
        out[at + 3] = bottom - top;
    }

    private static int Clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private void warnShape(int type, TileShape shape) {
        String tile = tileName(type);
        if (warnedTiles.add("zone " + tile))
            Logger.Warn(Logger.CATEGORY_RESOURCES, "Occluder grid of " + map.getDataName() + ": the zone "
                    + shape.name() + " (" + shape.shape() + ") of the tile " + tile
                    + " stops the light by its bounding box");
    }

    private void warnProperty(int type, EPropertyType found) {
        String tile = tileName(type);
        if (warnedTiles.add("property " + tile))
            Logger.Warn(Logger.CATEGORY_RESOURCES, "Occluder grid of " + map.getDataName() + ": the property "
                    + boolProperty + " of the tile " + tile + " is not a boolean (" + found
                    + "), the tile lets the light through");
    }

    // A tile type for a message: its number in its tile set, "of" the name of the tile set
    private String tileName(int type) {
        TileSetAtlas atlas = map.tileSetAtlas();
        int index = atlas.getTileSetIndexRelatedTo(type);
        String tileSet = index < 0 ? "?" : atlas.getTileSet(index).getDataName();
        int tile = index < 0 ? type : atlas.getTileSet(index).getConvertedId(type - atlas.getStartId(index));
        return tile + " of " + tileSet;
    }
}
