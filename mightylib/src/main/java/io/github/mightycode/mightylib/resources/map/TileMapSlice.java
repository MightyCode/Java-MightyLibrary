package io.github.mightycode.mightylib.resources.map;

import io.github.mightycode.mightylib.graphics.renderer._2D.light.ELightReception2D;
import org.apiguardian.api.API;

/**
 * A slice of a map, drawn in one go: tile layers in a row with the same drawing attributes (opacity, tint, offset,
 * parallax, light reception), between two layers of another kind, or one image layer ({@link #imageLayer()}); the game
 * draws its own objects between two slices (TileMap.slices()). Its tile layers keep their visibility: an invisible one
 * is not drawn, and its attributes do not count.
 */
@API(status = API.Status.EXPERIMENTAL)
public final class TileMapSlice {
    private final int index;
    private final int firstTileLayer, lastTileLayer;
    private final int firstLayerIndex, lastLayerIndex;
    // The layer that gives its attributes: its first visible one (its first one when all are invisible)
    private final MapLayer look;

    TileMapSlice(int index, int firstTileLayer, int lastTileLayer, int firstLayerIndex, int lastLayerIndex,
                 MapLayer look) {
        this.index = index;
        this.firstTileLayer = firstTileLayer;
        this.lastTileLayer = lastTileLayer;
        this.firstLayerIndex = firstLayerIndex;
        this.lastLayerIndex = lastLayerIndex;
        this.look = look;
    }

    // The slice of an image layer: no tile layer, an empty range
    TileMapSlice(int index, ImageLayer layer) {
        this(index, 0, -1, layer.index(), layer.index(), layer);
    }

    // Its place among the slices of the map, the back ones first
    public int index() {
        return index;
    }

    /** The image layer it draws, null for a slice of tile layers. */
    public ImageLayer imageLayer() {
        return look instanceof ImageLayer ? (ImageLayer) look : null;
    }

    // Its first tile layer, by its number among the tile layers (TileMap.tileLayer); 0 for an image
    public int firstTileLayer() {
        return firstTileLayer;
    }

    // Its last tile layer, by its number among the tile layers; -1 for an image (no tile layer from first to last)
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

    // From 0 to 1, applied to each of its layers (not to the slice as a whole)
    public float opacity() {
        return look.opacity();
    }

    // 0xAARRGGBB
    public int tintArgb() {
        return look.tintArgb();
    }

    // In pixels of the map
    public float offsetX() {
        return look.offsetX();
    }

    public float offsetY() {
        return look.offsetY();
    }

    // 1: moves with the map; 0: fixed on the screen
    public float parallaxX() {
        return look.parallaxX();
    }

    public float parallaxY() {
        return look.parallaxY();
    }

    /** How its layers receive the 2D light ({@link MapLayer#lightReception()}), null when they do not say it. */
    public ELightReception2D lightReception() {
        return look.lightReception();
    }

    // True when it has an opacity, an offset, a tint or a parallax
    public boolean usesDrawingAttributes() {
        return look.usesDrawingAttributes();
    }

    // True when it has an offset or a parallax
    public boolean isShifted() {
        return look.isShifted();
    }

    @Override
    public String toString() {
        if (look instanceof ImageLayer)
            return "slice " + index + " (image layer " + firstLayerIndex + ")";
        return "slice " + index + " (tile layers " + firstTileLayer + " to " + lastTileLayer + ")";
    }
}
