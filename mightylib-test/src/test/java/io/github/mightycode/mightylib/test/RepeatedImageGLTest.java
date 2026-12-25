package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.renderer._2D.batch.EBatch2DMode;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RepeatedImageRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.Scroll2D;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.camera.EPixelSnap;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import static io.github.mightycode.mightylib.test.BatchPictures.*;
import static org.junit.jupiter.api.Assertions.*;

/*
 * The picture of a RepeatedImageRenderer, drawn alone and in every mode of the batch: each pixel of its rectangle is
 * the one of the image drawn once, moved by the offset, and nothing is drawn out of the rectangle.
 */
@MightySceneTest(config = SceneRunnerTest.Config.class)
class RepeatedImageGLTest {
    private static final int SIZE = Pattern.SIZE;
    // The rectangle: larger than two copies, not a multiple of them
    private static final int LEFT = 30, TOP = 20, WIDTH = 150, HEIGHT = 90;

    @Test
    void theImageIsRepeatedAndCutToItsRectangle(SceneRunner runner) {
        check(runner, repeated -> repeated.setOffset(0, 0), 0, 0, SIZE, SIZE, 0, 0);
        check(runner, repeated -> repeated.setOffset(23, -10), 0, 0, SIZE, SIZE, 23, -10);
        // Far, and rounded to the pixel
        check(runner, repeated -> repeated.setOffset(6400.4f, -639.6f).setPixelSnap(EPixelSnap.ON), 0, 0, SIZE, SIZE,
                0, 0);
        // The same rectangle placed by its center
        check(runner, repeated -> repeated.setOffset(5, 7).setReferenceDirection(EDirection.None)
                .setPosition(LEFT + WIDTH / 2f, TOP + HEIGHT / 2f), 0, 0, SIZE, SIZE, 5, 7);
    }

    // The offset of the scroll, in units, wins over that of the renderer; a pixel of the image is 1 unit times its scale
    @Test
    void theImageMovesWithItsScroll(SceneRunner runner) {
        check(runner, repeated -> repeated.setOffset(1, 1).setScroll(new Scroll2D().setOffset(23, -10)), 0, 0, SIZE,
                SIZE, 23, -10);
        check(runner, repeated -> repeated.setOffset(4, 6).setScroll(new Scroll2D().setOffset(23, -10))
                .setScroll(null), 0, 0, SIZE, SIZE, 4, 6);
    }

    @Test
    void aRegionIsRepeatedWithoutItsNeighbors(SceneRunner runner) {
        check(runner, repeated -> repeated.setTextureRegion(new Vector4f(0.25f, 0.5f, 0.5f, 1f)).setOffset(-3, 9),
                16, 32, 16, 32, -3, 9);
    }

    private interface Setting {
        void set(RepeatedImageRenderer repeated);
    }

    // The part of the image repeated (its corner and its size in pixels), and the offset it must be drawn at
    private static void check(SceneRunner runner, Setting setting, int partX, int partY, int partWidth, int partHeight,
                              int offsetX, int offsetY) {
        inScene(runner, scene -> {
            try (Views.Scope ignored = Views.enter(scene)) {
                Capture capture = new Capture(runner);
                Pattern pattern = new Pattern();
                RectangleRenderer once = new RectangleRenderer(EngineResources.TEXTURE_2D);
                once.setMainTextureChannel(pattern);
                once.setSizePix(SIZE, SIZE);
                once.setPosition(new Vector2f(0, 0));
                RepeatedImageRenderer repeated = new RepeatedImageRenderer(EngineResources.TEXTURE_2D);
                repeated.setMainTextureChannel(pattern);
                repeated.setPosition(LEFT, TOP).setSizePix(WIDTH, HEIGHT);
                setting.set(repeated);
                try {
                    CapturedImage image = capture.draw(once::display).image();
                    for (EBatch2DMode mode : EBatch2DMode.values()) {
                        Views.engine().setBatch2DMode(mode);
                        CapturedImage drawn = capture.draw(repeated::display).image();
                        if (mode != EBatch2DMode.OFF)
                            assertEquals(1, scene.batch2D().lastFrameDraws(), mode + ": one draw");
                        for (int y = TOP - 5; y < TOP + HEIGHT + 5; ++y) {
                            for (int x = LEFT - 5; x < LEFT + WIDTH + 5; ++x) {
                                boolean inside = x >= LEFT && x < LEFT + WIDTH && y >= TOP && y < TOP + HEIGHT;
                                int expected = inside
                                        ? image.rgb(partX + Math.floorMod(x - LEFT - offsetX, partWidth),
                                                partY + Math.floorMod(y - TOP - offsetY, partHeight))
                                        : CapturedDrawing.DEFAULT_BACKGROUND;
                                assertClose(expected, drawn.rgb(x, y), mode + ", pixel " + x + ", " + y);
                            }
                        }
                    }
                } finally {
                    once.unload();
                    repeated.unload();
                    pattern.delete();
                }
            }
        });
    }

    private static void assertClose(int expected, int actual, String what) {
        for (int shift = 0; shift <= 16; shift += 8) {
            if (Math.abs((expected >> shift & 0xFF) - (actual >> shift & 0xFF)) > 2)
                fail(what + ": " + Integer.toHexString(actual) + " instead of " + Integer.toHexString(expected));
        }
    }

    // Scrolled at each frame, the count of its copies changing
    @Test
    void aDrawInTheBatchAllocatesNothing(SceneRunner runner) {
        inScene(runner, scene -> {
            try (Views.Scope ignored = Views.enter(scene)) {
                Pattern pattern = new Pattern();
                RepeatedImageRenderer repeated = new RepeatedImageRenderer(EngineResources.TEXTURE_2D);
                repeated.setMainTextureChannel(pattern);
                repeated.setSize(WIDTH, HEIGHT).setTint(new Color4f(1, 0.5f, 1, 1));
                try {
                    Views.engine().setBatch2DMode(EBatch2DMode.ORPHAN);
                    Allocations.assertNoAllocationPerOperation(count -> {
                        for (int i = 0; i < count; ++i)
                            repeated.setOffset(i * 0.7f, i).display();
                    }, scene.batch2D()::flush, DRAW_OPERATIONS);
                } finally {
                    repeated.unload();
                    pattern.delete();
                }
            }
        });
    }
}
