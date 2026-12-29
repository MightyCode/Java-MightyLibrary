package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGTextureCache;
import io.github.mightycode.mightylib.main.internal.MainAccess;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawSortKeys;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.EBatch2DMode;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.test.Allocations;
import io.github.mightycode.mightylib.test.CapturedDrawing;
import io.github.mightycode.mightylib.test.ImageComparison;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import io.github.mightycode.mightylibdemo.main.DemoTestConfig;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import static io.github.mightycode.mightylibdemo.scenes.TileMapBatchGLTest.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL30.*;

/**
 * The acceptance scene of the 2D batch: its mix (animated slimes and tiles of one atlas, shapes with strokes, texts)
 * batched is the mix drawn alone in every mode, sorted by state in a handful of draw calls, and a frame allocates
 * nothing per object; its world of the view culling draws a part of itself, and what its keys change in the engine
 * is set back when it is left. The CPU time is measured apart (tools/stress.py: it depends on the machine).
 */
@MightySceneTest(config = DemoTestConfig.class)
class Stress2DGLTest {
    private static final EBatch2DMode[] BATCHED = {EBatch2DMode.ORPHAN, EBatch2DMode.RING, EBatch2DMode.INSTANCED};
    // The mix sorted by state: one draw call per state (sprites of the atlas, shapes, texts), whatever N
    private static final int SORTED_MIX_MAX_CALLS = 3;

    // The scene after F pressed modes times (1: shapes, 2: mix, 3: svg, 4: culling) and N doubled doublings times from 1000
    // (halved for a negative number)
    private static Stress2D start(SceneRunner runner, int modes, int doublings) {
        runner.start("Stress2D").untilLoaded();
        runner.frames(2);
        for (int i = 0; i < modes; ++i)
            runner.key(GLFW_KEY_F, 1).frames(2);
        for (int i = 0; i < Math.abs(doublings); ++i)
            runner.key(doublings > 0 ? GLFW_KEY_K : GLFW_KEY_J, 1).frames(2);
        runner.frames(3);
        // The geometries of the SVG files asked by the frames built
        runner.engine().loadUntilDone();
        runner.frames(2);
        return (Stress2D) runner.scene();
    }

    @Test
    void theMixBatchedIsTheMixDrawnAlone(SceneRunner runner) {
        Stress2D scene = start(runner, 2, 1);
        assertEquals(2000, scene.objectCount());

        try (Views.Scope ignored = Views.enter(scene)) {
            try {
                // Unsorted: each batched mode is the picture drawn alone
                Views.engine().setBatch2DMode(EBatch2DMode.OFF);
                CapturedDrawing alone = runner.captureDrawing(scene::displayObjects);
                int drawn = alone.drawnPixels();
                assertTrue(drawn > 50_000, drawn + " pixels drawn");
                assertEveryModeDraws(runner, scene, alone, "");

                // Sorted by state: the overlapping objects of other states change order (drawn alone, the draws are
                // never sorted), the same picture in each batched mode, in a handful of draw calls
                scene.setDrawSortKey(DrawSortKeys.layerThenState());
                Views.engine().setBatch2DMode(EBatch2DMode.ORPHAN);
                CapturedDrawing sorted = runner.captureDrawing(scene::displayObjects);
                assertEquals(drawn, sorted.drawnPixels(), alone.width() * alone.height() / 500, "the same objects drawn, sorted");
                assertEveryModeDraws(runner, scene, sorted, "sorted ");
            } finally {
                Views.engine().setBatch2DMode(EBatch2DMode.ORPHAN);
                scene.setDrawSortKey(null);
            }
        }
    }

    // Each batched mode draws the expected picture; sorted, in at most SORTED_MIX_MAX_CALLS draw calls
    private static void assertEveryModeDraws(SceneRunner runner, Stress2D scene, CapturedDrawing expected,
                                             String sort) {
        for (EBatch2DMode mode : BATCHED) {
            Views.engine().setBatch2DMode(mode);
            CapturedDrawing batched = runner.captureDrawing(scene::displayObjects);
            int calls = scene.batch2D().lastFrameDrawCalls();
            String name = sort + mode;
            ImageComparison comparison = assertSamePicture(expected, batched, BATCHED_PICTURE, name);
            System.out.println("--Mix of 2000, " + name + ": " + calls + " draw calls, "
                    + comparison.differentPixels() + " different pixels");
            if (!sort.isEmpty())
                assertTrue(calls <= SORTED_MIX_MAX_CALLS, name + ": " + calls + " draw calls");
        }
    }

    // The seven vector shapes mixed, a third with a stroke: fills, strokes and grids in one draw call (the texts on the
    // screen of the scene add theirs)
    @Test
    void theShapesMixedAreOneDrawCall(SceneRunner runner) {
        Stress2D scene = start(runner, 1, 1);
        try (Views.Scope ignored = Views.enter(scene)) {
            try {
                for (EBatch2DMode mode : BATCHED) {
                    Views.engine().setBatch2DMode(mode);
                    runner.captureDrawing(scene::displayObjects);
                    assertEquals(1, scene.batch2D().lastFrameDrawCalls(), mode.toString());
                }
            } finally {
                Views.engine().setBatch2DMode(EBatch2DMode.ORPHAN);
            }
        }
    }

    // The SVG files of the demo mixed, turning: batched = drawn alone in every mode; one call per draw in their order
    // (5 files in turn: one call per run of draws of one range), one per file and level sorted by state
    @Test
    void theSVGFilesBatchedAreTheFilesDrawnAlone(SceneRunner runner) {
        Stress2D scene = start(runner, 3, -1);
        assertEquals(500, scene.objectCount());
        try (Views.Scope ignored = Views.enter(scene)) {
            try {
                Views.engine().setBatch2DMode(EBatch2DMode.OFF);
                CapturedDrawing alone = runner.captureDrawing(scene::displayObjects);
                assertTrue(alone.drawnPixels() > 50_000, alone.drawnPixels() + " pixels drawn");
                for (EBatch2DMode mode : BATCHED) {
                    Views.engine().setBatch2DMode(mode);
                    CapturedDrawing batched = runner.captureDrawing(scene::displayObjects);
                    assertSamePicture(alone, batched, BATCHED_PICTURE, "svg " + mode);
                    assertEquals(500, scene.batch2D().lastFrameDrawCalls(), mode.toString());
                    assertEquals(500, scene.batch2D().lastFrameDraws(), mode.toString());
                }
                scene.setDrawSortKey(DrawSortKeys.layerThenState());
                runner.captureDrawing(scene::displayObjects);
                int sorted = scene.batch2D().lastFrameDrawCalls();
                assertTrue(sorted >= 5 && sorted <= 25, sorted + " calls sorted by state");
                assertEquals(500, scene.batch2D().lastFrameDraws());
            } finally {
                scene.setDrawSortKey(null);
                Views.engine().setBatch2DMode(EBatch2DMode.ORPHAN);
            }
        }
    }

    // The SVG files in texture (T): batched = drawn alone in every mode; one call per page of the atlas (and texture of
    // its own) unsorted, the quads of the images of a page following each other whatever their file
    @Test
    void theSVGFilesInTextureAreOneCallPerPage(SceneRunner runner) {
        Stress2D scene = start(runner, 3, -1);
        runner.key(GLFW_KEY_T, 1).frames(3);
        runner.engine().loadUntilDone();
        runner.frames(4);
        try (Views.Scope ignored = Views.enter(scene)) {
            SVGTextureCache textures = MainAccess.engine().svgTextures(Views.engine());
            try {
                Views.engine().setBatch2DMode(EBatch2DMode.OFF);
                CapturedDrawing alone = runner.captureDrawing(scene::displayObjects);
                assertTrue(alone.drawnPixels() > 50_000, alone.drawnPixels() + " pixels drawn");
                assertEquals(0, textures.pendingRequests(), "every image made");
                int images = textures.pageCount() + textures.ownTextureCount();
                for (EBatch2DMode mode : BATCHED) {
                    Views.engine().setBatch2DMode(mode);
                    CapturedDrawing batched = runner.captureDrawing(scene::displayObjects);
                    assertSamePicture(alone, batched, BATCHED_PICTURE, "svg in texture " + mode);
                    assertEquals(500, scene.batch2D().lastFrameDraws(), mode.toString());
                    assertTrue(scene.batch2D().lastFrameDrawCalls() <= Math.max(1, images),
                            mode + ": " + scene.batch2D().lastFrameDrawCalls() + " calls for " + images
                                    + " textures");
                }
                System.out.println("--SVG in texture: " + scene.batch2D().lastFrameDrawCalls() + " calls, "
                        + textures.pageCount() + " pages, " + textures.ownTextureCount() + " textures of their own, "
                        + textures.sharedCount() + " shared images");
            } finally {
                Views.engine().setBatch2DMode(EBatch2DMode.ORPHAN);
            }
        }
        runner.key(GLFW_KEY_T, 1).frames(2);
    }

    // A frame of the SVG files (turning, choosing a geometry, writing its vertices) allocates nothing per file
    @Test
    void aFrameOfTheSVGFilesAllocatesNothingPerFile(SceneRunner runner) {
        start(runner, 3, -2);
        long atN = allocatedBy(runner, 20);

        runner.key(GLFW_KEY_K, 1).frames(2).key(GLFW_KEY_K, 1).frames(2);
        runner.engine().loadUntilDone();
        assertEquals(1000, ((Stress2D) runner.scene()).objectCount());
        long at4N = allocatedBy(runner, 20);

        // A byte per file and frame would be 15 KB more
        System.out.println("--SVG, 20 frames: " + atN + " bytes allocated at 250 files, " + at4N + " at 1000");
        assertTrue(at4N - atN < 8_000, atN + " bytes allocated at 250 files, " + at4N + " at 1000");
    }

    // With the ring of one coin in ten trimmed and turning (R), a frame builds their geometries again without
    // allocating: as much at 1000 files (100 built at each frame) as at 250 (25)
    @Test
    void aFrameOfAnAnimatedTrimAllocatesNothingPerFile(SceneRunner runner) {
        start(runner, 3, -2);
        runner.key(GLFW_KEY_R, 1).frames(3);
        runner.engine().loadUntilDone();
        assertEquals(25, instanceRanges(runner));
        long atN = allocatedBy(runner, 20);

        runner.key(GLFW_KEY_K, 1).frames(2).key(GLFW_KEY_K, 1).frames(2);
        runner.engine().loadUntilDone();
        runner.frames(2);
        assertEquals(100, instanceRanges(runner));
        long at4N = allocatedBy(runner, 20);

        // 48 bytes per geometry built would be 72 KB more
        System.out.println("--SVG trim, 20 frames: " + atN + " bytes allocated at 250 files, " + at4N + " at 1000");
        assertTrue(at4N - atN < 8_000, atN + " bytes allocated at 250 files, " + at4N + " at 1000");
    }

    // With the animated files (N), a frame plays the animations of every renderer (advance, evaluate, compose)
    // without allocating: as much at 1000 files as at 250
    @Test
    void aFrameOfTheAnimatedFilesAllocatesNothingPerFile(SceneRunner runner) {
        start(runner, 3, -2);
        runner.key(GLFW_KEY_N, 1).frames(3);
        runner.engine().loadUntilDone();
        runner.frames(2);
        assertEquals(250, animationPlayers(runner));
        long atN = allocatedBy(runner, 20);

        runner.key(GLFW_KEY_K, 1).frames(2).key(GLFW_KEY_K, 1).frames(2);
        runner.engine().loadUntilDone();
        runner.frames(2);
        assertEquals(1000, animationPlayers(runner));
        long at4N = allocatedBy(runner, 20);

        System.out.println("--SVG animated, 20 frames: " + atN + " bytes allocated at 250 files, " + at4N
                + " at 1000");
        assertTrue(at4N - atN < 8_000, atN + " bytes allocated at 250 files, " + at4N + " at 1000");
    }

    // With the files that animate their geometry (N twice), each renderer builds its own geometry again at each frame
    // (a range of its own each). The only allocation per file is the known one of the tessellator for the stroke of a
    // closed shape (a fill with a hole: the rings and the ring of the dashes; limites.md, Chemins vectoriels), bounded
    // here: nothing else grows with the files
    @Test
    void aFrameOfTheAnimatedGeometryAllocatesNothingPerFile(SceneRunner runner) {
        start(runner, 3, -2);
        runner.key(GLFW_KEY_N, 1).frames(3).key(GLFW_KEY_N, 1).frames(3);
        runner.engine().loadUntilDone();
        runner.frames(4);
        // The players of the files drawn before may not be collected yet: the ranges count the renderers
        assertEquals(250, runner.engine().engine().stats().toJson().getJSONObject("svgInstances").getInt("ranges"));
        long atN = allocatedBy(runner, 20);

        runner.key(GLFW_KEY_K, 1).frames(2).key(GLFW_KEY_K, 1).frames(2);
        runner.engine().loadUntilDone();
        runner.frames(4);
        assertEquals(1000, runner.engine().engine().stats().toJson().getJSONObject("svgInstances").getInt("ranges"));
        long at4N = allocatedBy(runner, 20);

        System.out.println("--SVG animated geometry, 20 frames: " + atN + " bytes allocated at 250 files, " + at4N
                + " at 1000");
        long perFileAndFrame = (at4N - atN) / (750 * 20);
        assertTrue(perFileAndFrame < 400, perFileAndFrame + " bytes allocated per file and frame: " + atN
                + " at 250 files, " + at4N + " at 1000");
        // N again: the still files, no geometry of their own left
        runner.key(GLFW_KEY_N, 1).frames(3);
        runner.engine().loadUntilDone();
        runner.frames(2);
        assertEquals(0, runner.engine().engine().stats().toJson().getJSONObject("svgInstances").getInt("ranges"));
    }

    // The players of animations of the SVG renderers alive
    private static int animationPlayers(SceneRunner runner) {
        return runner.engine().engine().stats().toJson().getJSONObject("svgAnimations").getInt("players");
    }

    // The ranges of the geometries of the SVG renderers held now
    private static int instanceRanges(SceneRunner runner) {
        return runner.engine().engine().stats().toJson().getJSONObject("svgInstances").getInt("ranges");
    }

    // A frame of the mix (turning, animating, drawing) allocates nothing per object: as much at 4N as at N
    @Test
    void aFrameOfTheMixAllocatesNothingPerObject(SceneRunner runner) {
        start(runner, 2, 1);
        long atN = allocatedBy(runner, 60);

        runner.key(GLFW_KEY_K, 1).frames(2).key(GLFW_KEY_K, 1).frames(2);
        assertEquals(8000, ((Stress2D) runner.scene()).objectCount());
        long at4N = allocatedBy(runner, 60);

        // A few KB per frame whatever N (texts of the counters...); a byte per object and frame would be 360 KB more
        System.out.println("--Mix, 60 frames: " + atN + " bytes allocated at 2000 objects, " + at4N + " at 8000");
        assertTrue(at4N - atN < 16_000, atN + " bytes allocated at 2000 objects, " + at4N + " at 8000");
    }

    // The world of the culling mode, at zoom 1 in its middle: the culling of the engine leaves out most of its draws
    @Test
    void theWorldOfTheCullingIsDrawnInPart(SceneRunner runner) {
        Stress2D scene = start(runner, 4, 0);
        // The fixed population of the world and its tile map, whatever N
        assertEquals(801, scene.objectCount());
        runner.key(GLFW_KEY_K, 1).frames(2);
        assertEquals(801, scene.objectCount());

        assertTrue(runner.engine().engine().isViewCulling2D());
        runner.frames(2);
        int culled = scene.batch2D().lastFrameCulled();
        int drawn = scene.batch2D().lastFrameDraws();
        assertTrue(culled > 400, culled + " draws culled");

        // C turns the culling off: nothing culled, the culled draws written again
        runner.key(GLFW_KEY_C, 1).frames(3);
        assertFalse(runner.engine().engine().isViewCulling2D());
        assertEquals(0, scene.batch2D().lastFrameCulled());
        int drawnWithoutCulling = scene.batch2D().lastFrameDraws();
        assertTrue(drawnWithoutCulling - drawn > culled / 2,
                drawn + " draws with the culling (" + culled + " culled), " + drawnWithoutCulling + " without");
    }

    // I, B and G turn on the tools of the culling (batch cull); back to the menu, they are off again
    @Test
    void leavingTheSceneTurnsOffTheToolsOfTheCulling(SceneRunner runner) {
        start(runner, 0, 0);
        JSONObject before = runner.execute("batch cull").getData();
        assertEquals(0, before.getInt("inset"));
        assertFalse(before.getBoolean("show"));
        assertFalse(before.getBoolean("frozen"));

        runner.key(GLFW_KEY_I, 1).frames(2).key(GLFW_KEY_B, 1).frames(2).key(GLFW_KEY_G, 1).frames(2);
        JSONObject on = runner.execute("batch cull").getData();
        assertTrue(on.getInt("inset") > 0);
        assertTrue(on.getBoolean("show"));
        assertTrue(on.getBoolean("frozen"));

        runner.key(GLFW_KEY_ESCAPE, 1).frames(3);
        assertFalse(runner.scene() instanceof Stress2D);
        JSONObject after = runner.execute("batch cull").getData();
        assertEquals(0, after.getInt("inset"));
        assertFalse(after.getBoolean("show"));
        assertFalse(after.getBoolean("frozen"));
    }

    // M and C change the mode of the batch and the culling of the engine; back to the menu, both are as before
    @Test
    void leavingTheSceneSetsBackTheBatchAndTheCulling(SceneRunner runner) {
        start(runner, 0, 0);
        EBatch2DMode mode = runner.engine().engine().batch2DMode();
        boolean culling = runner.engine().engine().isViewCulling2D();

        runner.key(GLFW_KEY_M, 1).frames(2).key(GLFW_KEY_C, 1).frames(2);
        assertNotEquals(mode, runner.engine().engine().batch2DMode());
        assertNotEquals(culling, runner.engine().engine().isViewCulling2D());

        runner.key(GLFW_KEY_ESCAPE, 1).frames(3);
        assertFalse(runner.scene() instanceof Stress2D);
        assertEquals(mode, runner.engine().engine().batch2DMode());
        assertEquals(culling, runner.engine().engine().isViewCulling2D());
    }

    // Bytes allocated by this thread (the main thread of the engine) in count frames: the least of 6 windows after one
    // to warm up (the first frames still run code the JIT has not compiled, which allocates more). The frames are sent
    // whole but no pixel is drawn: the CI draws them on the processor, minutes for a picture nobody reads
    private static long allocatedBy(SceneRunner runner, int count) {
        glEnable(GL_RASTERIZER_DISCARD);
        try {
            return Allocations.leastBytes(() -> runner.frames(count), 6);
        } finally {
            glDisable(GL_RASTERIZER_DISCARD);
        }
    }

    // The mode particles: about N alive, every emitter in one call of the batch; gone with the mode
    @Test
    void theParticlesAreOneDrawCall(SceneRunner runner) {
        Stress2D scene = start(runner, 6, 1);
        assertEquals(2000, scene.objectCount());
        try (Views.Scope ignored = Views.enter(scene)) {
            CapturedDrawing drawing = runner.captureDrawing(scene::displayObjects);
            assertTrue(drawing.drawnPixels() > 20_000, drawing.drawnPixels() + " pixels drawn");
            assertEquals(1, scene.batch2D().lastFrameDrawCalls(), "draw calls");
        }
        JSONObject listed = runner.execute("particles").getData().getJSONArray("particles").getJSONObject(0);
        assertEquals(2000, listed.getInt("alive"), 200);
        assertEquals(0, listed.getLong("refused"));
        runner.key(GLFW_KEY_F, 1).frames(2);
        assertEquals(0, runner.execute("particles").getData().getJSONArray("particles").length());
    }
}
