package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.entities.SpriteComponent;
import io.github.mightycode.mightylib.graphics.renderer.Renderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawSortKeys;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.EBatch2DMode;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.IDrawSortKey;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.SharedGeometry2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.BatchAccess;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.Batches2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.SVGElementState;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.SVGRenderer;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.svg.SVGDataLoader;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.test.BatchPictures.Capture;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;
import org.joml.Vector2i;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static io.github.mightycode.mightylib.test.BatchPictures.inScene;
import static org.junit.jupiter.api.Assertions.*;

/*
 * The SVG files drawn by SVGRenderer (src/test/sources/svg): drawn alone = batched in every mode, the files of one
 * state in one draw call, nothing before the first geometry, the nearest level while a level builds, currentColor and
 * opacity, the strokes in pixels at two zooms, the culling, no allocation per draw; the handles of the elements, and
 * the geometry of its own a renderer draws for a trim, a dash offset and a clip that moves (its range given back)
 */
@MightySceneTest(config = SVGRendererGLTest.Config.class, sources = "src/test/sources/svg")
class SVGRendererGLTest {
    // Fills (a gradient), rounded rectangle, dashed circle and a polyline in a turned group of opacity 0.8, a polygon
    private static final String BADGE = "kitBadge";
    // A square of currentColor (#00ff00)
    private static final String TINT = "kitTint";
    // A white line of 90 x 4 units, its stroke in user units, then in pixels (non-scaling-stroke)
    private static final String LINE = "kitLine";
    private static final String FIXED_LINE = "kitFixedLine";
    // The badge, drawn by one test only: its first geometry is built there
    private static final String FIRST = "kitFirst";
    // The square of currentColor, prepared by one test only
    private static final String PREPARED = "kitPrepared";
    // A robot with ids (body, arm, eye copied twice by <use>, alert hidden), and the same with the values of the
    // handles of the tests written in it
    private static final String ROBOT = "kitRobot";
    private static final String ROBOT_WRITTEN = "kitRobotWritten";
    // A line under a rectangle, a dashed line, and the same with the trim and the dash offset of the tests written in
    // it
    private static final String TRIM = "kitTrim";
    private static final String TRIM_WRITTEN = "kitTrimWritten";
    // A group cut by a clip path, a square in it, and the same with the clip and the square moved
    private static final String CLIP = "kitClip";
    private static final String CLIP_WRITTEN = "kitClipWritten";
    // Each kind of SMIL animation (begun at 100 s), and the same with the values of 101 s written in it
    private static final String SMIL = "kitSmil";
    private static final String SMIL_WRITTEN = "kitSmilWritten";
    // Animations of the geometry (lengths of basic shapes, stroke width, dashes, d, points; begun at 100 s), and the
    // same with the values of 101 s written in it
    private static final String SMIL_GEOMETRY = "kitSmilGeometry";
    private static final String SMIL_GEOMETRY_WRITTEN = "kitSmilGeometryWritten";
    // Animations of gradients (stops, lengths, gradientTransform, through href; begun at 100 s), and the same with
    // the values of 101 s written in it
    private static final String SMIL_GRADIENT = "kitSmilGradient";
    private static final String SMIL_GRADIENT_WRITTEN = "kitSmilGradientWritten";
    private static final String[] FILES = {BADGE, TINT, LINE, FIXED_LINE};
    private static final EDirection[] REFERENCES = {EDirection.LeftUp, EDirection.None, EDirection.RightDown,
            EDirection.Up};

    static final class Plugin implements IPlugin {
        @Override
        public String namespace() {
            return "kitsvg";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.resources().add(new SVGDataLoader());
        }
    }

    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return new SceneRunnerTest.Config().get().addPlugin(new Plugin());
        }
    }

    // The files turned, stretched, mirrored, tinted, faded, sharp, at each reference point
    private static List<SVGRenderer> picture() {
        List<SVGRenderer> renderers = new ArrayList<>();
        for (int i = 0; i < 10; ++i) {
            SVGRenderer svg = new SVGRenderer(FILES[i % FILES.length]);
            svg.setX(90 + (i % 5) * 170);
            svg.setY(110 + (i / 5) * 200);
            svg.setReferenceDirection(REFERENCES[i % REFERENCES.length]);
            if (i % 3 == 1)
                svg.setSize(i == 4 ? -120 : 140, 90 + i * 5);
            svg.setRotationZ(i * 0.3f - 0.6f);
            if (i == 5)
                svg.setCurrentColor(new Color4f(1f, 0.2f, 0.6f, 1f));
            if (i == 6)
                svg.setOpacity(0.6f);
            if (i == 7)
                svg.setAntialiasing(false);
            renderers.add(svg);
        }
        return renderers;
    }

    // The renderers made in the scene, their geometries at the current view built and the batch program loaded
    private static <T> T ready(SceneRunner runner, Scene scene, Supplier<T> make,
                                                 Consumer<T> prepare) {
        T made;
        try (Views.Scope ignored = Views.enter(scene)) {
            made = make.get();
            prepare.accept(made);
        }
        runner.engine().loadUntilDone();
        runner.frames(2);
        return made;
    }

    private static void prepareAll(List<SVGRenderer> renderers) {
        renderers.forEach(SVGRenderer::prepare);
    }

    // The batch program is asked at the first batched draw, then loaded
    private static void requestBatchProgram(SceneRunner runner, Scene scene, List<SVGRenderer> renderers) {
        try (Views.Scope ignored = Views.enter(scene)) {
            Views.engine().setBatch2DMode(EBatch2DMode.ORPHAN);
            new Capture(runner).draw(() -> renderers.forEach(SVGRenderer::display));
        }
        runner.engine().loadUntilDone();
        runner.frames(8);
    }

    private static void unload(Scene scene, List<? extends Renderer> renderers) {
        try (Views.Scope ignored = Views.enter(scene)) {
            renderers.forEach(Renderer::unload);
        }
    }

    @Test
    void eachFileIsDrawnAsAloneInOneDrawCall(SceneRunner runner) {
        inScene(runner, scene -> {
            List<SVGRenderer> renderers = ready(runner, scene, SVGRendererGLTest::picture,
                    SVGRendererGLTest::prepareAll);
            requestBatchProgram(runner, scene, renderers);

            try (Views.Scope ignored = Views.enter(scene)) {
                Capture capture = new Capture(runner);
                Runnable drawing = () -> renderers.forEach(SVGRenderer::display);
                renderers.forEach(svg -> assertTrue(svg.isReady(), svg.getSVG().getDataName()));
                capture.assertEveryModeDrawsTheSame(drawing);

                // Every file of one state: one draw each, one call per run of draws of one file at one level (its
                // range of the shared geometry: no draw indirect in GL 3.3), in the order of the draws
                Views.engine().setBatch2DMode(EBatch2DMode.ORPHAN);
                capture.draw(drawing);
                DrawBatch2D batch = scene.batch2D();
                int ranges = 0;
                String previous = null;
                for (SVGRenderer svg : renderers) {
                    String range = svg.getSVG().getDataName() + "@" + svg.getDrawnDetailLevel();
                    if (!range.equals(previous))
                        ++ranges;
                    previous = range;
                }
                assertEquals(renderers.size(), batch.lastFrameDraws());
                assertEquals(ranges, batch.lastFrameDrawCalls());
                assertEquals(Integer.valueOf(ranges), batch.lastFrameFormatCalls().get("svg"));
            }
            unload(scene, renderers);
        });
    }

    // 100 draws of two files alternated: sorted by state, the draws of each file regrouped, one call per file
    @Test
    void alternatedFilesSortedByStateAreOneCallPerFile(SceneRunner runner) {
        inScene(runner, scene -> {
            List<SVGRenderer> renderers = ready(runner, scene, () -> {
                List<SVGRenderer> made = new ArrayList<>();
                for (int i = 0; i < 100; ++i) {
                    SVGRenderer svg = new SVGRenderer(i % 2 == 0 ? BADGE : TINT);
                    svg.setSize(24, 24);
                    svg.setX(20 + (i % 10) * 30);
                    svg.setY(20 + (i / 10) * 30);
                    made.add(svg);
                }
                return made;
            }, SVGRendererGLTest::prepareAll);
            requestBatchProgram(runner, scene, renderers);

            try (Views.Scope ignored = Views.enter(scene)) {
                DrawBatch2D batch = scene.batch2D();
                IDrawSortKey before = batch.getDrawSortKey();
                batch.setDrawSortKey(DrawSortKeys.layerThenState());
                try {
                    Capture capture = new Capture(runner);
                    Runnable drawing = () -> renderers.forEach(SVGRenderer::display);
                    capture.assertEveryModeDrawsTheSame(drawing);

                    Views.engine().setBatch2DMode(EBatch2DMode.ORPHAN);
                    capture.draw(drawing);
                    assertEquals(100, batch.lastFrameDraws());
                    assertEquals(2, batch.lastFrameDrawCalls());
                } finally {
                    batch.setDrawSortKey(before);
                }
            }
            unload(scene, renderers);
        });
    }

    // The size of the document from the construction of a loaded file, before any draw; setSize, then back to it
    @Test
    void theSizeIsTheOneOfTheDocumentFromTheStart(SceneRunner runner) {
        inScene(runner, scene -> {
            try (Views.Scope ignored = Views.enter(scene)) {
                SVGRenderer svg = new SVGRenderer(LINE);
                assertEquals(100f, svg.getWidth());
                assertEquals(20f, svg.getHeight());
                svg.setSize(50, 60);
                svg.setSVG(TINT);
                assertEquals(50f, svg.getWidth());
                svg.setSizeToDocument();
                assertEquals(40f, svg.getWidth());
                assertEquals(40f, svg.getHeight());
                svg.unload();
            }
        });
    }

    // The document in its pixels, divided by the pixels per unit of the camera of the renderer, followed when they
    // change; setSize stays in units
    @Test
    void theSizeOfTheDocumentIsDividedByThePixelsPerUnitOfTheCamera(SceneRunner runner) {
        inScene(runner, scene -> {
            try (Views.Scope ignored = Views.enter(scene)) {
                Camera2D units = scene.camera2D().copy();
                units.setPixelsPerUnit(16);
                SVGRenderer svg = new SVGRenderer(TINT);
                svg.setReferenceCamera(units);
                svg.setSizeToDocument();
                // 40 pixels at 16 per unit
                assertEquals(2.5f, svg.getWidth());
                assertEquals(2.5f, svg.getHeight());

                units.setPixelsPerUnit(20);
                svg.prepare();
                assertEquals(2f, svg.getWidth());

                svg.setSize(3, 4);
                units.setPixelsPerUnit(10);
                svg.prepare();
                assertEquals(3f, svg.getWidth());
                assertEquals(4f, svg.getHeight());
                svg.unload();
            }
        });
    }

    // Nothing drawn before the first geometry; a new size draws the nearest level built until its own one is built
    @Test
    void theNearestLevelIsDrawnWhileTheAskedOneBuilds(SceneRunner runner) {
        inScene(runner, scene -> {
            SVGRenderer svg;
            try (Views.Scope ignored = Views.enter(scene)) {
                svg = new SVGRenderer(FIRST);
                svg.setX(100);
                svg.setY(100);
                assertTrue(svg.getSVG().isLoaded());
                assertFalse(svg.isReady());

                Capture capture = new Capture(runner);
                Views.engine().setBatch2DMode(EBatch2DMode.ORPHAN);
                CapturedDrawing nothing = capture.draw(svg::display);
                assertEquals(0, nothing.drawnPixels());
                assertEquals(0, scene.batch2D().lastFrameDraws());
                // A pixel per unit of the file: the level 0
                assertEquals(0, svg.getDetailLevel());
            }
            runner.engine().loadUntilDone();
            requestBatchProgram(runner, scene, List.of(svg));

            try (Views.Scope ignored = Views.enter(scene)) {
                Capture capture = new Capture(runner);
                assertTrue(svg.isReady());
                CapturedDrawing first = capture.draw(svg::display);
                assertTrue(first.drawnPixels() > 2000, "drawn: " + first.drawnPixels());
                assertEquals(0, svg.getDrawnDetailLevel());

                // Four times as large: the level 2 asked, the level 0 drawn meanwhile, at the new size
                svg.setSize(400, 400);
                CapturedDrawing meanwhile = capture.draw(svg::display);
                assertEquals(2, svg.getDetailLevel());
                assertEquals(0, svg.getDrawnDetailLevel());
                assertTrue(meanwhile.drawnPixels() > 8 * first.drawnPixels(), "drawn: " + meanwhile.drawnPixels());
            }
            runner.engine().loadUntilDone();

            try (Views.Scope ignored = Views.enter(scene)) {
                new Capture(runner).draw(svg::display);
                assertEquals(2, svg.getDrawnDetailLevel());
            }
            unload(scene, List.of(svg));
        });
    }

    // Prepared before its first draw: the level of the size of the document (40 x 40, a pixel per unit) built, drawn
    // at the first draw
    @Test
    void aPreparedFileIsDrawnAtItsLevelFromTheFirstDraw(SceneRunner runner) {
        inScene(runner, scene -> {
            SVGRenderer svg;
            try (Views.Scope ignored = Views.enter(scene)) {
                svg = new SVGRenderer(PREPARED);
                svg.setX(100);
                svg.setY(100);
                svg.prepare();
                assertEquals(40f, svg.getWidth());
                assertEquals(40f, svg.getHeight());
            }
            runner.engine().loadUntilDone();

            try (Views.Scope ignored = Views.enter(scene)) {
                assertTrue(svg.isReady());
                assertTrue(new Capture(runner).draw(svg::display).drawnPixels() > 1000);
                assertEquals(0, svg.getDetailLevel());
                assertEquals(0, svg.getDrawnDetailLevel());
            }
            unload(scene, List.of(svg));
        });
    }

    // currentColor of the renderer, its opacity, drawn alone and batched (the mesh drawn alone follows the changes)
    @Test
    void currentColorAndOpacityTintTheFile(SceneRunner runner) {
        inScene(runner, scene -> {
            Vector2i screen = screen(scene);
            SVGRenderer svg = ready(runner, scene, () -> {
                SVGRenderer tint = new SVGRenderer(TINT);
                tint.setReferenceDirection(EDirection.None);
                tint.setX(screen.x / 2f);
                tint.setY(screen.y / 2f);
                tint.setSize(80, 80);
                return tint;
            }, SVGRenderer::prepare);
            requestBatchProgram(runner, scene, List.of(svg));

            try (Views.Scope ignored = Views.enter(scene)) {
                Capture capture = new Capture(runner);
                for (EBatch2DMode mode : new EBatch2DMode[]{EBatch2DMode.OFF, EBatch2DMode.ORPHAN}) {
                    Views.engine().setBatch2DMode(mode);
                    svg.setCurrentColor(null).setOpacity(1f);
                    assertEquals(0x00FF00, center(capture.draw(svg::display)), mode + ": the color of the file");

                    svg.setCurrentColor(new Color4f(1f, 0f, 0f, 1f));
                    assertEquals(new Color4f(1f, 0f, 0f, 1f), svg.getCurrentColor());
                    assertEquals(0xFF0000, center(capture.draw(svg::display)), mode + ": the color given");

                    svg.setOpacity(0.5f);
                    CapturedDrawing faded = capture.draw(svg::display);
                    int red = (center(faded) >>> 16) & 0xFF;
                    int background = (faded.background() >>> 16) & 0xFF;
                    assertTrue(red > background + 40 && red < 235, mode + ": half faded, red " + red);
                    int green = (center(faded) >>> 8) & 0xFF;
                    assertTrue(green <= ((faded.background() >>> 8) & 0xFF), mode + ": no green of the file left");

                    svg.setOpacity(0f);
                    assertEquals(0, capture.draw(svg::display).drawnPixels(), mode + ": transparent");
                }
                assertThrows(IllegalArgumentException.class, () -> svg.setOpacity(1.5f));
                assertThrows(IllegalArgumentException.class, () -> svg.setOpacity(Float.NaN));
                svg.setCurrentColor(null).setOpacity(1f);
            }
            unload(scene, List.of(svg));
        });
    }

    // Over the color of the file, that of currentColor and the tint of a handle, by the color of an entity too
    @Test
    void theTintMultipliesEveryColorOfTheFile(SceneRunner runner) {
        inScene(runner, scene -> {
            Vector2i screen = screen(scene);
            SVGRenderer svg = ready(runner, scene, () -> {
                SVGRenderer tint = new SVGRenderer(TINT);
                tint.setReferenceDirection(EDirection.None);
                tint.setX(screen.x / 2f);
                tint.setY(screen.y / 2f);
                tint.setSize(80, 80);
                return tint;
            }, SVGRenderer::prepare);
            requestBatchProgram(runner, scene, List.of(svg));

            try (Views.Scope ignored = Views.enter(scene)) {
                Capture capture = new Capture(runner);
                for (EBatch2DMode mode : new EBatch2DMode[]{EBatch2DMode.OFF, EBatch2DMode.ORPHAN}) {
                    Views.engine().setBatch2DMode(mode);
                    svg.setCurrentColor(null).setTint(new Color4f(1f, 0.6f, 1f, 1f));
                    assertEquals(0x009900, center(capture.draw(svg::display)), mode + ": the color of the file");

                    svg.setCurrentColor(new Color4f(1f, 1f, 1f, 1f));
                    new SpriteComponent(svg).setColor(0.2f, 0.4f, 0.6f, 1f);
                    assertEquals(new Color4f(0.2f, 0.4f, 0.6f, 1f), svg.getTint());
                    assertEquals(0x336699, center(capture.draw(svg::display)), mode + ": the color of the entity");

                    svg.setTint(new Color4f(1f, 1f, 1f, 0f));
                    assertEquals(0, capture.draw(svg::display).drawnPixels(), mode + ": transparent");
                    svg.setTint(new Color4f(1f, 1f, 1f, 1f));
                    assertEquals(0xFFFFFF, center(capture.draw(svg::display)), mode + ": white, unchanged");
                }
            }
            unload(scene, List.of(svg));
        });
    }

    // A stroke in user units grows with the zoom, a stroke in pixels (non-scaling-stroke) keeps its width
    @Test
    void aNonScalingStrokeKeepsItsWidthInPixels(SceneRunner runner) {
        inScene(runner, scene -> {
            Vector2i screen = screen(scene);
            List<SVGRenderer> lines = ready(runner, scene, () -> {
                List<SVGRenderer> made = new ArrayList<>();
                for (String file : new String[]{LINE, FIXED_LINE}) {
                    SVGRenderer line = new SVGRenderer(file);
                    line.setReferenceDirection(EDirection.None);
                    line.setX(screen.x / 2f);
                    line.setY(screen.y / 2f);
                    made.add(line);
                }
                return made;
            }, SVGRendererGLTest::prepareAll);
            requestBatchProgram(runner, scene, lines);

            Camera2D camera = scene.camera2D();
            Vector2f zoom;
            try (Views.Scope ignored = Views.enter(scene)) {
                zoom = camera.getZoomLevel();
                camera.setZoomLevel(2);
                prepareAll(lines);
            }
            runner.engine().loadUntilDone();

            try (Views.Scope ignored = Views.enter(scene)) {
                Capture capture = new Capture(runner);
                try {
                    for (EBatch2DMode mode : new EBatch2DMode[]{EBatch2DMode.OFF, EBatch2DMode.ORPHAN}) {
                        Views.engine().setBatch2DMode(mode);
                        float[] widths = new float[4];
                        for (int z = 0; z < 2; ++z) {
                            camera.setZoomLevel(z + 1);
                            for (int l = 0; l < 2; ++l) {
                                SVGRenderer line = lines.get(l);
                                // 90 units long
                                widths[z * 2 + l] = (float) (whiteArea(capture.draw(line::display)) / (90 * (z + 1)));
                            }
                        }
                        String report = mode + ": widths in pixels " + Arrays.toString(widths);
                        assertEquals(4f, widths[0], 0.8f, report);
                        assertEquals(4f, widths[1], 0.8f, report);
                        assertEquals(8f, widths[2], 1.2f, report);
                        assertEquals(4f, widths[3], 0.8f, report);
                    }
                } finally {
                    camera.setZoomLevel(zoom);
                }
            }
            unload(scene, lines);
        });
    }

    // A stroke turned into a fill has its outline built half a pixel in: without antialiasing, its fringe draws that
    // half pixel full, so the stroke keeps its width (one pixel thinner otherwise)
    @Test
    void aStrokeTurnedIntoAFillKeepsItsWidthWithoutAntialiasing(SceneRunner runner) {
        inScene(runner, scene -> {
            Vector2i screen = screen(scene);
            List<SVGRenderer> lines = ready(runner, scene, () -> {
                SVGRenderer line = new SVGRenderer(LINE);
                line.setReferenceDirection(EDirection.None);
                line.setX(screen.x / 2f);
                line.setY(screen.y / 2f);
                return List.of(line);
            }, SVGRendererGLTest::prepareAll);
            requestBatchProgram(runner, scene, lines);

            try (Views.Scope ignored = Views.enter(scene)) {
                Capture capture = new Capture(runner);
                SVGRenderer line = lines.get(0);
                for (EBatch2DMode mode : new EBatch2DMode[]{EBatch2DMode.OFF, EBatch2DMode.ORPHAN}) {
                    Views.engine().setBatch2DMode(mode);
                    float[] widths = new float[2];
                    for (int a = 0; a < 2; ++a) {
                        line.setAntialiasing(a == 0);
                        // 90 units long
                        widths[a] = (float) (whiteArea(capture.draw(line::display)) / 90);
                    }
                    String report = mode + ": widths in pixels with and without antialiasing "
                            + Arrays.toString(widths);
                    assertEquals(4f, widths[0], 0.5f, report);
                    assertEquals(4f, widths[1], 0.5f, report);
                }
                line.setAntialiasing(true);
            }
            unload(scene, lines);
        });
    }

    // The files all over and around the view: the picture with the culling is the picture without it
    @Test
    void theCulledFilesAreTheFilesWithoutCulling(SceneRunner runner) {
        inScene(runner, scene -> {
            Vector2i screen = screen(scene);
            List<SVGRenderer> renderers = ready(runner, scene, () -> grid(screen), SVGRendererGLTest::prepareAll);
            requestBatchProgram(runner, scene, renderers);

            Camera2D camera = scene.camera2D();
            Vector2f position;
            Vector2f zoom;
            float rotation;
            try (Views.Scope ignored = Views.enter(scene)) {
                position = camera.getCamPosCopy();
                zoom = camera.getZoomLevel();
                rotation = camera.getRotation();
            }
            try {
                // The levels of every view of the comparison built first: one level drawn by both pictures
                for (float[] view : VIEWS) {
                    try (Views.Scope ignored = Views.enter(scene)) {
                        camera.setRotation(view[3]);
                        camera.setZoomLevel(view[2]);
                        camera.setPos(new Vector2f(view[0], view[1]));
                        prepareAll(renderers);
                    }
                    runner.engine().loadUntilDone();
                }

                try (Views.Scope ignored = Views.enter(scene)) {
                    int culled = ViewCullingGLTest.assertCullingChangesNoPixel(scene, new Capture(runner),
                            renderers.size(), () -> renderers.forEach(SVGRenderer::display));
                    assertTrue(culled > renderers.size(), "few files culled: " + culled);
                }
            } finally {
                try (Views.Scope ignored = Views.enter(scene)) {
                    Views.engine().setViewCulling2D(true);
                    camera.setPos(position);
                    camera.setZoomLevel(zoom);
                    camera.setRotation(rotation);
                }
            }
            unload(scene, renderers);
        });
    }

    // The views of ViewCullingGLTest: x, y, zoom, rotation
    private static final float[][] VIEWS = {
            {0, 0, 1, 0},
            {37, -23, 1, 0},
            {200, 150, 2, 0},
            {-180, -90, 0.5f, 0},
            {120, 60, 1.3f, 0.4f},
            {-60, 200, 4, -0.9f},
            {500, 300, 0.25f, 0.2f}
    };

    // A grid of files over twice the size of the screen, centered on it
    private static List<SVGRenderer> grid(Vector2i screen) {
        List<SVGRenderer> renderers = new ArrayList<>();
        int columns = 7, rows = 5;
        for (int row = 0; row < rows; ++row) {
            for (int column = 0; column < columns; ++column) {
                int i = row * columns + column;
                SVGRenderer svg = new SVGRenderer(FILES[i % FILES.length]);
                svg.setX(-screen.x * 0.5f + column * screen.x * 2f / (columns - 1));
                svg.setY(-screen.y * 0.5f + row * screen.y * 2f / (rows - 1));
                svg.setReferenceDirection(REFERENCES[i % REFERENCES.length]);
                svg.setSize(80 + i % 5 * 15, i % 3 == 0 ? -70 : 70);
                svg.setRotationZ((i % 5) * 0.35f - 0.7f);
                renderers.add(svg);
            }
        }
        return renderers;
    }

    // A batched draw allocates nothing: neither the choice of the geometry nor the writing of its vertices
    @Test
    void aBatchedDrawAllocatesNothing(SceneRunner runner) {
        inScene(runner, scene -> {
            List<SVGRenderer> renderers = ready(runner, scene, SVGRendererGLTest::picture,
                    SVGRendererGLTest::prepareAll);
            requestBatchProgram(runner, scene, renderers);

            try (Views.Scope ignored = Views.enter(scene)) {
                Views.engine().setBatch2DMode(EBatch2DMode.ORPHAN);
                DrawBatch2D batch = scene.batch2D();
                int size = renderers.size();
                Allocations.assertNoAllocationPerOperation(count -> {
                    for (int i = 0; i < count; ++i)
                        renderers.get(i % size).display();
                }, () -> {
                    BatchAccess.drawBatch().endView(batch);
                    assertTrue(batch.lastFrameDraws() > 0);
                }, BatchPictures.DRAW_OPERATIONS);
            }
            unload(scene, renderers);
        });
    }

    // The file alone, made and prepared in the scene
    private static List<SVGRenderer> badgeAlone() {
        List<SVGRenderer> list = new ArrayList<>();
        list.add(new SVGRenderer(BADGE));
        return list;
    }

    // Drawn alone, a file moved, turned, tinted and faded after its first draw (its mesh sent again in part: models,
    // colors) draws as the batch does
    @Test
    void aFileChangedAfterItsFirstDrawAloneDrawsAsTheBatch(SceneRunner runner) {
        inScene(runner, scene -> {
            List<SVGRenderer> renderers = ready(runner, scene, SVGRendererGLTest::badgeAlone,
                    SVGRendererGLTest::prepareAll);
            requestBatchProgram(runner, scene, renderers);
            SVGRenderer svg = renderers.get(0);
            try (Views.Scope ignored = Views.enter(scene)) {
                Capture capture = new Capture(runner);
                Views.engine().setBatch2DMode(EBatch2DMode.OFF);
                capture.draw(svg::display);
                svg.setRotationZ(0.4f);
                svg.setX(150);
                svg.setCurrentColor(new Color4f(0.2f, 0.4f, 1f, 1f));
                svg.setOpacity(0.7f);
                capture.assertEveryModeDrawsTheSame(svg::display);
            }
            unload(scene, renderers);
        });
    }

    // Drawn alone, a file that turns at each draw sends its models again without allocating
    @Test
    void aMovingFileDrawnAloneAllocatesNothing(SceneRunner runner) {
        inScene(runner, scene -> {
            List<SVGRenderer> renderers = ready(runner, scene, SVGRendererGLTest::badgeAlone,
                    SVGRendererGLTest::prepareAll);
            SVGRenderer svg = renderers.get(0);
            try (Views.Scope ignored = Views.enter(scene)) {
                Views.engine().setBatch2DMode(EBatch2DMode.OFF);
                svg.display();
                try {
                    Allocations.assertNoAllocationPerOperation(count -> {
                        for (int i = 0; i < count; ++i) {
                            // Turned: the rows of the elements change at each draw
                            svg.setRotationZ((i & 1) * 0.1f);
                            svg.display();
                        }
                    }, BatchPictures.DRAW_OPERATIONS);
                } finally {
                    renderers.forEach(Renderer::unload);
                }
            }
        });
    }

    // ---- Handles of the elements ----

    private static SVGRenderer robot(String file, Vector2i screen) {
        SVGRenderer svg = new SVGRenderer(file);
        svg.setReferenceDirection(EDirection.None);
        svg.setX(screen.x / 2f);
        svg.setY(screen.y / 2f);
        svg.setSize(240, 240);
        return svg;
    }

    // The values written in kitRobotWritten: arm turned around a pivot, body faded, eyes recolored (both copies), the
    // right eye moved through its <use>, the alert (display: none) shown; the gradient fill and currentColor stroke of
    // the badge replaced, the gradient of the lamp tinted (its stops multiplied in the file)
    private static void drive(SVGRenderer robot) {
        robot.element("arm").setPivot(40, 23).setRotation((float) Math.toRadians(30));
        robot.element("body").setOpacity(0.5f);
        robot.element("eye").setFillColor(new Color4f(32 / 255f, 1f, 32 / 255f, 1f));
        robot.element("rightEye").setPosition(0, 5);
        robot.element("alert").setVisible(true);
        robot.element("badge").setFillColor(new Color4f(1f, 1f, 0f, 1f)).setStrokeColor(new Color4f(1f, 0f, 1f, 1f));
        robot.element("lamp").setTint(new Color4f(1f, 0.5f, 1f, 1f));
    }

    @Test
    void theHandlesDrawWhatTheFileWouldWrite(SceneRunner runner) {
        inScene(runner, scene -> {
            Vector2i screen = screen(scene);
            List<SVGRenderer> renderers = ready(runner, scene, () -> List.of(robot(ROBOT, screen),
                    robot(ROBOT_WRITTEN, screen), robot(ROBOT, screen)), SVGRendererGLTest::prepareAll);
            SVGRenderer driven = renderers.get(0), written = renderers.get(1), plain = renderers.get(2);
            requestBatchProgram(runner, scene, renderers);

            try (Views.Scope ignored = Views.enter(scene)) {
                Capture capture = new Capture(runner);
                // Drawn first without handle, then driven: drawn alone, its mesh is sent again
                Views.engine().setBatch2DMode(EBatch2DMode.OFF);
                CapturedDrawing before = capture.draw(driven::display);
                capture.assertSame(capture.draw(plain::display), before, BatchPictures.SAME, "no handle yet");
                drive(driven);
                for (EBatch2DMode mode : new EBatch2DMode[]{EBatch2DMode.OFF, EBatch2DMode.ORPHAN}) {
                    Views.engine().setBatch2DMode(mode);
                    CapturedDrawing expected = capture.draw(written::display);
                    capture.assertSame(expected, capture.draw(driven::display), BatchPictures.SAME,
                            mode + ": the handles = the values written in the file");
                }
                capture.assertEveryModeDrawsTheSame(driven::display);
                assertTrue(driven.element("alert").isResolved());
                assertTrue(driven.element("alert").isVisible());

                // Reset: the file again, in both modes
                for (String id : new String[]{"arm", "body", "eye", "rightEye", "alert", "badge", "lamp"})
                    driven.element(id).reset();
                for (EBatch2DMode mode : new EBatch2DMode[]{EBatch2DMode.OFF, EBatch2DMode.ORPHAN}) {
                    Views.engine().setBatch2DMode(mode);
                    capture.assertSame(capture.draw(plain::display), capture.draw(driven::display),
                            BatchPictures.SAME, mode + ": reset = the file");
                }
                assertFalse(driven.element("alert").isVisible());
            }
            unload(scene, renderers);
        });
    }

    @Test
    void anElementScaledUpByItsHandleIsDrawnFiner(SceneRunner runner) {
        inScene(runner, scene -> {
            SVGRenderer svg = ready(runner, scene, () -> {
                SVGRenderer robot = new SVGRenderer(ROBOT);
                robot.setX(100);
                robot.setY(100);
                return robot;
            }, SVGRenderer::prepare);
            try (Views.Scope ignored = Views.enter(scene)) {
                Capture capture = new Capture(runner);
                capture.draw(svg::display);
                // The size of the document: a pixel per unit, the level 0
                assertEquals(0, svg.getDetailLevel());
                // Four times as large: two levels finer, once the handles are composed
                svg.element("arm").setScale(4f);
                capture.draw(svg::display);
                capture.draw(svg::display);
                assertEquals(2, svg.getDetailLevel());
                svg.element("arm").setScale(0.5f);
                capture.draw(svg::display);
                capture.draw(svg::display);
                assertEquals(0, svg.getDetailLevel());
            }
            unload(scene, List.of(svg));
        });
    }

    @Test
    void anElementMovedOutOfTheBoxOfTheFileIsNotCulled(SceneRunner runner) {
        inScene(runner, scene -> {
            SVGRenderer svg = ready(runner, scene, () -> {
                SVGRenderer robot = new SVGRenderer(ROBOT);
                // The file left of the screen, its arm moved onto it
                robot.setX(-80);
                robot.setY(60);
                robot.element("arm").setPosition(120, 0);
                return robot;
            }, SVGRenderer::prepare);
            requestBatchProgram(runner, scene, List.of(svg));
            try (Views.Scope ignored = Views.enter(scene)) {
                Capture capture = new Capture(runner);
                Views.engine().setBatch2DMode(EBatch2DMode.ORPHAN);
                try {
                    Views.engine().setViewCulling2D(false);
                    CapturedDrawing unculled = capture.draw(svg::display);
                    assertTrue(unculled.drawnPixels() > 50, "drawn: " + unculled.drawnPixels());
                    Views.engine().setViewCulling2D(true);
                    capture.assertSame(unculled, capture.draw(svg::display), BatchPictures.SAME, "culled");
                } finally {
                    Views.engine().setViewCulling2D(true);
                }
            }
            unload(scene, List.of(svg));
        });
    }

    @Test
    void aHandleOfAnUnknownIdDoesNothingWithAWarning(SceneRunner runner) {
        runner.engine().expectProblem(ELogLevel.WARNING, "no element with the id \"missing\"");
        inScene(runner, scene -> {
            Vector2i screen = screen(scene);
            List<SVGRenderer> renderers = ready(runner, scene, () -> List.of(robot(ROBOT, screen),
                    robot(ROBOT, screen)), SVGRendererGLTest::prepareAll);
            SVGRenderer driven = renderers.get(0), plain = renderers.get(1);
            try (Views.Scope ignored = Views.enter(scene)) {
                SVGElementState missing = driven.element("missing").setRotation(1f).setVisible(false);
                assertSame(missing, driven.element("missing"));
                Capture capture = new Capture(runner);
                Views.engine().setBatch2DMode(EBatch2DMode.OFF);
                capture.assertSame(capture.draw(plain::display), capture.draw(driven::display), BatchPictures.SAME,
                        "an empty handle");
                assertFalse(missing.isResolved());
            }
            unload(scene, renderers);
        });
    }

    // ---- Geometry of the renderer: trim, dash offset, clips ----

    private static SVGRenderer placed(String file, Vector2i screen, float width, float height) {
        SVGRenderer svg = new SVGRenderer(file);
        svg.setReferenceDirection(EDirection.None);
        svg.setX(screen.x / 2f);
        svg.setY(screen.y / 2f);
        svg.setSize(width, height);
        return svg;
    }

    // Driven, the file drawn in both modes as the values written in it, the same alone and batched; given back, the
    // file again
    private static void assertDrivenIsWritten(SceneRunner runner, Scene scene, String file, String writtenFile,
                                              float width, float height, Consumer<SVGRenderer> drive,
                                              Consumer<SVGRenderer> undrive) {
        Vector2i screen = screen(scene);
        List<SVGRenderer> renderers = ready(runner, scene, () -> List.of(placed(file, screen, width, height),
                placed(writtenFile, screen, width, height), placed(file, screen, width, height)),
                SVGRendererGLTest::prepareAll);
        SVGRenderer driven = renderers.get(0), written = renderers.get(1), plain = renderers.get(2);
        requestBatchProgram(runner, scene, renderers);
        try (Views.Scope ignored = Views.enter(scene)) {
            Capture capture = new Capture(runner);
            drive.accept(driven);
            for (EBatch2DMode mode : new EBatch2DMode[]{EBatch2DMode.OFF, EBatch2DMode.ORPHAN}) {
                Views.engine().setBatch2DMode(mode);
                capture.assertSame(capture.draw(written::display), capture.draw(driven::display),
                        BatchPictures.SAME, mode + ": the handles = the values written in the file");
            }
            capture.assertEveryModeDrawsTheSame(driven::display);
            undrive.accept(driven);
            for (EBatch2DMode mode : new EBatch2DMode[]{EBatch2DMode.OFF, EBatch2DMode.ORPHAN}) {
                Views.engine().setBatch2DMode(mode);
                capture.assertSame(capture.draw(plain::display), capture.draw(driven::display),
                        BatchPictures.SAME, mode + ": cleared = the file");
            }
        }
        unload(scene, renderers);
    }

    // The line trimmed to its first half under the rectangle drawn after it (the pieces in the order of the file),
    // the dashes moved by their offset
    @Test
    void aTrimAndADashOffsetDrawWhatTheFileWouldWrite(SceneRunner runner) {
        inScene(runner, scene -> assertDrivenIsWritten(runner, scene, TRIM, TRIM_WRITTEN, 300, 120, svg -> {
            svg.element("trimmed").setTrim(0f, 0.5f);
            svg.element("ants").setDashOffset(3f);
        }, svg -> {
            svg.element("trimmed").clearTrim();
            svg.element("ants").clearDashOffset();
        }));
    }

    // The clip path moved cuts where it is moved to; the square moved under it, partly out, is cut where it goes
    @Test
    void aMovedClipAndAShapeMovedUnderItDrawWhatTheFileWouldWrite(SceneRunner runner) {
        inScene(runner, scene -> assertDrivenIsWritten(runner, scene, CLIP, CLIP_WRITTEN, 240, 240, svg -> {
            svg.element("window").setPosition(10, 5);
            svg.element("hand").setPosition(28, 0);
        }, svg -> {
            svg.element("window").reset();
            svg.element("hand").reset();
        }));
    }

    // The animations of the file stopped by a seek: drawn as their values written in the file (opacity, fill, stroke
    // opacity, an additive rotation, a motion turned along its path, visibility and display set, a fill inherited);
    // before their begin, the file
    @Test
    void animationsStoppedByASeekDrawWhatTheFileWouldWrite(SceneRunner runner) {
        inScene(runner, scene -> assertDrivenIsWritten(runner, scene, SMIL, SMIL_WRITTEN, 160, 160, svg -> {
            svg.animation().pause();
            svg.animation().seek(101f);
        }, svg -> svg.animation().seek(0f)));
    }

    // The animations of the geometry stopped by a seek: each shape drawn as the shape written with the values of
    // that time (a radius and a center, a circle that grows from nothing, the width and the corners of a rectangle,
    // the end and the width of a line, dashes, a morphed path and polygon, a stroke width inherited); before their
    // begin, the file
    @Test
    void animationsOfTheGeometryStoppedByASeekDrawWhatTheFileWouldWrite(SceneRunner runner) {
        inScene(runner, scene -> assertDrivenIsWritten(runner, scene, SMIL_GEOMETRY, SMIL_GEOMETRY_WRITTEN, 160, 160,
                svg -> {
                    svg.animation().pause();
                    svg.animation().seek(101f);
                }, svg -> svg.animation().seek(0f)));
    }

    // The animations of gradients stopped by a seek: each gradient drawn as the gradient written with the values of
    // that time, by rows of the gradient table of its own (the two other renderers of the file keep the rows of the
    // level: the file); before their begin, the file
    @Test
    void animationsOfGradientsStoppedByASeekDrawWhatTheFileWouldWrite(SceneRunner runner) {
        inScene(runner, scene -> assertDrivenIsWritten(runner, scene, SMIL_GRADIENT, SMIL_GRADIENT_WRITTEN, 160, 160,
                svg -> {
                    svg.animation().pause();
                    svg.animation().seek(101f);
                }, svg -> svg.animation().seek(0f)));
    }

    // The range of its own geometry: one while a trim needs it (rewritten when the trim changes), given back when the
    // trim is cleared and by unload
    @Test
    void theRangeOfItsOwnGeometryIsGivenBack(SceneRunner runner) {
        inScene(runner, scene -> {
            Vector2i screen = screen(scene);
            SVGRenderer svg = ready(runner, scene, () -> placed(TRIM, screen, 300, 120), SVGRenderer::prepare);
            requestBatchProgram(runner, scene, List.of(svg));
            SharedGeometry2D shared;
            int before;
            try (Views.Scope ignored = Views.enter(scene)) {
                shared = SharedGeometry2D.of(Views.engine());
                Capture capture = new Capture(runner);
                Views.engine().setBatch2DMode(EBatch2DMode.ORPHAN);
                capture.draw(svg::display);
                before = shared.rangeCount();
                svg.element("trimmed").setTrim(0f, 0.5f);
                capture.draw(svg::display);
                assertEquals(before + 1, shared.rangeCount(), "a trim");
                svg.element("trimmed").setTrim(0f, 0.25f);
                capture.draw(svg::display);
                assertEquals(before + 1, shared.rangeCount(), "another trim: the same range");
                svg.element("trimmed").clearTrim();
                capture.draw(svg::display);
                assertEquals(before, shared.rangeCount(), "cleared");
                svg.element("ants").setDashOffset(2f);
                capture.draw(svg::display);
                assertEquals(before + 1, shared.rangeCount(), "a dash offset");
            }
            unload(scene, List.of(svg));
            assertEquals(before, shared.rangeCount(), "unloaded");
        });
    }

    // A trim that changes at each frame builds the geometry again and rewrites its range without allocating
    @Test
    void anAnimatedTrimAllocatesNothing(SceneRunner runner) {
        inScene(runner, scene -> {
            Vector2i screen = screen(scene);
            SVGRenderer svg = ready(runner, scene, () -> placed(TRIM, screen, 300, 120), SVGRenderer::prepare);
            requestBatchProgram(runner, scene, List.of(svg));
            try (Views.Scope ignored = Views.enter(scene)) {
                Views.engine().setBatch2DMode(EBatch2DMode.ORPHAN);
                DrawBatch2D batch = scene.batch2D();
                Batches2D batches = Batches2D.of(Views.engine());
                SVGElementState trimmed = svg.element("trimmed").setTrim(0f, 0.5f);
                svg.element("ants").setDashOffset(1f);
                svg.display();
                BatchAccess.drawBatch().endView(batch);
                // A frame per change: the places given back are reused once their frames are over. The draws are
                // sent after each run, as in aBatchedDrawAllocatesNothing
                Allocations.assertNoAllocationPerOperation(count -> {
                    for (int i = 0; i < count; ++i) {
                        batches.frameStarted();
                        trimmed.setTrim(0f, 0.2f + (i % 60) * 0.01f);
                        svg.display();
                    }
                }, () -> BatchAccess.drawBatch().endView(batch), 200);
            }
            unload(scene, List.of(svg));
        });
    }

    private static Vector2i screen(Scene scene) {
        try (Views.Scope ignored = Views.enter(scene)) {
            return scene.context().getWindow().getInfo().getVirtualSizeCopy();
        }
    }

    private static int center(CapturedDrawing drawing) {
        return drawing.image().rgb(drawing.width() / 2, drawing.height() / 2);
    }

    // The pixels covered by a white drawing over the background (those partly covered in part), from the red channel
    private static double whiteArea(CapturedDrawing drawing) {
        CapturedImage image = drawing.image();
        int background = (drawing.background() >>> 16) & 0xFF;
        double area = 0;
        for (int y = 0; y < image.height(); ++y) {
            for (int x = 0; x < image.width(); ++x) {
                int red = (image.rgb(x, y) >>> 16) & 0xFF;
                area += Math.max(0, red - background) / (double) (255 - background);
            }
        }
        return area;
    }
}
