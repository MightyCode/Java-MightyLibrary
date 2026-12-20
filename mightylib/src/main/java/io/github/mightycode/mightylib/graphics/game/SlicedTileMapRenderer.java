package io.github.mightycode.mightylib.graphics.game;

import io.github.mightycode.mightylib.graphics.renderer._2D.light.ELightReception2D;
import io.github.mightycode.mightylib.physics.cutout.ECutoutSide;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapSlice;
import org.apiguardian.api.API;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Draws a tile map slice by slice (TileMap.slices()), one renderer per slice: the game draws the objects of an
 * object layer between the slice before it and the slice after it. A reload of the map that changes its number of
 * slices makes the renderers again at the next update, with the position and scale given here.
 */
@API(status = API.Status.EXPERIMENTAL)
public final class SlicedTileMapRenderer {
    private final String shader;
    private final boolean frequentlyUpdate;
    private final List<TileMapRenderer> renderers = new ArrayList<>();
    private final Vector3f position = new Vector3f();
    private final Vector3f scale = new Vector3f(1, 1, 1);
    private TileMap tileMap;
    // Reception of the 2D light of every slice, and those set for one slice (by index), kept when made again
    private ELightReception2D reception = ELightReception2D.INHERIT;
    private final Map<Integer, ELightReception2D> sliceReceptions = new HashMap<>();
    // Side of the cutout zones where every slice is seen (null: everywhere), and those set for one slice
    private ECutoutSide cutout;
    private final Map<Integer, ECutoutSide> sliceCutouts = new HashMap<>();
    private final Set<Integer> uncutSlices = new HashSet<>();

    /**
     * @param shader the shader of the tiles (EngineResources.TEXTURE_2D for instance)
     * @param frequentlyUpdate true if the tiles of the map change often (dynamic buffers)
     */
    public SlicedTileMapRenderer(String shader, boolean frequentlyUpdate) {
        this.shader = shader;
        this.frequentlyUpdate = frequentlyUpdate;
    }

    // Draws this map from now on (main thread): one renderer per slice
    public void setTileMap(TileMap tileMap) {
        this.tileMap = tileMap;
        build();
    }

    public TileMap getTileMap() {
        return tileMap;
    }

    private void build() {
        unload();
        renderers.clear();
        for (int slice = 0; slice < tileMap.slices().size(); ++slice) {
            TileMapRenderer renderer = TileMapRenderer.ofSlice(shader, frequentlyUpdate, slice);
            renderer.setTilemap(tileMap);
            renderer.setPosition(position);
            renderer.setScale(scale);
            renderer.setLightReception(sliceReceptions.getOrDefault(slice, reception));
            renderer.setCutout(cutoutOf(slice));
            renderers.add(renderer);
        }
    }

    // The position of the map for every slice, in units of the camera
    public void setPosition(Vector3f position) {
        this.position.set(position);
        for (TileMapRenderer renderer : renderers)
            renderer.setPosition(position);
    }

    /**
     * How every slice receives the 2D light of the view (Renderer.setLightReception): AMBIENT for a far background,
     * NONE for glowing tiles; the slices given their own keep it.
     */
    public void setLightReception(ELightReception2D reception) {
        this.reception = Objects.requireNonNull(reception, "reception");
        for (int slice = 0; slice < renderers.size(); ++slice)
            renderers.get(slice).setLightReception(sliceReceptions.getOrDefault(slice, reception));
    }

    /** How one slice receives the 2D light, kept when the renderers are made again; null: that of every slice. */
    public void setLightReception(int slice, ELightReception2D reception) {
        if (reception == null)
            sliceReceptions.remove(slice);
        else
            sliceReceptions.put(slice, reception);
        if (slice >= 0 && slice < renderers.size())
            renderers.get(slice).setLightReception(sliceReceptions.getOrDefault(slice, this.reception));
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

    // The scale of the map for every slice
    public void setScale(Vector3f scale) {
        this.scale.set(scale);
        for (TileMapRenderer renderer : renderers)
            renderer.setScale(scale);
    }

    // Updates each slice (changed tiles, animations); made again if a reload changed the number of slices
    public void update() {
        if (tileMap == null)
            return;
        if (tileMap.slices().size() != renderers.size() && tileMap.isLoaded()) {
            build();
            return;
        }
        for (TileMapRenderer renderer : renderers)
            renderer.update();
    }

    // The number of slices drawn
    public int sliceCount() {
        return renderers.size();
    }

    // Draws one slice, nothing for a slice the map does not have
    public void display(int slice) {
        if (slice >= 0 && slice < renderers.size())
            renderers.get(slice).display();
    }

    // Draws one slice of the map
    public void display(TileMapSlice slice) {
        display(slice.index());
    }

    // Draws every slice, the back ones first (nothing between them)
    public void display() {
        for (TileMapRenderer renderer : renderers)
            renderer.display();
    }

    // The renderer of a slice (its mesh, its reference), null for a slice the map does not have
    public TileMapRenderer getTileMapRenderer(int slice) {
        return slice >= 0 && slice < renderers.size() ? renderers.get(slice) : null;
    }

    // Frees the renderers (in the unload of the scene)
    public void unload() {
        for (TileMapRenderer renderer : renderers)
            renderer.unload();
    }
}
