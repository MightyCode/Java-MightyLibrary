package io.github.mightycode.mightylib.resources.map;

import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.SingleSourceDataType;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import org.apiguardian.api.API;
import org.joml.Vector2i;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * A tile set as a resource: a texture cut into tiles, with their animations, rotations and flips, and for each tile
 * its properties and zones ({@link TileShape}) when its file gives them.
 */
public final class TileSet extends SingleSourceDataType {
    private String texture;
    private TextureData textureData;
    private final Vector2i tileSize;
    private final Vector2i tileNumber;
    private boolean useRotation, useFlip;

    /**
     * The animation of a tile of a tile set: the tile shown at each frame and its duration.
     */
    public static final class TileAnimation {
        final int refId;
        final int[] ids;
        final float[] times;

        public TileAnimation(int tileId, int frames){
            refId = tileId;
            ids = new int[frames];
            times = new float[frames];
        }

        /**
         * Sets a frame (for a reader of another format).
         * @param tileId  the tile shown, as the maps write it (with its orientation bits when the tile set uses them)
         * @param seconds the duration of the frame, more than 0
         */
        @API(status = API.Status.EXPERIMENTAL)
        public void setFrame(int frame, int tileId, float seconds) {
            ids[frame] = tileId;
            times[frame] = seconds;
        }

        public int getReferenceId(){
            return refId;
        }

        public float getTime(int frame){
            return times[frame];
        }

        public int getTileId(int frame){
            return ids[frame];
        }

        public int getFrameCount(){
            return ids.length;
        }
    }

    private Map<Integer, TileAnimation> animations;
    // Properties (and class) of the tile set, then of each tile that has some, by tile id (without orientation)
    private MapProperties properties = MapProperties.EMPTY;
    private Map<Integer, MapProperties> tileProperties = new HashMap<>();
    private Map<Integer, List<TileShape>> tileShapes = new HashMap<>();

    public TileSet(String dataName, String path) {
        super(TYPE_SET_UP.THREAD_CONTEXT, dataName, path);

        tileSize = new Vector2i();
        tileNumber = new Vector2i();

        texture = "error";

        animations = new HashMap<>();

        unload();
    }

    @Override
    protected DataType createReloadCopy() {
        return new TileSet(getDataName(), path());
    }

    @Override
    protected void swapContent(DataType copy) {
        TileSet other = (TileSet) copy;

        String otherTexture = other.texture;
        other.texture = texture;
        texture = otherTexture;

        TextureData otherTextureData = other.textureData;
        other.textureData = textureData;
        textureData = otherTextureData;

        swap(tileSize, other.tileSize);
        swap(tileNumber, other.tileNumber);

        boolean otherRotation = other.useRotation, otherFlip = other.useFlip;
        other.useRotation = useRotation;
        other.useFlip = useFlip;
        useRotation = otherRotation;
        useFlip = otherFlip;

        Map<Integer, TileAnimation> otherAnimations = other.animations;
        other.animations = animations;
        animations = otherAnimations;

        MapProperties otherProperties = other.properties;
        other.properties = properties;
        properties = otherProperties;

        Map<Integer, MapProperties> otherTileProperties = other.tileProperties;
        other.tileProperties = tileProperties;
        tileProperties = otherTileProperties;

        Map<Integer, List<TileShape>> otherShapes = other.tileShapes;
        other.tileShapes = tileShapes;
        tileShapes = otherShapes;
    }

    private static void swap(Vector2i first, Vector2i second) {
        int x = first.x, y = first.y;
        first.set(second);
        second.set(x, y);
    }

    public void setTileParameters(boolean useRotation, boolean useFlip){
        this.useRotation = useRotation;
        this.useFlip = useFlip;
    }

    // The properties of the tile set (their class: properties.className()), read by its reader
    @API(status = API.Status.EXPERIMENTAL)
    public void setProperties(MapProperties properties) {
        this.properties = Objects.requireNonNull(properties, "properties");
    }

    @API(status = API.Status.EXPERIMENTAL)
    public MapProperties properties() {
        return properties;
    }

    /**
     * The properties (their class: properties.className()) and the zones of a tile, read by its reader.
     * @param tileId the tile without orientation (getConvertedId)
     */
    @API(status = API.Status.EXPERIMENTAL)
    public void setTile(int tileId, MapProperties properties, List<TileShape> shapes) {
        Objects.requireNonNull(properties, "properties");
        if (properties.isEmpty() && properties.className().isEmpty())
            tileProperties.remove(tileId);
        else
            tileProperties.put(tileId, properties);

        if (shapes.isEmpty())
            tileShapes.remove(tileId);
        else
            tileShapes.put(tileId, Collections.unmodifiableList(new ArrayList<>(shapes)));
    }

    // The properties of a tile (without orientation), EMPTY if it has none; their class is the class of the tile
    @API(status = API.Status.EXPERIMENTAL)
    public MapProperties tileProperties(int tileId) {
        return tileProperties.getOrDefault(tileId, MapProperties.EMPTY);
    }

    // The zones of a tile (without orientation), in pixels of the tile, not oriented; empty if it has none
    @API(status = API.Status.EXPERIMENTAL)
    public List<TileShape> tileShapes(int tileId) {
        return tileShapes.getOrDefault(tileId, Collections.emptyList());
    }

    // The tiles that have properties or zones, without orientation, in no order
    @API(status = API.Status.EXPERIMENTAL)
    public Set<Integer> describedTiles() {
        Set<Integer> ids = new HashSet<>(tileProperties.keySet());
        ids.addAll(tileShapes.keySet());
        return ids;
    }

    public void addAnimation(int tileId, TileAnimation animation){
        animations.put(tileId, animation);
    }

    public TileAnimation getAnimation(int tileId){
        if (!animations.containsKey(tileId))
            return null;

        return animations.get(tileId);
    }

    public Collection<TileAnimation> getAnimations(){
        return animations.values();
    }

    public void setTileSize(String texture, Vector2i tileSize){
        this.tileSize.x = tileSize.x;
        this.tileSize.y = tileSize.y;

        this.texture = texture;

        // Unknown texture: the fallback one. The number of tiles is known once the texture is loaded (internLoad)
        textureData = resources().getResourceOrFallback(TextureData.class, texture);
        addDependency(textureData);
    }

    /**
     * The texture of the tiles and their size in pixels, from a texture data found by its reader (by path), a
     * dependency of the tile set.
     */
    @API(status = API.Status.EXPERIMENTAL)
    public void setTileSize(TextureData texture, Vector2i tileSize) {
        this.tileSize.set(tileSize);
        this.texture = texture.getDataName();
        textureData = texture;
        addDependency(texture);
    }

    /**
     * The number of tiles on each axis, for a tile set that is not a resource (written in a map): a tile set
     * loaded as a resource counts them from its texture.
     */
    @API(status = API.Status.EXPERIMENTAL)
    public void setTilesNumberAxis(int columns, int rows) {
        tileNumber.set(columns, rows);
    }

    public Vector2i tilesNumberAxis() {
        return new Vector2i(tileNumber);
    }

    public int getTotalNumberTile(){
        int total = tileNumber.x * tileNumber.y;
        if (useRotation)
            total *= 4;

        if (useFlip)
            total *= 4;

        return total;
    }

    public String texture(){ return texture; }

    // The texture data used (the fallback one for an unknown name), placed in the atlas of the maps
    TextureData textureData() { return textureData; }

    /**
     * Image pixels per world unit of the tiles: those of the texture ("pixelsPerUnit" of textures.json), 0 when it
     * does not declare them (the camera of the renderer decides) or without texture.
     */
    public float pixelsPerUnit() {
        return textureData == null ? 0f : textureData.getPixelsPerUnit();
    }

    public Vector2i tileSize() { return new Vector2i(tileSize); }

    public int getConvertedId(int id){
        if ((!useRotation && !useFlip) || id < 0)
            return id;

        if (useRotation && useFlip)
            return id / 16;

        return id / 4;
    }

    /**
     * Get the rotation information extracting via the id
     *
     * @param id id of the tile
     *
     * @return 0 : no rotation, 1 : 90° to the left, 2 : 180°, 3 90° to the right
     */
    public int getTileRotation(int id){
        if (!useRotation || id < 0)
            return 0;

        if (useFlip)
            return id % 16 % 4;

        return id % 4;
    }

    /**
     * Get the flip information extracting via the id
     *
     * @param id id of the tile
     *
     * @return 0 : no flip, 1 : 90° horizontal flip , 2 : 180° vertical flip, 3 90° both flips
     */
    public int getTileFlip(int id){
        if (!useFlip || id < 0)
            return 0;

        if (useRotation)
            return id % 16 / 4;

        return id % 4;
    }

    // flip * 4 + rotation of a tile id (0 without them): the orientation TileShape.oriented takes
    @API(status = API.Status.EXPERIMENTAL)
    public int getTileOrientation(int id) {
        return getTileFlip(id) * 4 + getTileRotation(id);
    }

    /**
     * The id of a tile with an orientation (flip * 4 + rotation) in this tile set, as the maps write it.
     * @throws IllegalArgumentException if the tile set does not use the rotation or the flip the orientation needs
     */
    @API(status = API.Status.EXPERIMENTAL)
    public int getOrientedId(int tileId, int orientation) {
        int flip = (orientation / 4) % 4, rotation = orientation % 4;
        if ((rotation != 0 && !useRotation) || (flip != 0 && !useFlip))
            throw new IllegalArgumentException("The tile set " + getDataName() + " does not use "
                    + (rotation != 0 && !useRotation ? "rotations" : "flips"));

        if (useRotation && useFlip)
            return tileId * 16 + flip * 4 + rotation;
        if (useRotation)
            return tileId * 4 + rotation;
        if (useFlip)
            return tileId * 4 + flip;
        return tileId;
    }

    // Whether the tile ids of the maps carry a rotation, a flip
    @API(status = API.Status.EXPERIMENTAL)
    public boolean usesRotation() {
        return useRotation;
    }

    @API(status = API.Status.EXPERIMENTAL)
    public boolean usesFlip() {
        return useFlip;
    }

    // Its image is placed in the atlas of the maps, which is what they draw
    @Override
    protected boolean drawsDependency(DataType dependency) {
        return dependency != textureData;
    }

    @Override
    protected boolean internLoad() {
        if (textureData == null || tileSize.x <= 0 || tileSize.y <= 0)
            return false;

        // A failed texture is replaced by the fallback: at least one tile, so the map can still be drawn
        TextureData usable = resources().usable(TextureData.class, textureData);
        tileNumber.x = Math.max(1, usable.getWidth() / tileSize.x);
        tileNumber.y = Math.max(1, usable.getHeight() / tileSize.y);
        return true;
    }


    // A tile set made by the code has no file to be read again from: it keeps what the code gave
    @Override
    protected void internCancelPreload() {
        if (validPath())
            internUnload();
    }

    @Override
    protected void internUnload() {
        useRotation = false;
        useFlip = false;
        animations.clear();
        properties = MapProperties.EMPTY;
        tileProperties.clear();
        tileShapes.clear();
        texture = "error";
        textureData = null;

        tileSize.set(0, 0);
        tileNumber.set(0, 0);
    }
}
