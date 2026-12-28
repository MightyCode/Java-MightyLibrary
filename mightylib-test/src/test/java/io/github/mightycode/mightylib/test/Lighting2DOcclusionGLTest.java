package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.Occluder2DComponent;
import io.github.mightycode.mightylib.graphics.renderer.EBlendMode;
import io.github.mightycode.mightylib.graphics.renderer.Material;
import io.github.mightycode.mightylib.graphics.renderer._2D.IRenderTextureBindable;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.ELightReception2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.IOcclusion2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Occluder2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.OccluderGrids;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.PointLight2D;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.physics.arcade.ArrayArcadeGrid;
import io.github.mightycode.mightylib.physics.arcade.EArcadeCell;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.EPixelSnap;
import org.junit.jupiter.api.Test;
import org.lwjgl.BufferUtils;

import java.nio.ByteBuffer;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.opengl.GL11.GL_RED;
import static org.lwjgl.opengl.GL11.GL_TEXTURE_2D;
import static org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE;
import static org.lwjgl.opengl.GL11.glGetTexImage;

/*
 * The occlusion image of a lighting read back: a camera at 16 pixels per unit at the origin, a grid of cells of 16
 * pixels at 16 pixels per unit (its pixels are those of the image), a light with shadows in the view.
 */
@MightySceneTest(config = SceneRunnerTest.Config.class)
class Lighting2DOcclusionGLTest {
    static final float PIXELS_PER_UNIT = 16f;

    static Consumer<OccludedScene> setup = scene -> {};

    public static final class OccludedScene extends Scene {
        Lighting2D lighting;
        final ArrayArcadeGrid grid = new ArrayArcadeGrid(10, 6, 16);
        final PointLight2D light = new PointLight2D(4f, 4f);
        int drawings;
        // Made by the drawer of a test, freed with the scene
        Material white;

        @Override
        public void launch(String[] args) {
            camera2D().setPixelsPerUnit(PIXELS_PER_UNIT);
            lighting = enableLighting2D();
            lighting.addOccluderGrid(OccluderGrids.of(grid, PIXELS_PER_UNIT));
            light.setShadows(true).setPosition(5f, 5f);
            lighting.add(light);
            setup.accept(this);
        }

        @Override
        public void display() {
            setVirtualScene();
            clear();
            setAndDisplayRealScene();
        }

        // A quad of four corners in world units, through the camera of the world or of the image
        void quad(DrawBatch2D batch, Camera2D camera, float... corners) {
            if (white == null) {
                white = new Material(EngineResources.COLOR_SHAPE_2D).setBlendMode(EBlendMode.NONE);
                white.retain();
            }
            int state = batch.state(white, camera, ELightReception2D.NONE);
            if (state >= 0)
                batch.quad(state, 0, 0f, corners[0], corners[1], 0f, 0f, corners[2], corners[3], 1f, 0f, corners[4],
                        corners[5], 1f, 1f, corners[6], corners[7], 0f, 1f, 0xFFFFFFFF);
        }

        @Override
        public void unload() {
            super.unload();
            if (white != null)
                white.release();
        }
    }

    private static OccludedScene start(SceneRunner runner, Consumer<OccludedScene> setUp) {
        setup = setUp;
        try {
            runner.start(OccludedScene::new).untilLoaded();
            runner.frames(2);
            return (OccludedScene) runner.scene();
        } finally {
            setup = scene -> {};
        }
    }

    // The occlusion image as it is now: its value (0 to 255) at an occlusion pixel, 0 outside its rectangle
    private static final class Pixels {
        private final IOcclusion2D occlusion;
        private final ByteBuffer texels;
        private final int textureWidth;

        Pixels(Lighting2D lighting) {
            occlusion = lighting.occlusion();
            IRenderTextureBindable texture = occlusion.texture();
            textureWidth = texture.getWidth();
            texels = BufferUtils.createByteBuffer(texture.getWidth() * texture.getHeight());
            texture.bindRenderTexture(0);
            glGetTexImage(GL_TEXTURE_2D, 0, GL_RED, GL_UNSIGNED_BYTE, texels);
        }

        int at(int x, int y) {
            int column = x - occlusion.x();
            int fromTop = y - occlusion.y();
            if (column < 0 || fromTop < 0 || column >= occlusion.width() || fromTop >= occlusion.height())
                return 0;
            // Its top row at the top of the rectangle: the rows of the texture go up
            int row = occlusion.height() - 1 - fromTop;
            return texels.get(row * textureWidth + column) & 0xFF;
        }
    }

    @Test
    void cellsOfTheGridAreOpaqueAndARowIsMerged(SceneRunner runner) {
        OccludedScene scene = start(runner, s -> s.grid.set(2, 1, EArcadeCell.SOLID)
                .fill(4, 3, 3, 1, EArcadeCell.SOLID).setBoxes(1, 4, EArcadeCell.SOLID, 0, 8, 16, 8));
        IOcclusion2D occlusion = scene.lighting.occlusion();
        assertTrue(occlusion.isDrawn());
        assertEquals(1, scene.lighting.lastShadowLights());
        assertEquals(0, occlusion.x(), "the view from the origin");
        assertEquals(0, occlusion.y());
        assertEquals(PIXELS_PER_UNIT, occlusion.pixelsPerUnit());
        assertEquals(5, scene.lighting.lastOcclusionCells());
        assertEquals(3, scene.lighting.lastOcclusionRects(), "the three cells of the row 3 in one rectangle");

        Pixels pixels = new Pixels(scene.lighting);
        assertEquals(255, pixels.at(40, 24), "the cell (2, 1)");
        assertEquals(0, pixels.at(8, 8), "a clear cell");
        assertEquals(0, pixels.at(63, 50));
        assertEquals(255, pixels.at(64, 50), "the first pixel of the run");
        assertEquals(255, pixels.at(111, 63), "its last pixel");
        assertEquals(0, pixels.at(112, 50));
        assertEquals(0, pixels.at(24, 68), "above the half box");
        assertEquals(255, pixels.at(24, 76), "the bottom half of the cell (1, 4)");
        runner.toEmptyScene();
    }

    @Test
    void aCellChangedIsSeenAtTheNextFrame(SceneRunner runner) {
        OccludedScene scene = start(runner, s -> {});
        assertEquals(0, new Pixels(scene.lighting).at(120, 8));

        scene.grid.set(7, 0, EArcadeCell.SOLID);
        runner.frames(1);
        assertEquals(255, new Pixels(scene.lighting).at(120, 8), "nothing to rebuild");
        scene.grid.set(7, 0, EArcadeCell.EMPTY);
        runner.frames(1);
        assertEquals(0, new Pixels(scene.lighting).at(120, 8));
        runner.toEmptyScene();
    }

    @Test
    void anOccluderTurnedOnOrOff(SceneRunner runner) {
        Occluder2D door = new Occluder2D(2f, 1f).setPosition(20f, 10f);
        OccludedScene scene = start(runner, s -> s.lighting.addOccluder(door));
        assertSame(scene.lighting, door.getLighting());
        assertEquals(1, scene.lighting.lastOccluders());
        Pixels pixels = new Pixels(scene.lighting);
        assertEquals(255, pixels.at(320, 160), "its center");
        assertEquals(255, pixels.at(304, 152), "its top left pixel");
        assertEquals(0, pixels.at(303, 152));
        assertEquals(0, pixels.at(336, 160), "right of it");

        door.setEnabled(false);
        runner.frames(1);
        assertEquals(0, scene.lighting.lastOccluders());
        assertEquals(0, new Pixels(scene.lighting).at(320, 160), "an open door");

        // Moved by its anchor
        door.setEnabled(true).setAnchor((occluder, out) -> out.set(4f, 4f));
        runner.frames(1);
        assertEquals(255, new Pixels(scene.lighting).at(64, 64));
        assertEquals(4f, door.getDrawnPosition().x());
        runner.toEmptyScene();
    }

    @Test
    void anOccluderOfAnEntityInTheLightingOfItsWorld(SceneRunner runner) {
        OccludedScene scene = start(runner, s -> {});
        EntityWorld world = new EntityWorld();
        try (Views.Scope ignored = Views.enter(scene)) {
            Entity early = new Entity("early").setPosition(2f, 2f).setSize(1f, 1f);
            Occluder2DComponent waiting = early.add(new Occluder2DComponent().addBox(0f, 2f, 1f, 1f));
            world.add(early);
            assertNull(waiting.occluder().getLighting(), "no lighting yet: it waits");

            world.setLighting2D(scene.lighting);
            assertSame(scene.lighting, waiting.occluder().getLighting(), "moved to the lighting given");
            assertSame(scene.lighting, waiting.occluder(1).getLighting(), "with its other rectangle");
            waiting.addBox(0f, 4f, 1f, 1f);
            assertSame(scene.lighting, waiting.occluder(2).getLighting(), "added while in it");
            Entity late = new Entity("late").setPosition(10f, 6f).setSize(2f, 1f);
            Occluder2DComponent carried = late.add(new Occluder2DComponent());
            world.add(late);
            assertTrue(scene.lighting.occluders().contains(carried.occluder()), "added with its entity");
        }
        runner.frames(1);
        Pixels pixels = new Pixels(scene.lighting);
        assertEquals(4, scene.lighting.lastOccluders());
        assertEquals(255, pixels.at(40, 40), "the box of the early entity");
        assertEquals(0, pixels.at(40, 56), "between its rectangles");
        assertEquals(255, pixels.at(40, 72));
        assertEquals(255, pixels.at(40, 104));
        assertEquals(255, pixels.at(191, 104), "the box of the late entity");
        assertEquals(0, pixels.at(192, 104));

        try (Views.Scope ignored = Views.enter(scene)) {
            world.clear();
            assertTrue(scene.lighting.occluders().isEmpty(), "removed with their entities");
        }
        runner.toEmptyScene();
    }

    @Test
    void aFreeDrawingSeesTheCameraOfTheImage(SceneRunner runner) {
        float[] seen = new float[2];
        OccludedScene scene = start(runner, s -> s.lighting.addOcclusionDrawer((lighting, batch, camera) -> {
            ++s.drawings;
            seen[0] = camera.getViewWidth();
            seen[1] = camera.getPixelsPerUnit();
        }));
        assertTrue(scene.drawings > 0);
        assertEquals(scene.lighting.occlusion().width() / PIXELS_PER_UNIT, seen[0], 1e-4f, "the rectangle in units");
        assertEquals(PIXELS_PER_UNIT, seen[1]);
        runner.toEmptyScene();
    }

    private static float[] turned(float centerX, float centerY, float width, float height, double degrees) {
        float cos = (float) Math.cos(Math.toRadians(degrees));
        float sin = (float) Math.sin(Math.toRadians(degrees));
        float[] corners = new float[8];
        for (int i = 0; i < 4; ++i) {
            float x = i == 0 || i == 3 ? -width / 2 : width / 2;
            float y = i < 2 ? -height / 2 : height / 2;
            corners[i * 2] = centerX + x * cos - y * sin;
            corners[i * 2 + 1] = centerY + x * sin + y * cos;
        }
        return corners;
    }

    // The pixels of the view where the shapes drawn in the world and the occlusion image differ, then the pixels of the
    // shapes on their contour
    private static int[] compare(SceneRunner runner, OccludedScene scene, float[] bar) {
        Camera2D camera = scene.camera2D();
        runner.frames(1);
        Pixels pixels = new Pixels(scene.lighting);
        CapturedImage world = runner.captureDrawing(0, () -> {
            for (int column = 2; column < 8; ++column)
                scene.quad(scene.batch2D(), camera, column, 3f, column + 1f, 3f, column + 1f, 4f, column, 4f);
            if (bar != null)
                scene.quad(scene.batch2D(), camera, bar);
        }).image();
        int wrong = 0;
        int contour = 0;
        for (int y = 1; y < world.height() - 1; ++y) {
            for (int x = 1; x < world.width() - 1; ++x) {
                boolean shape = (world.rgb(x, y) & 0xFF) > 127;
                if (shape != pixels.at(x, y) > 127)
                    ++wrong;
                if (shape && ((world.rgb(x - 1, y) & 0xFF) < 128 || (world.rgb(x + 1, y) & 0xFF) < 128
                        || (world.rgb(x, y - 1) & 0xFF) < 128 || (world.rgb(x, y + 1) & 0xFF) < 128))
                    ++contour;
            }
        }
        return new int[]{wrong, contour};
    }

    // A pixel of the view is in the occlusion image when the shape drawn in the world covers it: no pixel of the shape
    // lit as the ground, whatever the zoom, the place and the turn of the camera
    @Test
    void theOcclusionHasThePixelsOfTheShape(SceneRunner runner) {
        float[][] bar = new float[1][];
        // A row of tiles (2 to 7, row 3) drawn cell by cell in the world, merged in the image; margins all around
        OccludedScene scene = start(runner, s -> {
            s.grid.fill(2, 3, 6, 1, EArcadeCell.SOLID);
            s.light.setSize(90f, 60f);
            s.lighting.addOcclusionDrawer((lighting, batch, camera) -> {
                if (bar[0] != null)
                    s.quad(batch, camera, bar[0]);
            });
        });
        Camera2D camera = scene.camera2D();
        camera.setPixelSnap(EPixelSnap.OFF);
        int wrong = 0;
        int contour = 0;
        for (float zoom : new float[]{1f, 1.5f, 2f, 4f}) {
            for (float turn : new float[]{0f, 0.3f}) {
                for (float shift : new float[]{0f, 0.4f}) {
                    camera.setZoomLevel(zoom);
                    camera.setRotation(turn);
                    // The world turns around its origin: (5, 4.5) in the middle, on a pixel of the screen, shifted
                    double step = 1 / (PIXELS_PER_UNIT * zoom);
                    double left = 5 * Math.cos(turn) - 4.5 * Math.sin(turn) - camera.getViewWidth() / 2;
                    double top = 5 * Math.sin(turn) + 4.5 * Math.cos(turn) - camera.getViewHeight() / 2;
                    camera.setPos((float) ((Math.floor(left / step) + shift) * step),
                            (float) ((Math.floor(top / step) + shift) * step));
                    String where = "zoom " + zoom + ", camera turned by " + turn + ", shifted by " + shift;

                    bar[0] = null;
                    int[] tiles = compare(runner, scene, null);
                    IOcclusion2D occlusion = scene.lighting.occlusion();
                    assertTrue(occlusion.x() < 0 && occlusion.y() < 0, where + ": margins");
                    assertTrue(tiles[1] > 200 * zoom, where + ": the tiles in the view, " + tiles[1]);
                    if (turn == 0f)
                        assertEquals(0, tiles[0], where + ": pixels of the tiles and of the ground mixed");
                    for (int degrees = 8; degrees <= 20; degrees += 12) {
                        // 90 x 14 pixels
                        bar[0] = turned(5f, 5.5f, 90 / PIXELS_PER_UNIT, 14 / PIXELS_PER_UNIT, degrees);
                        int[] all = compare(runner, scene, bar[0]);
                        wrong += all[0];
                        contour += all[1];
                    }
                }
            }
        }
        // The card rounds a vertex to 1/256 of a pixel, not always the same way once moved by the margins: a pixel
        // whose center is that near to a turned side can change (0.3 to 1 in a pixel of the contour when the image is
        // not in the pixels of the view)
        assertTrue(contour > 20_000, "the contour of the shapes: " + contour);
        assertTrue(wrong * 1000 <= contour, wrong + " pixels wrong for " + contour + " on the contour");
        runner.toEmptyScene();
    }

    // A turned occluder of the engine: the pixels of the same quad drawn by a drawer of the game
    @Test
    void aTurnedOccluderHasThePixelsOfItsQuad(SceneRunner runner) {
        Occluder2D bar = new Occluder2D(90 / PIXELS_PER_UNIT, 14 / PIXELS_PER_UNIT).setPosition(12f, 8f);
        float[][] corners = new float[1][];
        OccludedScene scene = start(runner, s -> {
            s.lighting.addOccluder(bar);
            s.lighting.addOcclusionDrawer((lighting, batch, camera) -> {
                if (corners[0] != null)
                    s.quad(batch, camera, corners[0]);
            });
        });
        for (int degrees : new int[]{0, 5, 20, 45, 90, 137, -30}) {
            bar.setRotation((float) Math.toRadians(degrees)).setEnabled(true);
            corners[0] = null;
            runner.frames(1);
            Pixels occluder = new Pixels(scene.lighting);
            bar.setEnabled(false);
            corners[0] = turned(12f, 8f, bar.getWidth(), bar.getHeight(), degrees);
            runner.frames(1);
            Pixels quad = new Pixels(scene.lighting);
            int opaque = 0;
            for (int y = 0; y < 256; ++y) {
                for (int x = 100; x < 284; ++x) {
                    assertEquals(quad.at(x, y), occluder.at(x, y), degrees + " degrees, " + x + ", " + y);
                    opaque += occluder.at(x, y) > 127 ? 1 : 0;
                }
            }
            // Its area, to half a pixel along its contour (at 45 degrees it holds 19 diagonals of pixels, not 19.8)
            assertEquals(90 * 14, opaque, 104, degrees + " degrees");
        }
        runner.toEmptyScene();
    }

    @Test
    void aLightWithShadowsOutOfTheViewGrowsTheImage(SceneRunner runner) {
        OccludedScene scene = start(runner, s -> s.light.setPosition(-1f, 5f));
        IOcclusion2D occlusion = scene.lighting.occlusion();
        // Its box from -3 to 1: it lights inside the view
        assertTrue(occlusion.isDrawn());
        assertEquals(-48, occlusion.x());

        scene.light.setPosition(-10f, 5f);
        runner.frames(1);
        assertFalse(occlusion.isDrawn(), "its box out of the view: no light with shadows to draw for");
        assertEquals(0, scene.lighting.lastShadowLights());
        runner.toEmptyScene();
    }

    @Test
    void noImageWithoutALightWithShadows(SceneRunner runner) {
        OccludedScene scene = start(runner, s -> s.grid.set(2, 1, EArcadeCell.SOLID));
        assertTrue(scene.lighting.occlusion().isDrawn());

        scene.light.setShadows(false);
        runner.frames(1);
        assertFalse(scene.lighting.occlusion().isDrawn());
        assertEquals(0, scene.lighting.lastOcclusionCells());

        scene.light.setShadows(true).setEnabled(false);
        runner.frames(1);
        assertFalse(scene.lighting.occlusion().isDrawn(), "a light turned off");

        scene.light.setEnabled(true);
        scene.lighting.setShadowsEnabled(false);
        runner.frames(1);
        assertFalse(scene.lighting.occlusion().isDrawn(), "shadows turned off for the lighting");
        scene.lighting.setShadowsEnabled(true);
        runner.frames(1);
        assertTrue(scene.lighting.occlusion().isDrawn());
        runner.toEmptyScene();
    }

    @Test
    void aReleasedLightingRefusesItsOccluders(SceneRunner runner) {
        Occluder2D door = new Occluder2D(1f, 1f);
        OccludedScene scene = start(runner, s -> s.lighting.addOccluder(door));
        Lighting2D lighting = scene.lighting;
        runner.toEmptyScene();

        assertNull(door.getLighting(), "its occluders left with it");
        assertTrue(lighting.occluders().isEmpty());
        assertTrue(lighting.occluderGrids().isEmpty());
        assertThrows(IllegalStateException.class, () -> lighting.addOccluder(new Occluder2D(1f, 1f)));
        assertThrows(IllegalStateException.class, () -> lighting.addOccluderGrid(OccluderGrids.of(
                new ArrayArcadeGrid(1, 1, 16), 16f)));
        assertThrows(IllegalStateException.class, () -> lighting.addOcclusionDrawer((l, b, c) -> {}));
    }
}
