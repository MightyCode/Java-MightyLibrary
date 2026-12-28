package io.github.mightycode.mightylibdemo.scenes.lighting;

import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.ELightReception2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.EOccluderLight2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.EShadowEdge2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Light2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.PointLight2D;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;

import java.util.Locale;

/**
 * The zone edges of Lighting2D: one shape in front of one light, to look at the pixels where the light stops, at any
 * angle of the shape and any zoom and turn of the camera. The shape turned by the mouse: four rectangles (TurnedBar)
 * and a triangle of the game (PolygonOccluder); a cone or a point, with the size of its source; the look of the light
 * in the shape and its depth; the edge of its shadow, hard or smooth. The camera can turn and zoom without end around
 * the shape: each pixel of the shape must stay of the shape.
 */
public final class EdgesZone {
    public static final float WIDTH = 600;
    public static final float HEIGHT = 400;
    private static final float LIGHT_X = 230;
    private static final float SHAPE_X = 360;
    private static final float[][] SIZES = {{90, 14}, {50, 50}, {90, 4}, {48, 12}};
    private static final float TRIANGLE_RADIUS = 34;
    private static final float[] DEPTHS = {16, 8, 32, 0};
    private static final float[] SOURCES = {0, 10, 24};
    // The camera that turns: radians per second, the zoom from 1 to 4 and back in this time
    private static final float CAMERA_SPEED = 0.25f;
    private static final float ZOOM_SECONDS = 12f;

    private final Lighting2D lighting;
    private final float shapeX;
    private final float shapeY;
    private final TurnedBar[] bars = new TurnedBar[SIZES.length];
    // The shape after the bars
    private final PolygonOccluder triangle;
    private final ConeLight cone = new ConeLight(300, 0.45f);
    private final PointLight2D point = new PointLight2D(460, 396);
    private int shape;
    private int depth;
    private int source;
    private boolean pointLight;
    private EOccluderLight2D look = EOccluderLight2D.FADE;
    private EShadowEdge2D edge = EShadowEdge2D.HARD;
    private float degrees = 5;
    private boolean cameraTurning;
    private float cameraTime;

    /**
     * @param x the left of the zone, in pixels of the world
     * @param y the top of the zone, in pixels of the world
     */
    public EdgesZone(Lighting2D lighting, ZoneShapes shapes, float x, float y) {
        this.lighting = lighting;
        shapeX = x + SHAPE_X;
        shapeY = y + HEIGHT * 0.5f;
        shapes.rectangle(x, y, WIDTH, HEIGHT, new Color4f(0.55f, 0.53f, 0.5f, 1f));
        shapes.rectangle(x + LIGHT_X - 3, shapeY - 3, 6, 6, new Color4f(1f, 0.95f, 0.75f, 1f))
                .setLightReception(ELightReception2D.NONE);

        Color4f color = new Color4f(0.45f, 0.3f, 0.2f, 1f);
        for (int i = 0; i < SIZES.length; ++i)
            bars[i] = new TurnedBar(lighting, shapeX, shapeY, SIZES[i][0], SIZES[i][1], color);
        triangle = new PolygonOccluder(shapeX, shapeY, TRIANGLE_RADIUS, 3, color);
        cone.setDirection(0f);
        for (Light2D light : new Light2D[]{cone, point})
            lighting.add(light.setColor(new Color4f(1f, 0.95f, 0.8f, 1f)).setIntensity(1.6f).setShadows(true)
                    .setPosition(x + LIGHT_X, shapeY));
        apply();
    }

    /** Turns the shape toward this point of the world. */
    public void turnTo(Vector2f target) {
        degrees = (float) Math.toDegrees(Math.atan2(target.y - shapeY, target.x - shapeX));
        apply();
    }

    public void turnBy(float moreDegrees) {
        degrees += moreDegrees;
        apply();
    }

    public void nextShape() {
        if (shape == bars.length)
            lighting.removeOcclusionDrawer(triangle);
        shape = (shape + 1) % (bars.length + 1);
        if (shape == bars.length)
            lighting.addOcclusionDrawer(triangle);
        apply();
    }

    /** The light in the shape: faded, dark, lit whole. */
    public void nextLook() {
        look = EOccluderLight2D.values()[(look.ordinal() + 1) % EOccluderLight2D.values().length];
        apply();
    }

    public void nextDepth() {
        depth = (depth + 1) % DEPTHS.length;
        apply();
    }

    /** The size of the source of the point. */
    public void nextSource() {
        source = (source + 1) % SOURCES.length;
        apply();
    }

    /** The edge of the shadow: hard, smooth. */
    public void nextEdge() {
        edge = EShadowEdge2D.values()[(edge.ordinal() + 1) % EShadowEdge2D.values().length];
        apply();
    }

    /** The cone or the point. */
    public void switchLight() {
        pointLight = !pointLight;
        apply();
    }

    /** Starts to turn and zoom the camera around the shape, or stops it, straight again. */
    public void switchCamera(Camera2D camera) {
        cameraTurning = !cameraTurning;
        cameraTime = 0f;
        if (!cameraTurning) {
            camera.setRotation(0f);
            camera.setViewCenter(shapeX, shapeY);
        }
    }

    /**
     * The camera while it turns.
     * @param inside whether the view is on the zone: the camera is straight again when it leaves it
     */
    public void update(float seconds, Camera2D camera, boolean inside) {
        if (!cameraTurning)
            return;
        if (!inside) {
            cameraTurning = false;
            camera.setRotation(0f);
            return;
        }

        cameraTime += seconds;
        float angle = cameraTime * CAMERA_SPEED;
        camera.setRotation(angle);
        camera.setZoomLevel((float) (2.5 - 1.5 * Math.cos(cameraTime * 2 * Math.PI / ZOOM_SECONDS)));
        // The world turns around its origin: where the shape is once turned
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        camera.setViewCenter((float) (shapeX * cos - shapeY * sin), (float) (shapeX * sin + shapeY * cos));
    }

    private void apply() {
        float angle = (float) Math.toRadians(degrees);
        for (int i = 0; i < bars.length; ++i) {
            bars[i].setEnabled(i == shape);
            bars[i].setAngle(angle);
        }
        triangle.setAngle(angle);
        cone.setEnabled(!pointLight);
        point.setSource(SOURCES[source], SOURCES[source]).setEnabled(pointLight);
        for (Light2D light : new Light2D[]{cone, point})
            light.setShadowDepth(DEPTHS[depth]).setOccluderLight(look).setShadowEdge(edge);
    }

    /** What is shown, for the text of the scene. */
    public String describe() {
        return String.format(Locale.ROOT, "edges: angle %.1f   %s   %s   %s, depth %.0f   %s edge%s", degrees,
                shape == bars.length ? "triangle" : String.format(Locale.ROOT, "%.0f x %.0f", SIZES[shape][0],
                        SIZES[shape][1]),
                pointLight ? "point, source " + (int) SOURCES[source] : "cone", look.name().toLowerCase(Locale.ROOT),
                DEPTHS[depth], edge.name().toLowerCase(Locale.ROOT), cameraTurning ? "   camera turning" : "");
    }

    /** The shape, after the shapes of the zones. */
    public void display(DrawBatch2D batch, Camera2D camera) {
        if (shape == bars.length)
            triangle.display(batch, camera);
        else
            bars[shape].display();
    }

    public void unload() {
        for (TurnedBar bar : bars)
            bar.unload();
        triangle.release();
        cone.release();
    }
}
