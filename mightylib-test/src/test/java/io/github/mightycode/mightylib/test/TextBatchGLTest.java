package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.color.ERenderColorSpace;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.EBatch2DMode;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static io.github.mightycode.mightylib.test.BatchPictures.*;
import static org.junit.jupiter.api.Assertions.*;

// Text in the 2D batch: the same picture as drawn alone, one draw call for texts of one font whatever their color; a
// colored atlas (text-atlas: a font of two glyphs, A orange and B blue, opaque inside) read like a sprite
@MightySceneTest(config = SceneRunnerTest.Config.class, sources = "src/test/resources/text-atlas")
class TextBatchGLTest {
    private static final int ORANGE = 0xE6781E;
    private static final int BLUE = 0x28AADC;

    @Test
    void theBatchedTextsAreTheTextsDrawnAlone(SceneRunner runner) {
        inScene(runner, scene -> {
            List<Text> texts = new ArrayList<>();
            try (Views.Scope ignored = Views.enter(scene)) {
                EDirection[] references = {EDirection.LeftUp, EDirection.None, EDirection.RightDown};
                for (int i = 0; i < 6; ++i) {
                    Text text = new Text();
                    text.setFontSize(14 + i * 6);
                    text.setColor(new Color4f(0.15f * i, 1f - 0.12f * i, 0.3f, 1f - 0.1f * i));
                    text.setReference(references[i % references.length]);
                    text.setText("Batched text " + i + " : AaBbQq 0123 éàç");
                    text.setPosition(new Vector2f(30 + i * 40, 40 + i * 60));
                    text.setRotationZ(i == 4 ? 0.4f : 0f);
                    texts.add(text);
                }

                Text paragraph = new Text();
                paragraph.setFontSize(18);
                paragraph.setAlignment(ETextAlignment.Center);
                paragraph.setMaxWidth(420);
                paragraph.setText("A long paragraph wrapped at the spaces, centered, so that every line of it is a"
                        + " part of the same draw of the batch and keeps its place.");
                paragraph.setPosition(new Vector2f(700, 420));
                texts.add(paragraph);
            }
            runner.frames(5);

            try (Views.Scope ignored = Views.enter(scene)) {
                Capture capture = new Capture(runner);
                capture.assertEveryModeDrawsTheSame(() -> texts.forEach(Text::display));
                assertEquals(texts.size(), scene.batch2D().lastFrameDraws());
                assertEquals(1, scene.batch2D().lastFrameDrawCalls());

                texts.forEach(Text::unload);
            }
        });
    }

    // A colored atlas, alone (coloredText) and batched (sprite2D), in each color space of the draw: the same picture,
    // and the colors of the atlas as written (decoded by the card, encoded back by the draw or the framebuffer)
    @Test
    void aColoredAtlasIsDrawnWithItsColorsAloneAndBatched(SceneRunner runner) {
        inScene(runner, scene -> {
            Text text;
            try (Views.Scope ignored = Views.enter(scene)) {
                text = new Text();
                text.setFont("coloredAtlas");
                text.setFontSize(160);
                text.setColor(new Color4f(1f, 1f, 1f, 1f));
                text.setReference(EDirection.LeftUp);
                text.setText("AB");
                text.setPosition(new Vector2f(40, 40));
            }
            runner.frames(2);

            try (Views.Scope ignored = Views.enter(scene)) {
                try {
                    Capture capture = new Capture(runner);
                    for (ERenderColorSpace colorSpace : new ERenderColorSpace[]{ERenderColorSpace.GAMMA,
                            ERenderColorSpace.LINEAR}) {
                        scene.setColorSpace(colorSpace);
                        Views.engine().setBatch2DMode(EBatch2DMode.OFF);
                        CapturedImage alone = capture.draw(text::display).image();
                        // The inside of each glyph: 10 x 10 opaque texels of one color, drawn x10. The framebuffer of
                        // the capture is RGBA8, not sRGB: a linear draw is read back linear, not encoded
                        boolean linear = colorSpace == ERenderColorSpace.LINEAR;
                        int orange = linear ? toLinear(ORANGE) : ORANGE;
                        int blue = linear ? toLinear(BLUE) : BLUE;
                        assertTrue(pixelsOf(alone, orange) > 5_000, colorSpace + ": orange pixels " + pixelsOf(alone, orange));
                        assertTrue(pixelsOf(alone, blue) > 5_000, colorSpace + ": blue pixels " + pixelsOf(alone, blue));
                        capture.assertEveryModeDrawsTheSame(text::display);
                    }
                } finally {
                    scene.setColorSpace(ERenderColorSpace.INHERIT);
                    text.unload();
                }
            }
        });
    }

    // An sRGB color decoded to linear, on 8 bits
    private static int toLinear(int rgb) {
        int result = 0;
        for (int shift = 0; shift <= 16; shift += 8) {
            double channel = (rgb >> shift & 0xFF) / 255.0;
            double linear = channel <= 0.04045 ? channel / 12.92 : Math.pow((channel + 0.055) / 1.055, 2.4);
            result |= (int) Math.round(linear * 255) << shift;
        }
        return result;
    }

    // The pixels of this color, each channel within 2 levels
    private static int pixelsOf(CapturedImage image, int rgb) {
        int count = 0;
        for (int y = 0; y < image.height(); ++y) {
            for (int x = 0; x < image.width(); ++x) {
                int pixel = image.rgb(x, y);
                boolean same = true;
                for (int shift = 0; shift <= 16; shift += 8)
                    same &= Math.abs((pixel >> shift & 0xFF) - (rgb >> shift & 0xFF)) <= 2;
                if (same)
                    ++count;
            }
        }
        return count;
    }
}
