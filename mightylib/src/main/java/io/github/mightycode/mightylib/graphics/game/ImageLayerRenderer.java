package io.github.mightycode.mightylib.graphics.game;

import io.github.mightycode.mightylib.graphics.renderer.Mesh;
import io.github.mightycode.mightylib.graphics.renderer.MeshRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.IRenderTextureBindable;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.BatchGeometry2D;
import io.github.mightycode.mightylib.graphics.shader.ShaderUniforms;
import io.github.mightycode.mightylib.graphics.shader.ShaderValue;
import io.github.mightycode.mightylib.resources.map.ImageLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.joml.Vector4f;

/*
 * Draws the image of an image layer, a quad for each copy in view (SlicedTileMapRenderer places it like a slice of
 * tiles). Not GL_REPEAT: the parameters of a texture are shared with its other renderers. The model is moved to the
 * first copy drawn, so that the mesh changes only with the number of copies and its coordinates stay small however far
 * the camera is.
 */
final class ImageLayerRenderer extends MeshRenderer {
    // More copies than this are not drawn (a tiny image zoomed out), reported once
    static final int MAX_COPIES = 1 << 16;

    private static final int VERTICES = 4;
    private static final int[] QUAD_INDICES = {0, 1, 2, 2, 0, 3};

    private final int positionIndex, textureIndex, regionIndex;
    private TileMap map;
    private ImageLayer layer;
    private boolean limitReported;

    // What the mesh was built for
    private int builtColumns = -1, builtRows = -1;
    private float builtWidth, builtHeight;
    // The copies of the draw being written
    private int columns, rows;
    private float width, height;

    // Reused by each display
    private final Matrix4f clip = new Matrix4f();
    private final Vector4f viewBox = new Vector4f();
    private final int[] visible = new int[4];
    private final Vector3f firstCopy = new Vector3f();

    ImageLayerRenderer(String shaderName) {
        super(shaderName, true);
        getMesh().setEboStorage(Mesh.DYNAMIC_STORE);
        getMesh().setEbo(new int[0]);
        positionIndex = getMesh().addVboFloat(new float[0], 2, Mesh.DYNAMIC_STORE);
        textureIndex = getMesh().addVboFloat(new float[0], 2, Mesh.DYNAMIC_STORE);
        regionIndex = getMesh().addVboFloat(Mesh.COMMON_TEXTURE_REGION_CHANNEL, new float[0], 4, Mesh.DYNAMIC_STORE);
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
        width = image.getWidth();
        height = image.getHeight();
        if (width <= 0 || height <= 0)
            return;

        float unit = 1f / pixelsPerUnit;
        setModelUnit(unit);
        setPosition(position);
        findCopies();
        columns = visible[1] - visible[0] + 1;
        rows = visible[3] - visible[2] + 1;
        if (columns <= 0 || rows <= 0)
            return;
        limitCopies();

        firstCopy.set((float) (position.x + (double) visible[0] * width * unit * scale.x()),
                (float) (position.y + (double) visible[2] * height * unit * scale.y()), position.z);
        setPosition(firstCopy);
        display();
    }

    // The columns (visible 0, 1) and rows (2, 3) of copies in the view of the camera, the image alone without 2D view
    private void findCopies() {
        ShaderValue projection = getShaderValue(ShaderUniforms.PROJECTION);
        ShaderValue view = getShaderValue(ShaderUniforms.VIEW);
        boolean known = projection != null && view != null && projection.getObject() instanceof Matrix4f
                && view.getObject() instanceof Matrix4f;
        if (known) {
            clip.set((Matrix4f) projection.getObject()).mul((Matrix4f) view.getObject()).mul(modelMatrix());
            known = TileVisibility.LocalBox(clip, viewBox);
        }

        if (!known) {
            visible[0] = visible[1] = visible[2] = visible[3] = 0;
            return;
        }
        Copies(viewBox.x, viewBox.z, width, layer.repeatsX(), visible, 0);
        Copies(viewBox.y, viewBox.w, height, layer.repeatsY(), visible, 2);
    }

    /**
     * The copies of an image that overlap a segment [min, max]: the copy i spans [i * size, (i + 1) * size], the image
     * itself being the copy 0, the only one without repetition; a copy that only touches it is not. Written as first,
     * last at out[at], out[at + 1]; last &lt; first when none.
     */
    static void Copies(double min, double max, double size, boolean repeated, int[] out, int at) {
        double first = Math.floor(min / size), last = Math.ceil(max / size) - 1;
        if (!repeated) {
            boolean seen = first <= 0 && last >= 0;
            out[at] = 0;
            out[at + 1] = seen ? 0 : -1;
            return;
        }
        out[at] = (int) first;
        out[at + 1] = (int) last;
    }

    private void limitCopies() {
        if ((long) columns * rows <= MAX_COPIES)
            return;

        if (!limitReported) {
            limitReported = true;
            Logger.Warn(Logger.CATEGORY_RESOURCES, "Map " + map.getDataName() + ": the image layer " + layer.id() + " "
                    + layer.name() + " is repeated " + (long) columns * rows + " times in the view, " + MAX_COPIES
                    + " at most are drawn: a larger image is needed");
        }
        columns = Math.min(columns, MAX_COPIES);
        rows = Math.min(rows, MAX_COPIES / columns);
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
        batch.textureRegion(0, 1, 0, 1);
        int written = 0;
        for (int row = 0; row < rows; ++row) {
            for (int column = 0; column < columns; ++column) {
                for (int corner = 0; corner < VERTICES; ++corner) {
                    float x = (column + CornerX(corner)) * width, y = (row + CornerY(corner)) * height;
                    batch.vertex(BatchGeometry2D.TransformX(modelMatrix(), x, y),
                            BatchGeometry2D.TransformY(modelMatrix(), x, y), CornerX(corner), CornerY(corner), color);
                }
                for (int index : QUAD_INDICES)
                    batch.index(written + index);
                written += VERTICES;
            }
        }
        batch.endDraw();
        return true;
    }

    // Corners in the order of the tiles: left top, left bottom, right bottom, right top
    private static int CornerX(int corner) {
        return corner < 2 ? 0 : 1;
    }

    private static int CornerY(int corner) {
        return corner == 1 || corner == 2 ? 1 : 0;
    }

    // Drawn alone: the mesh holds the copies
    @Override
    public void draw() {
        if (columns != builtColumns || rows != builtRows || width != builtWidth || height != builtHeight)
            buildMesh();
        super.draw();
    }

    private void buildMesh() {
        int copies = columns * rows;
        float[] positions = new float[copies * VERTICES * 2];
        float[] textures = new float[copies * VERTICES * 2];
        float[] regions = new float[copies * VERTICES * 4];
        int[] indices = new int[copies * QUAD_INDICES.length];
        for (int copy = 0; copy < copies; ++copy) {
            for (int corner = 0; corner < VERTICES; ++corner) {
                int vertex = copy * VERTICES + corner;
                positions[2 * vertex] = (copy % columns + CornerX(corner)) * width;
                positions[2 * vertex + 1] = (copy / columns + CornerY(corner)) * height;
                textures[2 * vertex] = CornerX(corner);
                textures[2 * vertex + 1] = CornerY(corner);
                // The whole image: left, right, top, bottom
                regions[4 * vertex + 1] = 1;
                regions[4 * vertex + 3] = 1;
            }
            for (int index = 0; index < QUAD_INDICES.length; ++index)
                indices[copy * QUAD_INDICES.length + index] = copy * VERTICES + QUAD_INDICES[index];
        }
        getMesh().setEbo(indices);
        getMesh().updateVbo(positions, positionIndex);
        getMesh().updateVbo(textures, textureIndex);
        getMesh().updateVbo(regions, regionIndex);
        builtColumns = columns;
        builtRows = rows;
        builtWidth = width;
        builtHeight = height;
    }
}
