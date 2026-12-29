package io.github.mightycode.mightylib.resources.map;

import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.texture.TextureDataAtlas;
import io.github.mightycode.mightylib.utils.Logger;
import org.joml.Vector2i;

import java.util.ArrayList;
import java.util.List;

/**
 * The tile sets of a map gathered for its rendering: which tile set a tile belongs to, and their textures.
 */
public final class TileSetAtlas {
    // Content of the map, built with it and never registered in Resources (its textures are the map's dependencies)
    private final TextureDataAtlas textureAtlas;
    private List<TileSet> tilesets;
    private List<Integer> startIds;
    // The name of each tile set in the saves and the scripts: #name for one written in the map
    private List<String> names;
    private final String mapName;

    TileSetAtlas(String mapName) {
        this.mapName = mapName;
        textureAtlas = new TextureDataAtlas(DataType.TYPE_SET_UP.IMMEDIATELY_IN_CURRENT_CONTEXT, "tilemap:" + mapName, null);
        tilesets = new ArrayList<>();
        startIds = new ArrayList<>();
        names = new ArrayList<>();
    }

    // Reload of the map: takes the content of the new atlas, the same objects stay in use (renderers, GL texture)
    void replaceContentWith(TileSetAtlas newer) {
        List<TileSet> newerTilesets = newer.tilesets;
        newer.tilesets = tilesets;
        tilesets = newerTilesets;

        List<Integer> newerStartIds = newer.startIds;
        newer.startIds = startIds;
        startIds = newerStartIds;

        List<String> newerNames = newer.names;
        newer.names = names;
        names = newerNames;

        textureAtlas.replaceContentWith(newer.textureAtlas);
        textureAtlas.setPixelsPerUnit(newer.textureAtlas.getPixelsPerUnit());
    }

    void addTileSet(TileSet tileset, int startId) {
        tilesets.add(tileset);
        startIds.add(startId);

        String name = tileset.getDataName();
        int length = mapName.length();
        boolean written = name.length() > length && name.charAt(length) == '#' && name.startsWith(mapName);
        names.add(written ? name.substring(length) : name);
    }

    String nameOf(int index) {
        return names.get(index);
    }

    // The tilesets are loaded (dependencies of the map), so are their textures or their fallback
    boolean build(Resources resources) {
        textureAtlas.attachTo(resources);
        for (TileSet tileset : tilesets)
            textureAtlas.addTexture(tileset.textureData());
        textureAtlas.setPixelsPerUnit(firstTileSetPixelsPerUnit());

        return textureAtlas.build();
    }

    // Image pixels per world unit of the tiles, 0 when the camera of the renderer decides (set by build)
    float pixelsPerUnit() {
        return textureAtlas.getPixelsPerUnit();
    }

    // The tiles of a map share one scale: the pixels per unit of the first tile set's texture (0 = the camera decides),
    // the others differing reported once
    float firstTileSetPixelsPerUnit() {
        if (tilesets.isEmpty())
            return 0f;

        float pixelsPerUnit = tilesets.get(0).pixelsPerUnit();
        for (int i = 1; i < tilesets.size(); i++) {
            if (tilesets.get(i).pixelsPerUnit() != pixelsPerUnit) {
                Logger.Warn(Logger.CATEGORY_RESOURCES, "Map " + textureAtlas.getDataName() + ": the tile set "
                        + tilesets.get(i).getDataName() + " has " + tilesets.get(i).pixelsPerUnit()
                        + " pixels per unit, the first one " + pixelsPerUnit + " (0 = the camera): the first one is used");
                break;
            }
        }
        return pixelsPerUnit;
    }

    public int getTileSetIndexRelatedTo(int tileId){
        if (tileId == -1)
            return -1;

        int i;
        int endId;

        for (i = 0; i < tilesets.size(); i++){
            endId = startIds.get(i) + tilesets.get(i).getTotalNumberTile();

            if (tileId < endId)
                break;
        }

        if (i == tilesets.size())
            return -1;

        if (startIds.get(i) > tileId || tileId > startIds.get(i) + this.tilesets.get(i).getTotalNumberTile())
            return -1;

        return i;
    }

    public TileSet getTileSet(int index){
        return tilesets.get(index);
    }

    public Vector2i getTileSetPosition(int index) {
        // By the data added to the atlas: the fallback one for an unknown texture name
        return textureAtlas.getTexturePosition(tilesets.get(index).textureData().getDataName());
    }

    public int getStartId(int index){
        return startIds.get(index);
    }
    public Vector2i getTileSetSize(int index){
        return tilesets.get(index).tilesNumberAxis();
    }

    // The tile size of the first tile set, (0, 0) without tile set
    public Vector2i getTileSize(){
        return tilesets.isEmpty() ? new Vector2i() : tilesets.get(0).tileSize();
    }

    public TextureDataAtlas getTextureAtlas(){
        return textureAtlas;
    }

    public int getNumberTileset(){
        return tilesets.size();
    }

    public void clear() {
        tilesets.clear();
        startIds.clear();
        names.clear();

        textureAtlas.clear();
    }
}
