package io.github.mightycode.mightylibdemo.scenes.devtools;

import org.joml.Vector2i;
import org.joml.Vector4i;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

// The region of the window under the yellow frame: virtual pixels to pixels of the window, clipped to the image
class ScreenshotZoneTest {
    private static final Vector2i VIRTUAL = new Vector2i(1280, 720);

    @Test
    void frameInsideTheImageOfTheSameSize() {
        Vector4i image = new Vector4i(0, 0, 1280, 720);
        assertArrayEquals(new int[]{320, 180, 640, 360},
                ScreenshotZone.WindowRegion(320, 180, 960, 540, image, VIRTUAL));
    }

    @Test
    void scaledAndLetterboxedImage() {
        // A window of 1920 x 1200: the image is 1920 x 1080, 60 pixels below the top
        Vector4i image = new Vector4i(0, 60, 1920, 1080);
        assertArrayEquals(new int[]{480, 330, 960, 540},
                ScreenshotZone.WindowRegion(320, 180, 960, 540, image, VIRTUAL));
    }

    @Test
    void frameAcrossAnEdgeIsClipped() {
        Vector4i image = new Vector4i(0, 0, 1280, 720);
        assertArrayEquals(new int[]{1000, 0, 280, 100},
                ScreenshotZone.WindowRegion(1000, -50, 1500, 100, image, VIRTUAL));
    }

    @Test
    void frameLargerThanTheImageUnderAZoomedCamera() {
        // Zoomed in, the frame covers more than the whole image: the whole image is taken
        Vector4i image = new Vector4i(0, 60, 1920, 1080);
        assertArrayEquals(new int[]{0, 60, 1920, 1080},
                ScreenshotZone.WindowRegion(-400, -300, 2000, 1500, image, VIRTUAL));
    }

    @Test
    void frameOffTheImageIsRefused() {
        Vector4i image = new Vector4i(0, 0, 1280, 720);
        assertNull(ScreenshotZone.WindowRegion(1300, 100, 1500, 300, image, VIRTUAL));
        assertNull(ScreenshotZone.WindowRegion(100, -300, 300, -10, image, VIRTUAL));
        // Only touching the edge: nothing left
        assertNull(ScreenshotZone.WindowRegion(1280, 100, 1400, 300, image, VIRTUAL));
    }
}
