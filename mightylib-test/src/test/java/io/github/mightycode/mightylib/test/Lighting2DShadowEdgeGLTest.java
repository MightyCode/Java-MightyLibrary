package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.renderer._2D.IRenderTextureBindable;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.EShadowEdge2D;
import io.github.mightycode.mightylib.physics.arcade.EArcadeCell;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;
import org.lwjgl.BufferUtils;

import java.nio.FloatBuffer;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.opengl.GL11.GL_FLOAT;
import static org.lwjgl.opengl.GL11.GL_RED;
import static org.lwjgl.opengl.GL11.GL_TEXTURE_2D;
import static org.lwjgl.opengl.GL11.glGetTexImage;

/*
 * The edge of the shadows (EShadowEdge2D), read in the light image of the scene of Lighting2DShadowGLTest and compared
 * with the part of each pixel the light reaches, worked out by the test from the occlusion image: paths from the light
 * to points spread in the pixel, stopped by the first opaque texel they go through.
 */
@MightySceneTest(config = SceneRunnerTest.Config.class)
class Lighting2DShadowEdgeGLTest {
    // Points taken in a pixel along each axis
    private static final int POINTS = 6;

    private static Lighting2DShadowGLTest.ShadowScene start(SceneRunner runner) {
        runner.start(Lighting2DShadowGLTest.ShadowScene::new).untilLoaded();
        return (Lighting2DShadowGLTest.ShadowScene) runner.scene();
    }

    // What the lights gave to the pixels of the view, beside what they should have
    private static final class Image {
        private final Lighting2DShadowGLTest.ShadowScene scene;
        private final float[] light;
        private final int lightWidth;
        private final int lightHeight;
        private final float[] occlusion;
        private final int occlusionWidth;
        private final int occlusionHeight;
        private final Vector2f point = new Vector2f();

        Image(SceneRunner runner, Lighting2DShadowGLTest.ShadowScene scene) {
            this.scene = scene;
            runner.frames(2);
            IRenderTextureBindable image = scene.lighting.getImage();
            lightWidth = image.getWidth();
            lightHeight = image.getHeight();
            light = red(image);
            IRenderTextureBindable occluders = scene.lighting.occlusion().texture();
            occlusionWidth = occluders.getWidth();
            occlusionHeight = occluders.getHeight();
            occlusion = red(occluders);
        }

        private static float[] red(IRenderTextureBindable image) {
            FloatBuffer texels = BufferUtils.createFloatBuffer(image.getWidth() * image.getHeight());
            image.bindRenderTexture(0);
            glGetTexImage(GL_TEXTURE_2D, 0, GL_RED, GL_FLOAT, texels);
            float[] red = new float[texels.capacity()];
            texels.get(red);
            return red;
        }

        float at(int x, int y) {
            return light[(lightHeight - 1 - y) * lightWidth + x];
        }

        // Pixels of the view to texels of the occlusion image
        private double[] texel(double x, double y) {
            scene.camera2D().screenToWorld((float) x, (float) y, point);
            scene.lighting.occlusion().toOcclusion(point.x, point.y, point);
            return new double[]{point.x, point.y};
        }

        private boolean opaque(int x, int y) {
            return x >= 0 && y >= 0 && x < occlusionWidth && y < occlusionHeight
                    && occlusion[y * occlusionWidth + x] > 0.5f;
        }

        boolean opaqueAt(int x, int y) {
            double[] texel = texel(x + 0.5, y + 0.5);
            return opaque((int) Math.floor(texel[0]), (int) Math.floor(texel[1]));
        }

        // Every texel gone through from one point to another is clear
        private boolean reaches(double fromX, double fromY, double toX, double toY) {
            double dx = toX - fromX;
            double dy = toY - fromY;
            int x = (int) Math.floor(fromX);
            int y = (int) Math.floor(fromY);
            int wayX = dx < 0 ? -1 : 1;
            int wayY = dy < 0 ? -1 : 1;
            while (!opaque(x, y)) {
                double leaveX = dx == 0 ? 2 : (x + (dx < 0 ? 0 : 1) - fromX) / dx;
                double leaveY = dy == 0 ? 2 : (y + (dy < 0 ? 0 : 1) - fromY) / dy;
                if (Math.min(leaveX, leaveY) >= 1)
                    return true;
                if (leaveX == leaveY && opaque(x + wayX, y) && opaque(x, y + wayY))
                    return false;
                if (leaveX <= leaveY)
                    x += wayX;
                if (leaveY <= leaveX)
                    y += wayY;
            }
            return false;
        }

        // The part of a pixel a point of the world lights
        double coverage(double[] from, int x, int y) {
            double[] middle = texel(x + 0.5, y + 0.5);
            int corners = 0;
            for (int i = 0; i < 4; ++i)
                corners += reaches(from[0], from[1], middle[0] + (i % 2 - 0.5) * 0.98, middle[1] + (i / 2 - 0.5) * 0.98)
                        ? 1 : 0;
            if (corners == 0 && at(x, y) == 0f || corners == 4 && at(x, y) == 1f)
                return corners / 4.0;
            int lit = 0;
            for (int i = 0; i < POINTS * POINTS; ++i)
                lit += reaches(from[0], from[1], middle[0] + (i % POINTS + 0.5) / POINTS - 0.5,
                        middle[1] + (i / POINTS + 0.5) / POINTS - 0.5) ? 1 : 0;
            return lit / (double) (POINTS * POINTS);
        }

        double[] ofWorld(float x, float y) {
            scene.lighting.occlusion().toOcclusion(x, y, point);
            return new double[]{point.x, point.y};
        }
    }

    // How far the clear pixels of a part of the view are from what they should be: root mean square on the pixels of
    // the edge, and the worst of all
    private static double[] distance(Image image, float lightX, float lightY, int fromX, int fromY, int toX, int toY) {
        double[] light = image.ofWorld(lightX, lightY);
        double sum = 0;
        double worst = 0;
        int count = 0;
        for (int y = fromY; y < toY; ++y) {
            for (int x = fromX; x < toX; ++x) {
                if (image.opaqueAt(x, y))
                    continue;
                double expected = image.coverage(light, x, y);
                double away = Math.abs(expected - image.at(x, y));
                if (expected > 0 && expected < 1 || away > 0) {
                    sum += away * away;
                    ++count;
                    worst = Math.max(worst, away);
                }
            }
        }
        assertTrue(count > 50, "pixels of the edge: " + count);
        return new double[]{Math.sqrt(sum / count), worst};
    }

    // Behind the wall and behind a turned slab
    @Test
    void aSmoothEdgeIsThePartOfThePixelLit(SceneRunner runner) {
        Lighting2DShadowGLTest.ShadowScene scene = start(runner);
        float[] corners = new float[8];
        scene.lighting.addOcclusionDrawer(Lighting2DShadowGLTest.quad(runner, corners));
        scene.light.setSize(700f, 700f);
        for (boolean slab : new boolean[]{false, true}) {
            scene.grid.fill(9, 0, 1, 8, slab ? EArcadeCell.EMPTY : EArcadeCell.SOLID);
            if (slab)
                Lighting2DShadowGLTest.turn(corners, Math.toRadians(20), -7, 7);
            scene.light.setPosition(60.3f, 60.7f);
            for (int zoom : new int[]{1, 4}) {
                scene.camera2D().setZoomLevel(zoom);
                scene.camera2D().setViewCenter(190f, 130f);
                int left = scene.lighting.getImage().getWidth() / 2 - 40 * zoom;
                int top = scene.lighting.getImage().getHeight() / 2 - 30 * zoom;
                int right = left + 60 + 60 * zoom;
                int bottom = top + 60 + 50 * zoom;
                scene.lighting.setShadowEdge(EShadowEdge2D.HARD);
                double[] hard = distance(new Image(runner, scene), 60.3f, 60.7f, left, top, right, bottom);
                scene.lighting.setShadowEdge(EShadowEdge2D.SMOOTH);
                double[] smooth = distance(new Image(runner, scene), 60.3f, 60.7f, left, top, right, bottom);
                String where = (slab ? "slab" : "wall") + ", zoom " + zoom + ": rms " + smooth[0] + ", worst "
                        + smooth[1] + " (hard: " + hard[0] + ", " + hard[1] + ")";
                assertTrue(smooth[0] < 0.1 && smooth[1] < 0.35, where);
                assertTrue(hard[0] > 0.25, where);
            }
        }
        runner.toEmptyScene();
    }

    @Test
    void aHardEdgeHasNothingBetweenLightAndShadow(SceneRunner runner) {
        Lighting2DShadowGLTest.ShadowScene scene = start(runner);
        assertEquals(EShadowEdge2D.HARD, scene.lighting.getShadowEdge(), "by default");
        assertEquals(EShadowEdge2D.HARD, scene.lighting.shadowEdgeOf(scene.light));
        assertThrows(NullPointerException.class, () -> scene.lighting.setShadowEdge(null));
        assertEquals(0, between(new Image(runner, scene)));

        // Its own edge wins over the one of the lighting
        scene.light.setShadowEdge(EShadowEdge2D.SMOOTH);
        assertEquals(EShadowEdge2D.SMOOTH, scene.lighting.shadowEdgeOf(scene.light));
        assertTrue(between(new Image(runner, scene)) > 30, "a smooth edge has some");
        scene.lighting.setShadowEdge(EShadowEdge2D.SMOOTH);
        scene.light.setShadowEdge(EShadowEdge2D.HARD);
        assertEquals(0, between(new Image(runner, scene)));
        runner.toEmptyScene();
    }

    // Pixels of the light (200 x 200 around (100, 100)) neither lit nor in the shadow
    private static int between(Image image) {
        int between = 0;
        for (int y = 0; y < 200; ++y) {
            for (int x = 0; x < 200; ++x) {
                if (image.at(x, y) != 0f && image.at(x, y) != 1f)
                    ++between;
            }
        }
        return between;
    }

    // The light at any height over a floor and beside a wall: the pixels that touch them are lit whole
    // (the side of a pixel is then just on the border of the floor: a card whose 1.0 / x is a little low entered it)
    @Test
    void noDarkLineAlongAWall(SceneRunner runner) {
        Lighting2DShadowGLTest.ShadowScene scene = start(runner);
        scene.lighting.setShadowEdge(EShadowEdge2D.SMOOTH);
        // A floor under the wall: the inner corner at (144, 160)
        scene.grid.fill(0, 10, 12, 2, EArcadeCell.SOLID).fill(9, 0, 1, 10, EArcadeCell.SOLID);
        for (float height : new float[]{0.2f, 0.5f, 1f, 1.5f, 2f, 7.3f, 40f}) {
            for (int side = 0; side < 2; ++side) {
                scene.light.setPosition(side == 0 ? 60.4f : 144f - height, side == 0 ? 160f - height : 70.6f);
                Image image = new Image(runner, scene);
                for (int i = 0; i < 90; ++i) {
                    for (int row = 1; row <= 3; ++row) {
                        assertEquals(1f, image.at(143 - i, 160 - row), "light at " + height + " (" + side
                                + "), over the floor, x " + (143 - i) + ", row " + row);
                        assertEquals(1f, image.at(144 - row, 159 - i), "light at " + height + " (" + side
                                + "), beside the wall, y " + (159 - i) + ", row " + row);
                    }
                }
            }
        }
        runner.toEmptyScene();
    }

    @Test
    void nothingGoesBetweenTwoTilesInDiagonalNorThroughAThinWall(SceneRunner runner) {
        Lighting2DShadowGLTest.ShadowScene scene = start(runner);
        scene.lighting.setShadowEdge(EShadowEdge2D.SMOOTH);
        scene.light.setSize(400f, 400f);
        // Two tiles that touch at (160, 112), in both diagonals; the light in the axis of the joint, then beside it
        for (int turned = 0; turned < 2; ++turned) {
            scene.grid.fill(9, 0, 1, 8, EArcadeCell.EMPTY).fill(9, 6, 2, 2, EArcadeCell.EMPTY)
                    .set(9, 6 + turned, EArcadeCell.SOLID).set(10, 7 - turned, EArcadeCell.SOLID);
            for (float[] move : new float[][]{{0f, 0f}, {0.5f, 0.5f}, {0.5f, 0f}, {0.01f, 0f}, {0f, -0.37f}}) {
                float lightX = 160f - 60f + move[0];
                float lightY = 112f + (turned == 0 ? 60f : -60f) + move[1];
                scene.light.setPosition(lightX, lightY);
                Image image = new Image(runner, scene);
                for (int k = 0; k < 60; ++k) {
                    // On the way through the joint and next to it
                    for (int next = 0; next < 2; ++next) {
                        int y = turned == 0 ? 111 - k : 112 + k;
                        assertEquals(0f, image.at(160 + k + next, y), "tiles " + turned + ", light moved by " + move[0]
                                + ", " + move[1] + ", " + k + " pixels behind the joint");
                    }
                }
            }
        }
        scene.grid.fill(9, 6, 2, 2, EArcadeCell.EMPTY);

        // A wall of one pixel, straight then turned in steps that touch by their corners
        float[] corners = new float[8];
        scene.lighting.addOcclusionDrawer(Lighting2DShadowGLTest.quad(runner, corners));
        scene.light.setPosition(180.3f, 40.2f);
        for (int degrees = 0; degrees <= 45; degrees += 5) {
            double angle = Math.toRadians(degrees);
            Lighting2DShadowGLTest.turn(corners, angle, -0.75, 0.75);
            Image image = new Image(runner, scene);
            for (int i = -20; i <= 20; ++i) {
                for (int across = 3; across < 40; ++across) {
                    int x = (int) Math.floor(180 + i * Math.cos(angle) - across * Math.sin(angle));
                    int y = (int) Math.floor(100 + i * Math.sin(angle) + across * Math.cos(angle));
                    assertEquals(0f, image.at(x, y), "wall turned by " + degrees + ", " + i + " along, " + across
                            + " behind");
                }
            }
        }
        runner.toEmptyScene();
    }

    // A disc: smooth where its soft edge is thinner than a pixel, near the corner of the wall, the same farther
    @Test
    void theSoftEdgeOfASourceIsSmoothNearTheCornerToo(SceneRunner runner) {
        Lighting2DShadowGLTest.ShadowScene scene = start(runner);
        float radius = 5f;
        scene.light.setSize(400f, 400f).setSource(2 * radius, 2 * radius).setPosition(100f, 60.3f);
        Image hard = new Image(runner, scene);
        scene.lighting.setShadowEdge(EShadowEdge2D.SMOOTH);
        Image smooth = new Image(runner, scene);

        double hardSum = 0;
        double smoothSum = 0;
        int count = 0;
        int points = 16;
        // From the lower corners of the wall, (144, 128) and (160, 128), on
        for (int y = 128; y < 150; ++y) {
            for (int x = 144; x < 166; ++x) {
                double expected = 0;
                for (int i = 0; i < points; ++i) {
                    // Spread across the source as this pixel sees it
                    double toX = x + 0.5 - 100;
                    double toY = y + 0.5 - 60.3;
                    double far = Math.hypot(toX, toY);
                    double along = ((i + 0.5) / points * 2 - 1) * radius;
                    double[] from = smooth.ofWorld((float) (100 - toY / far * along),
                            (float) (60.3 + toX / far * along));
                    double[] middle = smooth.texel(x + 0.5, y + 0.5);
                    for (int j = 0; j < POINTS * POINTS; ++j)
                        expected += smooth.reaches(from[0], from[1], middle[0] + (j % POINTS + 0.5) / POINTS - 0.5,
                                middle[1] + (j / POINTS + 0.5) / POINTS - 0.5) ? 1 : 0;
                }
                expected /= points * POINTS * POINTS;
                if (expected <= 0 || expected >= 1)
                    continue;
                ++count;
                hardSum += Math.pow(expected - hard.at(x, y), 2);
                smoothSum += Math.pow(expected - smooth.at(x, y), 2);
            }
        }
        String where = "rms on " + count + " pixels: " + Math.sqrt(smoothSum / count) + " (hard: "
                + Math.sqrt(hardSum / count) + ")";
        assertTrue(count > 20, where);
        assertTrue(Math.sqrt(smoothSum / count) < 0.1 && smoothSum < hardSum / 2, where);

        // Far from it, the edge is wider than a pixel
        for (int y = 200; y < 260; ++y) {
            for (int x = 200; x < 290; ++x)
                assertEquals(hard.at(x, y), smooth.at(x, y), 0.12f, x + ", " + y);
        }
        runner.toEmptyScene();
    }
}
