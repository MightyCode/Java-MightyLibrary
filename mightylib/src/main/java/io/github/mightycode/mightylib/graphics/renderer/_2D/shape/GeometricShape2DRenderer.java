package io.github.mightycode.mightylib.graphics.renderer._2D.shape;

import io.github.mightycode.mightylib.graphics.path.EFillRule;
import io.github.mightycode.mightylib.graphics.path.FillGeometry;
import io.github.mightycode.mightylib.graphics.path.PathTessellator;
import io.github.mightycode.mightylib.graphics.path.Polylines;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.BatchFormat;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.BatchFormats;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.ViewCullBounds;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.BatchGeometry2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.internal.PathStrokes;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.internal.ScreenPixels;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.internal.StrokeOutline;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.scenes.camera.Camera;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector2f;
import org.joml.Vector4f;

import java.util.List;

/*
 * Base of the vector shapes made of triangles (stroke2DV.glsl): polylines, arrows, polygons. The subclass builds its
 * fills and strokes in a StrokeMesh when they change. An opaque stroke is extruded by the vertex shader: a change of
 * its width (or of zoom for virtual pixels) costs no new geometry. A semi-transparent one (alpha of its color under 1)
 * is turned into a fill on the CPU (StrokeOutline), every stroke of the shape united in one area, so that it blends
 * once where it overlaps itself: its width (and in virtual pixels the size of a pixel) then builds the geometry again,
 * as does crossing alpha 1 (StrokeBuild). The stroke is always centered on the line. Dashes are cut on the CPU
 * (PathDasher): in virtual pixels, the geometry is built again when the size of a pixel changes.
 */
abstract class GeometricShape2DRenderer extends VectorShape2DRenderer {
    // Flattening tolerance of a stroke turned into a fill, per unit of its half width: the grid of its fill
    private static final float STROKE_FILL_TOLERANCE = 1e-3f;

    private final StrokeMesh strokeMesh;
    private final Vector4f bounds = new Vector4f();
    private EStrokeJoin join;
    private float miterLimit;
    // Lengths of the dashes in the unit of the stroke, null for a solid stroke
    private float[] dashes;
    private float dashOffset;
    // What the geometry depends on through the stroke: the values of the build in progress, then of the last one
    private final StrokeBuild strokeBuild = new StrokeBuild();
    private Polylines dashLine;
    private PathStrokes strokes;
    private StrokeGeometry.Builder lineStroke;
    private Matrix4f worldToClip;
    // The strokes turned into a fill: their outlines gathered during a build, then filled as one area
    private Polylines strokeArea;
    private PathTessellator strokeTessellator;
    private FillGeometry strokeFill;
    private StrokeGeometry.Builder strokeFringe;

    private boolean geometryDirty;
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
        float width = getStrokeWidth();
        float alpha = batchStroke().color().getA();
        EStrokeUnit unit = getStrokeUnit();
        boolean dashed = dashes != null;
        float pixel = StrokeBuild.NeedsPixel(width, alpha, unit, dashed) ? worldPerPixel() : 1f;
        boolean strokeOutdated = strokeBuild.update(width, alpha, unit, dashed, isAntialiasing(), pixel,
                ScreenPixels.PerVirtualPixel());
        if (geometryDirty || strokeOutdated || geometryOutdated()) {
            strokeMesh.clear();
            if (strokeBuild.asFill()) {
                if (strokeArea == null)
                    strokeArea = new Polylines();
                strokeArea.clear();
            }
            buildGeometry(strokeMesh, strokeBuild.withStroke());
            if (strokeBuild.asFill())
                fillStrokeArea();
            strokeBuild.built();
            strokeMesh.writeBounds(bounds);
            textureBounds(bounds);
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
        }

        if (strokeMesh.vertexCount() == 0)
            return;

        super.display();
    }

    // The box the texture follows (min x, min y, width, height): the box of the bases built, changed by a geometry that
    // holds a part of the shape only
    void textureBounds(Vector4f bounds) {
        // The bases of the whole shape: nothing to change
    }

    // How far the stroke goes from the line, in world units: half its width, times the miter limit for miter joins
    final float strokeReach() {
        float width = getStrokeWidth();
        if (!(width > 0f))
            return 0f;
        float miter = join == EStrokeJoin.MITER ? Math.max(1f, miterLimit) : 1f;
        float world = getStrokeUnit() == EStrokeUnit.VIRTUAL_PIXELS
                ? width * worldPerPixel() * ScreenPixels.PerVirtualPixel() : width;
        return 0.5f * world * miter;
    }

    /*
     * World units covered by a pixel of the viewport through the camera of this renderer, along the direction where a
     * pixel is the largest (shapeWorldPerPixel of the shaders); 1 without viewport.
     */
    final float worldPerPixel() {
        Camera camera = getReferenceCamera() != null ? getReferenceCamera() : Views.current().camera2D();
        if (worldToClip == null)
            worldToClip = new Matrix4f();
        return ScreenPixels.WorldPerPixel(camera, worldToClip);
    }

    /*
     * Adds the stroke of a line (joins and miter limit of the renderer), dashed when dashes are set: each dash then
     * has the start cap at both ends.
     */
    final void addLineStroke(StrokeMesh mesh, List<Vector2f> points, boolean closed, EStrokeCap startCap,
                             EStrokeCap endCap) {
        if (dashes == null && !strokeBuild.asFill()) {
            mesh.addStroke(Stroker.stroke(points, closed, join, startCap, endCap, miterLimit), StrokeMesh.STROKE_COLOR);
            return;
        }
        addLinesStroke(mesh, line(points, closed), startCap, endCap);
    }

    // The same for polylines (their smooth points keep a smooth join)
    final void addLinesStroke(StrokeMesh mesh, Polylines lines, EStrokeCap startCap, EStrokeCap endCap) {
        if (lineStroke == null) {
            lineStroke = new StrokeGeometry.Builder();
            strokes = new PathStrokes();
        }
        float[] lengths = null;
        float dashScale = strokeBuild.dashScale();
        if (dashes != null) {
            lengths = new float[dashes.length];
            for (int i = 0; i < dashes.length; ++i)
                lengths[i] = dashes[i] * dashScale;
        }
        if (strokeBuild.asFill()) {
            addToStrokeArea(mesh, lines, strokes.outlineStroke(lines, lengths, dashOffset * dashScale, join, startCap,
                    endCap, miterLimit, strokeBuild.halfWidth(), strokeBuild.flatInset(),
                    getClass().getSimpleName()));
            return;
        }
        lineStroke.clear();
        strokes.stroke(lines, lengths, dashOffset * dashScale, join, startCap, endCap, miterLimit,
                getClass().getSimpleName(), lineStroke);
        mesh.addStroke(lineStroke.build(), StrokeMesh.STROKE_COLOR);
    }

    // The stroke of a line never dashed (the wings of an arrow), with the joins and miter limit of the renderer
    final void addSolidLineStroke(StrokeMesh mesh, List<Vector2f> points, boolean closed, EStrokeCap cap) {
        if (!strokeBuild.asFill()) {
            mesh.addStroke(Stroker.stroke(points, closed, join, cap, miterLimit), StrokeMesh.STROKE_COLOR);
            return;
        }
        if (strokes == null) {
            lineStroke = new StrokeGeometry.Builder();
            strokes = new PathStrokes();
        }
        Polylines lines = line(points, closed);
        addToStrokeArea(mesh, lines, strokes.outlineStroke(lines, null, 0f, join, cap, cap, miterLimit,
                strokeBuild.halfWidth(), strokeBuild.flatInset(), getClass().getSimpleName()));
    }

    // True while building with the stroke turned into a fill (addStrokeArea then unites an area with it)
    final boolean strokeAsFill() {
        return strokeBuild.asFill();
    }

    /*
     * Adds the triangle (x, y pairs, either winding) to the area of the strokes turned into a fill, in the stroke
     * color: covered once with them (the filled head of an arrow). Its edges go strokeFlatInset in. Only while
     * strokeAsFill.
     */
    final void addStrokeArea(StrokeMesh mesh, float[] triangle) {
        StrokeOutline.AddPolygon(strokeArea, StrokeOutline.InsetTriangle(triangle, strokeBuild.flatInset()));
        for (int i = 0; i + 1 < triangle.length; i += 2)
            mesh.includeInBox(triangle[i], triangle[i + 1]);
    }

    // How far the flat ends of the strokes and the edges of addStrokeArea go in during this build, in world units
    final float strokeFlatInset() {
        return strokeBuild.flatInset();
    }

    // The points as one polyline (reused)
    private Polylines line(List<Vector2f> points, boolean closed) {
        if (dashLine == null)
            dashLine = new Polylines();
        dashLine.clear();
        dashLine.beginSubpath();
        for (Vector2f point : points)
            dashLine.addPoint(point.x, point.y, false);
        dashLine.endSubpath(closed);
        return dashLine;
    }

    // The outline of a stroke into the area; its line widens the box as the bases of an extruded stroke would
    private void addToStrokeArea(StrokeMesh mesh, Polylines lines, Polylines outline) {
        strokeArea.addAll(outline);
        for (int i = 0; i < lines.pointCount(); ++i)
            mesh.includeInBox(lines.x(i), lines.y(i));
    }

    // The area of the strokes filled as one, in the stroke color, with its fringe; left out of the box
    private void fillStrokeArea() {
        if (strokeTessellator == null) {
            strokeTessellator = new PathTessellator();
            strokeFill = new FillGeometry();
            strokeFringe = new StrokeGeometry.Builder();
        }
        strokeTessellator.fill(strokeArea, EFillRule.NON_ZERO, strokeBuild.halfWidth() * STROKE_FILL_TOLERANCE,
                getClass().getSimpleName(), strokeFill);
        if (strokeFill.isEmpty())
            return;
        strokeMesh.addFill(strokeFill.positions(), strokeFill.indices(), StrokeMesh.STROKE_COLOR, false);
        strokeFringe.clear();
        PathStrokes.FillOutline(strokeFill, strokeFringe);
        strokeMesh.addStrokeFillFringe(strokeFringe.build(), -1f, StrokeMesh.STROKE_COLOR);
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
     * line, the dash that reaches the start is joined to the first one. A dash of length 0 is a dot with round caps, a
     * square with square ones (nothing with flat ones). Lengths that sum to 0 draw the line solid.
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
