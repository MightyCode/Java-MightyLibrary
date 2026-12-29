package io.github.mightycode.mightylib.physics.arcade;

import io.github.mightycode.mightylib.resources.map.EMapObjectShape;
import io.github.mightycode.mightylib.resources.map.MapLayer;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapInstance;
import io.github.mightycode.mightylib.resources.map.TileSetAtlas;
import io.github.mightycode.mightylib.resources.map.TileShape;
import io.github.mightycode.mightylib.utils.Logger;
import org.apiguardian.api.API;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.function.IntFunction;

/**
 * An {@link IArcadeGrid} that reads one layer of a map in play at each step: a tile changed by
 * {@link TileMapInstance#setTileType} acts at the next step, nothing to rebuild. The game says which tiles block with a
 * function from the tile number to its kind (a property of its tile set, an array).
 * <p>
 * The layer is found in its category once, again after each load or reload of the map. Until the map is loaded it has
 * no cell: every cell is outside, of the kind {@link #setOutside} gives ({@link EArcadeCell#EMPTY} by default).
 * <p>
 * The cells are on the grid of the map: the offset and the parallax of a layer are ignored (a warning).
 * <p>
 * {@link #ofTileRule} reads several tile layers instead, with a rule from the properties of a tile to its kind, and
 * the zones of the tiles as the boxes of their cells.
 */
public final class TileMapArcadeGrid implements IArcadeGrid {
    // The map in play, its tiles, and its map
    private final TileMapInstance tiles;
    private final TileMap map;
    // A layer of a category, kinds by tile number (the constructor), or null and -1
    private final String category;
    private final int layer;
    private final int cellSize;
    private final IntFunction<EArcadeCell> kinds;
    // Tile layers and the rule of their tiles (ofTileRule), or null
    private final int[] tileLayers;
    private final Function<MapProperties, EArcadeCell> rule;
    // Built from the rule for the version resolvedVersion of the map: kind and boxes of each tile type (null boxes:
    // the whole cell), whether a type has boxes
    private EArcadeCell[] typeKinds = new EArcadeCell[0];
    private int[][] typeBoxes = new int[0][];
    private boolean anyBoxes;
    // The tiles (tile set, tile) whose zones were not rectangles, warned once
    private final Set<String> warnedTiles = new HashSet<>();

    private int originX;
    private int originY;
    private EArcadeCell outside;

    // Layer numbered over all the categories, found for the version resolvedVersion of the map (-1: not yet)
    private int layerNumber;
    private int resolvedVersion;
    private boolean shiftedLayersChecked;

    /**
     * @param tiles    the map read, in play
     * @param category category of the layer ({@code TileLayer.DEFAULT_CATEGORY_NAME} for a map without categories)
     * @param layer    layer in its category, from 0
     * @param cellSize size of a tile in physics pixels (more than 0)
     * @param kinds    kind of a tile from its number (-1 for an empty tile); called for each cell read, many times
     *                 per step: fast and without allocation; {@code null} is {@link EArcadeCell#EMPTY}
     */
    public TileMapArcadeGrid(TileMapInstance tiles, String category, int layer, int cellSize,
                             IntFunction<EArcadeCell> kinds) {
        this.tiles = Objects.requireNonNull(tiles, "tiles");
        this.map = tiles.map();
        this.category = Objects.requireNonNull(category, "category");
        this.kinds = Objects.requireNonNull(kinds, "kinds");
        if (layer < 0)
            throw new IllegalArgumentException("Negative layer: " + layer);
        if (cellSize <= 0)
            throw new IllegalArgumentException("The size of a cell must be more than 0, got " + cellSize);

        this.layer = layer;
        this.cellSize = cellSize;
        this.outside = EArcadeCell.EMPTY;
        this.layerNumber = -1;
        this.tileLayers = null;
        this.rule = null;
        warnShiftedLayers();
    }

    private TileMapArcadeGrid(TileMapInstance tiles, int cellSize, Function<MapProperties, EArcadeCell> rule,
                              int[] tileLayers) {
        this.tiles = Objects.requireNonNull(tiles, "tiles");
        this.map = tiles.map();
        this.rule = Objects.requireNonNull(rule, "rule");
        if (cellSize <= 0)
            throw new IllegalArgumentException("The size of a cell must be more than 0, got " + cellSize);
        if (tileLayers.length == 0)
            throw new IllegalArgumentException("No tile layer");
        for (int tileLayer : tileLayers) {
            if (tileLayer < 0)
                throw new IllegalArgumentException("Negative tile layer: " + tileLayer);
        }

        this.category = null;
        this.layer = -1;
        this.kinds = null;
        this.tileLayers = tileLayers.clone();
        this.cellSize = cellSize;
        this.outside = EArcadeCell.EMPTY;
        this.layerNumber = -1;
        warnShiftedLayers();
    }

    // The cells stay on the grid of the map, where a layer with an offset or a parallax is not drawn: reported once,
    // here for a loaded map, otherwise at its first cell read
    private void warnShiftedLayers() {
        if (shiftedLayersChecked || map.tileLayerCount() == 0)
            return;

        shiftedLayersChecked = true;
        if (rule != null) {
            for (int tileLayer : tileLayers)
                warnShiftedLayer(tileLayer);
        } else if (Arrays.asList(map.getLayersCategories()).contains(category)) {
            // An unknown layer is refused at the first cell read
            int number = map.getLayerCategoryFrom(category) + layer;
            if (number <= map.getLayerCategoryTo(category))
                warnShiftedLayer(number);
        }
    }

    private void warnShiftedLayer(int number) {
        if (number >= map.tileLayerCount() || !map.tileLayer(number).isShifted())
            return;
        MapLayer shifted = map.tileLayer(number);
        Logger.Warn(Logger.CATEGORY_RESOURCES, "Map " + map.getDataName() + ": the collision grid read from the tile"
                + " layer " + shifted.id() + " " + shifted.name() + " ignores its offset and its parallax: its cells are"
                + " not where its tiles are drawn");
    }

    /**
     * The size of a cell, in physics pixels, for the tiles of the map to keep their size in world units: the width of a
     * tile (TileMap.tileWidth) divided by the pixels per unit of the map (TileMap.pixelsPerUnit), multiplied by those of
     * the world, rounded (at least 1). A map at 32 pixels per unit with tiles of 32 pixels and one at 16 with tiles of
     * 16 give the same cells. A size that is not a whole number of physics pixels is reported. The map is loaded.
     */
    @API(status = API.Status.EXPERIMENTAL)
    public static int CellSizeOf(TileMap map, ArcadeWorld2D world) {
        float size = map.tileWidth() / map.pixelsPerUnit() * world.pixelsPerUnit();
        int rounded = Math.max(1, Math.round(size));
        if (Math.abs(size - rounded) > 1e-3f)
            Logger.Warn(Logger.CATEGORY_RESOURCES, "Map " + map.getDataName() + ": a tile of " + map.tileWidth()
                    + " pixels at " + map.pixelsPerUnit() + " pixels per unit is " + size + " physics pixels at "
                    + world.pixelsPerUnit() + " pixels per unit: " + rounded + " used");
        return rounded;
    }

    /**
     * A grid over tile layers of the map, read at each step. The kind of a tile is the rule applied to its properties
     * (TileMap.tilePropertiesOfType, EMPTY for a tile without properties); its zones (oriented like the tile) are the
     * boxes of its cell, the whole cell for a tile without zones. A zone that is not a rectangle blocks by its bounding
     * box (a warning once per tile). A cell is the one of the first of these layers whose tile is not EMPTY.
     * <p>
     * The rule is applied once per tile type after each load or reload of the map, not at each step.
     * @param cellSize   size of a tile in physics pixels (more than 0, {@link #CellSizeOf} keeps the tiles at their
     *                   size in world units); the zones are scaled from the tiles of the map
     * @param rule       kind of a tile from its properties ({@code null} is {@link EArcadeCell#EMPTY})
     * @param tileLayers the tile layers read, by their numbers among the tile layers (TileMap.tileLayer), the first
     *                   one first
     */
    @API(status = API.Status.EXPERIMENTAL)
    public static TileMapArcadeGrid ofTileRule(TileMapInstance tiles, int cellSize,
                                               Function<MapProperties, EArcadeCell> rule, int... tileLayers) {
        return new TileMapArcadeGrid(tiles, cellSize, rule, tileLayers);
    }

    /** Places the left side of the column 0 and the top side of the row 0, in physics pixels. */
    public TileMapArcadeGrid setOrigin(int x, int y) {
        originX = x;
        originY = y;
        return this;
    }

    /** Kind of every cell outside the map. */
    public TileMapArcadeGrid setOutside(EArcadeCell kind) {
        outside = Objects.requireNonNull(kind, "kind");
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

    /**
     * {@inheritDoc}
     * @throws IllegalStateException if the loaded map has no such category or layer
     */
    @Override
    public EArcadeCell cell(int column, int row) {
        if (column < 0 || row < 0 || column >= map.mapWidth() || row >= map.mapHeight())
            return outside;

        int version = map.getVersion();
        if (layerNumber < 0 || version != resolvedVersion)
            resolve(version);

        if (rule != null) {
            int type = ruleType(column, row);
            return type < 0 ? EArcadeCell.EMPTY : typeKinds[type];
        }

        EArcadeCell kind = kinds.apply(tiles.getTileType(layerNumber, column, row));
        return kind == null ? EArcadeCell.EMPTY : kind;
    }

    // The tile type of the first layer whose tile is not EMPTY for the rule, -1 if none
    private int ruleType(int column, int row) {
        for (int tileLayer : tileLayers) {
            if (tileLayer >= map.tileLayerCount())
                continue;
            int type = tiles.getTileType(tileLayer, column, row);
            if (type >= 0 && type < typeKinds.length && typeKinds[type] != EArcadeCell.EMPTY)
                return type;
        }
        return -1;
    }

    @Override
    public boolean hasBoxes() {
        if (rule == null)
            return false;
        if (map.mapWidth() > 0 && (layerNumber < 0 || map.getVersion() != resolvedVersion))
            resolve(map.getVersion());
        return anyBoxes;
    }

    @Override
    public int boxCount(int column, int row) {
        if (rule == null || column < 0 || row < 0 || column >= map.mapWidth() || row >= map.mapHeight())
            return 0;
        if (layerNumber < 0 || map.getVersion() != resolvedVersion)
            resolve(map.getVersion());

        int type = ruleType(column, row);
        return type < 0 || typeBoxes[type] == null ? 0 : typeBoxes[type].length / 4;
    }

    @Override
    public void box(int column, int row, int index, int[] out) {
        int type = rule == null ? -1 : ruleType(column, row);
        if (type < 0 || typeBoxes[type] == null) {
            IArcadeGrid.super.box(column, row, index, out);
            return;
        }
        System.arraycopy(typeBoxes[type], index * 4, out, 0, 4);
    }

    private void resolve(int version) {
        warnShiftedLayers();
        if (rule != null) {
            buildTypes();
            layerNumber = 0;
            resolvedVersion = version;
            return;
        }

        String[] categories = map.getLayersCategories();
        boolean known = false;
        for (String name : categories) {
            if (name.equals(category)) {
                known = true;
                break;
            }
        }
        if (!known)
            throw new IllegalStateException("No layer category " + category + " in the map " + map.getDataName());

        int from = map.getLayerCategoryFrom(category);
        if (layer > map.getLayerCategoryTo(category) - from)
            throw new IllegalStateException("No layer " + layer + " in the category " + category + " of the map "
                    + map.getDataName());

        layerNumber = from + layer;
        resolvedVersion = version;
    }

    // The kind and the boxes of each tile type of the atlas of the map, from the rule
    private void buildTypes() {
        TileSetAtlas atlas = map.tileSetAtlas();
        int types = 0;
        for (int i = 0; i < atlas.getNumberTileset(); ++i)
            types = Math.max(types, atlas.getStartId(i) + atlas.getTileSet(i).getTotalNumberTile());

        EArcadeCell[] newKinds = new EArcadeCell[types];
        int[][] newBoxes = new int[types][];
        boolean boxes = false;
        int tileWidth = map.tileWidth() > 0 ? map.tileWidth() : atlas.getTileSize().x;
        int tileHeight = map.tileHeight() > 0 ? map.tileHeight() : atlas.getTileSize().y;
        for (int type = 0; type < types; ++type) {
            EArcadeCell kind = rule.apply(map.tilePropertiesOfType(type));
            newKinds[type] = kind == null ? EArcadeCell.EMPTY : kind;
            if (newKinds[type] == EArcadeCell.EMPTY)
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
            boxes = true;
        }

        typeKinds = newKinds;
        typeBoxes = newBoxes;
        anyBoxes = boxes;
    }

    // The bounding box of a zone in pixels of the tile, scaled to the cell, at least one pixel, inside the cell
    private void cellBox(TileShape shape, int tileWidth, int tileHeight, int[] out, int at) {
        float scaleX = cellSize / (float) tileWidth, scaleY = cellSize / (float) tileHeight;
        int left = clamp(Math.round(shape.x() * scaleX), 0, cellSize - 1);
        int top = clamp(Math.round(shape.y() * scaleY), 0, cellSize - 1);
        int right = clamp(Math.round((shape.x() + shape.width()) * scaleX), left + 1, cellSize);
        int bottom = clamp(Math.round((shape.y() + shape.height()) * scaleY), top + 1, cellSize);
        out[at] = left;
        out[at + 1] = top;
        out[at + 2] = right - left;
        out[at + 3] = bottom - top;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private void warnShape(int type, TileShape shape) {
        TileSetAtlas atlas = map.tileSetAtlas();
        int index = atlas.getTileSetIndexRelatedTo(type);
        String tileSet = index < 0 ? "?" : atlas.getTileSet(index).getDataName();
        int tile = index < 0 ? type : atlas.getTileSet(index).getConvertedId(type - atlas.getStartId(index));
        if (warnedTiles.add(tileSet + "#" + tile))
            Logger.Warn(Logger.CATEGORY_RESOURCES, "Arcade grid of " + map.getDataName() + ": the zone " + shape.name()
                    + " (" + shape.shape() + ") of the tile " + tile + " of " + tileSet
                    + " blocks by its bounding box");
    }
}
