package io.github.mightycode.mightylib.resources.map;

import org.apiguardian.api.API;
import org.joml.Vector2i;

/**
 * A layer of tiles of a tile map: the type of each of its tiles (-1 for none). Its number among the tile layers of the
 * map ({@link #tileLayerNumber()}) is the one {@link TileMap#getTileType(int, int, int)} takes; the categories of the
 * engine's format are ranges of these numbers.
 */
@API(status = API.Status.STABLE)
public final class TileLayer extends MapLayer {
    public static final String DEFAULT_CATEGORY_NAME = "Default";
    private final Vector2i mapSize;
    private final int[][] tiles;
    // The place among the tile layers of the map, set by the map (-1 before)
    private int tileLayerNumber = -1;
    // Its map is loaded: its tiles no longer change
    private boolean closed;

    public TileLayer(Vector2i mapSize){
        this(mapSize, new Attributes());
    }

    @API(status = API.Status.EXPERIMENTAL)
    public TileLayer(Vector2i mapSize, Attributes attributes){
        super(attributes);
        this.mapSize = new Vector2i(mapSize);

        tiles = new int[mapSize.y][mapSize.x];
    }

    /**
     * Fills a layer made by a reader or by the code, before its map is loaded.
     *
     * @throws IllegalStateException once its map is loaded: a game changes the tiles of its {@link TileMapInstance}
     */
    public void setTileType(int x, int y, int type){
        if (closed)
            throw new IllegalStateException("The tiles of a loaded map don't change: change those of a TileMapInstance");
        tiles[y][x] = type;
    }

    void close() {
        closed = true;
    }

    public int getTile(int x, int y) {
        return tiles[y][x];
    }

    // For an instance of the map that changes them
    int[][] copyTiles() {
        int[][] copy = new int[tiles.length][];
        for (int y = 0; y < tiles.length; ++y)
            copy[y] = tiles[y].clone();
        return copy;
    }

    public Vector2i mapSize(){
        return new Vector2i(mapSize);
    }

    // The place among the tile layers of its map (the layer number of TileMap.getTileType), -1 until it is in a map
    @API(status = API.Status.EXPERIMENTAL)
    public int tileLayerNumber() {
        return tileLayerNumber;
    }

    void setTileLayerNumber(int number) {
        tileLayerNumber = number;
    }
}
