package io.github.mightycode.mightylib.graphics.game;

import io.github.mightycode.mightylib.graphics.renderer.MeshRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.IRenderTextureBindable;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.BatchGeometry2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.internal.ImageCopies;
import io.github.mightycode.mightylib.graphics.shader.ShaderUniforms;
import io.github.mightycode.mightylib.resources.map.ImageLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/*
 * Draws the image of an image layer, a quad for each copy in view (ImageCopies; SlicedTileMapRenderer places it like a
 * slice of tiles). The model is moved to the first copy drawn, so that the mesh changes only with the number of copies
 * and its coordinates stay small however far the camera is.
 */
final class ImageLayerRenderer extends MeshRenderer {
    private final ImageCopies copies = new ImageCopies();
    private TileMap map;
    private ImageLayer layer;
    private boolean limitReported;

    // Reused by each display
    private final Vector3f firstCopy = new Vector3f();

    ImageLayerRenderer(String shaderName) {
        super(shaderName, true);
        copies.prepare(getMesh());
    }

    // The image of this layer from now on
    void setLayer(TileMap map, ImageLayer layer) {
        boolean sameImage = this.layer != null
                && this.layer.image().getDataName().equals(layer.image().getDataName());
        this.map = map;
        this.layer = layer;
        if (!sameImage)
            setMainTextureChannel(layer.image().getDataName());
    }

    // The color the image is multiplied by (sRGB, copied): the tint and the opacity of its slice
    void setSliceColor(Color4f color) {
        setTintColor(color);
    }

    /**
     * Draws the copies in view, the left top corner of the image itself (the copy 0) at this position.
     * @param scale of the map, already given to setScale
     * @param pixelsPerUnit pixels of the map per unit: a pixel of the image is one of them
     */
    void displayCopies(Vector3f position, Vector3fc scale, float pixelsPerUnit) {
        IRenderTextureBindable image = getMainTexture();
        float width = image.getWidth(), height = image.getHeight();
        if (width <= 0 || height <= 0)
            return;

        float unit = 1f / pixelsPerUnit;
        setModelUnit(unit);
        setPosition(position);
        copies.setSize(width, height);
        if (!copies.find(getShaderValue(ShaderUniforms.PROJECTION), getShaderValue(ShaderUniforms.VIEW), modelMatrix(),
                0, 0, layer.repeatsX(), layer.repeatsY()))
            return;
        limitCopies();
        copies.startAtFirst();

        firstCopy.set((float) (position.x + (double) copies.firstColumn() * width * unit * scale.x()),
                (float) (position.y + (double) copies.firstRow() * height * unit * scale.y()), position.z);
        setPosition(firstCopy);
        display();
    }

    private void limitCopies() {
        long found = copies.count();
        if (!copies.limit() || limitReported)
            return;

        limitReported = true;
        Logger.Warn(Logger.CATEGORY_RESOURCES, "Map " + map.getDataName() + ": the image layer " + layer.id() + " "
                + layer.name() + " is repeated " + found + " times in the view, " + ImageCopies.MAX_COPIES
                + " at most are drawn: a larger image is needed");
    }

    @Override
    protected boolean submitToBatch(DrawBatch2D batch) {
        if (!BatchGeometry2D.CanBatch(isDepthTest(), getMesh().getDrawMode()))
            return false;
        int place = batchPlace(batch);
        if (place < 0 || !BatchGeometry2D.TakesTriangles(batch, place))
            return false;

        int state = batchState(place);
        int color = batchColor();
        batch.beginDraw(state, getLayer(), getSortDepth());
        copies.write(batch, modelMatrix(), color);
        batch.endDraw();
        return true;
    }

    // Drawn alone: the mesh holds the copies
    @Override
    public void draw() {
        copies.sendTo(getMesh());
        super.draw();
    }
}
