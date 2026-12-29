package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.renderer._2D.batch.EBatch2DMode;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.TilePattern;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.TilePatternRenderer;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.animation.AnimationClip;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import java.util.List;

import static io.github.mightycode.mightylib.test.BatchPictures.*;
import static org.junit.jupiter.api.Assertions.*;

/*
 * The picture of a TilePatternRenderer, drawn alone and in every mode of the batch: each pixel of its rectangle is the
 * one of its tile in the image drawn once (never of a neighbor of the tile), and nothing is drawn out of the rectangle
 * nor of its cut.
 */
@MightySceneTest(config = SceneRunnerTest.Config.class)
class TilePatternGLTest {
    private static final int TILE = 16;
    private static final int LEFT = 30, TOP = 20;
    private static final float NONE = Float.POSITIVE_INFINITY;
    private static final int E = TilePattern.EMPTY;

    // The 16 tiles of the texture of the test, by their id; no two tiles of the patterns touch in the texture
    private static final AnimationSetData SET = new AnimationSetData("tiles", null).setContent("pattern", clips());

    private static List<AnimationClip> clips() {
        AnimationClip[] clips = new AnimationClip[16];
        for (int i = 0; i < clips.length; ++i)
            clips[i] = AnimationClip.builder("tile" + i).frame(i % 4 * TILE, i / 4 * TILE, TILE, TILE, 1).build();
        return List.of(clips);
    }

    private interface Setting {
        void set(TilePatternRenderer tiles);
    }

    @Test
    void theWholePatternRepeated(SceneRunner runner) {
        // A shaft of two tiles that are not neighbors, repeated down
        check(runner, 32, 100, tiles -> tiles.setPattern(TilePattern.of(SET, 2, 5, 7)), new int[][]{{5, 7}},
                0, 0, 32, 100);
        // Of any size, with an empty cell; placed by its center
        check(runner, 90, 70, tiles -> tiles.setPattern(TilePattern.of(SET, 2, 0, 10, 13, E))
                .setReferenceDirection(EDirection.None).setPosition(LEFT + 45, TOP + 35), new int[][]{{0, 10}, {13, E}},
                0, 0, 90, 70);
    }

    @Test
    void theBordersStayWhole(SceneRunner runner) {
        TilePattern pattern = TilePattern.of(SET, 3, 0, 2, 8, 10, 5, 15, 13, 7, 9).withBorders(1, 1, 1, 1);
        // The tile of each cell of a rectangle of 5 x 4 tiles
        int[][] drawn = {{0, 2, 2, 2, 8}, {10, 5, 5, 5, 15}, {10, 5, 5, 5, 15}, {13, 7, 7, 7, 9}};
        check(runner, 80, 64, tiles -> tiles.setPattern(pattern), drawn, 0, 0, 80, 64);
        // Cut on each side in the middle of its tiles
        check(runner, 80, 64, tiles -> tiles.setPattern(pattern).setCut(5, 20, 70, 61), drawn, 5, 20, 70, 61);
        // One side only
        check(runner, 80, 64, tiles -> tiles.setPattern(pattern).setCut(-NONE, -NONE, NONE, 23), drawn, 0, 0, 80, 23);
        check(runner, 80, 64, tiles -> tiles.setPattern(pattern).setCut(1, 2, 3, 4).clearCut(), drawn, 0, 0, 80, 64);
    }

    // drawn: the tile of each cell from the left top corner, repeated; pixels out of [cutLeft, cutRight) x [cutTop,
    // cutBottom) are the background
    private static void check(SceneRunner runner, int width, int height, Setting setting, int[][] drawn, int cutLeft,
                              int cutTop, int cutRight, int cutBottom) {
        inScene(runner, scene -> {
            try (Views.Scope ignored = Views.enter(scene)) {
                Capture capture = new Capture(runner);
                Pattern texture = new Pattern();
                RectangleRenderer once = new RectangleRenderer(EngineResources.TEXTURE_2D);
                once.setMainTextureChannel(texture);
                once.setSizePix(Pattern.SIZE, Pattern.SIZE);
                once.setPosition(new Vector2f(0, 0));
                TilePatternRenderer tiles = new TilePatternRenderer(EngineResources.TEXTURE_2D);
                tiles.setMainTextureChannel(texture);
                tiles.setPosition(LEFT, TOP).setSize(width, height);
                setting.set(tiles);
                try {
                    CapturedImage image = capture.draw(once::display).image();
                    for (EBatch2DMode mode : EBatch2DMode.values()) {
                        Views.engine().setBatch2DMode(mode);
                        CapturedImage picture = capture.draw(tiles::display).image();
                        if (mode != EBatch2DMode.OFF)
                            assertEquals(1, scene.batch2D().lastFrameDraws(), mode + ": one draw");
                        for (int y = -5; y < height + 5; ++y) {
                            for (int x = -5; x < width + 5; ++x) {
                                boolean inside = x >= cutLeft && x < cutRight && y >= cutTop && y < cutBottom;
                                int tile = !inside ? E
                                        : drawn[y / TILE % drawn.length][x / TILE % drawn[0].length];
                                int expected = tile == E ? CapturedDrawing.DEFAULT_BACKGROUND
                                        : image.rgb(tile % 4 * TILE + x % TILE, tile / 4 * TILE + y % TILE);
                                assertClose(expected, picture.rgb(LEFT + x, TOP + y), mode + ", pixel " + x + ", "
                                        + y);
                            }
                        }
                    }
                } finally {
                    once.unload();
                    tiles.unload();
                    texture.delete();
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

    @Test
    void nothingToDraw(SceneRunner runner) {
        inScene(runner, scene -> {
            try (Views.Scope ignored = Views.enter(scene)) {
                Pattern texture = new Pattern();
                TilePatternRenderer tiles = new TilePatternRenderer(EngineResources.TEXTURE_2D);
                tiles.setMainTextureChannel(texture);
                tiles.setPosition(LEFT, TOP).setSize(32, 32);
                Capture capture = new Capture(runner);
                try {
                    for (EBatch2DMode mode : EBatch2DMode.values()) {
                        Views.engine().setBatch2DMode(mode);
                        tiles.setPattern(null);
                        assertEquals(0, capture.draw(tiles::display).drawnPixels(), mode + ": no pattern");
                        tiles.setPattern(TilePattern.of(SET, 2, 5, E)).setCut(16, 0, 32, 32);
                        assertEquals(0, capture.draw(tiles::display).drawnPixels(), mode + ": empty cells only");
                        tiles.setCut(0, 32, 32, NONE);
                        assertEquals(0, capture.draw(tiles::display).drawnPixels(), mode + ": all of it cut");
                        tiles.clearCut();
                        assertEquals(16 * 32, capture.draw(tiles::display).drawnPixels(), mode + ": drawn again");
                    }
                } finally {
                    tiles.unload();
                    texture.delete();
                }
            }
        });
    }

    // Its size and its cut changed at each frame, the count of its tiles changing
    @Test
    void aDrawInTheBatchAllocatesNothing(SceneRunner runner) {
        inScene(runner, scene -> {
            try (Views.Scope ignored = Views.enter(scene)) {
                Pattern texture = new Pattern();
                TilePatternRenderer tiles = new TilePatternRenderer(EngineResources.TEXTURE_2D);
                tiles.setMainTextureChannel(texture);
                tiles.setPattern(TilePattern.of(SET, 3, 5, 7, 13).withBorders(1, 0, 1, 0))
                        .setTint(new Color4f(1, 0.5f, 1, 1));
                try {
                    Views.engine().setBatch2DMode(EBatch2DMode.ORPHAN);
                    Allocations.assertNoAllocationPerOperation(count -> {
                        for (int i = 0; i < count; ++i)
                            tiles.setSize(40 + i % 50, 60).setCut(0, 0, NONE, 20 + i % 30).display();
                    }, scene.batch2D()::flush, DRAW_OPERATIONS);
                } finally {
                    tiles.unload();
                    texture.delete();
                }
            }
        });
    }
}
