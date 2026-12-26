package io.github.mightycode.mightylib.graphics.renderer._2D.shape;

import io.github.mightycode.mightylib.graphics.renderer.IFlashable;
import io.github.mightycode.mightylib.graphics.renderer.ITintable;
import io.github.mightycode.mightylib.graphics.renderer.Material;
import io.github.mightycode.mightylib.graphics.renderer.RectangularFace;
import io.github.mightycode.mightylib.graphics.renderer.RendererUtils;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EFlip;
import io.github.mightycode.mightylib.utils.math.geometry.ERotation;
import org.joml.Vector2f;

/**
 * Draws a rectangle, colored or textured, of a size around a reference point: sprites, and the base of the other
 * rectangular renderers.
 */
public class RectangleRenderer extends Shape2DRenderer implements IFlashable, ITintable {
    private final RectangularFace face;

    public RectangleRenderer(String shaderName) {
        this(new Material(shaderName));
    }

    // A rectangle drawn with the material (shared with its other renderers)
    public RectangleRenderer(Material material) {
        super(material, true);

        face = new RectangularFace();
        setTexturePosition(RectangularFace.BasicTexturePosition());
    }

    @Override
    protected int[] getIndices(){
        return RectangularFace.IndicesForSquare();
    }

    @Override
    protected float[] calculatePosition(){
        return RendererUtils.calculatePositionForSquare(new Vector2f(1, 1), getReferencePoint());
    }

    @Override
    protected float[] calculateTexturePosition(){
        return face.textureCornerPosition(getTexturePosition());
    }

    public EFlip getTextureFlip() {
        return face.getFlip();
    }

    public RectangleRenderer setTextureFlip(EFlip textureFlip) {
        this.face.setFlip(textureFlip);

        return (RectangleRenderer) updateShapeTexture();
    }

    public ERotation getTextureRotation() {
        return face.getRotation();
    }

    public RectangleRenderer setTextureRotation(ERotation textureRotation) {
        this.face.setRotation(textureRotation);

        return (RectangleRenderer) updateShapeTexture();
    }

    /**
     * Multiplies the texture by this color (sRGB, copied; white: unchanged). Read by programs of texture (texture2D);
     * a rectangle of color ignores it: its color is setColorMode.
     */
    @Override
    public RectangleRenderer setTint(Color4f color) {
        setTintColor(color);
        return this;
    }

    /** See {@link #setTint}: not to be modified. */
    public Color4f getTint() {
        return tintColor();
    }

    /**
     * Mixes the texture towards this color, after the tint and before the light. Read by programs of texture
     * (texture2D); a rectangle of color ignores it.
     */
    @Override
    public void setFlash(Color4f color, float amount) {
        setFlashColor(color, amount);
    }

    @Override
    public void clearFlash() {
        clearFlashColor();
    }
}
