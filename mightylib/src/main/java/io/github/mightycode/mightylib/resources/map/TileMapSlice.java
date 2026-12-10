package io.github.mightycode.mightylib.resources.map;

import org.apiguardian.api.API;

/**
 * A slice of a map: tile layers in a row, between two layers of another kind (object layers), drawn in one go; the
 * game draws its own objects between two slices (TileMap.slices()). Its tile layers keep their visibility: an
 * invisible one is not drawn.
 */
@API(status = API.Status.EXPERIMENTAL)
public final class TileMapSlice {
    private final int index;
    private final int firstTileLayer, lastTileLayer;
    private final int firstLayerIndex, lastLayerIndex;

    TileMapSlice(int index, int firstTileLayer, int lastTileLayer, int firstLayerIndex, int lastLayerIndex) {
        this.index = index;
        this.firstTileLayer = firstTileLayer;
        this.lastTileLayer = lastTileLayer;
        this.firstLayerIndex = firstLayerIndex;
        this.lastLayerIndex = lastLayerIndex;
    }

    // Its place among the slices of the map, the back ones first
    public int index() {
        return index;
    }

    // Its first tile layer, by its number among the tile layers (TileMap.tileLayer)
    public int firstTileLayer() {
        return firstTileLayer;
    }

    // Its last tile layer, by its number among the tile layers
    public int lastTileLayer() {
        return lastTileLayer;
    }

    // The place of its first layer among every layer of the map (TileMap.layers())
    public int firstLayerIndex() {
        return firstLayerIndex;
    }

    // The place of its last layer among every layer of the map
    public int lastLayerIndex() {
        return lastLayerIndex;
    }

    @Override
    public String toString() {
        return "slice " + index + " (tile layers " + firstTileLayer + " to " + lastTileLayer + ")";
    }
}
