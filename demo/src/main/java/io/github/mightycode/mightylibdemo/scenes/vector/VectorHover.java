package io.github.mightycode.mightylibdemo.scenes.vector;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.ArrowRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EStrokeUnit;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.GridRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.PathRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.PointsRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.PolylineRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RoundedRectangleRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.VectorShape2DRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.SVGRenderer;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.MouseManager;
import io.github.mightycode.mightylib.physics.collision.CollisionRectangle;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.Direction;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;
import org.joml.Vector2fc;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.List;

/**
 * The tooltip of the scene Vector2D: the renderer of the drawing under the mouse, next to it on the screen. The zones
 * register their drawings at their launch; each one is found by a rectangle of the world around it, computed once
 * (around the whole turn of a turning one), the last registered first (drawn over the others).
 */
public final class VectorHover {
    // Space between a text and its background, in virtual pixels
    static final float PADDING = 6f;
    // From the mouse to the top left corner of the text, in virtual pixels
    private static final float OFFSET = 18f;
    private static final Vector4f UNIT_RANGE = new Vector4f(0, 0, 1, 1);

    // A drawing under the mouse: its bounding rectangle in the world and what to show
    private static final class Hoverable {
        private final CollisionRectangle bounds;
        private final String label;
        private final Object drawing;

        private Hoverable(CollisionRectangle bounds, String label, Object drawing) {
            this.bounds = bounds;
            this.label = label;
            this.drawing = drawing;
        }
    }

    private final Scene scene;
    private final List<Hoverable> hoverables = new ArrayList<>();
    private final CollisionRectangle mouseBounds = new CollisionRectangle(0, 0, 0.01f, 0.01f);
    private Text tooltip;
    private RoundedRectangleRenderer background;
    private String hovered;
    // The renderer under the mouse, null when none
    private Object hoveredDrawing;
    // The text of the tooltip, set again only when it changes
    private String shownLabel;

    public VectorHover(Scene scene) {
        this.scene = scene;
    }

    // The text and its background, on the camera of the screen
    public void launch() {
        Camera2D screen = scene.screenCamera2D();
        tooltip = new Text();
        tooltip.setReferenceCamera(screen);
        // Never shown (nothing is hovered yet): a Text takes the texture of its font with its first characters, the
        // references of the scene would otherwise depend on the place of the mouse (leakcheck)
        tooltip.setFontSize(18)
                .setReference(EDirection.LeftUp)
                .setColor(new Color4f(1, 1, 1, 1))
                .setText("Nothing");
        background = Background(screen);
    }

    // A dark rounded background with a thin border, on the screen: under a text of the scene
    static RoundedRectangleRenderer Background(Camera2D screen) {
        RoundedRectangleRenderer background = new RoundedRectangleRenderer();
        background.setReferenceCamera(screen);
        background.setCornerRadius(6f);
        background.setColorMode(new Color4f(0.22f, 0.24f, 0.32f, 0.92f));
        background.setStrokeColor(new Color4f(1f, 1f, 1f, 0.5f));
        background.setStrokeWidth(1f);
        background.setStrokeUnit(EStrokeUnit.VIRTUAL_PIXELS);
        return background;
    }

    // The background around the box of the text
    static void Around(RoundedRectangleRenderer background, Text text) {
        background.setPosition(new Vector2f(text.leftUpPosition()).sub(PADDING, PADDING));
        background.setSizePix(text.size().x + 2 * PADDING, text.size().y + 2 * PADDING);
    }

    /** Registers a shape where it is now, named by its renderer. */
    public void add(VectorShape2DRenderer shape) {
        add(shape, 0f);
    }

    /** The same, its rectangle widened by reach world units on each side: a shape that moves around its place. */
    public void add(VectorShape2DRenderer shape, float reach) {
        hoverables.add(new Hoverable(bounds(shape, reach, false), label(shape), shape));
    }

    /** Registers a shape turning around its center: the rectangle around the circle of its corners. */
    public void addTurning(VectorShape2DRenderer shape) {
        hoverables.add(new Hoverable(bounds(shape, 0f, true), label(shape), shape));
    }

    /** Registers an SVG file where it is now, with its size: named by its renderer and the name of the file. */
    public void add(SVGRenderer file, String name) {
        hoverables.add(new Hoverable(bounds(file, false), label(file, name), file));
    }

    /** Registers an SVG file turning around its reference point: the rectangle around the circle of its corners. */
    public void addTurning(SVGRenderer file, String name) {
        hoverables.add(new Hoverable(bounds(file, true), label(file, name), file));
    }

    private static CollisionRectangle bounds(VectorShape2DRenderer shape, float reach, boolean turning) {
        Vector2f position = shape.get2DPosition();
        Vector2f min = new Vector2f(Float.MAX_VALUE);
        Vector2f max = new Vector2f(-Float.MAX_VALUE);
        float margin;

        if (shape instanceof PointsRenderer) {
            PointsRenderer points = (PointsRenderer) shape;
            for (int i = 0; i < points.pointCount(); ++i)
                include(min, max, points.getPoint(i));
            margin = points.getPointSize() / 2;
        } else if (shape instanceof PolylineRenderer) {
            PolylineRenderer line = (PolylineRenderer) shape;
            for (int i = 0; i < line.pointCount(); ++i)
                include(min, max, line.getPoint(i));
            margin = 10f;
        } else if (shape instanceof ArrowRenderer) {
            ArrowRenderer arrow = (ArrowRenderer) shape;
            for (int i = 0; i < arrow.pointCount(); ++i)
                include(min, max, arrow.getPoint(i));
            margin = Math.max(10f, arrow.getHeadWidth());
        } else {
            // The size placed by its reference point at the position
            Vector2f size = new Vector2f(Math.abs(shape.scale().x), Math.abs(shape.scale().y));
            Vector2f reference = Direction.DirectionToRangedVector(shape.getReferenceDirection(), UNIT_RANGE);
            min.set(reference).mul(size).negate();
            max.set(min).add(size);
            if (turning)
                aroundTurn(min, max);
            margin = 4f;
        }

        margin += reach;
        min.add(position).sub(margin, margin);
        max.add(position).add(margin, margin);
        return new CollisionRectangle(min, new Vector2f(max).sub(min));
    }

    private static CollisionRectangle bounds(SVGRenderer file, boolean turning) {
        // A negative side mirrors the drawing around the reference point
        Vector2f size = new Vector2f(file.getWidth(), file.getHeight());
        Vector2fc reference = file.getReferencePoint();
        Vector2f first = new Vector2f(reference).mul(size).negate();
        Vector2f second = new Vector2f(first).add(size);
        Vector2f min = new Vector2f(first).min(second);
        Vector2f max = new Vector2f(first).max(second);
        if (turning)
            aroundTurn(min, max);

        Vector2f position = new Vector2f(file.position().x, file.position().y);
        min.add(position);
        max.add(position);
        return new CollisionRectangle(min, new Vector2f(max).sub(min));
    }

    // A rectangle relative to the center of a turn: the square around the circle of its farthest corner
    private static void aroundTurn(Vector2f min, Vector2f max) {
        float radius = Math.max(new Vector2f(min).length(), new Vector2f(max).length());
        radius = Math.max(radius, Math.max(new Vector2f(min.x, max.y).length(), new Vector2f(max.x, min.y).length()));
        min.set(-radius);
        max.set(radius);
    }

    private static void include(Vector2f min, Vector2f max, Vector2f point) {
        min.min(point);
        max.max(point);
    }

    private static String label(VectorShape2DRenderer shape) {
        String name = shape.getClass().getSimpleName();
        if (shape instanceof PolylineRenderer) {
            PolylineRenderer line = (PolylineRenderer) shape;
            return name + " (join " + line.getJoin()
                    + (line.isClosed() ? ", closed" : ", cap " + line.getCap()) + ")";
        }
        if (shape instanceof ArrowRenderer)
            return name + " (head " + (((ArrowRenderer) shape).isHeadFilled() ? "filled" : "open") + ")";
        if (shape instanceof PointsRenderer)
            return name + " (" + ((PointsRenderer) shape).pointCount() + " points, "
                    + ((PointsRenderer) shape).getPointShape() + ")";
        if (shape instanceof PathRenderer)
            return name + " (" + ((PathRenderer) shape).getFillRule() + ")";
        if (shape.getStrokeWidth() > 0f && !(shape instanceof GridRenderer))
            return name + " (stroke " + shape.getStrokeAlignment() + ")";
        return name;
    }

    private static String label(SVGRenderer file, String name) {
        return file.getClass().getSimpleName() + " (" + name + ".svg)";
    }

    /** True when this renderer is the drawing under the mouse (at the last update). */
    public boolean isHovered(Object drawing) {
        return drawing != null && drawing == hoveredDrawing;
    }

    // The drawing under the mouse, the tooltip next to the mouse
    public void update() {
        MouseManager mouse = scene.context().getMouseManager();
        String label = null;
        Object drawing = null;
        if (!mouse.isCaptured()) {
            Vector2f world = scene.camera2D().transformPosition(mouse.pos());
            mouseBounds.setX(world.x);
            mouseBounds.setY(world.y);
            for (int i = hoverables.size() - 1; i >= 0; --i) {
                Hoverable hoverable = hoverables.get(i);
                if (hoverable.bounds.isColliding(mouseBounds)) {
                    label = hoverable.label;
                    drawing = hoverable.drawing;
                    break;
                }
            }
        }

        hovered = label;
        hoveredDrawing = drawing;
        if (label == null)
            return;

        if (!label.equals(shownLabel)) {
            tooltip.setText(label);
            shownLabel = label;
        }
        tooltip.setPosition(mouse.pos().add(OFFSET, OFFSET));
        Around(background, tooltip);
    }

    // On the screen, over everything else of the scene
    public void display() {
        if (hovered == null)
            return;
        background.display();
        tooltip.display();
    }

    // The renderers are unloaded by their zones
    public void unload() {
        hoverables.clear();
        hovered = null;
        hoveredDrawing = null;
        shownLabel = null;
        if (tooltip != null) {
            tooltip.unload();
            background.unload();
            tooltip = null;
        }
    }

    // For the tests: the renderer named under the mouse (null: none), the box of the tooltip
    public String hoveredLabel() {
        return hovered;
    }

    public Vector2f tooltipTextPosition() {
        return new Vector2f(tooltip.leftUpPosition());
    }

    public Vector2f tooltipBackgroundPosition() {
        return background.get2DPosition();
    }
}
