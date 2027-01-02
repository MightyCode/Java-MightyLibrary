package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.renderer.Renderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.EBatch2DMode;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.ArrowRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.CircleRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EPointShape;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EStrokeAlignment;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EStrokeUnit;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.GridRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.PointsRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.PolylineRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RoundedRectangleRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.VectorShape2DRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.internal.StrokeOutline;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.ESVGDrawMode;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.SVGRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometryCache;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGTextureCache;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGTextureImage;
import io.github.mightycode.mightylib.main.EScaleMode;
import io.github.mightycode.mightylib.main.ESurfaceResolution;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.main.internal.MainAccess;
import io.github.mightycode.mightylib.resources.svg.SVGData;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

/*
 * The strokes in virtual pixels on a surface as fine as the window: 160 x 100 virtual pixels in a window of 500 x 330,
 * a factor 3, the image at 10, 15. Their width and their dashes are those of the virtual surface, only their
 * anti-aliasing is finer; drawn alone and in the 2D batch.
 */
@MightySceneTest(config = FineSurfaceStrokeGLTest.Config.class, sources = "src/test/sources/svg")
class FineSurfaceStrokeGLTest {
    private static final int WIDTH = 160, HEIGHT = 100, LEFT = 10, TOP = 15, FACTOR = 3;
    private static final EBatch2DMode[] MODES = {EBatch2DMode.OFF, EBatch2DMode.ORPHAN};
    private static final int BLACK = 0, WHITE = 0xFFFFFF;
    private static final String FIXED_LINE = "kitFixedLine", FIXED_CLIPPED = "kitFixedClipped",
            FIXED_FRAME = "kitFixedFrame";

    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return new SVGRendererGLTest.Config().get().setWindowSize(500, 330).setVirtualSize(WIDTH, HEIGHT)
                    .setScaleMode(EScaleMode.INTEGER).setSurfaceResolution(ESurfaceResolution.WINDOW);
        }
    }

    public static final class ShapesScene extends Scene {
        final List<Renderer> shapes = new ArrayList<>();

        @Override
        public void launch(String[] args) {
            setClearColor(0, 0, 0, 1f);
        }

        // A white stroke without fill, in virtual pixels
        <T extends VectorShape2DRenderer> T add(T shape, float x, float y, float strokeWidth, boolean antialiasing) {
            shape.setPosition(new Vector2f(x, y));
            shape.setNoColorNoTextureMode();
            shape.setStrokeWidth(strokeWidth).setStrokeUnit(EStrokeUnit.VIRTUAL_PIXELS)
                    .setStrokeColor(new Color4f(1f, 1f, 1f, 1f)).setAntialiasing(antialiasing);
            shapes.add(shape);
            return shape;
        }

        // A file at its size in virtual pixels, its top left corner at x, y
        SVGRenderer add(String file, float x, float y) {
            SVGRenderer svg = new SVGRenderer(file);
            svg.setReferenceDirection(EDirection.LeftUp);
            svg.setX(x);
            svg.setY(y);
            shapes.add(svg);
            return svg;
        }

        void clearShapes() {
            shapes.forEach(Renderer::unload);
            shapes.clear();
        }

        @Override
        public void display() {
            setVirtualScene();
            clear();
            shapes.forEach(Renderer::display);
            setAndDisplayRealScene();
        }

        @Override
        public void unload() {
            super.unload();
            clearShapes();
        }
    }

    // What is checked at a resolution of the surface, in a mode of the batch
    private interface ICheck {
        void check(ESurfaceResolution resolution, String name);
    }

    // Every mode at every resolution, the virtual surface first; the settings of the engine given back
    private static void everywhere(SceneRunner runner, ShapesScene scene, ICheck check) {
        Engine engine = runner.engine().engine();
        EBatch2DMode before = engine.batch2DMode();
        try {
            for (EBatch2DMode mode : MODES) {
                engine.setBatch2DMode(mode);
                // The batch programs load with the time of the frames
                runner.frames(8);
                for (ESurfaceResolution resolution : new ESurfaceResolution[]{ESurfaceResolution.VIRTUAL,
                        ESurfaceResolution.WINDOW}) {
                    scene.context().setSurfaceResolution(resolution);
                    runner.frames(2);
                    // The geometries of the SVG files for this surface
                    runner.engine().loadUntilDone();
                    runner.frames(2);
                    if (mode != EBatch2DMode.OFF)
                        assertEquals(scene.shapes.size(), scene.batch2D().lastFrameDraws(), "all in the batch");
                    check.check(resolution, mode + " " + resolution);
                }
            }
        } finally {
            engine.setBatch2DMode(before);
            scene.context().setSurfaceResolution(ESurfaceResolution.WINDOW);
        }
    }

    // The scene with its shapes, made in its view
    private static ShapesScene start(SceneRunner runner, Consumer<ShapesScene> shapes) {
        runner.start(ShapesScene::new).untilLoaded();
        ShapesScene scene = (ShapesScene) runner.scene();
        try (Views.Scope ignored = Views.enter(scene)) {
            shapes.accept(scene);
        }
        return scene;
    }

    private static int rgb(CapturedImage image, int x, int y) {
        return image.rgb(x, y) & 0xFFFFFF;
    }

    // The square of virtual pixels (x, y, width, height) lit, in virtual pixels: a half lit pixel counts half
    private static float litPixels(CapturedImage image, int x, int y, int width, int height) {
        long sum = 0;
        for (int py = TOP + y * FACTOR; py < TOP + (y + height) * FACTOR; ++py) {
            for (int px = LEFT + x * FACTOR; px < LEFT + (x + width) * FACTOR; ++px)
                sum += rgb(image, px, py) & 0xFF;
        }
        return sum / 255f / (FACTOR * FACTOR);
    }

    private static List<Vector2f> points(float... coordinates) {
        List<Vector2f> points = new ArrayList<>();
        for (int i = 0; i < coordinates.length; i += 2)
            points.add(new Vector2f(coordinates[i], coordinates[i + 1]));
        return points;
    }

    private static RoundedRectangleRenderer rectangle(float width, float height) {
        RoundedRectangleRenderer rectangle = new RoundedRectangleRenderer().setCornerRadius(0);
        rectangle.setReferenceDirection(EDirection.LeftUp);
        rectangle.setSizePix(width, height);
        return rectangle;
    }

    // Edges on whole virtual pixels, without anti-aliasing: the image of the virtual surface, pixel for pixel
    @Test
    void sharpStraightStrokesAtRestAreThoseOfTheVirtualSurface(SceneRunner runner) {
        ShapesScene started = start(runner, scene -> {
            // The outer corners of a stroke go round: inside the edge, they are square
            scene.add(rectangle(30, 20), 10, 10, 4, false).setStrokeAlignment(EStrokeAlignment.INNER);
            GridRenderer grid = new GridRenderer().setSpacing(10, 10);
            grid.setSizePix(40, 30);
            scene.add(grid, 75, 25, 2, false);
            scene.add(new PointsRenderer().setPointShape(EPointShape.SQUARE).setPointSize(6)
                    .setPoints(points(0, 0, 14, 3)), 110, 15, 2, false).setStrokeAlignment(EStrokeAlignment.INNER);
            scene.add(new PolylineRenderer().setPoints(points(0, 0, 90, 0)), 10, 50, 4, false).setDashes(6, 4);
            scene.add(new PolylineRenderer().setPoints(points(0, 0, 30, 0, 30, 20, 0, 20)).setClosed(true), 15, 65, 4,
                    false).setStrokeColor(new Color4f(1f, 1f, 1f, 0.5f));
        });

        CapturedImage[] expected = new CapturedImage[1];
        everywhere(runner, started, (resolution, name) -> {
            CapturedImage image = runner.capture();
            if (expected[0] == null) {
                expected[0] = image;
                // The outline of 4 inside 30 x 20, and the dashes: 9 of 6 x 4
                assertEquals(30 * 20 - 22 * 12, litPixels(image, 5, 5, 40, 30), 0.01f, name);
                assertEquals(9 * 6 * 4, litPixels(image, 5, 45, 100, 10), 0.01f, name);
                return;
            }
            for (int y = TOP; y < TOP + HEIGHT * FACTOR; ++y) {
                for (int x = LEFT; x < LEFT + WIDTH * FACTOR; ++x) {
                    if (rgb(expected[0], x, y) != rgb(image, x, y))
                        fail(name + " at " + x + "," + y + ": " + Integer.toHexString(rgb(image, x, y))
                                + " instead of " + Integer.toHexString(rgb(expected[0], x, y)));
                }
            }
        });
    }

    @Test
    void aRoundedRectangleIsSharpByDefault(SceneRunner runner) {
        start(runner, scene -> {
            RoundedRectangleRenderer rectangle = new RoundedRectangleRenderer();
            scene.shapes.add(rectangle);
            assertEquals(new Vector4f(0f, 0f, 0f, 0f), rectangle.getCornerRadii());
        });
    }

    // Without anti-aliasing: a line, its dashes, an arrow with a filled head, whole and dashed up to its head, each
    // opaque then semi-transparent 50 lower: the same pixels, of one color (blended once)
    @Test
    void semiTransparentStrokesCoverThePixelsOfOpaqueOnes(SceneRunner runner) {
        ShapesScene started = start(runner, scene -> {
            for (int copy = 0; copy < 2; ++copy) {
                float y = 50 * copy;
                Color4f color = new Color4f(1f, 1f, 1f, copy == 0 ? 1f : 0.5f);
                scene.add(new PolylineRenderer().setPoints(points(0, 0, 60, 0)), 10, 10 + y, 6, false)
                        .setStrokeColor(color);
                scene.add(new PolylineRenderer().setPoints(points(0, 0, 60, 0)), 10, 30 + y, 6, false)
                        .setDashes(7, 5).setStrokeColor(color);
                scene.add(new ArrowRenderer().setLine(new Vector2f(0, 0), new Vector2f(60, 0)).setHead(20, 15, true),
                        85, 12 + y, 4, false).setStrokeColor(color);
                scene.add(new ArrowRenderer().setLine(new Vector2f(0, 0), new Vector2f(60, 0)).setHead(20, 15, true),
                        85, 35 + y, 4, false).setDashes(8, 8).setStrokeColor(color);
            }
        });
        everywhere(runner, started, (resolution, name) -> {
            CapturedImage image = runner.capture();
            int color = rgb(image, LEFT + 40 * FACTOR, TOP + 60 * FACTOR);
            int different = 0;
            StringBuilder where = new StringBuilder();
            for (int y = TOP; y < TOP + 50 * FACTOR; ++y) {
                for (int x = LEFT; x < LEFT + WIDTH * FACTOR; ++x) {
                    int transparent = rgb(image, x, y + 50 * FACTOR);
                    if (transparent == (rgb(image, x, y) == BLACK ? BLACK : color))
                        continue;
                    if (++different <= 8)
                        where.append(' ').append((x - LEFT) / (float) FACTOR).append(',')
                                .append((y - TOP) / (float) FACTOR).append(':').append(Integer.toHexString(transparent));
                }
            }
            assertEquals(0, different, name + " different at" + where);
        });
    }

    // Curved and slanted strokes, anti-aliased: as much is lit on both surfaces (a stroke 3 times thinner, 3 times less)
    @Test
    void antialiasedStrokesAreAsWideAsOnTheVirtualSurface(SceneRunner runner) {
        ShapesScene started = start(runner, scene -> {
            CircleRenderer circle = new CircleRenderer();
            circle.setSizePix(36, 36);
            scene.add(circle, 25, 25, 4, true);
            scene.add(new PointsRenderer().setPointSize(12).setPoints(points(0, 0, 24, 0)), 65, 25, 4, true);
            scene.add(new PolylineRenderer().setPoints(points(0, 0, 30, 20, 10, 30)), 110, 10, 5, true);
            // 65 long: 5 whole dashes
            scene.add(new PolylineRenderer().setPoints(points(0, 0, 60, 25)), 10, 60, 5, true).setDashes(9, 5);
            scene.add(new PolylineRenderer().setPoints(points(0, 0, 50, 20, 60, 0)), 85, 65, 5, true)
                    .setStrokeColor(new Color4f(1f, 1f, 1f, 0.5f));
        });
        int[][] zones = {{0, 0, 50, 50}, {50, 10, 50, 30}, {100, 0, 50, 50}, {79, 51, 80, 45}};

        // The circle: a ring of 4 around a radius of 18
        float ring = (float) (2 * Math.PI * 18 * 4);
        float[] virtual = new float[zones.length];
        everywhere(runner, started, (resolution, name) -> {
            CapturedImage image = runner.capture();
            for (int i = 0; i < zones.length; ++i) {
                float lit = litPixels(image, zones[i][0], zones[i][1], zones[i][2], zones[i][3]);
                if (resolution == ESurfaceResolution.VIRTUAL)
                    virtual[i] = lit;
                assertTrue(lit > 50, name + " shape " + i);
                assertEquals(1f, lit / virtual[i], 0.06f, name + " shape " + i);
            }
            assertEquals(1f, litPixels(image, 0, 0, 50, 50) / ring, 0.06f, name + " ring");
            // 5 dashes of 9 x 5; a flat end fades over the pixel of the surface after it: half a pixel more
            float pixel = resolution == ESurfaceResolution.VIRTUAL ? 1f : 1f / FACTOR;
            assertEquals(1f, litPixels(image, 0, 51, 78, 45) / (5 * (9 + pixel) * 5), 0.03f, name + " dashes");
        });
    }

    // A non-scaling stroke of 4 on 90 units, extruded by the shader, and the same one turned into a fill by its clip
    // (45 units): as wide as on the virtual surface, but for the steps of the levels of the second one
    @Test
    void nonScalingStrokesOfAnSVGAreInVirtualPixels(SceneRunner runner) {
        ShapesScene started = start(runner, scene -> {
            scene.add(FIXED_LINE, 30, 10);
            scene.add(FIXED_CLIPPED, 30, 50);
        });
        everywhere(runner, started, (resolution, name) -> {
            CapturedImage image = runner.capture();
            assertEquals(4f, litPixels(image, 30, 10, 100, 20) / 90, 0.15f, name + " extruded");
            float clipped = clippedWidth(started.shapes.get(1), resolution);
            assertEquals(1f, litPixels(image, 30, 50, 100, 20) / 45 / clipped, 0.04f, name + " clipped");
            // Its 4 rows full, nothing beside
            int x = LEFT + 50 * FACTOR, y = TOP + 20 * FACTOR;
            assertEquals(WHITE, rgb(image, x, y - 2 * FACTOR), name);
            assertEquals(WHITE, rgb(image, x, y + 2 * FACTOR - 1), name);
            assertEquals(BLACK, rgb(image, x, y - 3 * FACTOR), name);
            assertEquals(BLACK, rgb(image, x, y + 3 * FACTOR), name);
        });
    }

    // Prepared out of the drawing, the viewport being the one of the window: the geometry of the first draw
    @Test
    void aPreparedSVGIsTheOneOfTheSurfaceOfTheView(SceneRunner runner) {
        ShapesScene started = start(runner, scene -> { });
        try (Views.Scope ignored = Views.enter(started)) {
            SVGRenderer svg = new SVGRenderer(FIXED_CLIPPED);
            runner.engine().loadUntilDone();
            SVGData data = Views.engine().resources().getResource(SVGData.class, FIXED_CLIPPED);
            SVGGeometryCache.Entry entry = MainAccess.engine().svgGeometries(Views.engine()).entry(data);
            assertEquals(0, entry.pixelScales().length);
            svg.prepare();
            assertArrayEquals(new int[]{FACTOR}, entry.pixelScales());
            svg.unload();
        }
    }

    // The width in virtual pixels of the stroke of 4 of a file drawn at its size, turned into a fill in pixels of its
    // level (up to a factor sqrt(2) from those of the surface)
    private static float clippedWidth(Renderer file, ESurfaceResolution resolution) {
        int pixels = resolution == ESurfaceResolution.VIRTUAL ? 1 : FACTOR;
        return 4 * pixels * StrokeOutline.LevelPixel(((SVGRenderer) file).getDrawnDetailLevel());
    }

    private static SVGTextureCache textures(ShapesScene scene) {
        try (Views.Scope ignored = Views.enter(scene)) {
            return MainAccess.engine().svgTextures(Views.engine());
        }
    }

    // Draws until the images of the files are made
    private static void untilImages(SceneRunner runner, ShapesScene scene) {
        for (int round = 0; round < 12; ++round) {
            if (scene.shapes.stream().allMatch(svg -> ((SVGRenderer) svg).getTextureWidth() > 0))
                return;
            runner.engine().loadUntilDone();
            runner.frames(1);
        }
        fail("Images not made: " + textures(scene).pendingRequests() + " requests");
    }

    // Two frames of 30 x 20 whose non-scaling stroke is 4 wide, the second one cut at half its height by a clip (turned
    // into a fill), drawn through an image: as wide as in vector, but for the shrinking of the image (up to sqrt(2)) for
    // the first one, the steps of its level for the second one
    @Test
    void nonScalingStrokesOfAnSVGImageAreInVirtualPixels(SceneRunner runner) {
        ShapesScene started = start(runner, scene -> scene.add(FIXED_FRAME, 30, 30).setDrawMode(ESVGDrawMode.TEXTURE));
        SVGTextureCache textures = textures(started);
        everywhere(runner, started, (resolution, name) -> {
            untilImages(runner, started);
            CapturedImage image = runner.capture();
            int pixels = resolution == ESurfaceResolution.VIRTUAL ? 1 : FACTOR;
            SVGTextureImage made = textures.images().get(0);
            assertEquals(1, textures.images().size(), name);
            assertEquals(pixels, made.key().pixelScale(), name);
            // 100 long
            float extruded = litPixels(image, 30, 30, 50, 40) / 100;
            assertTrue(extruded > 4 / 1.45f && extruded < 4.1f, name + " extruded " + extruded);
            float expected = 4 * pixels * StrokeOutline.LevelPixel(made.madeLevel());
            // Its top and the half of its sides: 50 long (its outline half a pixel of the level in, its fringe a pixel
            // of the image: a little wider)
            assertEquals(1f, litPixels(image, 80, 30, 50, 40) / 50 / expected, 0.15f, name + " clipped");
        });
    }

    // An image of a fixed size is stretched with the draw, its strokes too: the same one on every surface
    @Test
    void anSVGImageOfAFixedSizeIsTheSameOnEverySurface(SceneRunner runner) {
        ShapesScene started = start(runner, scene -> scene.add(FIXED_FRAME, 30, 30)
                .setDrawMode(ESVGDrawMode.TEXTURE).setTextureSize(200, 80));
        SVGTextureCache textures = textures(started);
        float[] virtual = new float[1];
        everywhere(runner, started, (resolution, name) -> {
            untilImages(runner, started);
            float lit = litPixels(runner.capture(), 30, 30, 100, 40);
            if (resolution == ESurfaceResolution.VIRTUAL)
                virtual[0] = lit;
            assertEquals(1, textures.images().size(), name);
            assertEquals(1, textures.images().get(0).key().pixelScale(), name);
            assertEquals(1, textures.totalRasterized(), name);
            // But for the filter of its texels
            assertEquals(1f, lit / virtual[0], 0.1f, name);
        });
    }

    // Files outside the view but for their stroke, which enters it by half a virtual pixel (extruded: its axis farther
    // from the view than a margin that counts its width in pixels of the surface) and by 1
    @Test
    void aNonScalingStrokeThatEntersTheViewIsNotCulled(SceneRunner runner) {
        ShapesScene started = start(runner, scene -> {
            scene.add(FIXED_LINE, 30, -11.5f);
            scene.add(FIXED_CLIPPED, 30, HEIGHT - 9);
        });
        everywhere(runner, started, (resolution, name) -> {
            CapturedImage image = runner.capture();
            assertEquals(0.5f, litPixels(image, 30, 0, 100, 5) / 90, 0.1f, name + " extruded");
            assertEquals(clippedWidth(started.shapes.get(1), resolution) / 2 - 1,
                    litPixels(image, 30, HEIGHT - 5, 100, 5) / 45, 0.15f, name + " clipped");
        });
    }

    // Shapes wholly outside the view, whose stroke alone enters it by 2 virtual pixels: never culled
    @Test
    void aStrokeThatEntersTheViewIsNotCulled(SceneRunner runner) {
        ShapesScene started = start(runner, scene -> {
            scene.add(rectangle(30, 10), -34, 5, 6, false).setStrokeAlignment(EStrokeAlignment.OUTER);
            scene.add(new PointsRenderer().setPointShape(EPointShape.SQUARE).setPointSize(10)
                    .setPoints(points(0, 0)), -9, 35, 6, false).setStrokeAlignment(EStrokeAlignment.OUTER);
            scene.add(new PolylineRenderer().setPoints(points(0, 0, 0, 10)), -4, 55, 12, false);
            scene.add(new PolylineRenderer().setPoints(points(0, 0, 0, 10)), -4, 80, 12, false)
                    .setStrokeColor(new Color4f(1f, 1f, 1f, 0.5f));
        });
        int[] rows = {10, 35, 60, 85};

        everywhere(runner, started, (resolution, name) -> {
            CapturedImage image = runner.capture();
            for (int row : rows) {
                int y = TOP + row * FACTOR + 1;
                int lit = rgb(image, LEFT, y);
                assertTrue(row == rows[3] ? lit != BLACK : lit == WHITE, name + " row " + row);
                assertEquals(lit, rgb(image, LEFT + 2 * FACTOR - 1, y), name + " row " + row);
                assertEquals(BLACK, rgb(image, LEFT + 2 * FACTOR, y), name + " row " + row);
            }
        });
    }
}
