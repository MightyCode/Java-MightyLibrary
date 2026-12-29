package io.github.mightycode.mightylib.graphics.game;

import io.github.mightycode.mightylib.graphics.renderer.MeshRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.ELightReception2D;
import io.github.mightycode.mightylib.physics.cutout.ECutoutSide;
import io.github.mightycode.mightylib.resources.map.ImageLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapInstance;
import io.github.mightycode.mightylib.resources.map.TileMapSlice;
import io.github.mightycode.mightylib.scenes.camera.Camera;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.apiguardian.api.API;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Draws a tile map slice by slice (TileMap.slices()), one renderer per slice: the game draws the objects of an
 * object layer between the slice before it and the slice after it. Each slice is drawn with its attributes, as in
 * the editor: opacity, tint, offset, parallax (from the camera of its renderer, read at each display) and light
 * reception; the slice of an image layer draws its image, repeated over the view. A reload of the map takes its new
 * slices and attributes at an update, with what is set here.
 */
@API(status = API.Status.EXPERIMENTAL)
public final class SlicedTileMapRenderer {
    private final String shader;
    private final boolean frequentlyUpdate;
    // A TileMapRenderer or, for an image layer, an ImageLayerRenderer
    private final List<MeshRenderer> renderers = new ArrayList<>();
    // The slices the renderers draw, and the version of the map they come from: those of the map once it is reloaded
    // and its new atlas shown
    private List<TileMapSlice> slices = Collections.emptyList();
    private int builtVersion;
    private final Vector3f position = new Vector3f();
    private final Vector3f scale = new Vector3f(1, 1, 1);
    // The map in play, its tiles, and its map
    private TileMapInstance tiles;
    private TileMap tileMap;
    // Reception of the 2D light of every slice, and those set for one slice (by index), kept when made again
    private ELightReception2D reception = ELightReception2D.INHERIT;
    private final Map<Integer, ELightReception2D> sliceReceptions = new HashMap<>();
    // Side of the cutout zones where every slice is seen (null: everywhere), and those set for one slice
    private ECutoutSide cutout;
    private final Map<Integer, ECutoutSide> sliceCutouts = new HashMap<>();
    private final Set<Integer> uncutSlices = new HashSet<>();
    // Opacity and tint set for one slice, multiplied with those of the map
    private final Map<Integer, Float> sliceOpacities = new HashMap<>();
    private final Map<Integer, Color4f> sliceTints = new HashMap<>();
    // The camera given to every slice (null: the one of the view), and the order of one slice in a sorted view
    private Camera referenceCamera;
    private final Map<Integer, Integer> sliceLayers = new HashMap<>();
    private final Map<Integer, Float> sliceSortDepths = new HashMap<>();
    // Reused by applyColor, then by each display
    private final Color4f color = new Color4f();
    private final SlicePlacement placement = new SlicePlacement();
    private final Vector3f placed = new Vector3f();

    /**
     * @param shader the shader of the tiles (EngineResources.TEXTURE_2D for instance)
     * @param frequentlyUpdate true if the tiles of the map change often (dynamic buffers)
     */
    public SlicedTileMapRenderer(String shader, boolean frequentlyUpdate) {
        this.shader = shader;
        this.frequentlyUpdate = frequentlyUpdate;
    }

    // Draws this map from now on (main thread): one renderer per slice
    public void setTileMap(TileMapInstance tiles) {
        build(tiles);
    }

    public TileMapInstance getTileMap() {
        return tiles;
    }

    // All or nothing: when a renderer cannot be made (a view without camera), the previous ones stay
    private void build(TileMapInstance newTiles) {
        TileMap map = newTiles.map();
        List<TileMapSlice> newSlices = map.slices();
        List<MeshRenderer> made = new ArrayList<>(newSlices.size());
        try {
            for (int slice = 0; slice < newSlices.size(); ++slice)
                addRenderer(made, newTiles, slice, newSlices.get(slice).imageLayer());
        } catch (RuntimeException | Error e) {
            for (MeshRenderer renderer : made)
                renderer.unload();
            throw e;
        }

        // Freed once the new ones hold the texture of the atlas: it would be sent again, black meanwhile
        List<MeshRenderer> previous = new ArrayList<>(renderers);
        renderers.clear();
        renderers.addAll(made);
        tiles = newTiles;
        tileMap = map;
        slices = newSlices;
        builtVersion = map.getVersion();
        placement.follow(map);
        for (int slice = 0; slice < renderers.size(); ++slice) {
            MeshRenderer renderer = renderers.get(slice);
            renderer.setPosition(position);
            renderer.setScale(scale);
            renderer.setCutout(cutoutOf(slice));
            renderer.setLayer(sliceLayers.getOrDefault(slice, 0));
            renderer.setSortDepth(sliceSortDepths.getOrDefault(slice, 0f));
            applyAttributes(slice);
        }
        for (MeshRenderer renderer : previous)
            renderer.unload();
    }

    // Added before it takes the map: freed with the others if that fails
    private void addRenderer(List<MeshRenderer> made, TileMapInstance map, int slice, ImageLayer image) {
        if (image != null) {
            ImageLayerRenderer renderer = new ImageLayerRenderer(shader);
            made.add(renderer);
            renderer.setReferenceCamera(referenceCamera);
            renderer.setLayer(map.map(), image);
        } else {
            TileMapRenderer renderer = TileMapRenderer.ofSlice(shader, frequentlyUpdate, slice);
            made.add(renderer);
            renderer.setReferenceCamera(referenceCamera);
            renderer.setTilemap(map);
        }
    }

    // As many slices, each of the same kind (tiles or image) as its renderer
    private boolean matchesRenderers(List<TileMapSlice> newer) {
        if (newer.size() != renderers.size())
            return false;
        for (int slice = 0; slice < newer.size(); ++slice) {
            if ((newer.get(slice).imageLayer() == null) == (renderers.get(slice) instanceof ImageLayerRenderer))
                return false;
        }
        return true;
    }

    // The attributes of a slice that its renderer keeps (its place is computed at each display)
    private void applyAttributes(int slice) {
        renderers.get(slice).setLightReception(receptionOf(slice));
        applyColor(slice);
    }

    // The tint and the opacity of the map multiplied by those of the game
    private void applyColor(int slice) {
        TileMapSlice drawn = slices.get(slice);
        int argb = drawn.tintArgb();
        color.set(((argb >> 16) & 0xFF) / 255f, ((argb >> 8) & 0xFF) / 255f, (argb & 0xFF) / 255f,
                (argb >>> 24) / 255f * drawn.opacity() * sliceOpacities.getOrDefault(slice, 1f));
        Color4f tint = sliceTints.get(slice);
        if (tint != null)
            color.mul(tint);
        MeshRenderer renderer = renderers.get(slice);
        if (renderer instanceof ImageLayerRenderer)
            ((ImageLayerRenderer) renderer).setSliceColor(color);
        else
            ((TileMapRenderer) renderer).setSliceColor(color);
    }

    // What the game set for the slice, else what the map says, else what the game set for every slice
    private ELightReception2D receptionOf(int slice) {
        ELightReception2D own = sliceReceptions.get(slice);
        if (own == null)
            own = slices.get(slice).lightReception();
        return own != null ? own : reception;
    }

    /**
     * The camera every slice is drawn with, instead of the one of the view: its parallax and its repeated images follow
     * it. Kept when the renderers are made again.
     */
    public void setReferenceCamera(Camera camera) {
        referenceCamera = Objects.requireNonNull(camera, "camera");
        for (MeshRenderer renderer : renderers)
            renderer.setReferenceCamera(camera);
    }

    /** The layer of one slice in a sorted view (Renderer.setLayer), 0 by default; kept like its opacity. */
    public void setLayer(int slice, int layer) {
        sliceLayers.put(slice, layer);
        if (slice >= 0 && slice < renderers.size())
            renderers.get(slice).setLayer(layer);
    }

    /** The depth of one slice in a sorted view (Renderer.setSortDepth), 0 by default; kept like its opacity. */
    public void setSortDepth(int slice, float sortDepth) {
        sliceSortDepths.put(slice, sortDepth);
        if (slice >= 0 && slice < renderers.size())
            renderers.get(slice).setSortDepth(sortDepth);
    }

    // The position of the map for every slice, in units of the camera
    public void setPosition(Vector3f position) {
        this.position.set(position);
        for (MeshRenderer renderer : renderers)
            renderer.setPosition(position);
    }

    /**
     * How every slice receives the 2D light of the view (Renderer.setLightReception): AMBIENT for a far background,
     * NONE for glowing tiles; the slices given their own, here or by the map (MapLayer.LIGHT_RECEPTION_PROPERTY),
     * keep it.
     */
    public void setLightReception(ELightReception2D reception) {
        this.reception = Objects.requireNonNull(reception, "reception");
        for (int slice = 0; slice < renderers.size(); ++slice)
            renderers.get(slice).setLightReception(receptionOf(slice));
    }

    /**
     * How one slice receives the 2D light, whatever the map says, kept when the renderers are made again; null: what
     * the map says for it, else that of every slice.
     */
    public void setLightReception(int slice, ELightReception2D reception) {
        if (reception == null)
            sliceReceptions.remove(slice);
        else
            sliceReceptions.put(slice, reception);
        if (slice >= 0 && slice < renderers.size())
            renderers.get(slice).setLightReception(receptionOf(slice));
    }

    /**
     * Where every slice is seen against the zones of the cutout image of the view (Material.setCutout): OUTSIDE only
     * outside them, INSIDE only inside them, null (the default) everywhere; the slices given their own keep it.
     */
    public void setCutout(ECutoutSide side) {
        cutout = side;
        for (int slice = 0; slice < renderers.size(); ++slice)
            renderers.get(slice).setCutout(cutoutOf(slice));
    }

    /** Where one slice is seen against the cutout zones (null: everywhere), kept when the renderers are made again. */
    public void setCutout(int slice, ECutoutSide side) {
        if (side == null) {
            sliceCutouts.remove(slice);
            uncutSlices.add(slice);
        } else {
            uncutSlices.remove(slice);
            sliceCutouts.put(slice, side);
        }
        if (slice >= 0 && slice < renderers.size())
            renderers.get(slice).setCutout(cutoutOf(slice));
    }

    /** The slice takes again the side of every slice. */
    public void resetCutout(int slice) {
        sliceCutouts.remove(slice);
        uncutSlices.remove(slice);
        if (slice >= 0 && slice < renderers.size())
            renderers.get(slice).setCutout(cutoutOf(slice));
    }

    private ECutoutSide cutoutOf(int slice) {
        if (uncutSlices.contains(slice))
            return null;
        return sliceCutouts.getOrDefault(slice, cutout);
    }

    /**
     * The opacity of one slice, from 0 to 1 (clamped), multiplied by the one of the map: a front layer that fades when
     * the player is behind it. 1 by default; kept when the renderers are made again. Applied to each of its layers.
     */
    public void setOpacity(int slice, float opacity) {
        if (Float.isNaN(opacity))
            throw new IllegalArgumentException("The opacity of the slice " + slice + " is not a number");
        float clamped = Math.max(0f, Math.min(1f, opacity));
        // Often given at each tick: nothing done (nor allocated) for the same one
        if (sliceOpacities.getOrDefault(slice, 1f) == clamped)
            return;
        sliceOpacities.put(slice, clamped);
        if (slice >= 0 && slice < renderers.size())
            applyColor(slice);
    }

    /**
     * The tint of one slice (sRGB, copied), multiplied by the one of the map; null or white (the default) leaves the
     * one of the map. Kept when the renderers are made again.
     */
    public void setTint(int slice, Color4f tint) {
        if (tint == null)
            sliceTints.remove(slice);
        else
            sliceTints.put(slice, tint.copy());
        if (slice >= 0 && slice < renderers.size())
            applyColor(slice);
    }

    // The scale of the map for every slice
    public void setScale(Vector3f scale) {
        this.scale.set(scale);
        for (MeshRenderer renderer : renderers)
            renderer.setScale(scale);
    }

    // Updates each slice (changed tiles, animations); takes the slices and the attributes of a map reloaded
    public void update() {
        if (tileMap == null)
            return;
        if (tileMap.getVersion() != builtVersion && tileMap.isLoaded() && !isWaitingForAtlas()) {
            if (!matchesRenderers(tileMap.slices())) {
                build(tiles);
                return;
            }
            slices = tileMap.slices();
            builtVersion = tileMap.getVersion();
            placement.follow(tileMap);
            for (int slice = 0; slice < renderers.size(); ++slice) {
                // A slice that has no offset any more is not placed at each display
                MeshRenderer renderer = renderers.get(slice);
                renderer.setPosition(position);
                if (renderer instanceof ImageLayerRenderer)
                    ((ImageLayerRenderer) renderer).setLayer(tileMap, slices.get(slice).imageLayer());
                applyAttributes(slice);
            }
        }
        for (MeshRenderer renderer : renderers) {
            if (renderer instanceof TileMapRenderer)
                ((TileMapRenderer) renderer).update();
        }
    }

    // The tiles of the map reloaded are drawn once the texture of its atlas shows them: the previous ones until then
    private boolean isWaitingForAtlas() {
        for (MeshRenderer renderer : renderers) {
            if (renderer instanceof TileMapRenderer)
                return ((TileMapRenderer) renderer).isWaitingForAtlas();
        }
        return false;
    }

    // The number of slices drawn
    public int sliceCount() {
        return renderers.size();
    }

    /**
     * The slice drawn at this index, null for a slice not drawn: the one of the map, or of its previous version while
     * a reloaded map is not drawn yet.
     */
    public TileMapSlice getSlice(int slice) {
        return slice >= 0 && slice < slices.size() ? slices.get(slice) : null;
    }

    // Draws one slice, nothing for a slice the map does not have
    public void display(int slice) {
        if (slice < 0 || slice >= renderers.size())
            return;

        MeshRenderer renderer = renderers.get(slice);
        TileMapSlice drawn = slices.get(slice);
        boolean image = renderer instanceof ImageLayerRenderer;
        if (image || drawn.isShifted()) {
            // A reloaded map is followed once its slices are drawn: the previous ones keep the origin they had
            if (tileMap.getVersion() == builtVersion)
                placement.follow(tileMap);
            // From the camera of this display: the same map in two views has two shifts
            renderer.setPosition(placement.place(drawn, renderer.getCamera(), position, scale, placed));
        }
        if (image)
            ((ImageLayerRenderer) renderer).displayCopies(placed, scale, placement.pixelsPerUnit());
        else
            renderer.display();
    }

    // Draws one slice of the map
    public void display(TileMapSlice slice) {
        display(slice.index());
    }

    // Draws every slice, the back ones first (nothing between them)
    public void display() {
        for (int slice = 0; slice < renderers.size(); ++slice)
            display(slice);
    }

    // The renderer of a slice of tiles (its mesh, its reference), null for a slice the map does not have or an image.
    // What is set on it alone is lost when the renderers are made again: prefer the settings of this class
    public TileMapRenderer getTileMapRenderer(int slice) {
        MeshRenderer renderer = slice >= 0 && slice < renderers.size() ? renderers.get(slice) : null;
        return renderer instanceof TileMapRenderer ? (TileMapRenderer) renderer : null;
    }

    // Frees the renderers (in the unload of the scene)
    public void unload() {
        for (MeshRenderer renderer : renderers)
            renderer.unload();
    }
}
