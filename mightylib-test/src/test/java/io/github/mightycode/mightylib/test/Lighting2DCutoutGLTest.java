package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.renderer._2D.IRenderTextureBindable;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.CutoutOccluderGrid;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.IOcclusion2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.OccluderGrids;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.PointLight2D;
import io.github.mightycode.mightylib.physics.arcade.ArrayArcadeGrid;
import io.github.mightycode.mightylib.physics.arcade.EArcadeCell;
import io.github.mightycode.mightylib.physics.cutout.CutoutSet2D;
import io.github.mightycode.mightylib.physics.cutout.CutoutShapes;
import io.github.mightycode.mightylib.physics.cutout.CutoutZone2D;
import io.github.mightycode.mightylib.physics.cutout.ECutoutSide;
import io.github.mightycode.mightylib.scenes.Scene;
import org.junit.jupiter.api.Test;
import org.lwjgl.BufferUtils;

import java.nio.ByteBuffer;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.opengl.GL11.GL_RED;
import static org.lwjgl.opengl.GL11.GL_TEXTURE_2D;
import static org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE;
import static org.lwjgl.opengl.GL11.glGetTexImage;

/*
 * The occlusion image of a layer cut by a zone, read back: a wall on the column 5 (x 80 to 95, y 0 to 79) cut by a
 * circle of 12 pixels at (84, 52), over a floor of another grid on the row 3 (y 48 to 63) that stays whole. Camera,
 * grids and set at 16 pixels per unit: the pixels of the image are those of the grids.
 */
@MightySceneTest(config = SceneRunnerTest.Config.class)
class Lighting2DCutoutGLTest {
    static final float PIXELS_PER_UNIT = 16f;

    public static final class CutScene extends Scene {
        Lighting2D lighting;
        final ArrayArcadeGrid wall = new ArrayArcadeGrid(10, 6, 16).fill(5, 0, 1, 5, EArcadeCell.SOLID);
        final ArrayArcadeGrid floor = new ArrayArcadeGrid(10, 6, 16).fill(0, 3, 10, 1, EArcadeCell.SOLID);
        final CutoutSet2D set = new CutoutSet2D(PIXELS_PER_UNIT);
        final CutoutZone2D zone = new CutoutZone2D(CutoutShapes.circle(12)).setPosition(84, 52);

        @Override
        public void launch(String[] args) {
            camera2D().setPixelsPerUnit(PIXELS_PER_UNIT);
            set.add(zone);
            lighting = enableLighting2D();
            lighting.addOccluderGrid(new CutoutOccluderGrid(OccluderGrids.of(wall, PIXELS_PER_UNIT), set,
                    ECutoutSide.OUTSIDE));
            lighting.addOccluderGrid(OccluderGrids.of(floor, PIXELS_PER_UNIT));
            lighting.add(new PointLight2D(4f, 4f).setShadows(true).setPosition(5f, 5f));
        }

        @Override
        public void display() {
            setVirtualScene();
            clear();
            setAndDisplayRealScene();
        }
    }

    private static int[][] read(Lighting2D lighting, int width, int height) {
        IOcclusion2D occlusion = lighting.occlusion();
        IRenderTextureBindable texture = occlusion.texture();
        ByteBuffer texels = BufferUtils.createByteBuffer(texture.getWidth() * texture.getHeight());
        texture.bindRenderTexture(0);
        glGetTexImage(GL_TEXTURE_2D, 0, GL_RED, GL_UNSIGNED_BYTE, texels);
        int[][] pixels = new int[height][width];
        for (int y = 0; y < height; ++y) {
            for (int x = 0; x < width; ++x) {
                int column = x - occlusion.x();
                int fromTop = y - occlusion.y();
                if (column < 0 || fromTop < 0 || column >= occlusion.width() || fromTop >= occlusion.height())
                    continue;
                int row = occlusion.height() - 1 - fromTop;
                pixels[y][x] = texels.get(row * texture.getWidth() + column) & 0xFF;
            }
        }
        return pixels;
    }

    @Test
    void zonePixelsClearOnTheCutLayerOnly(SceneRunner runner) {
        runner.start(CutScene::new).untilLoaded();
        runner.frames(2);
        CutScene scene = (CutScene) runner.scene();
        assertTrue(scene.lighting.occlusion().isDrawn());

        int[][] pixels = read(scene.lighting, 128, 96);
        int cleared = 0;
        for (int y = 0; y < 96; ++y) {
            for (int x = 0; x < 128; ++x) {
                boolean wall = x >= 80 && x < 96 && y < 80 && !scene.set.contains(x, y);
                boolean floor = y >= 48 && y < 64;
                assertEquals(wall || floor ? 255 : 0, pixels[y][x], "pixel " + x + ", " + y);
                if (x >= 80 && x < 96 && y < 80 && !wall && !floor)
                    ++cleared;
            }
        }
        assertTrue(cleared > 80, "the zone clears the wall: " + cleared + " pixels");

        scene.zone.setEnabled(false);
        runner.frames(1);
        assertEquals(255, read(scene.lighting, 128, 96)[40][84], "the zone off: the wall again");
        runner.toEmptyScene();
    }
}
