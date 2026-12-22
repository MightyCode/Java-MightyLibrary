package io.github.mightycode.mightylib.graphics.gui;

import io.github.mightycode.mightylib.graphics.renderer.Material;
import io.github.mightycode.mightylib.graphics.renderer._2D.IRenderTextureBindable;
import io.github.mightycode.mightylib.graphics.renderer._2D.NineSlice;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.color.ColorList;

import java.util.Objects;

/**
 * A texture, or a region of it, drawn in the rectangle: stretched (the default), scaled uniformly and centered (an
 * icon), or in nine-slice (a background of any size, a pixel art frame). Multiplied by a tint per state: a state
 * without its own tint takes the NORMAL one (white by default), DISABLED the NORMAL one faded (half its alpha).
 */
public final class TextureDrawable implements IGUIDrawable {
    private final String textureName;
    private final StateColors tints = new StateColors(ColorList.White());

    // In pixels of the texture; no region: the whole texture
    private boolean hasRegion;
    private float regionX, regionY, regionWidth, regionHeight;
    private boolean sliced;
    private float sliceLeft, sliceTop, sliceRight, sliceBottom;
    private float cornerScale = 1f;
    private boolean uniform;

    // Created at the first draw, on the main thread
    private Material material;
    private final NineSlice slice = new NineSlice();

    /**
     * The texture of this name (textures.json), loaded by a batch of the scene; an unknown name or a texture not loaded
     * draws the fallback texture, with a WARNING.
     */
    public TextureDrawable(String textureName) {
        this.textureName = Objects.requireNonNull(textureName, "textureName");
    }

    public String textureName() {
        return textureName;
    }

    /** The tint of a state (copied), multiplied with the texture; null removes it, except for NORMAL. */
    public TextureDrawable setTint(EGUIState state, Color4f tint) {
        tints.set(state, tint);
        return this;
    }

    /** The tint drawn in this state, after the fallbacks (not to be changed). */
    public Color4f tint(EGUIState state) {
        return tints.get(state);
    }

    /** Draws only this region of the texture, in pixels from its top left corner (an image of an atlas). */
    public TextureDrawable setRegion(float x, float y, float width, float height) {
        if (width <= 0 || height <= 0)
            throw new IllegalArgumentException("A region of " + width + " x " + height + " pixels");

        hasRegion = true;
        regionX = x;
        regionY = y;
        regionWidth = width;
        regionHeight = height;
        return this;
    }

    /** Draws the whole texture again. */
    public TextureDrawable clearRegion() {
        hasRegion = false;
        return this;
    }

    /**
     * Draws in nine-slice: the margins of the corners in pixels of the region, drawn at their size times the corner
     * scale in units of the camera; the edges and the center stretched.
     */
    public TextureDrawable setNineSlice(float left, float top, float right, float bottom) {
        sliced = true;
        sliceLeft = Math.max(0, left);
        sliceTop = Math.max(0, top);
        sliceRight = Math.max(0, right);
        sliceBottom = Math.max(0, bottom);
        return this;
    }

    public TextureDrawable clearNineSlice() {
        sliced = false;
        return this;
    }

    public boolean isNineSlice() {
        return sliced;
    }

    /** Units of the camera of a pixel of the corners in nine-slice: 1 by default, 2 for pixel art drawn twice as big. */
    public TextureDrawable setCornerScale(float scale) {
        if (scale <= 0)
            throw new IllegalArgumentException("A corner scale of " + scale);

        cornerScale = scale;
        return this;
    }

    /** Scaled uniformly to fit the rectangle and centered (an icon) instead of stretched; not in nine-slice. */
    public TextureDrawable setUniform(boolean uniform) {
        this.uniform = uniform;
        return this;
    }

    public boolean isUniform() {
        return uniform;
    }

    @Override
    public void draw(Camera2D camera, float x, float y, float width, float height, EGUIState state) {
        if (material == null) {
            Resources resources = Views.engine().resources();
            // An unknown name has its own WARNING (its fallback texture)
            if (resources.isExistingResource(TextureData.class, textureName))
                DrawableFiles.WarnIfNotLoaded(resources.getResource(TextureData.class, textureName),
                        TextureDrawable.class);
            material = new Material(EngineResources.TEXTURE_2D).setMainTexture(textureName);
            material.retain();
        }

        IRenderTextureBindable texture = material.getMainTexture();
        if (texture == null || texture.getWidth() <= 0 || texture.getHeight() <= 0)
            return;

        layout(slice, x, y, width, height, texture.getWidth(), texture.getHeight());
        Views.current().batch2D().drawNineSlice(material, camera, slice, tints.get(state), 0, 0f);
    }

    // The parts drawn in the rectangle for a texture of this size in pixels
    void layout(NineSlice target, float x, float y, float width, float height, float textureWidth,
                float textureHeight) {
        float sourceX = hasRegion ? regionX : 0, sourceY = hasRegion ? regionY : 0;
        float sourceWidth = hasRegion ? regionWidth : textureWidth;
        float sourceHeight = hasRegion ? regionHeight : textureHeight;

        if (sliced) {
            target.destination(x, y, width, height)
                    .margins(sliceLeft * cornerScale, sliceTop * cornerScale, sliceRight * cornerScale,
                            sliceBottom * cornerScale)
                    .sourcePixels(textureWidth, textureHeight, sourceX, sourceY, sourceWidth, sourceHeight,
                            sliceLeft, sliceTop, sliceRight, sliceBottom);
            return;
        }

        target.margins(0, 0, 0, 0)
                .sourcePixels(textureWidth, textureHeight, sourceX, sourceY, sourceWidth, sourceHeight, 0, 0, 0, 0);
        if (!uniform) {
            target.destination(x, y, width, height);
            return;
        }

        float fit = Math.min(width / sourceWidth, height / sourceHeight);
        float drawnWidth = sourceWidth * fit, drawnHeight = sourceHeight * fit;
        target.destination(x + (width - drawnWidth) * 0.5f, y + (height - drawnHeight) * 0.5f, drawnWidth,
                drawnHeight);
    }

    @Override
    public void unload() {
        if (material != null) {
            material.release();
            material = null;
        }
    }
}
