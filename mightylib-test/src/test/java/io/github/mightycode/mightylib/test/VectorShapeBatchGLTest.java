package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.path.EFillRule;
import io.github.mightycode.mightylib.graphics.path.VectorPath;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.BatchFormats;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.EBatch2DMode;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.ArcRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.ArrowRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.CircleRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EPointShape;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EStrokeCap;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EStrokeJoin;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EStrokeAlignment;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EStrokeUnit;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EllipseRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.GridRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.HexagonRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.PointsRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.PathRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.PolygonRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.PolylineRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RegularPolygonRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RoundedRectangleRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.TriangleRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.VectorShape2DRenderer;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.test.BatchPictures.Capture;
import io.github.mightycode.mightylib.test.BatchPictures.Pattern;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.Polygon;
import org.joml.Vector2f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

import static io.github.mightycode.mightylib.test.BatchPictures.inScene;
import static org.junit.jupiter.api.Assertions.*;

// The vector shapes in the 2D batch (one instance per shape, per point): the picture drawn alone in every mode. The
// source of the test adds a shape of a project (shaders/test/diamond2DF.glsl): its own batch program, and the same
// linked by mistake to the common program of the shapes of the engine
@MightySceneTest(config = VectorShapeBatchGLTest.Config.class, sources = "src/test/sources/projectshape")
class VectorShapeBatchGLTest {
    private static final EStrokeAlignment[] ALIGNMENTS = EStrokeAlignment.values();
    // The shaders of the shape of a project, in the source of the test
    private static final String DIAMOND = "kitDiamond2D";
    private static final String DIAMOND_BATCH = "kitDiamond2DBatch";
    private static final String DIAMOND_IN_COMMON = "kitDiamondInCommon2D";

    // The batch program of the shape of the project reads the format of the shapes, as a game registers it
    static final class Plugin implements IPlugin {
        @Override
        public String namespace() {
            return "kitshapes";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.shaders().batchFormat(DIAMOND_BATCH, BatchFormats.SHAPE);
        }
    }

    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return new SceneRunnerTest.Config().get().addPlugin(new Plugin());
        }
    }

    // A shape of a project: its fragment shader gives its distance, nothing more
    static final class DiamondRenderer extends VectorShape2DRenderer {
        DiamondRenderer(String shaderName) {
            super(shaderName);
        }
    }

    // Every shape of the engine: strokes of each alignment and unit, turned, mirrored, textured, sharp
    static List<VectorShape2DRenderer> picture(Pattern pattern) {
        List<VectorShape2DRenderer> shapes = new ArrayList<>();
        shapes.add(new CircleRenderer());
        shapes.add(new EllipseRenderer());
        shapes.add(new RoundedRectangleRenderer().setCornerRadii(4, 12, 20, 0));
        shapes.add(new TriangleRenderer().setVertices(new Vector2f(0, 0), new Vector2f(1, 0.3f),
                new Vector2f(0.4f, 1)));
        shapes.add(new ArcRenderer().setInnerRatio(0.5f).setAngles(0.3f, 4f));
        shapes.add(new RegularPolygonRenderer(5).setStartAngle(0.2f));
        shapes.add(new HexagonRenderer());
        shapes.add(new CircleRenderer());
        shapes.add(new EllipseRenderer());

        for (int i = 0; i < shapes.size(); ++i) {
            VectorShape2DRenderer shape = shapes.get(i);
            // A negative size mirrors the shape
            shape.setSizePix(i == 3 ? -110 : 110 + i * 6, i == 5 ? -80 : 80 + i * 4);
            shape.setPosition(new Vector2f(90 + (i % 5) * 170, 110 + (i / 5) * 200));
            shape.setRotationZ(i * 0.35f - 0.7f);
            shape.setColorMode(new Color4f(0.1f * i, 0.9f - 0.08f * i, 0.4f, i % 2 == 0 ? 1f : 0.6f));
            shape.setStrokeWidth(i % 3 == 0 ? 0 : 3 + i);
            shape.setStrokeColor(new Color4f(1f, 0.3f, 0.1f * i, 1f));
            shape.setStrokeAlignment(ALIGNMENTS[i % ALIGNMENTS.length]);
            shape.setStrokeUnit(i % 2 == 0 ? EStrokeUnit.WORLD : EStrokeUnit.VIRTUAL_PIXELS);
        }

        // Textured (tinted), a part of the texture; sharp edges
        shapes.get(7).setMainTextureChannel(pattern);
        shapes.get(7).setTexturePosition(new Vector4f(0.1f, 0.8f, 0.2f, 0.9f));
        shapes.get(8).setAntialiasing(false);

        GridRenderer grid = new GridRenderer().setSpacing(17, 23).setGridOrigin(new Vector2f(3, 5));
        grid.setSizePix(300, 160);
        grid.setPosition(new Vector2f(700, 480));
        grid.setRotationZ(0.2f);
        shapes.add(grid);

        PointsRenderer points = new PointsRenderer().setPointSize(14).setPointShape(EPointShape.SQUARE);
        for (int i = 0; i < 12; ++i)
            points.addPoint(new Vector2f(i * 22, (i % 4) * 15));
        points.setPosition(new Vector2f(150, 480));
        points.setRotationZ(-0.3f);
        points.setStrokeWidth(2);
        points.setColorMode(new Color4f(0.2f, 0.5f, 1f, 1f));
        shapes.add(points);

        PointsRenderer round = new PointsRenderer().setPointSize(10);
        for (int i = 0; i < 8; ++i)
            round.addPoint(new Vector2f(i * 18, i * 6));
        round.setPosition(new Vector2f(420, 560));
        round.setStrokeWidth(1.5f);
        round.setStrokeUnit(EStrokeUnit.VIRTUAL_PIXELS);
        round.setStrokeAlignment(EStrokeAlignment.OUTER);
        shapes.add(round);
        return shapes;
    }

    /*
     * The batch program of a material is asked at its first batched draw, then loaded with the time of the frames
     * (drawn alone meanwhile): one batched display, then frames
     */
    static void requestBatchPrograms(SceneRunner runner, io.github.mightycode.mightylib.scenes.Scene scene,
                                             List<? extends VectorShape2DRenderer> shapes) {
        runner.frames(8);
        try (Views.Scope ignored = Views.enter(scene)) {
            Capture capture = new Capture(runner);
            Views.engine().setBatch2DMode(EBatch2DMode.ORPHAN);
            capture.draw(() -> shapes.forEach(VectorShape2DRenderer::display));
        }
        runner.frames(8);
    }

    @Test
    void eachShapeIsDrawnAsAlone(SceneRunner runner) {
        inScene(runner, scene -> {
            List<VectorShape2DRenderer> shapes;
            Pattern pattern;
            try (Views.Scope ignored = Views.enter(scene)) {
                pattern = new Pattern();
                shapes = picture(pattern);
            }
            requestBatchPrograms(runner, scene, shapes);

            try (Views.Scope ignored = Views.enter(scene)) {
                Capture capture = new Capture(runner);
                Runnable drawing = () -> shapes.forEach(VectorShape2DRenderer::display);
                capture.assertEveryModeDrawsTheSame(drawing);

                // Every shape batched: each a draw of instances (the shapes of one state together)
                Views.engine().setBatch2DMode(EBatch2DMode.ORPHAN);
                capture.draw(drawing);
                assertEquals(shapes.size(), scene.batch2D().lastFrameDraws());
                assertEquals(0, scene.batch2D().lastFrameBarriers());
                assertEquals(scene.batch2D().lastFrameDrawCalls(), scene.batch2D().lastFrameInstancedDrawCalls());
                assertTrue(scene.batch2D().lastFrameFormatCalls().containsKey("shape"));
                assertTrue(scene.batch2D().lastFrameFormatCalls().containsKey("point"));
            }

            try (Views.Scope ignored = Views.enter(scene)) {
                shapes.forEach(VectorShape2DRenderer::unload);
                pattern.delete();
            }
        });
    }

    // Many circles of one look: one draw call
    @Test
    void equalShapesAreOneDrawCall(SceneRunner runner) {
        inScene(runner, scene -> {
            List<CircleRenderer> circles = new ArrayList<>();
            try (Views.Scope ignored = Views.enter(scene)) {
                for (int i = 0; i < 40; ++i) {
                    CircleRenderer circle = new CircleRenderer();
                    circle.setSizePix(12, 12);
                    circle.setPosition(new Vector2f(10 + i * 15, 40));
                    circle.setColorMode(new Color4f(i / 40f, 0.5f, 0.5f, 1f));
                    circle.setStrokeWidth(i % 4);
                    circles.add(circle);
                }
            }
            requestBatchPrograms(runner, scene, circles);

            try (Views.Scope ignored = Views.enter(scene)) {
                Capture capture = new Capture(runner);
                Views.engine().setBatch2DMode(EBatch2DMode.ORPHAN);
                capture.draw(() -> circles.forEach(CircleRenderer::display));
                assertEquals(40, scene.batch2D().lastFrameDraws());
                assertEquals(1, scene.batch2D().lastFrameDrawCalls());
            }

            try (Views.Scope ignored = Views.enter(scene)) {
                circles.forEach(CircleRenderer::unload);
            }
        });
    }

    // The seven shapes of the engine mixed, another kind at each draw (strokes of each alignment and unit, sharp
    // edges, turned): one draw call of the common program, the picture drawn alone, zoomed in too
    @Test
    void mixedShapesAreOneDrawCall(SceneRunner runner) {
        inScene(runner, scene -> {
            List<VectorShape2DRenderer> shapes = new ArrayList<>();
            try (Views.Scope ignored = Views.enter(scene)) {
                for (int i = 0; i < 21; ++i) {
                    VectorShape2DRenderer shape;
                    switch (i % 7) {
                        case 0:
                            shape = new RoundedRectangleRenderer().setCornerRadii(3, 9, 15, 0);
                            break;
                        case 1:
                            shape = new CircleRenderer();
                            break;
                        case 2:
                            shape = new EllipseRenderer();
                            break;
                        case 3:
                            shape = new TriangleRenderer();
                            break;
                        case 4:
                            shape = new ArcRenderer().setInnerRatio(0.4f).setAngles(0.2f * i, 3.5f);
                            break;
                        case 5:
                            shape = i == 12 ? new HexagonRenderer() : new RegularPolygonRenderer(3 + i % 5);
                            break;
                        default:
                            shape = new GridRenderer().setSpacing(9, 13);
                            break;
                    }
                    shape.setSizePix(60 + (i % 4) * 9, 44 + (i % 3) * 11);
                    shape.setPosition(new Vector2f(50 + (i % 7) * 125, 70 + (i / 7) * 150));
                    shape.setRotationZ(i * 0.3f - 1f);
                    shape.setColorMode(new Color4f(0.04f * i, 0.8f - 0.03f * i, 0.5f, i % 4 == 0 ? 0.7f : 1f));
                    shape.setStrokeWidth(i % 3 == 0 ? 0 : 2 + i % 4);
                    shape.setStrokeColor(new Color4f(1f, 0.25f, 0.04f * i, 1f));
                    shape.setStrokeAlignment(ALIGNMENTS[i % ALIGNMENTS.length]);
                    shape.setStrokeUnit(i % 2 == 0 ? EStrokeUnit.WORLD : EStrokeUnit.VIRTUAL_PIXELS);
                    shape.setAntialiasing(i % 5 != 2);
                    shapes.add(shape);
                }
            }
            // Freed even when a comparison fails (the reference of a new driver): the next tests see no leak
            try {
                requestBatchPrograms(runner, scene, shapes);

                try (Views.Scope ignored = Views.enter(scene)) {
                    Capture capture = new Capture(runner);
                    Runnable drawing = () -> shapes.forEach(VectorShape2DRenderer::display);
                    capture.assertEveryModeDrawsTheSame(drawing);
                    // The modes agree with each other; the picture alone also agrees with the series of the machine
                    // (a fault shared by every mode, a wrong stroke or shape, would pass the comparison of the modes)
                    Views.engine().setBatch2DMode(EBatch2DMode.OFF);
                    ReferenceImages.assertMatches(capture.draw(drawing).image(),
                            "VectorShapeBatch-mixed");

                    Camera2D camera = scene.camera2D();
                    camera.setZoomLevel(1.6f);
                    capture.assertEveryModeDrawsTheSame(drawing);
                    camera.setZoomLevel(1f);

                    Views.engine().setBatch2DMode(EBatch2DMode.ORPHAN);
                    capture.draw(drawing);
                    assertEquals(shapes.size(), scene.batch2D().lastFrameDraws());
                    assertEquals(1, scene.batch2D().lastFrameDrawCalls());
                }
            } finally {
                try (Views.Scope ignored = Views.enter(scene)) {
                    shapes.forEach(VectorShape2DRenderer::unload);
                }
            }
        });
    }

    // Pixels of exactly the color (r, g, b)
    private static int pixelsOf(CapturedDrawing picture, int r, int g, int b) {
        int rgb = (r << 16) | (g << 8) | b;
        int count = 0;
        for (int y = 0; y < picture.height(); ++y) {
            for (int x = 0; x < picture.width(); ++x) {
                if (picture.image().rgb(x, y) == rgb)
                    ++count;
            }
        }
        return count;
    }

    // A shape of a project with its own batch program between two circles: three series, the picture drawn alone;
    // linked to the common program instead, its quad is magenta
    @Test
    void aShapeOfAProjectKeepsItsOwnProgram(SceneRunner runner) {
        inScene(runner, scene -> {
            List<VectorShape2DRenderer> shapes = new ArrayList<>();
            DiamondRenderer inCommon;
            try (Views.Scope ignored = Views.enter(scene)) {
                for (int i = 0; i < 3; ++i) {
                    VectorShape2DRenderer shape = i == 1 ? new DiamondRenderer(DIAMOND) : new CircleRenderer();
                    shape.setSizePix(120, 90);
                    shape.setPosition(new Vector2f(80 + i * 200, 120));
                    shape.setRotationZ(0.3f * i);
                    shape.setColorMode(new Color4f(0.3f * i, 0.7f, 0.2f, 1f));
                    shape.setStrokeWidth(4);
                    shape.setStrokeColor(new Color4f(1f, 0.9f, 0.1f, 1f));
                    shapes.add(shape);
                }
                inCommon = new DiamondRenderer(DIAMOND_IN_COMMON);
                inCommon.setSizePix(100, 100);
                inCommon.setPosition(new Vector2f(300, 400));
                inCommon.setColorMode(new Color4f(0.1f, 0.2f, 0.9f, 1f));
            }
            List<VectorShape2DRenderer> all = new ArrayList<>(shapes);
            all.add(inCommon);
            requestBatchPrograms(runner, scene, all);

            try (Views.Scope ignored = Views.enter(scene)) {
                Capture capture = new Capture(runner);
                Runnable drawing = () -> shapes.forEach(VectorShape2DRenderer::display);
                capture.assertEveryModeDrawsTheSame(drawing);

                Views.engine().setBatch2DMode(EBatch2DMode.ORPHAN);
                capture.draw(drawing);
                assertEquals(3, scene.batch2D().lastFrameDraws());
                assertEquals(3, scene.batch2D().lastFrameDrawCalls());

                // Alone: the diamond; in the common program: its whole quad magenta
                Views.engine().setBatch2DMode(EBatch2DMode.OFF);
                assertEquals(0, pixelsOf(capture.draw(inCommon::display), 255, 0, 255));
                Views.engine().setBatch2DMode(EBatch2DMode.ORPHAN);
                CapturedDrawing batched = capture.draw(inCommon::display);
                assertEquals(1, scene.batch2D().lastFrameDraws());
                assertTrue(pixelsOf(batched, 255, 0, 255) >= 100 * 100, pixelsOf(batched, 255, 0, 255) + " magenta");
            }

            try (Views.Scope ignored = Views.enter(scene)) {
                all.forEach(VectorShape2DRenderer::unload);
            }
        });
    }

    // Polylines of each join and cap, closed, an arrow, polygons filled and stroked (one textured): per vertex values
    static List<VectorShape2DRenderer> strokes(Pattern pattern) {
        List<VectorShape2DRenderer> shapes = new ArrayList<>();
        EStrokeJoin[] joins = EStrokeJoin.values();
        EStrokeCap[] caps = EStrokeCap.values();
        for (int i = 0; i < 6; ++i) {
            List<Vector2f> points = new ArrayList<>();
            for (int p = 0; p < 5; ++p)
                points.add(new Vector2f(p * 30, (p % 2) * (25 + i * 6)));
            PolylineRenderer line = new PolylineRenderer().setPoints(points).setCap(caps[i % caps.length])
                    .setClosed(i == 5);
            line.setJoin(joins[i % joins.length]);
            line.setPosition(new Vector2f(60 + (i % 3) * 230, 60 + (i / 3) * 140));
            line.setRotationZ(0.2f * i);
            line.setStrokeWidth(4 + i * 2);
            line.setStrokeUnit(i % 2 == 0 ? EStrokeUnit.WORLD : EStrokeUnit.VIRTUAL_PIXELS);
            line.setStrokeColor(new Color4f(0.15f * i, 0.8f, 1f - 0.1f * i, i == 2 ? 0.5f : 1f));
            line.setAntialiasing(i != 4);
            shapes.add(line);
        }

        ArrowRenderer arrow = new ArrowRenderer().setLine(new Vector2f(0, 0), new Vector2f(160, 40))
                .setHead(30, 24, true);
        arrow.setPosition(new Vector2f(700, 100));
        arrow.setStrokeWidth(5);
        arrow.setStrokeColor(new Color4f(1f, 0.9f, 0.2f, 1f));
        shapes.add(arrow);

        Polygon concave = Polygon.CreateBuilder()
                .addVertex(new Vector2f(0, 0)).addVertex(new Vector2f(1, 0.4f)).addVertex(new Vector2f(2, 0))
                .addVertex(new Vector2f(1.6f, 1)).addVertex(new Vector2f(2, 2)).addVertex(new Vector2f(0.2f, 1.6f))
                .build();
        // A five-pointed star drawn in one go, its edges crossing: full under NON_ZERO, hollow under EVEN_ODD
        Polygon.PolygonBuilder star = Polygon.CreateBuilder();
        for (int k = 0; k < 5; ++k) {
            double angle = Math.PI / 2 + k * 4 * Math.PI / 5;
            star.addVertex(new Vector2f((float) Math.cos(angle), (float) Math.sin(angle)));
        }
        for (int i = 0; i < 2; ++i) {
            PolygonRenderer polygon = new PolygonRenderer(star.build()).setFillRule(i == 0 ? EFillRule.NON_ZERO
                    : EFillRule.EVEN_ODD);
            polygon.setSizePix(110, 110);
            polygon.setPosition(new Vector2f(740 + i * 130, 260));
            polygon.setColorMode(new Color4f(0.95f, 0.75f, 0.1f, 1f));
            polygon.setStrokeWidth(2);
            polygon.setStrokeColor(new Color4f(0.4f, 0.2f, 0.1f, 1f));
            shapes.add(polygon);
        }

        // Dashes: a polyline in virtual pixels with round caps and an offset, an arrow and a polygon outline in world
        // units
        List<Vector2f> zigzag = new ArrayList<>();
        for (int p = 0; p < 6; ++p)
            zigzag.add(new Vector2f(p * 40, (p % 2) * 30));
        PolylineRenderer dashed = new PolylineRenderer().setPoints(zigzag).setCap(EStrokeCap.ROUND);
        dashed.setDashes(14, 8, 4, 8);
        dashed.setDashOffset(5);
        dashed.setPosition(new Vector2f(60, 470));
        dashed.setStrokeWidth(5);
        dashed.setStrokeUnit(EStrokeUnit.VIRTUAL_PIXELS);
        dashed.setStrokeColor(new Color4f(0.2f, 0.9f, 0.4f, 1f));
        shapes.add(dashed);
        ArrowRenderer dashedArrow = new ArrowRenderer().setLine(new Vector2f(0, 0), new Vector2f(140, -30))
                .setHead(24, 20, false);
        dashedArrow.setDashes(10);
        dashedArrow.setPosition(new Vector2f(340, 480));
        dashedArrow.setStrokeWidth(4);
        dashedArrow.setStrokeColor(new Color4f(1f, 0.5f, 0.2f, 1f));
        shapes.add(dashedArrow);
        PolygonRenderer dashedPolygon = new PolygonRenderer(concave);
        dashedPolygon.setDashes(12, 6);
        dashedPolygon.setSizePix(100, 80);
        dashedPolygon.setPosition(new Vector2f(620, 470));
        dashedPolygon.setColorMode(new Color4f(0.2f, 0.3f, 0.8f, 0.6f));
        dashedPolygon.setStrokeWidth(4);
        dashedPolygon.setStrokeColor(new Color4f(0.95f, 0.95f, 0.95f, 1f));
        shapes.add(dashedPolygon);

        // A path of curves with a hole (an arc walked the other way), and an open curve stroked alone in dashes
        VectorPath ring = new VectorPath.Builder().moveTo(0, 40).cubicTo(0, -10, 90, -15, 100, 30)
                .quadTo(110, 90, 40, 85).cubicTo(10, 82, 0, 70, 0, 40).close()
                .moveTo(70, 45).arcTo(20, 20, 0, true, false, 69, 44).close().build();
        PathRenderer path = new PathRenderer(ring).setCap(EStrokeCap.ROUND);
        path.setSizePix(150, 120);
        path.setPosition(new Vector2f(110, 300));
        path.setRotationZ(-0.25f);
        path.setColorMode(new Color4f(0.5f, 0.2f, 0.8f, 0.9f));
        path.setStrokeWidth(3);
        path.setStrokeColor(new Color4f(0.1f, 0.1f, 0.1f, 1f));
        shapes.add(path);
        PathRenderer wave = new PathRenderer(new VectorPath.Builder().moveTo(0, 0).cubicTo(30, -40, 60, 40, 90, 0)
                .cubicTo(120, -40, 150, 40, 180, 0).build()).setCap(EStrokeCap.SQUARE);
        wave.setDashes(9, 5);
        wave.setPosition(new Vector2f(500, 250));
        wave.setColorMode(new Color4f(0f, 0f, 0f, 0f));
        wave.setStrokeWidth(3);
        wave.setStrokeUnit(EStrokeUnit.VIRTUAL_PIXELS);
        wave.setStrokeColor(new Color4f(0.9f, 0.3f, 0.9f, 1f));
        shapes.add(wave);

        // Last: the textured polygon ends the run of untextured strokes
        for (int i = 0; i < 2; ++i) {
            PolygonRenderer polygon = new PolygonRenderer(concave);
            polygon.setSizePix(i == 0 ? 120 : -90, 100);
            polygon.setPosition(new Vector2f(300 + i * 260, 380));
            polygon.setRotationZ(0.3f - 0.5f * i);
            polygon.setColorMode(new Color4f(0.3f, 0.6f * i, 0.9f, 0.8f));
            polygon.setStrokeWidth(3 + 3 * i);
            polygon.setStrokeColor(new Color4f(0.9f, 0.2f, 0.4f, 1f));
            if (i == 1)
                polygon.setMainTextureChannel(pattern);
            shapes.add(polygon);
        }
        return shapes;
    }

    // A semi-transparent line that crosses itself, and an arrow whose filled head meets its line: each blended once,
    // so the inside of the strokes has a single color (it would be brighter where two triangles overlap); opaque
    // again, extruded by the shader, the inside has a single color too
    @Test
    void semiTransparentStrokesBlendOnce(SceneRunner runner) {
        inScene(runner, scene -> {
            List<VectorShape2DRenderer> shapes = new ArrayList<>();
            try (Views.Scope ignored = Views.enter(scene)) {
                PolylineRenderer cross = new PolylineRenderer().setPoints(List.of(new Vector2f(0, 0),
                        new Vector2f(120, 120), new Vector2f(120, 0), new Vector2f(0, 120)));
                cross.setPosition(new Vector2f(100, 100));
                cross.setStrokeWidth(24);
                cross.setStrokeColor(new Color4f(1f, 1f, 1f, 0.5f));
                shapes.add(cross);
                ArrowRenderer arrow = new ArrowRenderer().setLine(new Vector2f(0, 0), new Vector2f(220, 0))
                        .setHead(70, 70, true);
                arrow.setPosition(new Vector2f(320, 160));
                arrow.setStrokeWidth(24);
                arrow.setStrokeColor(new Color4f(1f, 1f, 1f, 0.5f));
                shapes.add(arrow);
            }
            requestBatchPrograms(runner, scene, shapes);

            try (Views.Scope ignored = Views.enter(scene)) {
                Capture capture = new Capture(runner);
                Runnable drawing = () -> shapes.forEach(VectorShape2DRenderer::display);
                capture.assertEveryModeDrawsTheSame(drawing);
                assertOneColorInside(capture.draw(drawing), "semi-transparent");

                // Zoomed in: the same, the strokes in world units grow
                scene.camera2D().setZoomLevel(1.5f);
                assertOneColorInside(capture.draw(drawing), "zoomed in");
                scene.camera2D().setZoomLevel(1f);
            }

            try (Views.Scope ignored = Views.enter(scene)) {
                shapes.forEach(VectorShape2DRenderer::unload);
            }
        });
    }

    // A semi-transparent stroke, turned into a fill with its outline half a pixel in, has the width of the opaque one,
    // with and without antialiasing (its fringe draws that half pixel full without)
    @Test
    void aSemiTransparentStrokeHasItsWidthWithAndWithoutAntialiasing(SceneRunner runner) {
        inScene(runner, scene -> {
            PolylineRenderer line;
            try (Views.Scope ignored = Views.enter(scene)) {
                line = new PolylineRenderer().setPoints(List.of(new Vector2f(0, 0), new Vector2f(200, 0)));
                line.setCap(EStrokeCap.BUTT);
                line.setPosition(new Vector2f(150, 200));
                line.setStrokeWidth(8);
            }
            requestBatchPrograms(runner, scene, List.of(line));

            try (Views.Scope ignored = Views.enter(scene)) {
                try {
                    Capture capture = new Capture(runner);
                    float[] widths = new float[4];
                    for (int i = 0; i < 4; ++i) {
                        float alpha = i < 2 ? 1f : 0.5f;
                        line.setStrokeColor(new Color4f(1f, 1f, 1f, alpha));
                        line.setAntialiasing(i % 2 == 0);
                        // 200 pixels long
                        widths[i] = (float) (coveredArea(capture.draw(line::display)) / alpha / 200);
                    }
                    String report = "widths in pixels (opaque, opaque without antialiasing, semi-transparent, "
                            + "semi-transparent without antialiasing) " + Arrays.toString(widths);
                    for (float width : widths)
                        assertEquals(8f, width, 0.5f, report);
                } finally {
                    line.unload();
                }
            }
        });
    }

    // The covered area in pixels of a white drawing: the red above the background, a full pixel at white
    private static double coveredArea(CapturedDrawing picture) {
        int background = (picture.background() >>> 16) & 0xFF;
        double area = 0;
        for (int y = 0; y < picture.height(); ++y) {
            for (int x = 0; x < picture.width(); ++x) {
                int red = (picture.image().rgb(x, y) >>> 16) & 0xFF;
                area += Math.max(0, red - background) / (double) (255 - background);
            }
        }
        return area;
    }

    // The most common red among the drawn pixels is the one of the inside of the strokes: none is brighter
    private static void assertOneColorInside(CapturedDrawing picture, String what) {
        int[] reds = new int[256];
        for (int y = 0; y < picture.height(); ++y) {
            for (int x = 0; x < picture.width(); ++x) {
                int rgb = picture.image().rgb(x, y);
                if (rgb != picture.background())
                    reds[(rgb >> 16) & 0xFF]++;
            }
        }
        int common = 0, brightest = 0;
        for (int red = 0; red < 256; ++red) {
            if (reds[red] > reds[common])
                common = red;
            if (reds[red] > 0)
                brightest = red;
        }
        assertTrue(reds[common] > 3000, what + ": the inside is not of one color: " + reds[common] + " pixels of red "
                + common);
        assertTrue(brightest <= common + 2, what + ": pixels of red " + brightest + " brighter than the inside ("
                + common + "): blended twice");
    }

    @Test
    void geometricShapesAreDrawnAsAlone(SceneRunner runner) {
        inScene(runner, scene -> {
            List<VectorShape2DRenderer> shapes;
            Pattern pattern;
            try (Views.Scope ignored = Views.enter(scene)) {
                pattern = new Pattern();
                shapes = strokes(pattern);
            }
            requestBatchPrograms(runner, scene, shapes);

            try (Views.Scope ignored = Views.enter(scene)) {
                Capture capture = new Capture(runner);
                Runnable drawing = () -> shapes.forEach(VectorShape2DRenderer::display);
                capture.assertEveryModeDrawsTheSame(drawing);

                // Zoomed in: the widths in virtual pixels stay, the others grow
                Camera2D camera = scene.camera2D();
                camera.setZoomLevel(1.7f);
                capture.assertEveryModeDrawsTheSame(drawing);
                camera.setZoomLevel(1f);

                // Every shape in one draw call: the widths and colors are values of the vertices
                Views.engine().setBatch2DMode(EBatch2DMode.ORPHAN);
                capture.draw(drawing);
                assertEquals(shapes.size(), scene.batch2D().lastFrameDraws());
                assertEquals(0, scene.batch2D().lastFrameBarriers());
                assertTrue(scene.batch2D().lastFrameFormatCalls().get("stroke") <= 2,
                        scene.batch2D().lastFrameFormatCalls().toString());
            }

            try (Views.Scope ignored = Views.enter(scene)) {
                shapes.forEach(VectorShape2DRenderer::unload);
                pattern.delete();
            }
        });
    }
}
