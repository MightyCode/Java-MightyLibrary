package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import static io.github.mightycode.mightylib.test.BatchPictures.*;
import static org.junit.jupiter.api.Assertions.*;

// The pixel art font of the engine: its texels drawn whole, at its size, at the multiples of it and centered
@MightySceneTest(config = SceneRunnerTest.Config.class)
class PixelFontGLTest {
    private static final int SIZE = 16;
    private static final String TEXT = "Jugé whisky 0123 Mm%";

    // The same texels at two and three times the size, each one a square of 2 x 2 or 3 x 3 pixels
    @Test
    void aMultipleOfTheSizeRepeatsEveryPixel(SceneRunner runner) {
        inScene(runner, scene -> {
            for (String font : new String[]{EngineResources.PIXEL_FONT, EngineResources.PIXEL_FONT_BOLD_ITALIC}) {
                CapturedImage one = draw(runner, font, SIZE, EDirection.LeftUp, 10, 10);
                assertTrue(inkOf(one)[4] > 200, font + ": pixels drawn " + inkOf(one)[4]);

                for (int scale = 2; scale <= 3; ++scale) {
                    CapturedImage scaled = draw(runner, font, SIZE * scale, EDirection.LeftUp, 10 * scale, 10 * scale);
                    int different = 0;
                    for (int y = 0; y < scaled.height(); ++y) {
                        for (int x = 0; x < scaled.width(); ++x) {
                            if (scaled.rgb(x, y) != one.rgb(x / scale, y / scale))
                                ++different;
                        }
                    }
                    assertEquals(0, different, font + " x" + scale + ": pixels different from the ones of the size 16");
                }
            }
        });
    }

    // Centered, a text of an odd width starts on half a pixel: it is drawn on the pixels, as from its left top
    @Test
    void aCenteredTextStaysOnThePixels(SceneRunner runner) {
        inScene(runner, scene -> {
            // A width even then odd: one of them has its half on half a pixel
            for (String text : new String[]{TEXT, TEXT + "!"}) {
                CapturedImage left = draw(runner, text, EngineResources.PIXEL_FONT, SIZE, EDirection.LeftUp, 10, 10);
                CapturedImage centered = draw(runner, text, EngineResources.PIXEL_FONT, SIZE, EDirection.None, 200, 100);
                int[] expected = inkOf(left), actual = inkOf(centered);
                assertEquals(expected[2] - expected[0], actual[2] - actual[0], text + ": width");
                assertEquals(expected[3] - expected[1], actual[3] - actual[1], text + ": height");
                for (int y = expected[1]; y <= expected[3]; ++y) {
                    for (int x = expected[0]; x <= expected[2]; ++x)
                        assertEquals(left.rgb(x, y), centered.rgb(x - expected[0] + actual[0],
                                y - expected[1] + actual[1]), text + ": pixel " + x + ", " + y);
                }
            }
        });
    }

    private static CapturedImage draw(SceneRunner runner, String font, float size, EDirection reference, int x, int y) {
        return draw(runner, TEXT, font, size, reference, x, y);
    }

    private static CapturedImage draw(SceneRunner runner, String content, String font, float size,
                                      EDirection reference, int x, int y) {
        Text text;
        try (Views.Scope ignored = Views.enter(runner.scene())) {
            text = new Text();
            text.setFont(font).setFontSize(size).setReference(reference).setAlignment(ETextAlignment.Center)
                    .setColor(new Color4f(1f, 1f, 1f, 1f)).setText(content);
            text.setPosition(new Vector2f(x, y));
        }
        runner.frames(2);

        try (Views.Scope ignored = Views.enter(runner.scene())) {
            CapturedImage image = new Capture(runner).draw(text::display).image();
            text.unload();
            return image;
        }
    }

    // Left, top, right, bottom of the white pixels, and their number
    private static int[] inkOf(CapturedImage image) {
        int[] ink = {image.width(), image.height(), -1, -1, 0};
        for (int y = 0; y < image.height(); ++y) {
            for (int x = 0; x < image.width(); ++x) {
                if (image.rgb(x, y) != 0xFFFFFF)
                    continue;

                ink[0] = Math.min(ink[0], x);
                ink[1] = Math.min(ink[1], y);
                ink[2] = Math.max(ink[2], x);
                ink[3] = Math.max(ink[3], y);
                ++ink[4];
            }
        }
        return ink;
    }
}
