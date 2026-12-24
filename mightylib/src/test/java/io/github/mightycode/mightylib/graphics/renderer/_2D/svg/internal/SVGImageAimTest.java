package io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/*
 * The aim of an image: its margins, and a level and a box that do not depend on the geometry of the first guess, on
 * boxes that grow with the level as the ones of strokes do (their outline half a pixel of the level in)
 */
class SVGImageAimTest {
    // A square of this side (its strokes included) seen by an image of SIZE pixels
    private static final class Strokes implements SVGImageAim.ILevels {
        static final int SIZE = 68;
        final float side;
        final List<Integer> aimed = new ArrayList<>();
        // Built up to this level only
        int built = Integer.MAX_VALUE;

        Strokes(float side) {
            this.side = side;
        }

        @Override
        public boolean aim(int level, SVGImageAim aim) {
            aimed.add(level);
            if (level > built)
                return false;
            float in = 0.5f * (float) Math.pow(2, -level);
            aim.set(SIZE, SIZE, in, in, side - in, side - in, 1f, 1f);
            return true;
        }
    }

    private static SVGTextureImage settled(Strokes strokes, int guess) {
        SVGImageAim aim = new SVGImageAim();
        assertTrue(aim.settle(guess, strokes));
        SVGTextureImage image = new SVGTextureImage(new SVGTextureImage.Key(), false);
        aim.to(image, 0);
        return image;
    }

    @Test
    void theBoxIsWidenedByTheMarginInPixels() {
        SVGImageAim aim = new SVGImageAim();
        // 68 pixels, 2 of margin on each side: 64 pixels for 16 units
        aim.set(68, 68, 0f, 0f, 16f, 16f, 1f, 1f);
        SVGTextureImage image = new SVGTextureImage(new SVGTextureImage.Key(), false);
        aim.to(image, 0);
        assertEquals(2, image.level());
        assertArrayEquals(new float[]{-0.5f, -0.5f, 16.5f, 16.5f}, image.box());
        // The largest scale of the handles asks a finer level, for the same box
        aim.set(68, 68, 0f, 0f, 16f, 16f, 1f, 4f);
        assertEquals(4, aim.level());
        // No room for the margins: the box alone
        aim.set(4, 4, 0f, 0f, 16f, 16f, 1f, 1f);
        aim.to(image, 0);
        assertArrayEquals(new float[]{0f, 0f, 16f, 16f}, image.box());
    }

    // Around the sides where the pixels per unit are a power of 2, where two levels ask each other or both themselves
    @Test
    void theAimDoesNotDependOnTheFirstGuess() {
        for (float side = 3f; side < 70f; side += 0.0625f) {
            SVGTextureImage expected = settled(new Strokes(side), 0);
            for (int guess = -1; guess <= 8; ++guess) {
                SVGTextureImage image = settled(new Strokes(side), guess);
                assertEquals(expected.level(), image.level(), "side " + side + " from " + guess);
                assertArrayEquals(expected.box(), image.box(), "side " + side + " from " + guess);
            }
        }
    }

    // The source keeps the geometry aimed last: the one of the level of the image
    @Test
    void theLastLevelAimedIsTheOneOfTheImage() {
        for (float side = 3f; side < 70f; side += 0.0625f) {
            Strokes strokes = new Strokes(side);
            SVGTextureImage image = settled(strokes, 3);
            assertEquals(image.level(), strokes.aimed.get(strokes.aimed.size() - 1), "side " + side);
        }
    }

    @Test
    void waitsForALevelNotBuilt() {
        Strokes strokes = new Strokes(16f);
        strokes.built = 1;
        assertFalse(new SVGImageAim().settle(0, strokes));
        strokes.built = 8;
        assertTrue(new SVGImageAim().settle(0, strokes));
    }

    @Test
    void anImageOfItsOwnKeepsTheLevelAsked() {
        SVGImageAim aim = new SVGImageAim();
        assertTrue(aim.aimAt(5, new Strokes(16f)));
        assertEquals(5, aim.level());
    }
}
