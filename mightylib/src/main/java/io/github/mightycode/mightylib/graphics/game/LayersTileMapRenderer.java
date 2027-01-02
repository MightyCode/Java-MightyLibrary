package io.github.mightycode.mightylib.graphics.game;

import io.github.mightycode.mightylib.physics.cutout.ECutoutSide;
import io.github.mightycode.mightylib.resources.map.TileLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapInstance;
import io.github.mightycode.mightylib.resources.map.TileMapSlice;
import io.github.mightycode.mightylib.utils.Logger;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Draws the tile layers of a map, one category of layers at a time in the order of the map (the back ones first): the
 * game can draw its own objects between two categories. The drawing attributes of the layers (opacity, offset...) and
 * the image layers are those of {@link SlicedTileMapRenderer}: not drawn here, a warning.
 */
public final class LayersTileMapRenderer {
    // In the order of the categories of the map: the order display() draws them in (the back ones first)
    private final Map<String, TileMapRenderer> layerTileMapRenderer;
    private final String shader;
    private final boolean frequentlyUpdate;
    // Side of the cutout zones where a category is seen, kept when the map changes
    private final Map<String, ECutoutSide> cutouts = new HashMap<>();

    public LayersTileMapRenderer(String shader, boolean frequentlyUpdate) {
        layerTileMapRenderer = new LinkedHashMap<>();
        this.shader = shader;
        this.frequentlyUpdate = frequentlyUpdate;
    }

    public void setTileMap(TileMapInstance tiles) {
        TileMap tilemap = tiles.map();
        unloadExistingRenderer();

        for (String category : tilemap.getLayersCategories()) {
            TileMapRenderer renderer = new TileMapRenderer(shader, frequentlyUpdate, category);
            renderer.setTilemap(tiles);
            renderer.setCutout(cutouts.get(category));
            layerTileMapRenderer.put(category, renderer);
        }

        for (TileMapSlice slice : tilemap.slices()) {
            if (slice.imageLayer() != null) {
                Logger.Warn(Logger.CATEGORY_RESOURCES, "Map " + tilemap.getDataName() + ": the image layer "
                        + slice.imageLayer().id() + " " + slice.imageLayer().name() + " is not drawn by a renderer of"
                        + " categories: draw the map with SlicedTileMapRenderer");
                break;
            }
        }
    }

    /**
     * Where a category of layers is seen against the zones of the cutout image of the view (Material.setCutout):
     * OUTSIDE only outside them (a hollow wall), INSIDE only inside them (a bridge), null (the default) everywhere;
     * kept when the map changes.
     */
    public void setCutout(String category, ECutoutSide side) {
        if (side == null)
            cutouts.remove(category);
        else
            cutouts.put(category, side);
        TileMapRenderer renderer = layerTileMapRenderer.get(category);
        if (renderer != null)
            renderer.setCutout(side);
    }

    public void update() {
        for (TileMapRenderer renderer : layerTileMapRenderer.values())
            renderer.update();
    }

    public void display(String category) {
        if (layerTileMapRenderer.containsKey(category)) {
            layerTileMapRenderer.get(category).display();
        }
    }

    public void display() {
        for (String key : layerTileMapRenderer.keySet())
            display(key);
    }

    public void displayDefault(){
        display(TileLayer.DEFAULT_CATEGORY_NAME);
    }
    public TileMapRenderer getTileMapRenderer(String category){
        return layerTileMapRenderer.get(category);
    }
    public Collection<String> getCategories(){
        return layerTileMapRenderer.keySet();
    }
    public boolean containsCategory(String category){
        return layerTileMapRenderer.containsKey(category);
    }
    public void unloadExistingRenderer() {
        for(TileMapRenderer renderer : layerTileMapRenderer.values())
            renderer.unload();
        // Each geometry given back once: a second unload, or another map after it, finds nothing
        layerTileMapRenderer.clear();
    }

    public void unload(){
        unloadExistingRenderer();
    }
}
