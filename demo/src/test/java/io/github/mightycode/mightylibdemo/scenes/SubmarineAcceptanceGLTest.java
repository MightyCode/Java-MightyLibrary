package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.BloomEffect2D;
import io.github.mightycode.mightylib.main.ESurfaceResolution;
import io.github.mightycode.mightylib.main.WindowInfo;
import io.github.mightycode.mightylib.physics.cutout.CutoutSet2D;
import io.github.mightycode.mightylib.physics.cutout.CutoutShapes;
import io.github.mightycode.mightylib.physics.cutout.CutoutZone2D;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.test.CapturedImage;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoTestConfig;
import io.github.mightycode.mightylibdemo.scenes.submarine.ESubmarineElement;
import io.github.mightycode.mightylibdemo.scenes.submarine.SubmarineLevel;
import org.joml.Vector2f;
import org.joml.Vector2i;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.EnumSet;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/*
 * The scrolling by pixels of the window, accepted on a whole game: Submarine2D, in a window of 2, 4 and 5 times its
 * virtual size. At rest, nothing but the finer steps tells the two surfaces apart; moving, each of its five speeds goes
 * on by pixels of the window, never back; the virtual surface is the same once the other one was seen.
 */
@MightySceneTest(config = DemoTestConfig.class)
class SubmarineAcceptanceGLTest {
    private static final int WIDTH = Submarine2D.WIDTH, HEIGHT = Submarine2D.HEIGHT;
    // Open water, cave, large enemy: every background is there on a whole virtual pixel, and the zoom is 1
    private static final float[] PLACES = {32, 96, 158};
    private static final int IMAGES = 60;
    // Levels of a channel: the light of a place is computed at another pixel of its image, which has a margin on the
    // fine surface, and rounded otherwise by some cards (FineSurfaceLightGLTest)
    private static final int LIGHT_TOLERANCE = 1;
    // Levels of the mean of a virtual pixel, with the halo of the bloom: smooth on the fine surface, where the other one
    // has a step for each virtual pixel. More in the heart of a jellyfish, where the halo reaches the top of the levels:
    // cut there as a whole on the virtual surface, in a part of its window pixels alone on the fine one
    private static final int BLOOM_TOLERANCE = 2, BRIGHTEST_TOLERANCE = 4;
    // Among the virtual pixels of the image, those at the top of the levels at most
    private static final int BRIGHTEST = WIDTH * HEIGHT / 1000;
    private static final Identifier FREEZE = Identifier.of("test", "submarine_freeze");

    private SceneRunner runner;
    private Submarine2D scene;
    private int factor;

    @AfterEach
    void restore() {
        runner.releaseInputs();
        runner.engine().run(() -> runner.engine().engine().time().game().resume(FREEZE));
        Submarine2D.WINDOW_FACTOR.reset();
        runner.toEmptyScene();
    }

    private void start(SceneRunner runner, int factor) {
        this.runner = runner;
        this.factor = factor;
        runner.toEmptyScene();
        runner.resetGameTime();
        runner.resetRandom();
        Submarine2D.WINDOW_FACTOR.set(factor);
        runner.start("Submarine2D").untilLoaded();
        runner.frames(3);
        scene = (Submarine2D) runner.scene();
        WindowInfo window = scene.context().getWindow().getInfo();
        Vector2i wanted = new Vector2i(WIDTH * factor, HEIGHT * factor);
        // A screen smaller than the window asked for
        assumeTrue(factor == 2 || window.getSizeCopy().equals(wanted), "no window of " + wanted.x + " x " + wanted.y);
        assertEquals(wanted, window.getSizeCopy());
    }

    // The dive there, with a hole in its rock; the time of the game stopped or not
    private void place(float distance, boolean frozen) {
        runner.engine().run(() -> {
            scene.level().placeAt(distance);
            int x = (int) (distance + 15) * SubmarineLevel.PPU;
            scene.level().rock().zones().add(new CutoutZone2D(CutoutShapes.circle(20)).setPosition(x, 245));
            if (frozen)
                runner.engine().engine().time().game().pause(FREEZE);
            else
                runner.engine().engine().time().game().resume(FREEZE);
        });
    }

    private void bloom(boolean enabled) {
        scene.screenEffects2D().effect(BloomEffect2D.NAME).setEnabled(enabled);
    }

    private CapturedImage capture(ESurfaceResolution resolution) {
        scene.context().setSurfaceResolution(resolution);
        runner.frames(2);
        return runner.capture();
    }

    // The largest difference of a channel
    private static int distance(int color, int other) {
        int most = 0;
        for (int shift = 0; shift <= 16; shift += 8)
            most = Math.max(most, Math.abs(((color >> shift) & 0xFF) - ((other >> shift) & 0xFF)));
        return most;
    }

    private static void assertSame(CapturedImage expected, CapturedImage actual, int tolerance, String what) {
        for (int y = 0; y < expected.height(); ++y) {
            for (int x = 0; x < expected.width(); ++x) {
                if (distance(expected.rgb(x, y), actual.rgb(x, y)) > tolerance)
                    fail(what + " at " + x + "," + y + ": " + Integer.toHexString(actual.rgb(x, y)) + " instead of "
                            + Integer.toHexString(expected.rgb(x, y)));
            }
        }
    }

    private float mean(CapturedImage image, int column, int row, int shift) {
        int sum = 0;
        for (int y = 0; y < factor; ++y) {
            for (int x = 0; x < factor; ++x)
                sum += (image.rgb(column * factor + x, row * factor + y) >> shift) & 0xFF;
        }
        return sum / (float) (factor * factor);
    }

    private void assertSameMeans(CapturedImage expected, CapturedImage actual, String what) {
        float most = 0;
        int brightest = 0;
        String where = "";
        for (int row = 0; row < HEIGHT; ++row) {
            for (int column = 0; column < WIDTH; ++column) {
                float pixel = 0;
                for (int shift = 0; shift <= 16; shift += 8) {
                    pixel = Math.max(pixel, Math.abs(mean(expected, column, row, shift)
                            - mean(actual, column, row, shift)));
                }
                if (pixel > BLOOM_TOLERANCE)
                    ++brightest;
                if (pixel > most) {
                    most = pixel;
                    where = column + "," + row;
                }
            }
        }
        assertTrue(most <= BRIGHTEST_TOLERANCE, what + ": " + most + " levels at the virtual pixel " + where);
        assertTrue(brightest <= BRIGHTEST, what + ": " + brightest + " virtual pixels away by more than "
                + BLOOM_TOLERANCE + " levels");
    }

    @ParameterizedTest(name = "x{0}")
    @ValueSource(ints = {2, 4, 5})
    void atRestTheImageIsThatOfTheVirtualSurface(int factor, SceneRunner runner) {
        start(runner, factor);
        // Without the help of the demo: its letters are smooth, and finer on the fine surface
        scene.field().show(EnumSet.complementOf(EnumSet.of(ESubmarineElement.HELP)));
        for (float distance : PLACES) {
            place(distance, true);
            bloom(false);
            CapturedImage virtual = capture(ESurfaceResolution.VIRTUAL);
            CapturedImage fine = capture(ESurfaceResolution.WINDOW);
            assertEquals(factor, scene.context().getWindow().getInfo().getSurfaceScale());
            assertSame(virtual, fine, LIGHT_TOLERANCE, "at " + distance);
            // Turned off: not a trace of the other surface
            assertSame(virtual, capture(ESurfaceResolution.VIRTUAL), 0, "turned off at " + distance);

            bloom(true);
            CapturedImage virtualHalo = capture(ESurfaceResolution.VIRTUAL);
            assertSameMeans(virtualHalo, capture(ESurfaceResolution.WINDOW), "bloom at " + distance);
            assertSame(virtualHalo, capture(ESurfaceResolution.VIRTUAL), 0, "bloom turned off at " + distance);
        }
    }

    private static boolean isSame(CapturedImage image, CapturedImage other) {
        for (int y = 0; y < image.height(); ++y) {
            for (int x = 0; x < image.width(); ++x) {
                if (image.rgb(x, y) != other.rgb(x, y))
                    return false;
            }
        }
        return true;
    }

    // Two images without them would be the same too: each one changes what is compared above
    @Test
    void theLightTheHolesAndTheBloomAreSeen(SceneRunner runner) {
        start(runner, 2);
        scene.field().show(EnumSet.complementOf(EnumSet.of(ESubmarineElement.HELP)));
        place(96, true);
        bloom(true);
        CapturedImage whole = capture(ESurfaceResolution.VIRTUAL);

        bloom(false);
        CapturedImage noBloom = capture(ESurfaceResolution.VIRTUAL);
        assertFalse(isSame(whole, noBloom), "bloom");
        runner.engine().run(() -> {
            CutoutSet2D zones = scene.level().rock().zones();
            zones.remove(zones.zones().get(0));
        });
        CapturedImage noHole = capture(ESurfaceResolution.VIRTUAL);
        assertFalse(isSame(noBloom, noHole), "hole");
        scene.lighting2D().setEnabled(false);
        assertFalse(isSame(noHole, capture(ESurfaceResolution.VIRTUAL)), "light");
    }

    // ---- Moving ----

    /** Where the element is, in units, for the state drawn by this frame. */
    private interface IPlace {
        void at(SubmarineLevel level, float part, Vector2f out);
    }

    private void showAlone(ESubmarineElement element) {
        scene.field().show(EnumSet.of(element));
        scene.lighting2D().setEnabled(false);
        scene.screenEffects2D().setEnabled(false);
        scene.context().setSurfaceResolution(ESurfaceResolution.WINDOW);
    }

    // Whether the image is the first one moved by these window pixels, over this width in virtual pixels. The rows by
    // three: each row of a virtual pixel in its turn, whatever the factor
    private boolean isMoved(CapturedImage first, CapturedImage image, int moveX, int moveY, int width) {
        int right = width * factor, bottom = HEIGHT * factor;
        for (int y = Math.max(0, moveY); y < Math.min(bottom, bottom + moveY); y += 3) {
            for (int x = Math.max(0, moveX); x < Math.min(right, right + moveX); ++x) {
                if (image.rgb(x, y) != first.rgb(x - moveX, y - moveY))
                    return false;
            }
        }
        return true;
    }

    // Sixty images, one by tick, at uneven parts of a tick: the whole element is moved, by its exact way
    // to a window pixel, and never goes back on that way
    private void assertMoves(ESubmarineElement element, int width, IPlace place) {
        showAlone(element);
        runner.frames(2);
        Vector2f start = new Vector2f(), now = new Vector2f();
        CapturedImage first = runner.capture();
        place.at(scene.level(), scene.field().drawnPart(), start);
        assertFalse(isMoved(first, first, 1, 0, width), element + " is not seen to move");
        runner.engine().run(() -> runner.engine().engine().time().game().resume(FREEZE));

        int lastX = 0, lastY = 0;
        float tick = (float) runner.engine().engine().time().fixedDeltaTime();
        for (int i = 0; i < IMAGES; ++i) {
            runner.ticks(1);
            runner.engine().advance(tick * (i * 7 % 10) / 10);
            CapturedImage image = runner.capture();
            place.at(scene.level(), scene.field().drawnPart(), now);
            float wantedX = (now.x - start.x) * SubmarineLevel.PPU * factor;
            float wantedY = (now.y - start.y) * SubmarineLevel.PPU * factor;
            int foundX = 0, foundY = 0, found = 0;
            // What does not move stays on its pixel
            float reachX = wantedX == 0 ? 0 : 1.001f, reachY = wantedY == 0 ? 0 : 1.001f;
            for (int y = (int) Math.ceil(wantedY - reachY); y <= wantedY + reachY; ++y) {
                for (int x = (int) Math.ceil(wantedX - reachX); x <= wantedX + reachX; ++x) {
                    if (isMoved(first, image, x, y, width)) {
                        foundX = x;
                        foundY = y;
                        ++found;
                    }
                }
            }
            String where = element + " at the image " + i + ", moved by " + wantedX + "," + wantedY;
            assertEquals(1, found, where + ": places found");
            assertTrue(foundX * Math.signum(wantedX) >= lastX * Math.signum(wantedX)
                    && foundY * Math.signum(wantedY) >= lastY * Math.signum(wantedY), where + " goes back: " + foundX
                    + "," + foundY + " after " + lastX + "," + lastY);
            lastX = foundX;
            lastY = foundY;
        }
        float way = Math.abs(now.x - start.x) + Math.abs(now.y - start.y);
        assertEquals(way > 0, lastX != 0 || lastY != 0, element + " moved");
    }

    private static IPlace background(float pace) {
        return (level, part, out) -> out.set(-level.distance(part) * pace, 0);
    }

    @ParameterizedTest(name = "x{0}")
    @ValueSource(ints = {2, 4, 5})
    void eachSpeedGoesOnByPixelsOfTheWindow(int factor, SceneRunner runner) {
        start(runner, factor);
        // Before the first enemy
        place(8, true);
        assertMoves(ESubmarineElement.FAR, WIDTH, background(1 / 8f));
        place(8, true);
        assertMoves(ESubmarineElement.MIDDLE, WIDTH, background(1 / 4f));
        place(8, true);
        assertMoves(ESubmarineElement.NEAR, WIDTH, background(1 / 2f));
        place(96, true);
        assertMoves(ESubmarineElement.ROCK, WIDTH, background(1));
        // The score changes at the right
        place(8, true);
        assertMoves(ESubmarineElement.HUD, WIDTH / 2, (level, part, out) -> out.set(0, 0));
        // Still in the view that moves on, then steered
        place(8, true);
        assertMoves(ESubmarineElement.SUBMARINE, WIDTH, (level, part, out) -> out.set(0, 0));
        place(8, true);
        runner.hold(ActionId.SUBMARINE_RIGHT).hold(ActionId.SUBMARINE_DOWN);
        assertMoves(ESubmarineElement.SUBMARINE, WIDTH,
                (level, part, out) -> out.set(level.subX(part), level.subY(part)));
    }
}
