package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.renderer._2D.IRenderTextureBindable;
import io.github.mightycode.mightylib.graphics.renderer._2D.cutout.Cutout2D;
import io.github.mightycode.mightylib.physics.cutout.CutoutSet2D;
import io.github.mightycode.mightylib.physics.cutout.CutoutShapes;
import io.github.mightycode.mightylib.physics.cutout.CutoutZone2D;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import org.joml.Vector2f;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.lwjgl.BufferUtils;

import java.nio.ByteBuffer;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.opengl.GL11.GL_RED;
import static org.lwjgl.opengl.GL11.GL_TEXTURE_2D;
import static org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE;
import static org.lwjgl.opengl.GL11.glGetTexImage;

/*
 * The cutout image of a scene read back pixel by pixel: 1 exactly where the set contains the pixel of the world under
 * the pixel of the view, at any zoom. Camera and set at 16 pixels per unit, the view from (320, 180) to (960, 540)
 * pixels of the set.
 */
@MightySceneTest(config = SceneRunnerTest.Config.class)
class Cutout2DGLTest {
    static final float PIXELS_PER_UNIT = 16f;

    public static final class CutScene extends Scene {
        Cutout2D cutout;
        final CutoutSet2D set = new CutoutSet2D(PIXELS_PER_UNIT);

        @Override
        public void launch(String[] args) {
            camera2D().setPixelsPerUnit(PIXELS_PER_UNIT);
            set.add(new CutoutZone2D(CutoutShapes.circle(40)).setPosition(600, 350));
            set.add(new CutoutZone2D(CutoutShapes.rectangle(24, 15)).setPosition(700, 400));
            set.add(new CutoutZone2D(CutoutShapes.circle(5)).setPosition(5000, 50));
            cutout = enableCutout2D().setSet(set);
            assertSame(cutout, enableCutout2D(), "the same image");
        }

        @Override
        public void display() {
            setVirtualScene();
            clear();
            setAndDisplayRealScene();
        }
    }

    private static int[][] read(Cutout2D cutout) {
        IRenderTextureBindable texture = cutout.getImage();
        int width = texture.getWidth();
        int height = texture.getHeight();
        ByteBuffer texels = BufferUtils.createByteBuffer(width * height);
        texture.bindRenderTexture(0);
        glGetTexImage(GL_TEXTURE_2D, 0, GL_RED, GL_UNSIGNED_BYTE, texels);
        int[][] pixels = new int[height][width];
        // Its top row at the top of the view: the rows of the texture go up
        for (int y = 0; y < height; ++y) {
            for (int x = 0; x < width; ++x)
                pixels[y][x] = texels.get((height - 1 - y) * width + x) & 0xFF;
        }
        return pixels;
    }

    private static void assertImageIsTheSet(CutScene scene) {
        int[][] pixels = read(scene.cutout);
        Vector2f world = new Vector2f();
        int inside = 0;
        for (int y = 0; y < pixels.length; ++y) {
            for (int x = 0; x < pixels[y].length; ++x) {
                scene.camera2D().screenToWorld(x + 0.5f, y + 0.5f, world);
                boolean contained = scene.set.contains((int) Math.floor(world.x * PIXELS_PER_UNIT),
                        (int) Math.floor(world.y * PIXELS_PER_UNIT));
                assertEquals(contained ? 255 : 0, pixels[y][x], "view pixel " + x + ", " + y);
                if (contained)
                    ++inside;
            }
        }
        assertTrue(inside > 1000, "the zones are seen: " + inside);
    }

    @Test
    void aTurnedCameraDrawsTheZonesItSees(SceneRunner runner) {
        runner.start(CutScene::new).untilLoaded();
        CutScene scene = (CutScene) runner.scene();
        // A quarter of a turn around the origin of the world: the circle at (600, 350) is seen at (-350, 600)
        scene.camera2D().setRotation((float) (Math.PI / 2));
        scene.camera2D().setViewCenter(-350f / PIXELS_PER_UNIT, 600f / PIXELS_PER_UNIT);
        runner.frames(2);
        assertEquals(2, scene.cutout.lastZones(), "a quarter of a turn: the zone far from the view is not drawn");
        assertImageIsTheSet(scene);

        // Another angle, the circle still in the middle of the view
        float cos = (float) Math.cos(0.5);
        float sin = (float) Math.sin(0.5);
        scene.camera2D().setRotation(0.5f);
        scene.camera2D().setViewCenter((cos * 600f - sin * 350f) / PIXELS_PER_UNIT,
                (sin * 600f + cos * 350f) / PIXELS_PER_UNIT);
        runner.frames(2);
        assertEquals(2, scene.cutout.lastZones(), "half a radian");
        assertEquals(255, read(scene.cutout)[360][640], "the middle of the circle");
        runner.toEmptyScene();
    }

    @Test
    void imageIsTheSetPixelByPixel(SceneRunner runner) {
        runner.start(CutScene::new).untilLoaded();
        runner.frames(2);
        CutScene scene = (CutScene) runner.scene();
        assertSame(scene.cutout, scene.cutout2D());
        assertImageIsTheSet(scene);
        assertEquals(2, scene.cutout.lastZones(), "the zone far from the view is not drawn");

        scene.camera2D().setZoomLevel(2f);
        runner.frames(2);
        assertImageIsTheSet(scene);

        CommandResult shown = runner.execute("cutout show on");
        assertTrue(shown.isSuccess(), shown.getMessage());
        runner.frames(1);
        JSONObject data = runner.execute("cutout edge 2").getData();
        assertTrue(data.getBoolean("show"));
        assertEquals(2, data.getInt("edge"));
        assertEquals(3, data.getJSONArray("zones").length());
        assertEquals(1280, data.getJSONObject("image").getInt("width"));
        assertEquals(scene.cutout.lastZones(), data.getInt("drawnZones"));
        runner.execute("cutout show off");
        runner.execute("cutout edge 0");

        scene.cutout.setEnabled(false);
        runner.frames(1);
        assertEquals(0, scene.cutout.lastZones());
        for (int[] row : read(scene.cutout)) {
            for (int value : row)
                assertEquals(0, value, "disabled: empty");
        }
        runner.toEmptyScene();
        assertThrows(IllegalStateException.class, scene.cutout::render, "released with its scene");
    }
}
