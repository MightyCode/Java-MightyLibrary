package io.github.mightycode.mightylib.physics.arcade;

import io.github.mightycode.mightylib.resources.map.TileMap;

import java.util.Objects;
import java.util.function.IntFunction;

/**
 * An {@link IArcadeGrid} that reads one layer of a {@link TileMap} at each step: a tile changed by
 * {@link TileMap#setTileType} acts at the next step, nothing to rebuild. The game says which tiles block with a
 * function from the tile number to its kind (a property of its tile set, an array).
 * <p>
 * The layer is found in its category once, again after each load or reload of the map. Until the map is loaded it has
 * no cell: every cell is outside, of the kind {@link #setOutside} gives ({@link EArcadeCell#EMPTY} by default).
 */
public final class TileMapArcadeGrid implements IArcadeGrid {
    private final TileMap map;
    private final String category;
    private final int layer;
    private final int cellSize;
    private final IntFunction<EArcadeCell> kinds;

    private int originX;
    private int originY;
    private EArcadeCell outside;

    // Layer numbered over all the categories, found for the version resolvedVersion of the map (-1: not yet)
    private int layerNumber;
    private int resolvedVersion;

    /**
     * @param map      the map read
     * @param category category of the layer ({@code TileLayer.DEFAULT_CATEGORY_NAME} for a map without categories)
     * @param layer    layer in its category, from 0
     * @param cellSize size of a tile in physics pixels (more than 0)
     * @param kinds    kind of a tile from its number (-1 for an empty tile); called for each cell read, many times
     *                 per step: fast and without allocation; {@code null} is {@link EArcadeCell#EMPTY}
     */
    public TileMapArcadeGrid(TileMap map, String category, int layer, int cellSize, IntFunction<EArcadeCell> kinds) {
        this.map = Objects.requireNonNull(map, "map");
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

    public TileMap map() {
        return map;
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

        EArcadeCell kind = kinds.apply(map.getTileType(layerNumber, column, row));
        return kind == null ? EArcadeCell.EMPTY : kind;
    }

    private void resolve(int version) {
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
}
