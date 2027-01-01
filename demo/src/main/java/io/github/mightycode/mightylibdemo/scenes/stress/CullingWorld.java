package io.github.mightycode.mightylibdemo.scenes.stress;

import io.github.mightycode.mightylib.graphics.game.LayersTileMapRenderer;
import io.github.mightycode.mightylib.graphics.renderer.Mesh;
import io.github.mightycode.mightylib.graphics.renderer.MeshRenderer;
import io.github.mightycode.mightylib.graphics.renderer.Renderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.Animation2DRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.CircleRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EStrokeAlignment;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EStrokeUnit;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.PointsRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.PolygonRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.PolylineRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RoundedRectangleRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.VectorShape2DRenderer;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.animation.Animator;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapInstance;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylib.utils.math.geometry.Polygon;
import org.joml.Vector2f;
import org.joml.Vector2i;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The world of the culling mode of Stress2D: five screens by four filled with every batched renderer (rectangles,
 * animations, vector shapes with strokes in world units and in pixels, polylines, polygons, points, texts, meshes) over
 * the tile map "map", always the same population (seed 7). The first five draws are out of the culling
 * (setViewCulling(false)), the five next ones have a margin of 300 units (setViewCullMargin). Needs the batches "anim"
 * and "map-assets".
 */
public final class CullingWorld {
    private static final long SEED = 7;
    private static final int SCREENS_X = 5;
    private static final int SCREENS_Y = 4;

    private final List<Renderer> items = new ArrayList<>();
    private final List<Animation2DRenderer> animations = new ArrayList<>();
    private LayersTileMapRenderer map;
    private float width;
    private float height;

    /** Creates the draws of the world for a screen of the given virtual size (main thread, the batches loaded). */
    public void launch(Resources resources, Vector2i screen) {
        width = screen.x * (float) SCREENS_X;
        height = screen.y * (float) SCREENS_Y;
        Random random = new Random(SEED);

        map = new LayersTileMapRenderer("texture2D", false);
        map.setTileMap(new TileMapInstance(resources.getResource(TileMap.class, "map")));

        for (int i = 0; i < 500; ++i) {
            RectangleRenderer rectangle = new RectangleRenderer(i % 3 == 0 ? "colorShape2D" : "texture2D");
            if (i % 3 == 0)
                rectangle.setColorMode(randomColor(random));
            else
                rectangle.setMainTextureChannel("slime");
            rectangle.setSizePix(30 + random.nextInt(70), 30 + random.nextInt(70));
            place(rectangle, random);
        }

        for (int i = 0; i < 60; ++i) {
            Animation2DRenderer animation = new Animation2DRenderer("texture2D");
            animation.setMainTextureChannel("slime");
            animation.init(new Animator(resources.getResource(AnimationSetData.class, "slime")));
            animation.setShiftRotation(EDirection.None);
            animation.setScale(new Vector2f(3 + random.nextInt(5)));
            place(animation, random);
            animations.add(animation);
        }

        for (int i = 0; i < 120; ++i)
            place(shape(random, i), random);

        for (int i = 0; i < 30; ++i) {
            List<Vector2f> points = new ArrayList<>();
            for (int p = 0; p < 5; ++p)
                points.add(new Vector2f(p * 35, (p % 2) * (20 + random.nextInt(30))));
            PolylineRenderer line = new PolylineRenderer().setPoints(points);
            line.setStrokeWidth(3 + random.nextInt(6));
            line.setStrokeUnit(i % 2 == 0 ? EStrokeUnit.WORLD : EStrokeUnit.VIRTUAL_PIXELS);
            line.setStrokeColor(randomColor(random));
            place(line, random);
        }

        for (int i = 0; i < 10; ++i) {
            PointsRenderer points = new PointsRenderer().setPointSize(10 + random.nextInt(10));
            for (int p = 0; p < 12; ++p)
                points.addPoint(new Vector2f(random.nextInt(200), random.nextInt(120)));
            points.setColorMode(randomColor(random));
            place(points, random);
        }

        for (int i = 0; i < 60; ++i) {
            Text text = new Text();
            text.setFontSize(14 + random.nextInt(14)).setColor(randomColor(random));
            text.setText("Text " + i + " AaBbQq");
            place(text, random);
        }

        for (int i = 0; i < 20; ++i) {
            MeshRenderer quad = new MeshRenderer("texture2D", true);
            Mesh mesh = quad.getMesh();
            mesh.keepCpuData();
            mesh.setEbo(new int[]{0, 1, 2, 0, 2, 3});
            mesh.addVboFloat(new float[]{-0.5f, -0.5f, -0.5f, 0.5f, 0.5f, 0.5f, 0.5f, -0.5f}, 2, Mesh.STATIC_STORE);
            mesh.addVboFloat(new float[]{0f, 0f, 0f, 1f, 1f, 1f, 1f, 0f}, 2, Mesh.STATIC_STORE);
            quad.setMainTextureChannel("slime");
            quad.setScale(new Vector3f(60 + random.nextInt(60), 40 + random.nextInt(40), 1));
            place(quad, random);
        }

        // Out of the culling: always written, whatever the view
        for (int i = 0; i < 5; ++i)
            items.get(i).setViewCulling(false);
        // A margin of the renderer: kept while it is within 300 units of the view
        for (int i = 5; i < 10; ++i)
            items.get(i).setViewCullMargin(300);
    }

    // A circle, a rounded rectangle or a polygon, by turns, with a stroke
    private static VectorShape2DRenderer shape(Random random, int i) {
        VectorShape2DRenderer shape;
        switch (i % 3) {
            case 0:
                shape = new CircleRenderer();
                shape.setSizePix(40 + random.nextInt(40), 40 + random.nextInt(40));
                break;
            case 1:
                shape = new RoundedRectangleRenderer().setCornerRadius(10);
                shape.setSizePix(50 + random.nextInt(60), 30 + random.nextInt(40));
                break;
            default:
                Polygon polygon = Polygon.CreateBuilder().addVertex(new Vector2f(0, 0))
                        .addVertex(new Vector2f(1, 0.3f)).addVertex(new Vector2f(0.6f, 1))
                        .addVertex(new Vector2f(0.1f, 0.8f)).build();
                shape = new PolygonRenderer(polygon);
                shape.setSizePix(60 + random.nextInt(50), 60 + random.nextInt(50));
                break;
        }
        shape.setColorMode(randomColor(random));
        stroke(shape, random, i);
        return shape;
    }

    private static Color4f randomColor(Random random) {
        return new Color4f(0.3f + random.nextFloat() * 0.7f, 0.3f + random.nextFloat() * 0.7f,
                0.3f + random.nextFloat() * 0.7f, 1f);
    }

    // Half of the strokes in world units, half in pixels, each alignment
    private static void stroke(VectorShape2DRenderer shape, Random random, int i) {
        shape.setStrokeWidth(2 + random.nextInt(8));
        shape.setStrokeUnit(i % 2 == 0 ? EStrokeUnit.WORLD : EStrokeUnit.VIRTUAL_PIXELS);
        shape.setStrokeAlignment(EStrokeAlignment.values()[i % EStrokeAlignment.values().length]);
        shape.setStrokeColor(new Color4f(1f, 1f, 1f, 1f));
    }

    // Anywhere in the world, at any angle, then kept
    private void place(Renderer renderer, Random random) {
        renderer.setX(random.nextFloat() * width);
        renderer.setY(random.nextFloat() * height);
        renderer.setRotationZ(random.nextFloat() * 6.28f);
        items.add(renderer);
    }

    /** The draws of the world: the tile map and every renderer. */
    public int drawCount() {
        return items.size() + 1;
    }

    /** The center of the world, in its units. */
    public Vector2f center() {
        return new Vector2f(width / 2f, height / 2f);
    }

    public void update() {
        for (Animation2DRenderer animation : animations)
            animation.update();
        map.update();
    }

    public void display() {
        map.display();
        for (Renderer item : items)
            item.display();
    }

    // Also for a world whose launch failed half way
    public void unload() {
        if (map != null) {
            map.unload();
            map = null;
        }
        for (Renderer item : items)
            item.unload();
        items.clear();
        animations.clear();
    }
}
