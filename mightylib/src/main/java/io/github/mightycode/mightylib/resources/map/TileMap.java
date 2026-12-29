package io.github.mightycode.mightylib.resources.map;

import io.github.mightycode.mightylib.graphics.GLElement;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.ELightReception2D;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.SingleSourceDataType;
import io.github.mightycode.mightylib.resources.texture.Texture;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import io.github.mightycode.mightylib.utils.Logger;
import org.apiguardian.api.API;
import org.joml.Vector2i;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * A tile map as a resource: its layers in drawing order ({@link #layers()}, the back ones first), of tiles over tile
 * sets ({@link TileLayer}, changed by the code tile by tile, each change raising its version), of objects
 * ({@link ObjectLayer}, read only) or of an image ({@link ImageLayer}), and its properties. The tile layers are numbered
 * among themselves (the layer number of getTileType and setTileType); the categories of the engine's format are named
 * ranges of them.
 */
public final class TileMap extends SingleSourceDataType {
    // Increased at each tile changed and at each reload (main thread): readers compare it to the version they used
    private int tilesVersion;
    // Tile changes made by the code since the map was loaded or reloaded (a tile changed twice counts twice): lost by
    // a reload, which reports them
    private int tileChanges;

    private final Vector2i mapSize;
    private final TileSetAtlas tileSetAtlas;

    // The images of the tile sets written in the map: dependencies of the map, placed in its atlas
    private Set<TextureData> tilesetImages = new HashSet<>();

    private TileLayer[] layers;
    // Every layer in drawing order (tiles, objects and images), unmodifiable
    private List<MapLayer> allLayers = Collections.emptyList();
    // The slices of the tile layers between the other layers, and those of the image layers, unmodifiable
    private List<TileMapSlice> slices = Collections.emptyList();
    // The objects of every object layer by id
    private Map<Integer, MapObject> objects = new HashMap<>();
    private MapProperties properties = MapProperties.EMPTY;
    // Size of a tile of the map in pixels, (0, 0) when the reader does not give it: the one of the first tile set
    private final Vector2i tileSize = new Vector2i();
    // In pixels of the map, from its left top corner: where the parallax of its layers shows no shift
    private float parallaxOriginX, parallaxOriginY;

    private String[] layersCategories;
    private HashMap<String, Integer> layersCategoriesFrom;
    private HashMap<String, Integer> layersCategoriesTo;

    public TileMap(String dataName, String path) {
        this(TYPE_SET_UP.THREAD_CONTEXT, dataName, path);
    }

    public TileMap(TYPE_SET_UP typeSetUp, String dataName, String path) {
        super(typeSetUp, dataName, path);
        this.mapSize = new Vector2i();
        this.tileSetAtlas = new TileSetAtlas(dataName);

        layersCategoriesFrom = new HashMap<>();
        layersCategoriesTo = new HashMap<>();

        unload();
    }

    // The texture of the atlas (shared with TileMapRenderer), sent once the map is loaded (its atlas built)
    @Override
    public Class<? extends GLElement> glElementType() {
        return Texture.class;
    }

    @Override
    public String glElementName() {
        return tileSetAtlas.getTextureAtlas().getDataName();
    }

    @Override
    public Texture createGLElement() {
        Texture texture = new Texture(tileSetAtlas.getTextureAtlas());
        // The atlas is not managed by Resources: a failed map must not keep a loading screen waiting
        texture.addResourceDependency(this);
        return texture;
    }

    @Override
    protected DataType createReloadCopy() {
        return new TileMap(getTypeSetUp(), getDataName(), path());
    }

    // The atlas objects stay the same (used by the renderers): only their content is exchanged.
    // The file wins: the changes made by the code to the previous version are lost, and reported.
    @Override
    protected void swapContent(DataType copy) {
        TileMap other = (TileMap) copy;

        int width = mapSize.x, height = mapSize.y;
        mapSize.set(other.mapSize);
        other.mapSize.set(width, height);

        tileSetAtlas.replaceContentWith(other.tileSetAtlas);
        Set<TextureData> otherImages = other.tilesetImages;
        other.tilesetImages = tilesetImages;
        tilesetImages = otherImages;

        TileLayer[] otherLayers = other.layers;
        other.layers = layers;
        layers = otherLayers;

        String[] otherCategories = other.layersCategories;
        other.layersCategories = layersCategories;
        layersCategories = otherCategories;

        List<MapLayer> otherAllLayers = other.allLayers;
        other.allLayers = allLayers;
        allLayers = otherAllLayers;

        List<TileMapSlice> otherSlices = other.slices;
        other.slices = slices;
        slices = otherSlices;

        Map<Integer, MapObject> otherObjects = other.objects;
        other.objects = objects;
        objects = otherObjects;

        MapProperties otherProperties = other.properties;
        other.properties = properties;
        properties = otherProperties;

        int tileWidth = tileSize.x, tileHeight = tileSize.y;
        tileSize.set(other.tileSize);
        other.tileSize.set(tileWidth, tileHeight);

        float originX = parallaxOriginX, originY = parallaxOriginY;
        setParallaxOrigin(other.parallaxOriginX, other.parallaxOriginY);
        other.setParallaxOrigin(originX, originY);

        HashMap<String, Integer> otherFrom = other.layersCategoriesFrom, otherTo = other.layersCategoriesTo;
        other.layersCategoriesFrom = layersCategoriesFrom;
        other.layersCategoriesTo = layersCategoriesTo;
        layersCategoriesFrom = otherFrom;
        layersCategoriesTo = otherTo;

        if (tileChanges > 0)
            Logger.Warn(Logger.CATEGORY_RESOURCES, getDataName() + " reloaded: " + tileChanges
                    + " tile changes made by the code are lost");
        tileChanges = 0;
        ++tilesVersion;
    }

    public void addTileset(TileSet tileset, int startId) {
        addDependency(tileset);
        keepImage(tileset);
        tileSetAtlas.addTileSet(tileset, startId);
    }

    // An external tile set has its image as its own dependency
    private void keepImage(TileSet tileset) {
        if (tileset.textureData() != null && Objects.equals(tileset.path(), path()))
            tilesetImages.add(tileset.textureData());
    }

    // The tiles are drawn from the atlas of the map, not from the images of its tile sets
    @Override
    protected boolean drawsDependency(DataType dependency) {
        if (!(dependency instanceof TextureData) || !tilesetImages.contains(dependency))
            return true;

        for (MapLayer layer : allLayers) {
            if (layer instanceof ImageLayer && layer.isVisible() && ((ImageLayer) layer).image() == dependency)
                return true;
        }
        return false;
    }

    /**
     * A tile set whose tiles the map does not draw (objects of tiles only): a dependency of the map, not in its atlas.
     */
    @API(status = API.Status.EXPERIMENTAL)
    public void addObjectTileset(TileSet tileset) {
        addDependency(tileset);
        keepImage(tileset);
    }

    /**
     * The tile layers of the engine's format, every one a layer of the map in this order, grouped by category: each
     * category from its first layer to the first layer of the next one.
     * @param layersCategories null or empty: one category, TileLayer.DEFAULT_CATEGORY_NAME
     */
    public void setInformation(Vector2i mapSize, TileLayer[] layers, String[] layersCategories, int[] layersCategoriesBeginIndex) {
        this.mapSize.set(mapSize);
        this.layers = layers.clone();
        placeLayers(Arrays.asList(this.layers));

        if (layersCategories == null || layersCategories.length == 0){
            this.layersCategories = new String[]{TileLayer.DEFAULT_CATEGORY_NAME};
            this.layersCategoriesFrom.put(TileLayer.DEFAULT_CATEGORY_NAME, 0);
            this.layersCategoriesTo.put(TileLayer.DEFAULT_CATEGORY_NAME, layers.length - 1);
        } else {
            this.layersCategories = layersCategories.clone();

            assert layersCategories.length == layersCategoriesBeginIndex.length;

            for (int i = 0; i < layersCategories.length; ++i)
                if (i < layersCategories.length - 1) {
                    layersCategoriesFrom.put(layersCategories[i], layersCategoriesBeginIndex[i]);
                    layersCategoriesTo.put(layersCategories[i], layersCategoriesBeginIndex[i + 1] - 1);
                } else {
                    layersCategoriesFrom.put(layersCategories[i], layersCategoriesBeginIndex[i]);
                    layersCategoriesTo.put(layersCategories[i], layers.length - 1);
                }
        }
    }


    /**
     * Every layer of the map in drawing order, tiles, objects and images; the tile layers in one category,
     * TileLayer.DEFAULT_CATEGORY_NAME. The object ids must be unique in the map.
     * @throws IllegalArgumentException if two objects have the same id
     */
    @API(status = API.Status.EXPERIMENTAL)
    public void setLayers(Vector2i mapSize, List<? extends MapLayer> ordered) {
        List<TileLayer> tileLayers = new ArrayList<>();
        for (MapLayer layer : ordered) {
            if (layer instanceof TileLayer)
                tileLayers.add((TileLayer) layer);
        }

        setInformation(mapSize, tileLayers.toArray(new TileLayer[0]), null, null);
        placeLayers(ordered);
    }

    // The order of the layers, their numbers, the slices, the objects by id
    private void placeLayers(List<? extends MapLayer> ordered) {
        Map<Integer, MapObject> byId = new HashMap<>();
        List<TileMapSlice> cut = new ArrayList<>();
        int tileLayerNumber = 0;
        // The open slice: its first tile layer and its first place, -1 when none; the visible layer it is drawn like
        int sliceFirstTile = -1, sliceFirstIndex = -1;
        MapLayer sliceLook = null;
        for (int index = 0; index <= ordered.size(); ++index) {
            MapLayer layer = index < ordered.size() ? ordered.get(index) : null;
            boolean tiles = layer instanceof TileLayer;
            // An invisible layer of tiles or of an image is not drawn: it cuts nothing
            boolean drawn = layer != null && layer.isVisible();
            boolean cuts = tiles ? drawn && sliceLook != null && !sliceLook.isDrawnLike(layer)
                    : drawn || !(layer instanceof ImageLayer);
            if (sliceFirstTile >= 0 && cuts) {
                cut.add(new TileMapSlice(cut.size(), sliceFirstTile, tileLayerNumber - 1, sliceFirstIndex, index - 1,
                        sliceLook != null ? sliceLook : ordered.get(sliceFirstIndex)));
                sliceFirstTile = -1;
                sliceLook = null;
            }
            if (layer == null)
                break;

            layer.setIndex(index);
            if (tiles) {
                if (sliceFirstTile < 0) {
                    sliceFirstTile = tileLayerNumber;
                    sliceFirstIndex = index;
                }
                if (sliceLook == null && drawn)
                    sliceLook = layer;
                ((TileLayer) layer).setTileLayerNumber(tileLayerNumber++);
            } else if (layer instanceof ImageLayer) {
                if (drawn)
                    cut.add(new TileMapSlice(cut.size(), (ImageLayer) layer));
            } else if (layer instanceof ObjectLayer) {
                for (MapObject object : ((ObjectLayer) layer).objects()) {
                    if (byId.putIfAbsent(object.id(), object) != null)
                        throw new IllegalArgumentException("Two objects of id " + object.id() + " in the map "
                                + getDataName());
                }
            }
        }

        allLayers = Collections.unmodifiableList(new ArrayList<>(ordered));
        slices = Collections.unmodifiableList(cut);
        objects = byId;
    }

    // The properties of the map, their class (properties.className()) being the class of the map
    @API(status = API.Status.EXPERIMENTAL)
    public void setProperties(MapProperties properties) {
        this.properties = Objects.requireNonNull(properties, "properties");
    }

    @API(status = API.Status.EXPERIMENTAL)
    public MapProperties properties() {
        return properties;
    }

    // The property of the map that gives its pixels per unit
    private static final String PIXELS_PER_UNIT_PROPERTY = "pixelsPerUnit";

    /**
     * Pixels of the map grid per world unit: what divides the positions and sizes of its objects and zones, given in
     * pixels (MapObject.boxInUnits). The property pixelsPerUnit of the map when it is a number
     * &gt; 0, else the pixels per unit of the project (EngineConfig.getPixelsPerUnit of the engine of the thread, 1
     * without engine).
     */
    @API(status = API.Status.EXPERIMENTAL)
    public float pixelsPerUnit() {
        float declared = properties.getFloat(PIXELS_PER_UNIT_PROPERTY, 0f);
        if (declared > 0f && !Float.isInfinite(declared))
            return declared;
        return ProjectPixelsPerUnit();
    }

    // The pixels per unit of the project: those of the engine of the thread, 1 without engine
    private static float ProjectPixelsPerUnit() {
        Engine engine = Engine.currentOrNull();
        return engine != null ? engine.config().getPixelsPerUnit() : 1f;
    }

    // The size of a tile of the map in pixels, when its file gives it (else the one of its first tile set)
    @API(status = API.Status.EXPERIMENTAL)
    public void setTileSize(int width, int height) {
        tileSize.set(width, height);
    }

    // In pixels: the one the file gives, else the one of the first tile set, 0 without tile set
    @API(status = API.Status.EXPERIMENTAL)
    public int tileWidth() {
        if (tileSize.x > 0 || tileSetAtlas.getNumberTileset() == 0)
            return tileSize.x;
        return tileSetAtlas.getTileSize().x;
    }

    @API(status = API.Status.EXPERIMENTAL)
    public int tileHeight() {
        if (tileSize.y > 0 || tileSetAtlas.getNumberTileset() == 0)
            return tileSize.y;
        return tileSetAtlas.getTileSize().y;
    }

    /**
     * The point of the map where a view centered on it shows the layers in parallax without shift, in pixels of the
     * map from its left top corner; (0, 0) by default.
     */
    @API(status = API.Status.EXPERIMENTAL)
    public void setParallaxOrigin(float x, float y) {
        parallaxOriginX = x;
        parallaxOriginY = y;
    }

    // In pixels of the map
    @API(status = API.Status.EXPERIMENTAL)
    public float parallaxOriginX() {
        return parallaxOriginX;
    }

    @API(status = API.Status.EXPERIMENTAL)
    public float parallaxOriginY() {
        return parallaxOriginY;
    }

    // Every layer in drawing order (the back ones first), tiles, objects and images; unmodifiable, empty until loaded
    @API(status = API.Status.EXPERIMENTAL)
    public List<MapLayer> layers() {
        return allLayers;
    }

    /**
     * What is drawn of the map, the back slices first: the tile layers in a row between two layers of another kind,
     * cut again where the drawing attributes of the visible ones change (opacity, tint, offset, parallax, light
     * reception), and each visible image layer. A map of tile layers without such attributes has one slice.
     * Unmodifiable, empty until loaded; a reload may change them.
     */
    @API(status = API.Status.EXPERIMENTAL)
    public List<TileMapSlice> slices() {
        return slices;
    }

    // The tile layers (the layer numbers of getTileType)
    @API(status = API.Status.EXPERIMENTAL)
    public int tileLayerCount() {
        return layers == null ? 0 : layers.length;
    }

    // A tile layer by its number among the tile layers
    @API(status = API.Status.EXPERIMENTAL)
    public TileLayer tileLayer(int layerNumber) {
        return layers[layerNumber];
    }

    // The object of this id in any object layer, null if none
    @API(status = API.Status.EXPERIMENTAL)
    public MapObject object(int id) {
        return objects.get(id);
    }

    // The objects of every object layer
    @API(status = API.Status.EXPERIMENTAL)
    public int objectCount() {
        return objects.size();
    }

    /**
     * The properties of the tile at this position of a tile layer (its number among the tile layers), EMPTY for an
     * empty tile or a tile without properties; their class is the class of the tile.
     */
    @API(status = API.Status.EXPERIMENTAL)
    public MapProperties tileProperties(int layerNumber, int x, int y) {
        return tilePropertiesOfType(getTileType(layerNumber, x, y));
    }

    // The properties of a tile type as the layers write it (getTileType), EMPTY for -1 or a tile without properties
    @API(status = API.Status.EXPERIMENTAL)
    public MapProperties tilePropertiesOfType(int tileType) {
        int index = tileSetAtlas.getTileSetIndexRelatedTo(tileType);
        if (index < 0)
            return MapProperties.EMPTY;

        TileSet tileSet = tileSetAtlas.getTileSet(index);
        return tileSet.tileProperties(tileSet.getConvertedId(tileType - tileSetAtlas.getStartId(index)));
    }

    /**
     * The zones of the tile at this position of a tile layer, oriented like the tile, in pixels of the tile; empty
     * for an empty tile or a tile without zones. Unmodifiable (a new list for an oriented tile).
     */
    @API(status = API.Status.EXPERIMENTAL)
    public List<TileShape> tileShapes(int layerNumber, int x, int y) {
        return tileShapesOfType(getTileType(layerNumber, x, y));
    }

    // The zones of a tile type as the layers write it (getTileType), oriented like it
    @API(status = API.Status.EXPERIMENTAL)
    public List<TileShape> tileShapesOfType(int tileType) {
        int index = tileSetAtlas.getTileSetIndexRelatedTo(tileType);
        if (index < 0)
            return Collections.emptyList();

        TileSet tileSet = tileSetAtlas.getTileSet(index);
        int raw = tileType - tileSetAtlas.getStartId(index);
        List<TileShape> shapes = tileSet.tileShapes(tileSet.getConvertedId(raw));
        int orientation = tileSet.getTileOrientation(raw);
        if (shapes.isEmpty() || orientation == 0)
            return shapes;

        Vector2i size = tileSet.tileSize();
        List<TileShape> oriented = new ArrayList<>(shapes.size());
        for (TileShape shape : shapes)
            oriented.add(shape.oriented(orientation, size.x, size.y));
        return Collections.unmodifiableList(oriented);
    }

    /**
     * The type of a tile by its names, for the layers of this map as it is now: it changes with the tile sets of the map.
     *
     * @param tileset     the name of a tile set that a tile layer of the map draws; {@code #name} for one written in the
     *                    map
     * @param tile        its place in the tile set, from 0, without orientation
     * @param orientation flip * 4 + rotation, 0 as drawn ({@link TileSet#getOrientedId})
     * @return -1 when the map has no such tile, or its tile set does not use this orientation
     */
    @API(status = API.Status.EXPERIMENTAL)
    public int tileType(String tileset, int tile, int orientation) {
        for (int index = 0; index < tileSetAtlas.getNumberTileset(); ++index) {
            TileSet tileSet = tileSetAtlas.getTileSet(index);
            if (!tileSet.getDataName().equals(tileset) && !tilesetName(index).equals(tileset))
                continue;

            Vector2i tiles = tileSet.tilesNumberAxis();
            boolean oriented = orientation >= 0 && orientation < 16
                    && (orientation % 4 == 0 || tileSet.usesRotation()) && (orientation < 4 || tileSet.usesFlip());
            if (tile < 0 || tile >= tiles.x * tiles.y || !oriented)
                return -1;
            return tileSetAtlas.getStartId(index) + tileSet.getOrientedId(tile, orientation);
        }
        return -1;
    }

    // The name of a tile set of the atlas for the changes of the map: one written in the map without the name of the
    // map, which a save may rename
    String tilesetName(int index) {
        String name = tileSetAtlas.getTileSet(index).getDataName();
        return name.startsWith(getDataName() + "#") ? name.substring(getDataName().length()) : name;
    }

    public Vector2i getMapSize() { return new Vector2i(mapSize); }

    public int mapHeight() { return mapSize.y; }

    public int mapWidth() { return mapSize.x; }

    public TileSetAtlas tileSetAtlas() { return tileSetAtlas; }

    public String[] getLayersCategories() { return layersCategories; }

    public int getLayerCategoryTo(String category) { return layersCategoriesTo.get(category); }
    public int getLayerCategoryFrom(String category) { return layersCategoriesFrom.get(category); }


    public void setTileType(int layerNumber, int x, int y, int type){
        setTile(layerNumber, x, y, type);
    }

    private void setTile(int layerNumber, int x, int y, int type) {
        int previousType = layers[layerNumber].getTile(x, y);
        layers[layerNumber].setTileType(x, y, type);

        if (isLoaded() && previousType != type) {
            ++tileChanges;
            ++tilesVersion;
        }
    }

    /**
     * Increased at each tile changed (setTileType with another value, once loaded) and at each reload: a reader
     * keeps the version it built with and builds again when it differs, nothing to clear. See also getVersion (the
     * content read from the file, increased by the load and the reload only).
     */
    public int tilesVersion() {
        return tilesVersion;
    }

    // Tile changes made by the code since the load or the last reload (a reload loses them)
    int tileChanges() {
        return tileChanges;
    }

    /**
     * Tile of a layer numbered over all the categories (the number setTileType takes), -1 for an empty tile.
     * @throws IndexOutOfBoundsException outside the map or its layers
     */
    public int getTileType(int layerNumber, int x, int y) {
        return layers[layerNumber].getTile(x, y);
    }

    public int getTileType(String category, int layerNumber, int x, int y) {
        int from = layersCategoriesFrom.get(category);
        int to = layersCategoriesTo.get(category);

        int range = to - from;

        if (layerNumber > range)
            return -1;

        return layers[layerNumber + from].getTile(x, y);
    }


    public int numberOfNonEmptyTile(String category){
        int tileNumber = 0;

        int from = layersCategoriesFrom.get(category);
        int to = layersCategoriesTo.get(category);

        for (int layer = from; layer <= to; ++layer){
            for (int y = 0; y < mapSize.y; ++y){
                for (int x = 0; x < mapSize.x; ++x){
                    if (layers[layer].getTile(x, y) != -1)
                        ++tileNumber;
                }
            }
        }
        return tileNumber;
    }

    @Override
    protected boolean internLoad() {
        if (layers == null || mapSize.x == 0 || mapSize.y == 0 || !tileSetAtlas.build(resources()))
            return false;
        reportPixelsPerUnit();
        reportLightReceptions();
        return true;
    }

    // A property LightReception that is not the name of a reception: the layer inherits it
    void reportLightReceptions() {
        for (MapLayer layer : allLayers) {
            if (layer.hasUnknownLightReception())
                Logger.Warn(Logger.CATEGORY_RESOURCES, "Map " + getDataName() + ": property "
                        + MapLayer.LIGHT_RECEPTION_PROPERTY + " of the layer " + layer.id() + " " + layer.name()
                        + " is not one of " + Arrays.toString(ELightReception2D.values()) + ", INHERIT is used");
        }
    }

    /*
     * A property pixelsPerUnit that is not a number > 0 is reported. The tiles are drawn by the pixels per unit of
     * their tile sets (else of the camera, the project's in general), the objects and zones placed by those of the map:
     * a difference draws the tiles at another size than the grid of the map, reported too (a map without tile set
     * drawn has no tile to compare). Once the atlas is built.
     */
    void reportPixelsPerUnit() {
        if (properties.has(PIXELS_PER_UNIT_PROPERTY)) {
            float declared = properties.getFloat(PIXELS_PER_UNIT_PROPERTY, 0f);
            if (!(declared > 0f) || Float.isInfinite(declared))
                Logger.Warn(Logger.CATEGORY_RESOURCES, "Map " + getDataName() + ": property " + PIXELS_PER_UNIT_PROPERTY
                        + " is not a number > 0, the pixels per unit of the project are used");
        }

        if (tileSetAtlas.getNumberTileset() == 0)
            return;
        float tiles = tileSetAtlas.pixelsPerUnit();
        float tilesScale = tiles > 0f ? tiles : ProjectPixelsPerUnit();
        float mapScale = pixelsPerUnit();
        if (tilesScale != mapScale)
            Logger.Warn(Logger.CATEGORY_RESOURCES, "Map " + getDataName() + ": its grid has " + mapScale
                    + " pixels per unit (property " + PIXELS_PER_UNIT_PROPERTY + ", else the project), its tiles "
                    + (tiles > 0f ? tiles + " (texture of its tile sets)" : tilesScale + " (the camera, the project's)")
                    + ": the tiles are not drawn at the size of the grid of its objects and zones");
    }

    // A map made by the code has no file to be read again from: it keeps what the code gave
    @Override
    protected void internCancelPreload() {
        if (validPath())
            internUnload();
    }

    @Override
    public void internUnload() {
        layers = null;
        allLayers = Collections.emptyList();
        slices = Collections.emptyList();
        objects = new HashMap<>();
        properties = MapProperties.EMPTY;
        tileSize.set(0, 0);
        setParallaxOrigin(0, 0);
        tileChanges = 0;
        tileSetAtlas.clear();
        tilesetImages.clear();
        mapSize.x = 0;
        mapSize.y = 0;

        layersCategoriesFrom.clear();
        layersCategoriesTo.clear();
    }
}
