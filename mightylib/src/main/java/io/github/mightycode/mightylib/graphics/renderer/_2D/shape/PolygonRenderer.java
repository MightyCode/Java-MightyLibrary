package io.github.mightycode.mightylib.graphics.renderer._2D.shape;

import io.github.mightycode.mightylib.graphics.path.EFillRule;
import io.github.mightycode.mightylib.graphics.path.FillGeometry;
import io.github.mightycode.mightylib.graphics.path.PathTessellator;
import io.github.mightycode.mightylib.graphics.path.Polylines;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylib.utils.math.geometry.Polygon;
import org.joml.Vector2f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.List;

/**
 * A polygon (convex or not, either winding, its edges may cross) filling the size of the shape (its bounding box
 * stretched onto it), with smooth edges and a stroke centered on its edges (joins of setJoin, dashes of setDashes).
 * Filled under its fill rule (NON_ZERO by default: setFillRule), with the color or the texture over its bounding box.
 * Reference point: a point of the bounding box (0..1), at the center by default, or a vertex (setReferenceVertex).
 */
public final class PolygonRenderer extends GeometricShape2DRenderer {
    // Miter limit of the fringe of the fill: it follows the sharp corners
    private static final float FRINGE_MITER_LIMIT = 20f;

    private final Polygon polygon;
    private EFillRule fillRule = EFillRule.NON_ZERO;
    private PathTessellator tessellator;
    private Polylines fillLine;
    private StrokeGeometry.Builder fringe;
    private final Vector2f builtSize = new Vector2f(Float.NaN);
    private final Vector2f builtReference = new Vector2f(Float.NaN);

    public PolygonRenderer(Polygon polygon) {
        this(EngineResources.STROKE_2D, polygon);
    }

    // A shader of the project, with the attributes and parameters of stroke2DV.glsl
    public PolygonRenderer(String shaderName, Polygon polygon) {
        super(shaderName);
        this.polygon = polygon;
        setReferenceDirection(EDirection.None);
    }

    /** Which parts of a polygon whose edges cross are filled: NON_ZERO by default. */
    public PolygonRenderer setFillRule(EFillRule rule) {
        if (rule == null)
            throw new IllegalArgumentException("The fill rule can't be null");
        fillRule = rule;
        geometryChanged();
        return this;
    }

    public EFillRule getFillRule() {
        return fillRule;
    }

    public int numberVertex() {
        return polygon.size();
    }

    // The vertex of this index at the position of the renderer
    public void setReferenceVertex(int index) {
        Vector4f box = polygon.getBoundingBox();
        Vector2f vertex = polygon.get(index);
        setReferencePoint(new Vector2f((vertex.x - box.x) / (box.z - box.x), (vertex.y - box.y) / (box.w - box.y)));
    }

    // The side (1 left, -1 right of the direction of the edges) of the outside of a closed outline
    static float outerSide(List<Vector2f> outline) {
        float area = 0f;
        for (int i = 0; i < outline.size(); ++i) {
            Vector2f a = outline.get(i);
            Vector2f b = outline.get((i + 1) % outline.size());
            area += a.x * b.y - b.x * a.y;
        }
        // Positive area: the inside is on the left of the edges
        return area > 0f ? -1f : 1f;
    }

    @Override
    boolean geometryOutdated() {
        return builtSize.x != scale().x || builtSize.y != scale().y || !builtReference.equals(getReferencePoint());
    }

    @Override
    void buildGeometry(StrokeMesh mesh, boolean withStroke) {
        builtSize.set(scale().x, scale().y);
        builtReference.set(getReferencePoint());

        // The vertices in the frame of the shape: world units from the reference point
        Vector4f box = polygon.getBoundingBox();
        float width = Math.max(box.z - box.x, 1e-6f);
        float height = Math.max(box.w - box.y, 1e-6f);
        Vector2f reference = getReferencePoint();
        List<Vector2f> outline = new ArrayList<>();
        float[] positions = new float[polygon.size() * 2];
        for (int i = 0; i < polygon.size(); ++i) {
            Vector2f vertex = polygon.get(i);
            float x = ((vertex.x - box.x) / width - reference.x) * scale().x;
            float y = ((vertex.y - box.y) / height - reference.y) * scale().y;
            positions[i * 2] = x;
            positions[i * 2 + 1] = y;
            outline.add(new Vector2f(x, y));
        }

        // The fill under its rule, its fringe along the edges of the filled area (crossings resolved, the area on
        // the left of each edge)
        if (tessellator == null) {
            tessellator = new PathTessellator();
            fillLine = new Polylines();
            fringe = new StrokeGeometry.Builder();
        }
        fillLine.clear();
        fillLine.beginSubpath();
        for (int i = 0; i < positions.length; i += 2)
            fillLine.addPoint(positions[i], positions[i + 1], false);
        fillLine.endSubpath(true);
        FillGeometry fill = tessellator.fill(fillLine, fillRule);
        mesh.addFill(fill.positions(), fill.indices(), StrokeMesh.FILL_COLOR);
        fringe.clear();
        Stroker.stroke(fill.outline(), EStrokeJoin.MITER, EStrokeCap.BUTT, EStrokeCap.BUTT, FRINGE_MITER_LIMIT, fringe);
        mesh.addFillFringe(fringe.build(), -1f, StrokeMesh.FILL_COLOR);

        // The stroke along the edges as given
        if (withStroke)
            addLineStroke(mesh, outline, true, EStrokeCap.BUTT, EStrokeCap.BUTT);
    }
}
