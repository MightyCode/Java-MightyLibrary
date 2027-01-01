package io.github.mightycode.mightylibdemo.scenes.submarine;

import io.github.mightycode.mightylib.graphics.renderer._2D.light.CutoutOccluderGrid;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.IOccluderGrid2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.OccluderGrids;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.ArrayArcadeGrid;
import io.github.mightycode.mightylib.physics.arcade.CutoutArcadeGrid;
import io.github.mightycode.mightylib.physics.arcade.EArcadeCell;
import io.github.mightycode.mightylib.physics.cutout.CutoutSet2D;
import io.github.mightycode.mightylib.physics.cutout.CutoutShapes;
import io.github.mightycode.mightylib.physics.cutout.CutoutZone2D;
import io.github.mightycode.mightylib.physics.cutout.ECutoutSide;
import io.github.mightycode.mightylib.physics.cutout.ICutoutShape2D;
import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.map.TileLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileSet;
import org.joml.Vector2i;

import java.util.List;
import java.util.Random;

/**
 * The rock of a dive, without GL: a ground in the open water, a cave that walls close, an arena for the large enemy. The
 * explosions dig it, one round zone each: the same zones cut what stops the submarine, what is drawn ({@link #zones})
 * and what stops the light ({@link #shadowGrid}). One unit is a tile.
 */
public final class SubmarineRock {
    /** Pixels of a tile, which are those of a unit. */
    public static final int TILE = 16;
    // More than the view: seen by the sides, and above and below it, when the view moves back
    private static final int LEFT = -8, TOP = -6, ROWS = 29;
    static final int COLUMNS = (int) SubmarineLevel.END + 60;
    private static final int LOWEST = TOP + ROWS;

    // The cave, from its first column to the one after its last
    static final int CAVE_LEFT = 78, CAVE_RIGHT = 164;
    private static final int OPEN_GROUND = 15;
    // Rows from the middle of the cave to its rock
    private static final int CAVE_HALF = 4;
    private static final int WALL_EVERY = 20, WALL_WIDTH = 2, FIRST_WALL = CAVE_LEFT + 14;
    private static final ICutoutShape2D HOLE = CutoutShapes.circle(20);

    private final int[] ceilings = new int[COLUMNS];
    private final int[] grounds = new int[COLUMNS];
    private final ArrayArcadeGrid cells = new ArrayArcadeGrid(COLUMNS, ROWS, TILE).setOrigin(LEFT * TILE, TOP * TILE);
    private final CutoutSet2D zones = new CutoutSet2D(TILE);
    private final ArcadeWorld2D world = new ArcadeWorld2D("submarine");

    SubmarineRock(Random random) {
        int middle = 8;
        for (int column = 0; column < COLUMNS; ++column) {
            int place = LEFT + column;
            // No step higher than a tile: the submarine has the time to go along
            if (column % 3 == 0)
                middle = Math.max(6, Math.min(10, middle + random.nextInt(3) - 1));
            boolean cave = place >= CAVE_LEFT && place < CAVE_RIGHT;
            ceilings[column] = cave ? middle - CAVE_HALF : place >= CAVE_RIGHT ? 0 : TOP;
            grounds[column] = cave ? middle + CAVE_HALF : OPEN_GROUND + random.nextInt(2);
            cells.fill(column, 0, 1, ceilings[column] - TOP, EArcadeCell.SOLID);
            cells.fill(column, grounds[column] - TOP, 1, LOWEST - grounds[column], EArcadeCell.SOLID);
            if (isWall(place))
                cells.fill(column, 0, 1, ROWS, EArcadeCell.SOLID);
        }
        world.setPixelsPerUnit(TILE);
        world.setGrid(new CutoutArcadeGrid(cells, zones, ECutoutSide.OUTSIDE));
    }

    /** Whether the cave is closed there. */
    static boolean isWall(int place) {
        return place >= FIRST_WALL && place < CAVE_RIGHT - WALL_EVERY / 2
                && (place - FIRST_WALL) % WALL_EVERY < WALL_WIDTH;
    }

    /** The first row without rock there, a wall left out: the lowest side of the ceiling. */
    int ceiling(int place) {
        return ceilings[place - LEFT];
    }

    /** The first row of the ground there. */
    int ground(int place) {
        return grounds[place - LEFT];
    }

    /** Whether a box, of this center and these halves of its sides, touches the rock. */
    boolean touches(float x, float y, float halfWidth, float halfHeight) {
        return !world.fits(x - halfWidth, y - halfHeight, 2 * halfWidth, 2 * halfHeight);
    }

    /** An explosion there takes the rock around it away. */
    void dig(float x, float y) {
        zones.add(new CutoutZone2D(HOLE).setPosition(Math.round(x * TILE), Math.round(y * TILE)));
    }

    /** Forgets the zones that are wholly on the left of this place: a dive keeps few of them. */
    void forgetBefore(float x) {
        List<CutoutZone2D> all = zones.zones();
        float pixel = x * TILE - CutoutShapes.radiusOf(HOLE);
        for (int i = all.size() - 1; i >= 0; --i) {
            CutoutZone2D zone = all.get(i);
            if (zone.x() < pixel)
                zones.remove(zone);
        }
    }

    /** The holes, for what is drawn. */
    public CutoutSet2D zones() {
        return zones;
    }

    /** What stops the light: the same rock, with the same holes. */
    public IOccluderGrid2D shadowGrid() {
        return new CutoutOccluderGrid(OccluderGrids.of(cells, TILE), zones, ECutoutSide.OUTSIDE);
    }

    /** The left and the top of its map, in units. */
    public static int left() {
        return LEFT;
    }

    public static int top() {
        return TOP;
    }

    /**
     * The rock as a map, without its holes: made here, no file. Its tiles are those of submarineTiles.tsj: four whole
     * ones, then the surfaces of a ground and of a ceiling.
     */
    public TileMap map(TileSet tiles) {
        Vector2i size = new Vector2i(COLUMNS, ROWS);
        TileLayer layer = new TileLayer(size);
        for (int row = 0; row < ROWS; ++row) {
            for (int column = 0; column < COLUMNS; ++column)
                layer.setTileType(column, row, tile(column, row));
        }
        TileMap map = new TileMap(DataType.TYPE_SET_UP.IMMEDIATELY_IN_CURRENT_CONTEXT, "submarineRockMap", "none");
        map.addTileset(tiles, 0);
        map.setInformation(size, new TileLayer[]{layer}, null, null);
        map.setPreloaded();
        return map;
    }

    private int tile(int column, int row) {
        if (!isRock(column, row))
            return -1;
        // Spread without a visible order, and the same at each dive
        int kind = (column * 7 + row * 13 + column * row) & 3;
        if (!isRock(column, row - 1))
            return 4 + (kind & 1);
        return isRock(column, row + 1) ? kind : 6 + (kind & 1);
    }

    // Beyond the map, the rock goes on: no surface at its top and at its bottom
    private boolean isRock(int column, int row) {
        return row < 0 || row >= ROWS || cells.cell(column, row) == EArcadeCell.SOLID;
    }

    void unload() {
        world.unregister();
    }
}
