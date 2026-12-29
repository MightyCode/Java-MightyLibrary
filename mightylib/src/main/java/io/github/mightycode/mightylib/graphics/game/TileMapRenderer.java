package io.github.mightycode.mightylib.graphics.game;

import io.github.mightycode.mightylib.graphics.renderer.MeshRenderer;
import io.github.mightycode.mightylib.graphics.renderer.Mesh;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.BatchGeometry2D;
import io.github.mightycode.mightylib.graphics.shader.ShaderUniforms;
import io.github.mightycode.mightylib.graphics.shader.ShaderValue;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.resources.map.*;
import io.github.mightycode.mightylib.resources.texture.Texture;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.Direction;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector2f;
import org.joml.Vector2i;
import org.joml.Vector4f;
import org.joml.Vector4fc;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.Objects;

/**
 * Draws the layers of one category or one slice of a tile map in one mesh, only the tiles in view. An animated tile rewrites only
 * its texture coordinates, a tile changed by the game only itself, at the next update.
 */
public final class TileMapRenderer extends MeshRenderer {
    // Tile of the map using an animation: where it is in the buffers, to update only its texture position, and its own
    // orientation, put over the one of each frame (0 when the animation is the one of this oriented tile)
    private static class AnimatedTileInstance {
        private final int bufferIndex;
        private final int rotation, flip;

        AnimatedTileInstance(int bufferIndex, int rotation, int flip) {
            this.bufferIndex = bufferIndex;
            this.rotation = rotation;
            this.flip = flip;
        }
    }

    private static class AnimatedTile {
        private float countTime;
        private int currentFrame;
        private int oldTileId;
        private final List<AnimatedTileInstance> concernedTiles;

        private final int tileSetIndex;
        private final TileSet.TileAnimation animation;

        AnimatedTile(int tileSetIndex, TileSet.TileAnimation animation) {
            this.tileSetIndex = tileSetIndex;
            this.animation = animation;
            concernedTiles = new ArrayList<>();

            countTime = 0;
            currentFrame = 0;
            oldTileId = -1;
        }

        void addConcernedTile(AnimatedTileInstance tile){
            concernedTiles.add(tile);
        }

        void clearConcernedTiles(){
            concernedTiles.clear();
        }

        List<AnimatedTileInstance> getConcernedTiles(){
            return concernedTiles;
        }

        TileSet.TileAnimation getAnimationData(){
            return animation;
        }

        void update(float seconds){
            countTime += seconds;
            oldTileId = animation.getTileId(currentFrame);

            while (countTime > animation.getTime(currentFrame)) {
                countTime -= animation.getTime(currentFrame);
                ++currentFrame;

                while (currentFrame < 0)
                    currentFrame += animation.getFrameCount();

                while(currentFrame >= animation.getFrameCount())
                    currentFrame -= animation.getFrameCount();
            }
        }

        boolean hasBeenUpdated(){
            return oldTileId != animation.getTileId(currentFrame);
        }

        int getCurrentTileId(){
            return animation.getTileId(currentFrame);
        }
    }

    private static final int NUMBER_INDICES = 4;
    private static final int SIZE_INDICES = 6;
    private static final int SIZE_COORDINATES = 8;
    // The region of a tile, for each of its 4 vertices (4 floats each)
    private static final int SIZE_REGIONS = 16;
    // The triangles of a tile, like setTilesIndices
    private static final int[] QUAD_INDICES = {0, 1, 2, 2, 0, 3};
    private final int positionIndex;
    private final int textureIndex;
    private final int regionIndex;
    // Offset of the left top corner of the map from the position of the renderer, set by the reference
    private final Vector2f referenceOffset;
    private EDirection reference;
    // The map in play, its tiles, and its map
    private TileMapInstance tiles;
    private TileMap tilemap;
    // Version of the map content (load, reload) and of its tiles the tiles were built with
    private int tileMapVersion;
    private int builtTilesVersion;
    // Texture of the atlas, and the tiles per axis of each tileset when the tiles were built
    private Texture atlasTexture;
    private Vector2i[] tileSetsNumber;
    private TileSetAtlas tileSetAtlas;
    // The category of layers it draws, or null for a slice
    private final String layerCategory;
    // The slice it draws (TileMap.slices()), -1 for a category
    private final int sliceIndex;
    private final List<AnimatedTile> animatedTiles;

    private Vector2i tileSize;

    private Vector2i realMapSize;

    int[] tilesIndices = null;
    float[] tilesTexturePosition = null;
    // The tile of the tileset each tile reads only inside (left, right, top, bottom), per vertex
    float[] tilesTextureRegion = null;
    float[] tilesPosition = null;

    // Index of the compact arrays for the batched draw: the column of each tile, the first tile of each row of each
    // layer (layer by layer, rows from the top; one more at the end), and the grid they were built with
    private int[] tilesColumn = new int[0];
    private int[] rowStarts = new int[]{0};
    private int builtFirstLayer, builtLayers, builtRows, builtColumns;
    // The layers (of those built) with a place in the arrays for every cell: those an empty cell of which was filled
    private boolean[] fullLayers = new boolean[0];
    // The places that draw nothing (a cell emptied since the build, an empty one of a full layer), those of animated tiles
    private final BitSet emptyPlaces = new BitSet();
    private final BitSet animatedPlaces = new BitSet();
    // Of one update: the places written again, whether everything is to be built again
    private static final int UPLOADS = 64;
    private int[] changedPlaces = new int[16];
    private int changedCount;
    private boolean rebuildNeeded;
    private final TileMapInstance.IChangedTile changeTile = this::changeTile;
    // Reused by each batched draw: the clip transform of the map, the box of the view, the visible range
    private final Matrix4f clip = new Matrix4f();
    private final Vector4f viewBox = new Vector4f();
    private final int[] visibleRange = new int[4];
    // Reused by orientTexturePosition for each oriented animated tile
    private final float[] shownCorners = new float[SIZE_COORDINATES];

    /** Draws the layers of a category of the map (TileMap.getLayersCategories()). */
    public TileMapRenderer(String shaderName, boolean willChange, String layerCategory) {
        this(shaderName, willChange, Objects.requireNonNull(layerCategory, "layerCategory"), -1);
    }

    // Draws a slice of the map (TileMap.slices()): its visible tile layers, without their attributes, applied by
    // SlicedTileMapRenderer. A slice the map does not have (after a reload that removed it) draws nothing.
    static TileMapRenderer ofSlice(String shaderName, boolean willChange, int sliceIndex) {
        if (sliceIndex < 0)
            throw new IllegalArgumentException("slice " + sliceIndex);
        return new TileMapRenderer(shaderName, willChange, null, sliceIndex);
    }

    private TileMapRenderer(String shaderName, boolean willChange, String layerCategory, int sliceIndex) {
        super(shaderName, true);
        this.sliceIndex = sliceIndex;

        // Null let renderer's old setting for text
        this.reference = EDirection.LeftUp;

        this.referenceOffset = new Vector2f(0, 0);

        getMesh().setEboStorage(Mesh.STATIC_STORE);
        getMesh().setEbo(new int[0]);

        positionIndex = getMesh().addVboFloat(new float[0],
                2, (willChange) ? Mesh.DYNAMIC_STORE : Mesh.STATIC_STORE);
        textureIndex = getMesh().addVboFloat(new float[0],
                2,  (willChange) ? Mesh.DYNAMIC_STORE : Mesh.STATIC_STORE);
        regionIndex = getMesh().addVboFloat(Mesh.COMMON_TEXTURE_REGION_CHANNEL, new float[0],
                4,  (willChange) ? Mesh.DYNAMIC_STORE : Mesh.STATIC_STORE);

        animatedTiles = new ArrayList<>();

        this.layerCategory = layerCategory;
        followImageUnit();
    }

    // The tiles are built in image pixels: the model divides them by the pixels per unit of the atlas of the tile sets
    // (those of the first tile set's texture), else of the camera, read again at each update and display (the position
    // of the map stays in units)
    private void followImageUnit() {
        setModelUnit(1f / imagePixelsPerUnit(getMainTexture()));
    }

    /** Draws the visible tiles; the pixels per unit of the tile sets and of the camera are read again first. */
    @Override
    public void display() {
        followImageUnit();
        super.display();
    }

    public TileMapRenderer setReference(EDirection reference){
        if (reference == null)
            return this;

        this.reference = reference;
        // Without map yet: placed by setTilemap
        if (tilemap != null)
            this.loadTileMapInformation();

        return this;
    }

    public EDirection reference() {
        return this.reference;
    }

    public void setTilemap(TileMapInstance tiles) {
        reset();
        this.tiles = tiles;
        this.tilemap = tiles.map();
        this.tileMapVersion = tilemap.getVersion();
        this.builtTilesVersion = tiles.tilesVersion();
        this.tileSetAtlas = tilemap.tileSetAtlas();
        // The same element as the one a batch listing the map sends during the loading
        atlasTexture = glResources().addElementOrReturnIfPresent(Texture.class, tilemap.createGLElement(), tilemap.glElementName());
        setMainTextureChannel(atlasTexture);

        loadGeneralInformation();

        loadTileMapInformation();
        if (layerCategory != null)
            warnUnusedAttributes();
    }

    // The color its tiles are multiplied by (sRGB, copied): the tint and the opacity of its slice
    void setSliceColor(Color4f color) {
        setTintColor(color);
    }

    // The map was reloaded, but the texture of its atlas does not show it yet: the previous tiles are drawn
    boolean isWaitingForAtlas() {
        return tilemap != null && tilemap.getVersion() != tileMapVersion && atlasTexture.isLoaded()
                && !atlasTexture.isUpToDate();
    }

    // The attributes of the layers are those of the slices: a category draws its layers in place, as they are
    private void warnUnusedAttributes() {
        for (int layer = tilemap.getLayerCategoryFrom(layerCategory);
                layer <= tilemap.getLayerCategoryTo(layerCategory); ++layer) {
            TileLayer tileLayer = tilemap.tileLayer(layer);
            if (tileLayer.isVisible() && (tileLayer.usesDrawingAttributes() || tileLayer.lightReception() != null)) {
                Logger.Warn(Logger.CATEGORY_RESOURCES, "Map " + tilemap.getDataName() + ": the tile layer "
                        + tileLayer.id() + " " + tileLayer.name() + " has an opacity, an offset, a tint, a parallax or"
                        + " a light reception, not applied by a renderer of categories: draw it with"
                        + " SlicedTileMapRenderer");
                return;
            }
        }
    }

    public TileMapInstance getTileMap(){
        return tiles;
    }

    private void loadGeneralInformation() {
        animatedTiles.clear();
        tileSetsNumber = new Vector2i[tileSetAtlas.getNumberTileset()];
        for (int i = 0; i <  tileSetAtlas.getNumberTileset(); ++i){
            TileSet tileSet = tileSetAtlas.getTileSet(i);
            // Kept: a reloaded tileset changes it before the atlas texture that matches it is shown
            tileSetsNumber[i] = tileSet.tilesNumberAxis();

            for (TileSet.TileAnimation animation : tileSet.getAnimations()) {
                animatedTiles.add(new AnimatedTile(i, animation));
            }
        }

        // Without tile set drawn (objects only): the tiles of the map, none drawn
        tileSize = tileSetAtlas.getNumberTileset() > 0 ? tileSetAtlas.getTileSize()
                : new Vector2i(tilemap.tileWidth(), tilemap.tileHeight());
        realMapSize = tilemap.getMapSize().mul(tileSize, new Vector2i());
    }

    private void loadTileMapInformation() {
        // Local: the position goes through the model matrix
        ReferenceOffset(reference, realMapSize, referenceOffset);

        int layerIndexFrom, layerIndexTo;
        if (layerCategory != null) {
            layerIndexFrom = tilemap.getLayerCategoryFrom(layerCategory);
            layerIndexTo = tilemap.getLayerCategoryTo(layerCategory);
        } else if (sliceIndex < tilemap.slices().size()) {
            TileMapSlice slice = tilemap.slices().get(sliceIndex);
            layerIndexFrom = slice.firstTileLayer();
            layerIndexTo = slice.lastTileLayer();
        } else {
            layerIndexFrom = 0;
            layerIndexTo = -1;
        }

        builtFirstLayer = layerIndexFrom;
        builtLayers = Math.max(0, layerIndexTo - layerIndexFrom + 1);
        builtRows = tilemap.mapHeight();
        builtColumns = tilemap.mapWidth();
        if (fullLayers.length != builtLayers)
            fullLayers = new boolean[builtLayers];

        int tileNumber = 0;
        for (int layer = layerIndexFrom; layer <= layerIndexTo; ++layer) {
            if (!tilemap.tileLayer(layer).isVisible())
                continue;
            if (fullLayers[layer - layerIndexFrom]) {
                tileNumber += builtRows * builtColumns;
                continue;
            }
            for (int y = 0; y < builtRows; ++y)
                for (int x = 0; x < builtColumns; ++x)
                    if (tileSetAtlas.getTileSetIndexRelatedTo(tiles.getTileType(layer, x, y)) >= 0)
                        ++tileNumber;
        }
        int tileCount = 0;

        tilesIndices = new int[tileNumber * 6];
        tilesTexturePosition = new float[tileNumber * 8];
        tilesTextureRegion = new float[tileNumber * SIZE_REGIONS];
        tilesPosition = new float[tileNumber * 8];
        tilesColumn = new int[tileNumber];
        rowStarts = new int[builtLayers * builtRows + 1];
        emptyPlaces.clear();
        animatedPlaces.clear();

        // Rebuilt from scratch below, otherwise the lists would grow at each reload
        for (AnimatedTile animatedTile : animatedTiles)
            animatedTile.clearConcernedTiles();

        for (int layer = layerIndexFrom; layer <= layerIndexTo; ++layer) {
            // An invisible layer: its rows empty
            boolean visible = tilemap.tileLayer(layer).isVisible();
            boolean full = fullLayers[layer - layerIndexFrom];
            for (int y = 0; y < builtRows; ++y) {
                rowStarts[(layer - layerIndexFrom) * builtRows + y] = tileCount;
                for (int x = 0; visible && x < builtColumns; ++x) {
                    int type = tiles.getTileType(layer, x, y);
                    int tileSetIndex = tileSetAtlas.getTileSetIndexRelatedTo(type);
                    if (tileSetIndex < 0 && !full)
                        continue;

                    setTilesIndices(tilesIndices, tileCount);
                    tilesColumn[tileCount] = x;
                    // The arrays are new: an empty place has its corners at one point
                    if (tileSetIndex < 0)
                        emptyPlaces.set(tileCount);
                    else
                        writeTile(tileCount, type, tileSetIndex, x, y);
                    ++tileCount;
                }
            }
        }

        rowStarts[rowStarts.length - 1] = tileCount;

        getMesh().setEbo(tilesIndices);
        getMesh().updateVbo(tilesTexturePosition, textureIndex);
        getMesh().updateVbo(tilesTextureRegion, regionIndex);
        getMesh().updateVbo(tilesPosition, positionIndex);
    }

    // The tile of this type (of the tile set at this index) in the arrays, at this place of theirs
    private void writeTile(int place, int type, int tileSetIndex, int x, int y) {
        int rawTileType = type - tileSetAtlas.getStartId(tileSetIndex);
        TileSet tileSet = tileSetAtlas.getTileSet(tileSetIndex);

        AnimatedTile animatedTile = animatedTile(tileSetIndex, tileSet, rawTileType);
        int rotation = 0, flip = 0;
        if (animatedTile != null) {
            if (animatedTile.getAnimationData().getReferenceId() != rawTileType) {
                rotation = tileSet.getTileRotation(rawTileType);
                flip = tileSet.getTileFlip(rawTileType);
            }
            rawTileType = animatedTile.getCurrentTileId();
            animatedTile.addConcernedTile(new AnimatedTileInstance(place, rotation, flip));
            animatedPlaces.set(place);
        }

        setTilePosition(tilesPosition, place, getTilePosition(x, y));

        Vector2i tileTexturePosition = getTilePosition(tileSet.getConvertedId(rawTileType), tileSetsNumber[tileSetIndex]);
        Vector4f tileTextureRect = getTileTextureRect(tileTexturePosition, tileSetIndex);
        setTextureRegion(tilesTextureRegion, place * SIZE_REGIONS, tileTextureRect);
        setTexturePosition(tilesTexturePosition, place * SIZE_COORDINATES, tileTextureRect,
                tileSet.getTileRotation(rawTileType), tileSet.getTileFlip(rawTileType));
        orientTexturePosition(tilesTexturePosition, place * SIZE_COORDINATES, rotation, flip, shownCorners);
    }

    // ---- Tiles changed since the build ----

    // Writes the tiles changed since the version built, false when everything is to be built again
    private boolean changeTiles() {
        changedCount = 0;
        rebuildNeeded = false;
        if (!tiles.changedSince(builtTilesVersion, changeTile) || rebuildNeeded)
            return false;
        uploadChangedPlaces();
        return true;
    }

    private void changeTile(int layerNumber, int x, int y) {
        int layer = layerNumber - builtFirstLayer;
        if (layer < 0 || layer >= builtLayers || !tilemap.tileLayer(layerNumber).isVisible())
            return;

        int rowIndex = layer * builtRows + y;
        int place = TileVisibility.FirstInRow(tilesColumn, rowStarts[rowIndex], rowStarts[rowIndex + 1], x);
        boolean hasPlace = place < rowStarts[rowIndex + 1] && tilesColumn[place] == x;
        int type = tiles.getTileType(layerNumber, x, y);
        int tileSetIndex = tileSetAtlas.getTileSetIndexRelatedTo(type);
        if (!hasPlace) {
            // The next cells filled in this layer will have their place
            if (tileSetIndex >= 0) {
                fullLayers[layer] = true;
                rebuildNeeded = true;
            }
            return;
        }

        // The lists of the animated tiles hold their places
        boolean animated = tileSetIndex >= 0 && animatedTile(tileSetIndex, tileSetAtlas.getTileSet(tileSetIndex),
                type - tileSetAtlas.getStartId(tileSetIndex)) != null;
        if (animated || animatedPlaces.get(place))
            rebuildNeeded = true;
        if (rebuildNeeded)
            return;

        if (tileSetIndex >= 0) {
            emptyPlaces.clear(place);
            writeTile(place, type, tileSetIndex, x, y);
        } else {
            emptyPlaces.set(place);
            Arrays.fill(tilesPosition, place * SIZE_COORDINATES, (place + 1) * SIZE_COORDINATES, 0f);
        }
        if (changedCount == changedPlaces.length)
            changedPlaces = Arrays.copyOf(changedPlaces, 2 * changedCount);
        changedPlaces[changedCount++] = place;
    }

    // The places close to each other in one upload: never many more than UPLOADS, however many tiles changed
    private void uploadChangedPlaces() {
        Arrays.sort(changedPlaces, 0, changedCount);
        int gap = changedCount <= UPLOADS ? UPLOADS : Math.max(UPLOADS, tilesColumn.length / UPLOADS);
        for (int first = 0; first < changedCount; ) {
            int last = first;
            while (last + 1 < changedCount && changedPlaces[last + 1] - changedPlaces[last] <= gap)
                ++last;

            int start = changedPlaces[first], count = changedPlaces[last] - start + 1;
            getMesh().updateVboPart(tilesTexturePosition, textureIndex, start * SIZE_COORDINATES, count * SIZE_COORDINATES);
            getMesh().updateVboPart(tilesTextureRegion, regionIndex, start * SIZE_REGIONS, count * SIZE_REGIONS);
            getMesh().updateVboPart(tilesPosition, positionIndex, start * SIZE_COORDINATES, count * SIZE_COORDINATES);
            first = last + 1;
        }
        if (Logger.isGLErrorCheck())
            Logger.CheckOpenGLError("Upload of the tiles changed in a map");
    }

    /**
     * Batched (one draw for the layers of its category) when its shader has a batch equivalent: only the tiles in
     * the view of its camera are written, a cost of the visible tiles, not of the map; the order of the tiles is the
     * one of the mesh (layer, then row, then column). Each tile read only inside its tile of the tileset.
     */
    @Override
    protected boolean submitToBatch(DrawBatch2D batch) {
        if (tilemap == null || !BatchGeometry2D.CanBatch(isDepthTest(), getMesh().getDrawMode()))
            return false;

        visibleTiles();
        int firstColumn = visibleRange[0], lastColumn = visibleRange[1];
        int firstRow = visibleRange[2], lastRow = visibleRange[3];
        int total = rowStarts[rowStarts.length - 1] - emptyPlaces.cardinality();
        boolean allDrawn = emptyPlaces.isEmpty();
        if (firstColumn > lastColumn || firstRow > lastRow) {
            Engine.current().stats().countTiles(total, 0);
            return true;
        }

        int place = batchPlace(batch);
        if (place < 0 || !BatchGeometry2D.TakesTriangles(batch, place))
            return false;
        int state = batchState(place);

        int color = batchColor();
        Matrix4fc model = modelMatrix();
        batch.beginDraw(state, getLayer(), getSortDepth());
        int written = 0;
        for (int layer = 0; layer < builtLayers; ++layer) {
            for (int row = firstRow; row <= lastRow; ++row) {
                int rowIndex = layer * builtRows + row;
                int end = rowStarts[rowIndex + 1];
                int tile = TileVisibility.FirstInRow(tilesColumn, rowStarts[rowIndex], end, firstColumn);
                for (; tile < end && tilesColumn[tile] <= lastColumn; ++tile) {
                    if (!allDrawn && emptyPlaces.get(tile))
                        continue;
                    int at = tile * SIZE_COORDINATES;
                    int region = tile * SIZE_REGIONS;
                    batch.textureRegion(tilesTextureRegion[region], tilesTextureRegion[region + 1],
                            tilesTextureRegion[region + 2], tilesTextureRegion[region + 3]);
                    for (int corner = 0; corner < NUMBER_INDICES; ++corner) {
                        float x = tilesPosition[at + 2 * corner];
                        float y = tilesPosition[at + 2 * corner + 1];
                        batch.vertex(BatchGeometry2D.TransformX(model, x, y), BatchGeometry2D.TransformY(model, x, y),
                                tilesTexturePosition[at + 2 * corner], tilesTexturePosition[at + 2 * corner + 1],
                                color);
                    }
                    for (int index = 0; index < SIZE_INDICES; ++index)
                        batch.index(written + QUAD_INDICES[index]);
                    written += NUMBER_INDICES;
                }
            }
        }
        batch.endDraw();
        Engine.current().stats().countTiles(total - written / NUMBER_INDICES, written / NUMBER_INDICES);
        return true;
    }

    // The columns (visibleRange 0, 1) and rows (2, 3) in the view of the camera of the renderer, all without camera
    private void visibleTiles() {
        ShaderValue projection = getShaderValue(ShaderUniforms.PROJECTION);
        ShaderValue view = getShaderValue(ShaderUniforms.VIEW);
        boolean known = projection != null && view != null && projection.getObject() instanceof Matrix4f
                && view.getObject() instanceof Matrix4f;
        if (known) {
            clip.set((Matrix4f) projection.getObject()).mul((Matrix4f) view.getObject()).mul(modelMatrix());
            known = BatchGeometry2D.LocalBox(clip, viewBox);
        }

        if (!known) {
            visibleRange[0] = 0;
            visibleRange[1] = builtColumns - 1;
            visibleRange[2] = 0;
            visibleRange[3] = builtRows - 1;
            return;
        }

        // A tile spans [i * size + offset, (i + 1) * size + offset], as placed by TileEdges
        TileVisibility.Range(viewBox.x, viewBox.z, tileSize.x, referenceOffset.x, tileSize.x + referenceOffset.x,
                builtColumns, visibleRange, 0);
        TileVisibility.Range(viewBox.y, viewBox.w, tileSize.y, referenceOffset.y, tileSize.y + referenceOffset.y,
                builtRows, visibleRange, 2);
    }

    /** Updates by the duration of the last tick of the engine of the current thread ({@link GameTime#DeltaTime()}). */
    public void update(){
        update(GameTime.DeltaTime());
    }

    /** Builds the tiles again when the map changed, moves the animated tiles by this time, in seconds. */
    public void update(float seconds){
        followImageUnit();
        // Reloaded: built again from the new version (same atlas objects), once the atlas texture shows it.
        // Meanwhile, the previous tiles stay with the previous texture, the animations wait.
        if (tilemap.getVersion() != tileMapVersion) {
            if (isWaitingForAtlas())
                return;

            tileMapVersion = tilemap.getVersion();
            builtTilesVersion = tiles.tilesVersion();
            fullLayers = new boolean[0];
            loadGeneralInformation();
            loadTileMapInformation();
        }

        boolean animationChanged = false;

        // Every animation must advance each tick, otherwise they drift apart
        for (AnimatedTile animatedTile : animatedTiles) {
            animatedTile.update(seconds);

            if (animatedTile.hasBeenUpdated()) {
                updateAnimatedTileTexture(animatedTile);
                animationChanged = true;
            }
        }

        int tilesVersion = tiles.tilesVersion();
        if (tilesVersion != builtTilesVersion) {
            boolean changed = changeTiles();
            builtTilesVersion = tilesVersion;
            if (!changed) {
                loadTileMapInformation();
                return;
            }
        }
        // An animation only changes texture positions
        if (animationChanged) {
            getMesh().updateVbo(tilesTexturePosition, textureIndex);
            getMesh().updateVbo(tilesTextureRegion, regionIndex);
        }
    }

    // The animation of a tile of the tile set at this index, null when it has none
    private AnimatedTile animatedTile(int tileSetIndex, TileSet tileSet, int tileId) {
        if (animatedTiles.isEmpty())
            return null;

        TileSet.TileAnimation animation = AnimationOf(tileSet, tileId);
        if (animation == null)
            return null;

        // By id: a tile set reloaded has other animations until the map is read again
        for (AnimatedTile animatedTile : animatedTiles) {
            if (animatedTile.tileSetIndex == tileSetIndex
                    && animatedTile.getAnimationData().getReferenceId() == animation.getReferenceId())
                return animatedTile;
        }
        return null;
    }

    // The animation written for this tile with its orientation, else the one of the tile without orientation (shown
    // with the orientation of the tile), null when it has none
    static TileSet.TileAnimation AnimationOf(TileSet tileSet, int tileId) {
        TileSet.TileAnimation exact = tileSet.getAnimation(tileId);
        if (exact != null || tileSet.getTileOrientation(tileId) == 0)
            return exact;
        return tileSet.getAnimation(tileSet.getOrientedId(tileSet.getConvertedId(tileId), 0));
    }

    private void updateAnimatedTileTexture(AnimatedTile animatedTile) {
        int currentTileId = animatedTile.getCurrentTileId();
        int tileSetIndex = animatedTile.tileSetIndex;
        TileSet tileSet = tileSetAtlas.getTileSet(tileSetIndex);

        Vector2i tileTexturePosition = getTilePosition(tileSet.getConvertedId(currentTileId), tileSetsNumber[tileSetIndex]);
        Vector4f tileTextureRect = getTileTextureRect(tileTexturePosition, tileSetIndex);

        for (AnimatedTileInstance tile : animatedTile.getConcernedTiles()) {
            setTextureRegion(tilesTextureRegion, tile.bufferIndex * SIZE_REGIONS, tileTextureRect);
            setTexturePosition(tilesTexturePosition, tile.bufferIndex * SIZE_COORDINATES,
                    tileTextureRect,
                    tileSet.getTileRotation(currentTileId),
                    tileSet.getTileFlip(currentTileId));
            orientTexturePosition(tilesTexturePosition, tile.bufferIndex * SIZE_COORDINATES, tile.rotation, tile.flip,
                    shownCorners);
        }
    }

    private void setTilesIndices(int[] tilesIndices, int tileCount) {
        tilesIndices[tileCount * SIZE_INDICES] = tileCount * NUMBER_INDICES;
        tilesIndices[tileCount * SIZE_INDICES + 1] = tileCount * NUMBER_INDICES + 1;
        tilesIndices[tileCount * SIZE_INDICES + 2] = tileCount * NUMBER_INDICES + 2;
        tilesIndices[tileCount * SIZE_INDICES + 3] = tileCount * NUMBER_INDICES + 2;
        tilesIndices[tileCount * SIZE_INDICES + 4] = tileCount * NUMBER_INDICES;
        tilesIndices[tileCount * SIZE_INDICES + 5] = tileCount * NUMBER_INDICES + 3;
    }

    // X, Y from (x, z) -> X, Y to (y, w)
    private Vector4f getTilePosition(int x, int y) {
        return TileEdges(x, y, tileSize, referenceOffset, new Vector4f());
    }

    /**
     * Offset of the left top corner of a map of this size (pixels) from its point of reference (Direction.AnchorOffset),
     * in whole units toward zero: a map of an odd width is not placed half a pixel away.
     */
    static Vector2f ReferenceOffset(EDirection reference, Vector2i mapSize, Vector2f out) {
        Direction.AnchorOffset(reference, mapSize.x, mapSize.y, out);
        return out.set((int) out.x, (int) out.y);
    }

    // Left, right, top, bottom of the tile (x, y) of a map whose left top corner is at offset, written in out
    static Vector4f TileEdges(int x, int y, Vector2i tileSize, Vector2f offset, Vector4f out) {
        return out.set(x * tileSize.x + offset.x, (x + 1) * tileSize.x + offset.x,
                y * tileSize.y + offset.y, (y + 1) * tileSize.y + offset.y);
    }

    private void setTilePosition(float[] tilesPosition, int tileCount, Vector4f rect) {
        tilesPosition[tileCount * SIZE_COORDINATES] = rect.x;
        tilesPosition[tileCount * SIZE_COORDINATES + 1] = rect.z;

        tilesPosition[tileCount * SIZE_COORDINATES + 2] = rect.x;
        tilesPosition[tileCount * SIZE_COORDINATES + 3] = rect.w;

        tilesPosition[tileCount * SIZE_COORDINATES + 4] = rect.y;
        tilesPosition[tileCount * SIZE_COORDINATES + 5] = rect.w;

        tilesPosition[tileCount * SIZE_COORDINATES + 6] = rect.y;
        tilesPosition[tileCount * SIZE_COORDINATES + 7] = rect.z;
    }

    private Vector2i getTilePosition(int tileType, Vector2i numberTile) {
        return new Vector2i(
                (tileType) % numberTile.x,
                (tileType) / numberTile.x
        );
    }

    private Vector4f getTileTextureRect(Vector2i tileTexturePosition, int tileSetIndex) {
        Vector2i tileSetPosition = tileSetAtlas.getTileSetPosition(tileSetIndex);

        return new Vector4f(
                (tileTexturePosition.x * 1.0f * tileSize.x + tileSetPosition.x) / atlasTexture.getWidth(),
                ((tileTexturePosition.x + 1.0f) * tileSize.x + tileSetPosition.x) / atlasTexture.getWidth(),
                (tileTexturePosition.y * 1.0f * tileSize.y + tileSetPosition.y) / atlasTexture.getHeight(),
                ((tileTexturePosition.y + 1.0f) * tileSize.y + tileSetPosition.y) / atlasTexture.getHeight()
        );
    }

    // The region of the 4 corners of a tile (16 floats from index): its rect (left, right, top, bottom), min then max
    // whatever its order (a flipped rect gives the same region)
    static void setTextureRegion(float[] textureRegion, int index, Vector4fc rect) {
        float left = Math.min(rect.x(), rect.y()), right = Math.max(rect.x(), rect.y());
        float top = Math.min(rect.z(), rect.w()), bottom = Math.max(rect.z(), rect.w());
        for (int corner = 0; corner < NUMBER_INDICES; ++corner) {
            textureRegion[index + 4 * corner] = left;
            textureRegion[index + 4 * corner + 1] = right;
            textureRegion[index + 4 * corner + 2] = top;
            textureRegion[index + 4 * corner + 3] = bottom;
        }
    }

    // Texture coordinates of the 4 corners of a tile (8 floats from index). flip: 1 horizontal, 2 vertical, 3 both
    // (originalPosition unchanged); rotation: quarter turns, 0 to 3
    static void setTexturePosition(float[] texturePosition, int index, Vector4fc originalPosition,
                                   int rotation, int flip) {
        boolean horizontal = flip == 1 || flip == 3, vertical = flip == 2 || flip == 3;
        float x = horizontal ? originalPosition.y() : originalPosition.x();
        float y = horizontal ? originalPosition.x() : originalPosition.y();
        float z = vertical ? originalPosition.w() : originalPosition.z();
        float w = vertical ? originalPosition.z() : originalPosition.w();

        // Corners in drawing order: (x, z), (x, w), (y, w), (y, z); each quarter turn starts one corner later.
        // Any other rotation value is drawn without rotation
        int first = rotation >= 1 && rotation <= 3 ? rotation : 0;
        for (int corner = 0; corner < 4; ++corner) {
            int source = (first + corner) % 4;
            texturePosition[index + 2 * corner] = source < 2 ? x : y;
            texturePosition[index + 2 * corner + 1] = source == 0 || source == 3 ? z : w;
        }
    }

    // Turns what the 4 corners show (written by setTexturePosition) by one more orientation, over the first one;
    // shown: SIZE_COORDINATES values written here, reused by the caller
    static void orientTexturePosition(float[] texturePosition, int index, int rotation, int flip, float[] shown) {
        if (rotation == 0 && flip == 0)
            return;

        boolean horizontal = flip == 1 || flip == 3, vertical = flip == 2 || flip == 3;
        System.arraycopy(texturePosition, index, shown, 0, SIZE_COORDINATES);
        for (int corner = 0; corner < 4; ++corner) {
            // Corners (left, top), (left, bottom), (right, bottom), (right, top): 3 - n is across, n ^ 1 above or below
            int source = (rotation + corner) % 4;
            if (horizontal)
                source = 3 - source;
            if (vertical)
                source ^= 1;
            texturePosition[index + 2 * corner] = shown[2 * source];
            texturePosition[index + 2 * corner + 1] = shown[2 * source + 1];
        }
    }

    public void reset() {
        this.tilemap = null;
        this.tiles = null;
        tilesColumn = new int[0];
        rowStarts = new int[]{0};
        builtLayers = 0;
        fullLayers = new boolean[0];
        emptyPlaces.clear();
        animatedPlaces.clear();
        this.tileSetAtlas = null;
        getMesh().setEbo(new int[0]);
        getMesh().updateVbo(new float[0], positionIndex);
        getMesh().updateVbo(new float[0], textureIndex);
        getMesh().updateVbo(new float[0], regionIndex);

        animatedTiles.clear();
    }
}