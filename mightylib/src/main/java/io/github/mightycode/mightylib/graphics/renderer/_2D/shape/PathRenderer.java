package io.github.mightycode.mightylib.graphics.renderer._2D.shape;

import io.github.mightycode.mightylib.graphics.path.EFillRule;
import io.github.mightycode.mightylib.graphics.path.FillGeometry;
import io.github.mightycode.mightylib.graphics.path.PathDetail;
import io.github.mightycode.mightylib.graphics.path.VectorPath;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.internal.PathStrokes;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.scenes.camera.Camera;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector4f;

/**
 * A vector path (lines, curves, arcs, several subpaths, holes, crossings) filling the size of the shape: the box of
 * the path stretched onto it, the default size being the size of the box. Filled under its fill rule (NON_ZERO by
 * default) with the color or the texture over the box, smooth edges, a stroke centered on the path (width, unit,
 * joins, caps, dashes as for the other shapes; open subpaths are filled as if closed, stroked open). Reference point:
 * a point of the box (0..1), at the center by default.
 * <p>
 * The curves are flattened at the level of detail of the size of the path on screen ({@link PathDetail}): when it
 * changes by a factor of 2, through the zoom or the size, the geometry is built again on the main thread. Zoomed deep
 * into the path, only the part around the view is built (its curves out of it replaced by their chords), again when
 * the view moves by about its size; beyond the finest level the {@code float} coordinates hold, that level is drawn
 * larger.
 */
public final class PathRenderer extends GeometricShape2DRenderer {
    private final PathShape shape = new PathShape();
    private EStrokeCap cap = EStrokeCap.BUTT;
    private StrokeGeometry.Builder fringe;
    private final Matrix4f frameToClip = new Matrix4f();

    public PathRenderer(VectorPath path) {
        this(EngineResources.STROKE_2D, path);
    }

    // A shader of the project, with the attributes and parameters of stroke2DV.glsl
    public PathRenderer(String shaderName, VectorPath path) {
        super(shaderName);
        shape.setPath(path);
        setReferenceDirection(EDirection.None);
        setSizePix(shape.boxWidth(), shape.boxHeight());
    }

    /** Replaces the path; the size is kept (the new box is stretched onto it). */
    public PathRenderer setPath(VectorPath path) {
        shape.setPath(path);
        geometryChanged();
        return this;
    }

    public VectorPath getPath() {
        return shape.path();
    }

    /** Which parts of the path are filled where its subpaths overlap or cross: NON_ZERO by default. */
    public PathRenderer setFillRule(EFillRule rule) {
        shape.setRule(rule);
        geometryChanged();
        return this;
    }

    public EFillRule getFillRule() {
        return shape.rule();
    }

    /** The caps of the ends of the open subpaths and of the dashes, BUTT by default. */
    public PathRenderer setCap(EStrokeCap cap) {
        if (cap == null)
            throw new IllegalArgumentException("The cap can't be null");
        this.cap = cap;
        geometryChanged();
        return this;
    }

    public EStrokeCap getCap() {
        return cap;
    }

    /** The level of detail of the geometry last built ({@link PathDetail#level(float)}). */
    public int getDetailLevel() {
        return shape.builtLevel();
    }

    /** The number of triangles of the fill last built. */
    public int getFillTriangleCount() {
        return shape.fill().indexCount() / 3;
    }

    // The level of detail of the next display: the size of a pixel of the camera, the box stretched onto the size;
    // what it draws of the path chosen for the view (whole, or cropped to it zoomed deep)
    private int currentLevel() {
        Vector2f reference = getReferencePoint();
        int level = shape.level(worldPerPixel(), scale().x, scale().y, reference.x, reference.y);
        Camera camera = getReferenceCamera() != null ? getReferenceCamera() : Views.current().camera2D();
        ((Matrix4f) camera.getProjection().getObject()).mul((Matrix4f) camera.getView().getObject(), frameToClip);
        // The frame of the shape is divided by its size before the model (utils/stroke2DVertex.glsl)
        frameToClip.mul(modelMatrix()).scale(1f / SafeSize(scale().x), 1f / SafeSize(scale().y), 1f);
        shape.choose(frameToClip, level, scale().x, scale().y, reference.x, reference.y);
        return level;
    }

    // Cropped to the view: the texture over the exact box of the path in the frame, not over the part built
    @Override
    void textureBounds(Vector4f bounds) {
        if (shape.isCropped())
            shape.frameBox(bounds);
    }

    // A size as the shader divides by it: at least 1e-6 in magnitude, its sign kept
    private static float SafeSize(float size) {
        return (size < 0f ? -1f : 1f) * Math.max(Math.abs(size), 1e-6f);
    }

    @Override
    boolean geometryOutdated() {
        Vector2f reference = getReferencePoint();
        return shape.outdated(currentLevel(), scale().x, scale().y, reference.x, reference.y);
    }

    @Override
    void buildGeometry(StrokeMesh mesh, boolean withStroke) {
        Vector2f reference = getReferencePoint();
        shape.build(currentLevel(), scale().x, scale().y, reference.x, reference.y, withStroke ? strokeReach() : 0f,
                "a PathRenderer");

        // The fill, its fringe along the edges of the filled area (the area on the left of each edge)
        FillGeometry fill = shape.fill();
        mesh.addFill(fill.positions(), fill.indices(), StrokeMesh.FILL_COLOR);
        if (fringe == null)
            fringe = new StrokeGeometry.Builder();
        fringe.clear();
        PathStrokes.FillOutline(fill, fringe);
        mesh.addFillFringe(fringe.build(), -1f, StrokeMesh.FILL_COLOR);

        // The stroke along the subpaths as given
        if (withStroke)
            addLinesStroke(mesh, shape.lines(), cap, cap);
    }
}
