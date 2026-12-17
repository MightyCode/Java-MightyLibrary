package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.color.ERenderColorSpace;
import io.github.mightycode.mightylib.graphics.renderer.Renderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.EBatch2DMode;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.SVGRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGradientMath;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.resources.svg.SVGDocument;
import io.github.mightycode.mightylib.resources.svg.SVGGradient;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.test.BatchPictures.Capture;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2i;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static io.github.mightycode.mightylib.test.BatchPictures.inScene;
import static org.junit.jupiter.api.Assertions.*;

/*
 * The gradients of SVG files drawn per pixel (svg2DF.glsl): the pixels are those SVGGradientMath computes on the CPU,
 * in the linear and the gamma modes, drawn alone and batched; files with gradients stay in one series.
 */
@MightySceneTest(config = SVGRendererGLTest.Config.class, sources = "src/test/sources/svg")
class SVGGradientsGLTest {
    // 100 x 100 units: a linear gradient on its top half (x from 10 to 90), a radial one reflected on its bottom half
    private static final String GRADIENTS = "kitGradients";
    private static final String BADGE = "kitBadge";
    // The file drawn at (X, Y), SIZE units wide: 2 world units per unit of the file
    private static final float X = 100, Y = 60, SIZE = 200;
    // Per channel, of 255: the rounding of the ramp, of its filtering and of the framebuffer
    private static final int TOLERANCE = 4;

    private static SVGRenderer gradients() {
        SVGRenderer svg = new SVGRenderer(GRADIENTS);
        svg.setReferenceDirection(EDirection.LeftUp);
        svg.setX(X);
        svg.setY(Y);
        svg.setSize(SIZE, SIZE);
        return svg;
    }

    private static List<SVGRenderer> ready(SceneRunner runner, Scene scene, List<SVGRenderer> renderers) {
        try (Views.Scope ignored = Views.enter(scene)) {
            renderers.forEach(SVGRenderer::prepare);
        }
        runner.engine().loadUntilDone();
        runner.frames(2);
        // The batch program asked at the first batched draw, then loaded
        try (Views.Scope ignored = Views.enter(scene)) {
            Views.engine().setBatch2DMode(EBatch2DMode.ORPHAN);
            new Capture(runner).draw(() -> renderers.forEach(SVGRenderer::display));
        }
        runner.engine().loadUntilDone();
        runner.frames(8);
        return renderers;
    }

    @Test
    void pixelsAreTheGradientsComputedOnTheCPU(SceneRunner runner) {
        inScene(runner, scene -> {
            List<SVGRenderer> renderers = new ArrayList<>();
            try (Views.Scope ignored = Views.enter(scene)) {
                renderers.add(gradients());
            }
            ready(runner, scene, renderers);
            SVGRenderer svg = renderers.get(0);
            Vector2i screen = screen(scene);

            SVGDocument document = svg.getSVG().document();
            Expected along = new Expected(document.gradient("along"), 0, 0, 100, 50);
            Expected ring = new Expected(document.gradient("ring"), 0, 50, 100, 100);

            try (Views.Scope ignored = Views.enter(scene)) {
                Capture capture = new Capture(runner);
                for (ERenderColorSpace space : new ERenderColorSpace[]{ERenderColorSpace.LINEAR,
                        ERenderColorSpace.GAMMA}) {
                    svg.setColorSpace(space);
                    for (EBatch2DMode mode : new EBatch2DMode[]{EBatch2DMode.OFF, EBatch2DMode.ORPHAN}) {
                        Views.engine().setBatch2DMode(mode);
                        CapturedDrawing drawing = capture.draw(svg::display);
                        float pixelsPerUnit = drawing.width() / (float) screen.x;
                        int checked = 0;
                        // Points of the file away from the edges of the rectangles (their fringes)
                        for (int fy = 4; fy <= 96; fy += 4) {
                            if (fy > 46 && fy < 54)
                                continue;
                            for (int fx = 4; fx <= 96; fx += 4) {
                                float worldX = X + fx * SIZE / 100f, worldY = Y + fy * SIZE / 100f;
                                int px = (int) (worldX * pixelsPerUnit), py = (int) (worldY * pixelsPerUnit);
                                // The center of that pixel, back in the units of the file
                                float ux = ((px + 0.5f) / pixelsPerUnit - X) * 100f / SIZE;
                                float uy = ((py + 0.5f) / pixelsPerUnit - Y) * 100f / SIZE;
                                int expected = (fy < 50 ? along : ring).rgb(ux, uy);
                                int actual = drawing.image().rgb(px, py);
                                assertClose(expected, actual, space + ", " + mode + " at (" + ux + ", " + uy + ")");
                                ++checked;
                            }
                        }
                        assertTrue(checked > 400);
                    }
                }
                svg.setColorSpace(ERenderColorSpace.INHERIT);
            }
            unload(scene, renderers);
        });
    }

    @Test
    void filesWithGradientsDrawAloneAsBatchedInOneSeries(SceneRunner runner) {
        inScene(runner, scene -> {
            List<SVGRenderer> renderers = new ArrayList<>();
            try (Views.Scope ignored = Views.enter(scene)) {
                renderers.add(gradients());
                SVGRenderer turned = gradients();
                turned.setX(420);
                turned.setRotationZ(0.5f);
                turned.setOpacity(0.6f);
                renderers.add(turned);
                SVGRenderer badge = new SVGRenderer(BADGE);
                badge.setX(700);
                badge.setY(80);
                renderers.add(badge);
            }
            ready(runner, scene, renderers);

            try (Views.Scope ignored = Views.enter(scene)) {
                Capture capture = new Capture(runner);
                Runnable drawing = () -> renderers.forEach(SVGRenderer::display);
                capture.assertEveryModeDrawsTheSame(drawing);

                Views.engine().setBatch2DMode(EBatch2DMode.ORPHAN);
                capture.draw(drawing);
                DrawBatch2D batch = scene.batch2D();
                assertEquals(renderers.size(), batch.lastFrameDraws());
                // One call per file (its range of the shared geometry): the two gradients files, then the badge
                assertEquals(2, batch.lastFrameDrawCalls());
            }
            unload(scene, renderers);
        });
    }

    private static void assertClose(int expected, int actual, String what) {
        for (int shift = 0; shift <= 16; shift += 8) {
            int e = (expected >>> shift) & 0xFF, a = (actual >>> shift) & 0xFF;
            if (Math.abs(e - a) > TOLERANCE)
                fail(what + ": expected " + Integer.toHexString(expected) + ", drawn " + Integer.toHexString(actual));
        }
    }

    private static void unload(Scene scene, List<? extends Renderer> renderers) {
        try (Views.Scope ignored = Views.enter(scene)) {
            renderers.forEach(Renderer::unload);
        }
    }

    private static Vector2i screen(Scene scene) {
        try (Views.Scope ignored = Views.enter(scene)) {
            return scene.context().getWindow().getInfo().getVirtualSizeCopy();
        }
    }

    // The color SVGGradientMath gives to a point of the file (0xRRGGBB, opaque gradients)
    private static final class Expected {
        private final float[] params = new float[SVGGradientMath.PARAM_FLOATS];
        private final byte[] ramp = new byte[SVGGradientMath.RAMP_BYTES];
        private final float[] color = new float[4];

        Expected(SVGGradient gradient, float minX, float minY, float maxX, float maxY) {
            assertTrue(SVGGradientMath.Params(gradient, minX, minY, maxX, maxY, params, 0));
            SVGGradientMath.Ramp(gradient, ramp, 0);
        }

        int rgb(float x, float y) {
            SVGGradientMath.SampleRamp(ramp, 0, SVGGradientMath.RampPosition(params, 0, x, y), color);
            return (Math.round(color[0] * 255) << 16) | (Math.round(color[1] * 255) << 8) | Math.round(color[2] * 255);
        }
    }
}
