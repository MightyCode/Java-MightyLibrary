package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.renderer._2D.batch.EBatch2DMode;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EGaugeFill;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.GaugeRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.shader.ShaderUniforms;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.EPixelSnap;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import static io.github.mightycode.mightylib.test.BatchPictures.*;
import static org.junit.jupiter.api.Assertions.*;

/*
 * The picture of a GaugeRenderer, drawn alone and in every mode of the batch: each pixel of its rectangle is that of
 * its part, nothing is drawn out of it.
 */
@MightySceneTest(config = SceneRunnerTest.Config.class)
class GaugeGLTest {
    private static final int LEFT = 30, TOP = 20;
    private static final Color4f RED = new Color4f(1, 0, 0, 1), BLUE = new Color4f(0, 0, 1, 1);
    private static final Color4f NONE = new Color4f(0, 0, 0, 0), WHITE = new Color4f(1, 1, 1, 1);
    private static final int BACKGROUND = CapturedDrawing.DEFAULT_BACKGROUND;

    // The color expected at a pixel of the rectangle, from its left top corner; -1: not looked at
    private interface Expected {
        int at(int x, int y);
    }

    private static void check(SceneRunner runner, GaugeRenderer gauge, int width, int height, Expected expected) {
        Capture capture = new Capture(runner);
        for (EBatch2DMode mode : EBatch2DMode.values()) {
            Views.engine().setBatch2DMode(mode);
            CapturedImage drawn = capture.draw(gauge::display).image();
            for (int y = -5; y < height + 5; ++y) {
                for (int x = -5; x < width + 5; ++x) {
                    boolean inside = x >= 0 && x < width && y >= 0 && y < height;
                    int color = inside ? expected.at(x, y) : BACKGROUND;
                    if (color != -1)
                        assertClose(color, drawn.rgb(LEFT + x, TOP + y),
                                gauge.getFill() + ", " + mode + ", pixel " + x + ", " + y);
                }
            }
        }
    }

    private static void assertClose(int expected, int actual, String what) {
        for (int shift = 0; shift <= 16; shift += 8) {
            if (Math.abs((expected >> shift & 0xFF) - (actual >> shift & 0xFF)) > 2)
                fail(what + ": " + Integer.toHexString(actual) + " instead of " + Integer.toHexString(expected));
        }
    }

    private static GaugeRenderer colored() {
        return new GaugeRenderer(EngineResources.COLOR_SHAPE_2D).setPosition(LEFT, TOP).setColors(RED, BLUE);
    }

    @Test
    void aBarOfTwoColors(SceneRunner runner) {
        inScene(runner, scene -> {
            try (Views.Scope ignored = Views.enter(scene)) {
                GaugeRenderer gauge = colored().setSizePix(40, 20).setPixelSnap(EPixelSnap.ON);
                try {
                    // 0.26 * 40 = 10.4 pixels, 0.26 * 20 = 5.2
                    gauge.setValue(0.26f);
                    check(runner, gauge.setFill(EGaugeFill.LEFT_TO_RIGHT), 40, 20, (x, y) -> x < 10 ? 0xFF0000 : 0xFF);
                    check(runner, gauge.setFill(EGaugeFill.RIGHT_TO_LEFT), 40, 20,
                            (x, y) -> x >= 30 ? 0xFF0000 : 0xFF);
                    check(runner, gauge.setFill(EGaugeFill.TOP_TO_BOTTOM), 40, 20, (x, y) -> y < 5 ? 0xFF0000 : 0xFF);
                    check(runner, gauge.setFill(EGaugeFill.BOTTOM_TO_TOP), 40, 20,
                            (x, y) -> y >= 15 ? 0xFF0000 : 0xFF);

                    // Placed by another point, almost empty, then empty and full
                    gauge.setFill(EGaugeFill.LEFT_TO_RIGHT).setReferenceDirection(EDirection.RightDown)
                            .setPosition(LEFT + 40, TOP + 20);
                    check(runner, gauge.setValue(0.0001f), 40, 20, (x, y) -> x < 1 ? 0xFF0000 : 0xFF);
                    check(runner, gauge.setValue(0), 40, 20, (x, y) -> 0xFF);
                    check(runner, gauge.setValue(1), 40, 20, (x, y) -> 0xFF0000);
                    // A color given as to another renderer does not replace those of the parts
                    gauge.setColorMode(WHITE);
                    check(runner, gauge, 40, 20, (x, y) -> 0xFF0000);
                    gauge.updateShaderValue(ShaderUniforms.COLOR, WHITE);
                    check(runner, gauge.setValue(0.5f), 40, 20, (x, y) -> x < 20 ? 0xFF0000 : 0xFF);
                } finally {
                    gauge.unload();
                }
            }
        });
    }

    // AUTO: the pixel is that of the view, zoom included, 40 x 20 of them whatever the size in units
    @Test
    void theBorderIsOnThePixelOfTheZoomedCamera(SceneRunner runner) {
        inScene(runner, scene -> {
            try (Views.Scope ignored = Views.enter(scene)) {
                Camera2D camera = scene.camera2D();
                Vector2f position = camera.getCamPosCopy();
                Vector2f zoomBefore = camera.getZoomLevel();
                EPixelSnap snapBefore = camera.getPixelSnap();
                GaugeRenderer gauge = colored();
                try {
                    camera.setPixelSnap(EPixelSnap.ON);
                    assertTrue(gauge.isPixelSnapped());
                    for (float zoom : new float[]{1, 2, 4}) {
                        camera.setZoomLevel(zoom);
                        camera.setPos(new Vector2f(0, 0));
                        gauge.setPosition(LEFT / zoom, TOP / zoom).setSize(40 / zoom, 20 / zoom);
                        // 0.28 * 40 = 11.2 pixels, 0.28 * 20 = 5.6
                        check(runner, gauge.setFill(EGaugeFill.LEFT_TO_RIGHT).setValue(0.28f), 40, 20,
                                (x, y) -> x < 11 ? 0xFF0000 : 0xFF);
                        check(runner, gauge.setFill(EGaugeFill.TOP_TO_BOTTOM), 40, 20,
                                (x, y) -> y < 6 ? 0xFF0000 : 0xFF);
                        check(runner, gauge.setValue(0.0001f), 40, 20, (x, y) -> y < 1 ? 0xFF0000 : 0xFF);
                    }
                } finally {
                    camera.setZoomLevel(zoomBefore);
                    camera.setPos(position);
                    camera.setPixelSnap(snapBefore);
                    gauge.unload();
                }
            }
        });
    }

    @Test
    void aTransparentPartIsNotDrawn(SceneRunner runner) {
        inScene(runner, scene -> {
            try (Views.Scope ignored = Views.enter(scene)) {
                GaugeRenderer gauge = colored().setSizePix(40, 20).setValue(0.5f);
                try {
                    Capture capture = new Capture(runner);
                    capture.draw(gauge::display);
                    assertEquals(2, scene.batch2D().lastFrameDraws());
                    check(runner, gauge.setColors(NONE, BLUE), 40, 20, (x, y) -> x < 20 ? BACKGROUND : 0xFF);
                    Views.engine().setBatch2DMode(EBatch2DMode.ORPHAN);
                    capture.draw(gauge::display);
                    assertEquals(1, scene.batch2D().lastFrameDraws());
                    check(runner, gauge.setColors(RED, NONE), 40, 20, (x, y) -> x < 20 ? 0xFF0000 : BACKGROUND);
                } finally {
                    gauge.unload();
                }
            }
        });
    }

    // Not square: the needle still goes through the corners. The pixels it crosses are not looked at
    @Test
    void aRadialFillGoesAroundWithoutHole(SceneRunner runner) {
        inScene(runner, scene -> {
            try (Views.Scope ignored = Views.enter(scene)) {
                GaugeRenderer gauge = colored().setSizePix(60, 30);
                try {
                    for (EGaugeFill fill : new EGaugeFill[]{EGaugeFill.CLOCKWISE, EGaugeFill.COUNTER_CLOCKWISE}) {
                        for (float value : new float[]{0.05f, 0.125f, 0.3f, 0.5f, 0.7f, 0.875f, 0.95f}) {
                            gauge.setFill(fill).setValue(value);
                            check(runner, gauge, 60, 30, (x, y) -> {
                                double turn = turn((x + 0.5) / 60, (y + 0.5) / 30, fill);
                                if (Math.abs(turn - value) < 0.01)
                                    return -1;
                                return turn < value ? 0xFF0000 : 0xFF;
                            });
                            // On the needle: one of the two colors, never the background
                            CapturedImage drawn = new Capture(runner).draw(gauge::display).image();
                            for (int y = 0; y < 30; ++y) {
                                for (int x = 0; x < 60; ++x) {
                                    int color = drawn.rgb(LEFT + x, TOP + y);
                                    assertTrue(color == 0xFF0000 || color == 0xFF, value + ", pixel " + x + ", " + y
                                            + ": " + Integer.toHexString(color));
                                }
                            }
                        }
                    }
                } finally {
                    gauge.unload();
                }
            }
        });
    }

    // The part of a turn from the middle of the top side to this place of a square of side 1
    private static double turn(double x, double y, EGaugeFill fill) {
        double turn = Math.atan2(x - 0.5, 0.5 - y) / (2 * Math.PI);
        if (fill == EGaugeFill.COUNTER_CLOCKWISE)
            turn = -turn;
        return turn < 0 ? turn + 1 : turn;
    }

    // The pattern is different at every pixel: a pixel of a neighbor of the region would show
    @Test
    void aRegionOfAnAtlasWithoutItsNeighbors(SceneRunner runner) {
        inScene(runner, scene -> {
            try (Views.Scope ignored = Views.enter(scene)) {
                Pattern pattern = new Pattern();
                RectangleRenderer once = new RectangleRenderer(EngineResources.TEXTURE_2D);
                once.setMainTextureChannel(pattern);
                once.setSizePix(Pattern.SIZE, Pattern.SIZE);
                once.setPosition(new Vector2f(0, 0));
                GaugeRenderer gauge = new GaugeRenderer(EngineResources.TEXTURE_2D);
                gauge.setMainTextureChannel(pattern);
                // 16 x 32 pixels of the image from (16, 32), drawn twice as large
                gauge.setTextureRegion(new Vector4f(0.25f, 0.5f, 0.5f, 1f)).setPosition(LEFT, TOP).setSizePix(32, 64)
                        .setColors(WHITE, new Color4f(0, 0, 0, 1)).setPixelSnap(EPixelSnap.ON);
                try {
                    CapturedImage image = new Capture(runner).draw(once::display).image();
                    // 0.29 * 16 = 4.64 pixels of the image: 5 of them, 10 on the screen
                    check(runner, gauge.setValue(0.29f), 32, 64,
                            (x, y) -> x < 10 ? image.rgb(16 + x / 2, 32 + y / 2) : 0);
                    // 0.29 * 32 = 9.28 pixels of the image: 9 of them, 18 on the screen
                    check(runner, gauge.setFill(EGaugeFill.TOP_TO_BOTTOM), 32, 64,
                            (x, y) -> y < 18 ? image.rgb(16 + x / 2, 32 + y / 2) : 0);
                    check(runner, gauge.setFill(EGaugeFill.CLOCKWISE), 32, 64, (x, y) -> {
                        double turn = turn((x + 0.5) / 32, (y + 0.5) / 64, EGaugeFill.CLOCKWISE);
                        if (Math.abs(turn - 0.29) < 0.02)
                            return -1;
                        return turn < 0.29 ? image.rgb(16 + x / 2, 32 + y / 2) : 0;
                    });
                    // Flipped, and all of it flashed
                    gauge.setFill(EGaugeFill.LEFT_TO_RIGHT).setTextureRegion(new Vector4f(0.5f, 0.25f, 0.5f, 1f));
                    check(runner, gauge, 32, 64, (x, y) -> x < 10 ? image.rgb(31 - x / 2, 32 + y / 2) : 0);
                    gauge.setFlash(RED, 1);
                    check(runner, gauge, 32, 64, (x, y) -> 0xFF0000);
                } finally {
                    once.unload();
                    gauge.unload();
                    pattern.delete();
                }
            }
        });
    }

    @Test
    void theValueIsLimitedAndIsANumber(SceneRunner runner) {
        inScene(runner, scene -> {
            try (Views.Scope ignored = Views.enter(scene)) {
                GaugeRenderer gauge = colored();
                try {
                    assertEquals(0, gauge.getValue());
                    assertEquals(1, gauge.setValue(3).getValue());
                    assertEquals(0, gauge.setValue(-0.5f).getValue());
                    assertEquals(1, gauge.setValue(Float.POSITIVE_INFINITY).getValue());
                    assertThrows(IllegalArgumentException.class, () -> gauge.setValue(Float.NaN));
                    assertEquals(1, gauge.getValue(), "unchanged");

                    Color4f color = new Color4f(1, 0, 0, 1);
                    gauge.setColors(color, color);
                    color.setG(1);
                    assertEquals(RED, gauge.getFilledColor(), "copied");
                    assertEquals(RED, gauge.getRestColor(), "copied");
                } finally {
                    gauge.unload();
                }
            }
        });
    }

    @Test
    void aDrawInTheBatchAllocatesNothing(SceneRunner runner) {
        inScene(runner, scene -> {
            try (Views.Scope ignored = Views.enter(scene)) {
                GaugeRenderer gauge = colored().setSizePix(40, 20);
                EGaugeFill[] fills = EGaugeFill.values();
                try {
                    Views.engine().setBatch2DMode(EBatch2DMode.ORPHAN);
                    Allocations.assertNoAllocationPerOperation(count -> {
                        for (int i = 0; i < count; ++i)
                            gauge.setFill(fills[i % fills.length]).setValue(i % 100 / 100f).display();
                    }, scene.batch2D()::flush, DRAW_OPERATIONS);
                } finally {
                    gauge.unload();
                }
            }
        });
    }
}
