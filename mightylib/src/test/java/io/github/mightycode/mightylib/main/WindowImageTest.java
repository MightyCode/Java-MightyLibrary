package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.resources.texture.Icon;
import org.joml.Vector2f;
import org.joml.Vector4i;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// The image of the virtual scene kept by WindowInfo: computed again on each change, the conversion of the mouse
// is the inverse of the rectangle drawn
class WindowImageTest {
    private static WindowInfo info(int width, int height, int virtualWidth, int virtualHeight, EScaleMode mode) {
        WindowInfo info = new WindowInfo();
        info.size.set(width, height);
        info.virtualSize.set(virtualWidth, virtualHeight);
        info.scaleMode = mode;
        info.updateImage();
        return info;
    }

    @Test
    void theCornerOfTheImageIsTheOriginAndTheBordersAreOutOfBounds() {
        WindowInfo info = info(1000, 600, 480, 270, EScaleMode.INTEGER);
        Vector2f pos = new Vector2f();

        assertEquals(new Vector2f(0, 0), info.windowToVirtual(20, 30, pos));
        assertTrue(info.isOnImage(20, 30));
        // The last window pixel of the image: inside, at the end of the last virtual pixel
        assertTrue(info.isOnImage(979, 569));
        assertEquals(new Vector2f(479.5f, 269.5f), info.windowToVirtual(979, 569, pos));

        // Left border and top border: negative; right border: beyond the virtual size
        info.windowToVirtual(5, 5, pos);
        assertTrue(pos.x < 0 && pos.y < 0, pos.toString());
        assertFalse(info.isOnImage(5, 5));
        info.windowToVirtual(995, 300, pos);
        assertTrue(pos.x > 480, pos.toString());
        assertFalse(info.isOnImage(995, 300));
    }

    @Test
    void theMouseConversionIsTheInverseOfTheDrawnRectangle() {
        for (EScaleMode mode : EScaleMode.values()) {
            WindowInfo info = info(1000, 600, 480, 270, mode);
            Vector4i rect = info.getImageRect(new Vector4i());
            Vector2f pos = new Vector2f();

            // The corners of the drawn rectangle are the corners of the virtual scene
            assertEquals(new Vector2f(0, 0), info.windowToVirtual(rect.x, rect.y, pos), mode.name());
            info.windowToVirtual(rect.x + rect.z, rect.y + rect.w, pos);
            assertEquals(480f, pos.x, 1e-3, mode.name());
            assertEquals(270f, pos.y, 1e-3, mode.name());
            // The OpenGL rectangle is the same one, from the bottom
            assertEquals(600, rect.y + rect.w + info.getImageGLY(), mode.name());
        }
    }

    @Test
    void aChangeOfModeOrOfSizeComputesTheImageAgain() {
        WindowInfo info = info(1000, 600, 480, 270, EScaleMode.FIT);
        assertEquals(1000f / 480, info.getScaleFactor(), 1e-6);
        assertFalse(info.isIntegerScaled());

        info.scaleMode = EScaleMode.INTEGER;
        info.updateImage();
        assertEquals(2f, info.getScaleFactor());
        assertTrue(info.isIntegerScaled());
        assertEquals(new Vector4i(20, 30, 960, 540), info.getImageRect(new Vector4i()));

        // A window made smaller than the virtual size: FIT, the mode asked stays
        info.size.set(400, 300);
        info.updateImage();
        assertFalse(info.isIntegerScaled());
        assertEquals(EScaleMode.INTEGER, info.getScaleMode());
    }

    @Test
    void theSurfaceIsAsFineAsTheWindowOnlyWithAWholeFactor() {
        WindowInfo info = info(1000, 600, 480, 270, EScaleMode.INTEGER);
        assertEquals(1, info.getSurfaceScale());

        info.surfaceResolution = ESurfaceResolution.WINDOW;
        assertEquals(2, info.getSurfaceScale());

        // Follows the size of the window, 1 when it is smaller than the virtual size
        info.size.set(2560, 1440);
        info.updateImage();
        assertEquals(5, info.getSurfaceScale());
        info.size.set(400, 300);
        info.updateImage();
        assertEquals(1, info.getSurfaceScale());

        // FIT, even at a whole factor
        info.size.set(960, 540);
        info.scaleMode = EScaleMode.FIT;
        info.updateImage();
        assertEquals(2f, info.getScaleFactor());
        assertEquals(1, info.getSurfaceScale());
        assertEquals(ESurfaceResolution.WINDOW, info.getSurfaceResolution());
    }

    @Test
    void theSurfaceHasTheVirtualSizeByDefault() {
        assertEquals(ESurfaceResolution.VIRTUAL, new WindowInfo().getSurfaceResolution());
        assertEquals(ESurfaceResolution.VIRTUAL, new EngineConfig().getSurfaceResolution());
        assertNull(new WindowConfig().getSurfaceResolution());
        assertThrows(NullPointerException.class, () -> new EngineConfig().setSurfaceResolution(null));
    }

    @Test
    void aWindowTakesTheSurfaceOfTheProjectUnlessItGivesOne() {
        DisplaySettings display = new DisplaySettings();
        assertEquals(ESurfaceResolution.WINDOW, new WindowConfig()
                .toCreationInfo(0, display, EScaleMode.FIT, ESurfaceResolution.WINDOW, new Icon[0]).SurfaceResolution);
        assertEquals(ESurfaceResolution.VIRTUAL, new WindowConfig().setSurfaceResolution(ESurfaceResolution.VIRTUAL)
                .toCreationInfo(0, display, EScaleMode.FIT, ESurfaceResolution.WINDOW, new Icon[0]).SurfaceResolution);
    }

    @Test
    void aSurfaceResolutionIsReadFromText() {
        assertEquals(ESurfaceResolution.WINDOW, ESurfaceResolution.FromText("window"));
        assertEquals(ESurfaceResolution.VIRTUAL, ESurfaceResolution.FromText("Virtual"));
        assertNull(ESurfaceResolution.FromText("screen"));
    }

    @Test
    void theBorderIsBlackByDefault() {
        WindowInfo info = new WindowInfo();
        assertEquals("#000000FF", info.getBorderColor().toHex());
        assertEquals(EScaleMode.FIT, info.getScaleMode());
        assertEquals(EScaleMode.FIT, new EngineConfig().getScaleMode());
        assertNull(new WindowConfig().getScaleMode());
    }
}
