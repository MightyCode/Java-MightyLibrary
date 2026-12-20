package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.EBatch2DMode;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.ArrayArcadeGrid;
import io.github.mightycode.mightylib.physics.arcade.CutoutArcadeGrid;
import io.github.mightycode.mightylib.physics.arcade.EArcadeCell;
import io.github.mightycode.mightylib.physics.cutout.CutoutSet2D;
import io.github.mightycode.mightylib.physics.cutout.CutoutShapes;
import io.github.mightycode.mightylib.physics.cutout.CutoutZone2D;
import io.github.mightycode.mightylib.physics.cutout.ECutoutSide;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;
import org.lwjgl.BufferUtils;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.opengl.GL11.GL_RGBA;
import static org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE;
import static org.lwjgl.opengl.GL11.glReadPixels;

/*
 * A layer of solid cells drawn with a material cut by the cutout image of the scene (colored and textured cells, the
 * shaders of the shapes and of the sprites), read back from the surface: a pixel is drawn exactly where a box of one
 * pixel does not fit in the cut arcade grid of the same layer and zones (the same pixels in the drawing and in the
 * collisions), batched or drawn alone. Camera, grid and set at 16 pixels per unit; the view shows the pixels 320 to
 * 960 by 180 to 540 of the set.
 */
@MightySceneTest(config = SceneRunnerTest.Config.class)
class CutoutReadGLTest {
    static final float PIXELS_PER_UNIT = 16f;

    public static final class CutScene extends Scene {
        // Columns 34 to 45, rows 18 to 27 (pixels 544 to 735 by 288 to 447), one cell made of boxes
        final ArrayArcadeGrid grid = new ArrayArcadeGrid(60, 40, 16).fill(34, 18, 12, 10, EArcadeCell.SOLID)
                .setBoxes(40, 18, EArcadeCell.SOLID, 0, 0, 16, 5, 3, 9, 6, 7);
        final CutoutSet2D set = new CutoutSet2D(PIXELS_PER_UNIT);
        final List<RectangleRenderer> cells = new ArrayList<>();
        RectangleRenderer hud;
        ByteBuffer read;
        int width;
        int height;

        @Override
        public void launch(String[] args) {
            camera2D().setPixelsPerUnit(PIXELS_PER_UNIT);
            set.add(new CutoutZone2D(CutoutShapes.circle(48)).setPosition(640, 360));
            set.add(new CutoutZone2D(CutoutShapes.rectangle(30, 70)).setPosition(560, 300));
            enableCutout2D().setSet(set);

            int[] box = new int[4];
            for (int row = 0; row < grid.rows(); ++row) {
                for (int column = 0; column < grid.columns(); ++column) {
                    if (grid.cell(column, row) != EArcadeCell.SOLID)
                        continue;
                    int count = Math.max(1, grid.boxCount(column, row));
                    for (int i = 0; i < count; ++i) {
                        if (grid.boxCount(column, row) > 0)
                            grid.box(column, row, i, box);
                        else
                            box = new int[]{0, 0, 16, 16};
                        // Half of the cells textured (white texture: the textured shaders, alone and batched)
                        RectangleRenderer cell;
                        if ((column + row) % 2 == 0) {
                            cell = new RectangleRenderer(EngineResources.TEXTURE_2D);
                            cell.setMainTextureChannel(EngineResources.WHITE_TEXTURE);
                        } else {
                            cell = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
                            cell.setColorMode(new Color4f(1f, 1f, 1f, 1f));
                        }
                        cell.setSizePix(box[2], box[3]);
                        cell.setPosition(new Vector2f((column * 16 + box[0]) / PIXELS_PER_UNIT,
                                (row * 16 + box[1]) / PIXELS_PER_UNIT));
                        cell.setCutout(ECutoutSide.OUTSIDE);
                        cells.add(cell);
                    }
                }
            }
            // A HUD over the top left of the view: not cut
            hud = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
            hud.setReferenceCamera(screenCamera2D());
            hud.setColorMode(new Color4f(1f, 0f, 0f, 1f));
            hud.setSizePix(40, 30);
            hud.setPosition(new Vector2f(0f, 0f));
        }

        @Override
        public void display() {
            setVirtualScene();
            clear();
            for (RectangleRenderer cell : cells)
                cell.display();
            hud.display();
            if (read == null) {
                GLContext context = GLContext.current();
                width = context.viewportWidth();
                height = context.viewportHeight();
                GLContext.FlushCurrentDraws(this);
                read = BufferUtils.createByteBuffer(width * height * 4);
                glReadPixels(0, 0, width, height, GL_RGBA, GL_UNSIGNED_BYTE, read);
            }
            setAndDisplayRealScene();
        }

        void side(ECutoutSide side) {
            for (RectangleRenderer cell : cells)
                cell.setCutout(side);
        }

        @Override
        public void unload() {
            for (RectangleRenderer cell : cells)
                cell.unload();
            hud.unload();
            super.unload();
        }

        // The red and green of the surface at a pixel of the view (from the top)
        int red(int x, int y) {
            return read.get(((height - 1 - y) * width + x) * 4) & 0xFF;
        }

        int green(int x, int y) {
            return read.get(((height - 1 - y) * width + x) * 4 + 1) & 0xFF;
        }
    }

    private static void assertSamePixels(SceneRunner runner, CutScene scene, ECutoutSide side) {
        scene.read = null;
        runner.frames(2);
        assertNotNull(scene.read);
        ArcadeWorld2D world = new ArcadeWorld2D();
        world.setPixelsPerUnit(PIXELS_PER_UNIT);
        world.setGrid(new CutoutArcadeGrid(scene.grid, scene.set, side));
        Vector2f at = new Vector2f();
        int drawn = 0;
        for (int y = 0; y < scene.height; ++y) {
            for (int x = 0; x < scene.width; ++x) {
                if (x < 40 && y < 30) {
                    assertEquals(255, scene.red(x, y), "the HUD is not cut");
                    continue;
                }
                scene.camera2D().screenToWorld(x + 0.5f, y + 0.5f, at);
                float px = (float) Math.floor(at.x * PIXELS_PER_UNIT) / PIXELS_PER_UNIT;
                float py = (float) Math.floor(at.y * PIXELS_PER_UNIT) / PIXELS_PER_UNIT;
                boolean solid = !world.fits(px, py, 1 / PIXELS_PER_UNIT, 1 / PIXELS_PER_UNIT);
                assertEquals(solid ? 255 : 0, scene.green(x, y) > 128 ? 255 : 0, side + " view pixel " + x + ", " + y);
                if (solid)
                    ++drawn;
            }
        }
        assertTrue(drawn > 1000, "drawn: " + drawn);
    }

    @Test
    void drawnAtThePixelsOfTheCollisions(SceneRunner runner) {
        runner.start(CutScene::new).untilLoaded();
        runner.frames(2);
        CutScene scene = (CutScene) runner.scene();
        try {
            for (EBatch2DMode mode : new EBatch2DMode[]{EBatch2DMode.ORPHAN, EBatch2DMode.OFF}) {
                try (Views.Scope ignored = Views.enter(scene)) {
                    Views.engine().setBatch2DMode(mode);
                }
                scene.side(ECutoutSide.OUTSIDE);
                assertSamePixels(runner, scene, ECutoutSide.OUTSIDE);
                scene.side(ECutoutSide.INSIDE);
                assertSamePixels(runner, scene, ECutoutSide.INSIDE);
                if (mode != EBatch2DMode.OFF)
                    assertTrue(scene.batch2D().lastFrameDraws() > 0, "the cut cells are batched");
            }
        } finally {
            try (Views.Scope ignored = Views.enter(scene)) {
                Views.engine().setBatch2DMode(EBatch2DMode.ORPHAN);
            }
        }
        runner.toEmptyScene();
    }
}
