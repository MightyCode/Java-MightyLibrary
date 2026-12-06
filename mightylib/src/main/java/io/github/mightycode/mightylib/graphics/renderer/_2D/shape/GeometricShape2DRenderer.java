package io.github.mightycode.mightylib.graphics.renderer._2D.shape;

import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.path.PathDasher;
import io.github.mightycode.mightylib.graphics.path.Polylines;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.BatchFormat;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.BatchFormats;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.ViewCullBounds;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.BatchGeometry2D;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.scenes.camera.Camera;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector2f;
import org.joml.Vector4f;

import java.util.List;

/*
 * Base of the vector shapes made of triangles (stroke2DV.glsl): polylines, arrows, polygons. The subclass builds its
 * fills and strokes in a StrokeMesh when they change; the vertex shader extrudes the strokes by their width, so a
 * change of width (or of zoom for screen pixels) costs no new geometry. The stroke is always centered on the line.
 * Dashes are cut on the CPU (PathDasher): in screen pixels, the geometry is built again when the size of a pixel
 * changes.
 */
abstract class GeometricShape2DRenderer extends VectorShape2DRenderer {
    private final StrokeMesh strokeMesh;
    private final Vector4f bounds = new Vector4f();
    private EStrokeJoin join;
    private float miterLimit;
    // Lengths of the dashes in the unit of the stroke, null for a solid stroke
    private float[] dashes;
    private float dashOffset;
    // World units per unit of the dashes for the geometry being built, and for the last one built (NaN: none)
    private float dashScale = 1f;
    private float builtDashScale = Float.NaN;
    private PathDasher dasher;
    private Polylines dashLine;
    private Polylines dashed;
    private StrokeGeometry.Builder lineStroke;
    private Matrix4f worldToClip;

    private boolean geometryDirty;
    private boolean builtWithStroke;
    // The bases and indices of the last geometry built, for the batch
    private float[] batchBases = new float[0];
    private int[] batchIndices = new int[0];
    // Box of the bases and longest extrusions of the last geometry built (view culling)
    private final float[] basesBox = new float[4];
    private final float[] longestExtrusions = new float[2];
    private boolean hasBasesBox;

    GeometricShape2DRenderer(String shaderName) {
        super(shaderName);

        strokeMesh = new StrokeMesh(getMesh());
        join = EStrokeJoin.MITER;
        miterLimit = Stroker.DEFAULT_MITER_LIMIT;
        geometryDirty = true;
    }

    // Builds again the geometry at the next display
    final void geometryChanged() {
        geometryDirty = true;
    }

    // Adds the fills and the strokes of the shape (withStroke: the stroke has a width)
    abstract void buildGeometry(StrokeMesh mesh, boolean withStroke);

    // True when what the geometry depends on changed since it was built (size, reference point)
    boolean geometryOutdated() {
        return false;
    }

    // Builds the geometry when it changed; draws nothing without triangles
    @Override
    public void display() {
        boolean withStroke = getStrokeWidth() > 0f;
        float scale = withStroke && dashes != null && getStrokeUnit() == EStrokeUnit.SCREEN_PIXELS
                ? worldPerPixel() : 1f;
        if (geometryDirty || withStroke != builtWithStroke || scale != builtDashScale || geometryOutdated()) {
            strokeMesh.clear();
            dashScale = scale;
            buildGeometry(strokeMesh, withStroke);
            builtDashScale = scale;
            strokeMesh.writeBounds(bounds);
            strokeMesh.upload(getMesh());
            batchBases = strokeMesh.bases();
            batchIndices = strokeMesh.indices();
            hasBasesBox = BatchGeometry2D.Box(batchBases, batchBases.length / 2, basesBox);
            ShapeCullBounds.LongestExtrusions(strokeMesh.uploadedExtrusions(), batchBases.length / 2,
                    longestExtrusions);
            updateShapeIndices();
            updateShapePosition();
            updateShapeTexture();
            geometryDirty = false;
            builtWithStroke = withStroke;
        }

        if (strokeMesh.vertexCount() == 0)
            return;

        super.display();
    }

    /*
     * World units covered by a pixel of the viewport through the camera of this renderer, along the direction where a
     * pixel is the largest (shapeWorldPerPixel of the shaders); 1 without viewport.
     */
    final float worldPerPixel() {
        GLContext context = GLContext.currentOrNull();
        if (context == null || context.viewportWidth() <= 0 || context.viewportHeight() <= 0)
            return 1f;
        Camera camera = getReferenceCamera() != null ? getReferenceCamera() : Views.current().camera2D();
        if (worldToClip == null)
            worldToClip = new Matrix4f();
        ((Matrix4f) camera.getProjection().getObject()).mul((Matrix4f) camera.getView().getObject(), worldToClip);
        float halfWidth = context.viewportWidth() * 0.5f, halfHeight = context.viewportHeight() * 0.5f;
        float xx = worldToClip.m00() * halfWidth, xy = worldToClip.m01() * halfHeight;
        float yx = worldToClip.m10() * halfWidth, yy = worldToClip.m11() * halfHeight;
        float a = xx * xx + xy * xy, b = xx * yx + xy * yy, c = yx * yx + yy * yy;
        float halfTrace = 0.5f * (a + c);
        float smallest = halfTrace - (float) Math.sqrt(Math.max(halfTrace * halfTrace - (a * c - b * b), 0f));
        float worldPerPixel = 1f / (float) Math.sqrt(Math.max(smallest, 1e-12f));
        return Float.isFinite(worldPerPixel) ? worldPerPixel : 1f;
    }

    /*
     * Adds the stroke of a line (joins and miter limit of the renderer), dashed when dashes are set: each dash then
     * has the start cap at both ends.
     */
    final void addLineStroke(StrokeMesh mesh, List<Vector2f> points, boolean closed, EStrokeCap startCap,
                             EStrokeCap endCap) {
        if (dashes == null) {
            mesh.addStroke(Stroker.stroke(points, closed, join, startCap, endCap, miterLimit), StrokeMesh.STROKE_COLOR);
            return;
        }
        if (dashLine == null)
            dashLine = new Polylines();
        dashLine.clear();
        dashLine.beginSubpath();
        for (Vector2f point : points)
            dashLine.addPoint(point.x, point.y, false);
        dashLine.endSubpath(closed);
        addLinesStroke(mesh, dashLine, startCap, endCap);
    }

    // The same for polylines (their smooth points keep a smooth join)
    final void addLinesStroke(StrokeMesh mesh, Polylines lines, EStrokeCap startCap, EStrokeCap endCap) {
        if (lineStroke == null)
            lineStroke = new StrokeGeometry.Builder();
        Polylines stroked = lines;
        EStrokeCap dashEndCap = endCap;
        if (dashes != null) {
            if (dasher == null) {
                dasher = new PathDasher();
                dashed = new Polylines();
            }
            float[] lengths = new float[dashes.length];
            for (int i = 0; i < dashes.length; ++i)
                lengths[i] = dashes[i] * dashScale;
            dasher.dash(lines, lengths, dashOffset * dashScale, getClass().getSimpleName(), dashed);
            stroked = dashed;
            dashEndCap = startCap;
        }
        lineStroke.clear();
        Stroker.stroke(stroked, join, startCap, dashEndCap, miterLimit, lineStroke);
        mesh.addStroke(lineStroke.build(), StrokeMesh.STROKE_COLOR);
    }

    @Override
    BatchFormat batchFormat() {
        return BatchFormats.STROKE;
    }

    // Its triangles (strokeVertex): the box of the bases widened by the longest extrusions
    @Override
    protected final boolean viewCullBounds(ViewCullBounds out) {
        return hasBasesBox && ShapeCullBounds.Stroke(out, basesBox, longestExtrusions[0], longestExtrusions[1],
                scale().x, scale().y, batchStroke(), isAntialiasing());
    }

    // Its vertices with the values of the shape on each, then its triangles
    @Override
    void writeBatchDraw(DrawBatch2D batch, int fill) {
        float[] extrusions = strokeMesh.uploadedExtrusions();
        float[] coverages = strokeMesh.uploadedCoverages();
        float[] paints = strokeMesh.uploadedPaints();
        Matrix4fc model = modelMatrix();
        Vector2f size = batchSize();
        Vector4f texture = batchTexturePosition();
        ShapeStroke stroke = batchStroke();
        int strokeColor = stroke.color().toIntRGBA();
        float width = stroke.width(), unit = stroke.unit().shaderValue(), antialiased = isAntialiasing() ? 1f : 0f;
        float textured = batchTextured() ? 1f : 0f;

        int count = batchBases.length / 2;
        for (int i = 0; i < count; ++i) {
            batch.put(batchBases[2 * i], batchBases[2 * i + 1]);
            batch.put(extrusions[4 * i], extrusions[4 * i + 1], extrusions[4 * i + 2], extrusions[4 * i + 3]);
            batch.put(coverages[4 * i], coverages[4 * i + 1], coverages[4 * i + 2], coverages[4 * i + 3]);
            batch.put(paints[2 * i], paints[2 * i + 1]);
            BatchGeometry2D.WriteModelRows(batch, model);
            batch.put(size.x, size.y);
            batch.putInt(fill);
            batch.putInt(strokeColor);
            batch.put(width, unit, antialiased, textured);
            batch.put(texture.x, texture.y, texture.z, texture.w);
            batch.put(bounds.x, bounds.y, bounds.z, bounds.w);
        }
        for (int index : batchIndices)
            batch.index(index);
    }

    @Override
    protected final int[] getIndices() {
        return strokeMesh.indices();
    }

    @Override
    protected final float[] calculatePosition() {
        return strokeMesh.bases();
    }

    // Not read by stroke2DV.glsl (the texture follows the bounding box), as long as the positions
    @Override
    protected final float[] calculateTexturePosition() {
        return new float[strokeMesh.vertexCount() * 2];
    }

    @Override
    protected final void writeShapeParameters(Vector4f first, Vector4f second) {
        first.set(bounds);
    }

    // MITER by default
    public final VectorShape2DRenderer setJoin(EStrokeJoin join) {
        if (join == null)
            throw new IllegalArgumentException("The join can't be null");
        this.join = join;
        geometryChanged();
        return this;
    }

    public final EStrokeJoin getJoin() {
        return join;
    }

    // Longest miter, in widths of the line, beyond which it becomes a bevel (4 by default, like SVG)
    public final VectorShape2DRenderer setMiterLimit(float miterLimit) {
        this.miterLimit = Math.max(miterLimit, 1f);
        geometryChanged();
        return this;
    }

    public final float getMiterLimit() {
        return miterLimit;
    }

    /**
     * Dashes the stroke: lengths alternating dash and gap, in the unit of the stroke (setStrokeUnit), an odd count
     * repeated once; no length for a solid stroke (the default). Each dash takes the caps of the line; on a closed
     * line, the dash that reaches the start is joined to the first one. Lengths that sum to 0 draw the line solid.
     *
     * @throws IllegalArgumentException for a negative or non-finite length
     */
    public final VectorShape2DRenderer setDashes(float... lengths) {
        if (lengths == null || lengths.length == 0) {
            dashes = null;
        } else {
            for (float length : lengths) {
                if (!(length >= 0f) || Float.isInfinite(length))
                    throw new IllegalArgumentException("A length of dash must be 0 or above and finite: " + length);
            }
            dashes = lengths.clone();
        }
        geometryChanged();
        return this;
    }

    /** A copy of the lengths of the dashes, empty for a solid stroke. */
    public final float[] getDashes() {
        return dashes == null ? new float[0] : dashes.clone();
    }

    /**
     * Where the pattern of the dashes starts along the line, in the unit of the stroke (0 by default): a growing offset
     * moves the dashes back along the line.
     *
     * @throws IllegalArgumentException for a non-finite offset
     */
    public final VectorShape2DRenderer setDashOffset(float offset) {
        if (!Float.isFinite(offset))
            throw new IllegalArgumentException("The offset of the dashes must be finite: " + offset);
        dashOffset = offset;
        if (dashes != null)
            geometryChanged();
        return this;
    }

    public final float getDashOffset() {
        return dashOffset;
    }
}
