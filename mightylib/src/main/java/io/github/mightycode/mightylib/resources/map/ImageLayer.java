package io.github.mightycode.mightylib.resources.map;

import io.github.mightycode.mightylib.resources.texture.TextureData;
import org.apiguardian.api.API;

import java.util.Objects;

import static org.apiguardian.api.API.Status.EXPERIMENTAL;

/**
 * A layer of a tile map made of one image, its left top corner on the one of the map (moved by its offset and its
 * parallax), repeated or not along each axis: a sky, a background. Drawn as a slice of the map
 * ({@link TileMapSlice#imageLayer()}); a pixel of the image is a pixel of the map.
 */
@API(status = EXPERIMENTAL)
public final class ImageLayer extends MapLayer {
    private final TextureData image;
    private final boolean repeatX, repeatY;

    /** @param image a dependency of the map when the layer is visible (TileMap.addDependency) */
    public ImageLayer(Attributes attributes, TextureData image, boolean repeatX, boolean repeatY) {
        super(attributes);
        this.image = Objects.requireNonNull(image, "image");
        this.repeatX = repeatX;
        this.repeatY = repeatY;
    }

    // Not loaded by the map when the layer is invisible
    public TextureData image() {
        return image;
    }

    // Repeated without end along the width
    public boolean repeatsX() {
        return repeatX;
    }

    // Repeated without end along the height
    public boolean repeatsY() {
        return repeatY;
    }
}
