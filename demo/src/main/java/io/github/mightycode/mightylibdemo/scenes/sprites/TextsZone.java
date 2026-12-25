package io.github.mightycode.mightylibdemo.scenes.sprites;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;
import org.joml.Vector2f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.List;

/**
 * Texts of the world: the padding of a text (setPadding) around its lines for several references and alignments, each
 * over a blue box of its size; a paragraph wrapped at a width (setMaxWidth), with a word longer than the width and an
 * explicit line feed; texts of several sizes and colors; the pixel art font of the engine in its four styles.
 */
public final class TextsZone {
    private static final String CONTENT = "Padding\nof a text";
    private static final String LONG_CONTENT = "A long text wrapped at the spaces, with a very long word: "
            + "supercalifragilisticexpialidocious.\nAn explicit line feed is kept.";
    private static final List<String> PIXEL_FONTS = List.of(EngineResources.PIXEL_FONT, EngineResources.PIXEL_FONT_BOLD,
            EngineResources.PIXEL_FONT_ITALIC, EngineResources.PIXEL_FONT_BOLD_ITALIC);
    private static final Color4f BOX = new Color4f(0.15f, 0.3f, 0.7f, 1f);

    private final DemoZoneArea area;

    // The texts drawn over a box of their size, then the others
    private final List<Text> boxed = new ArrayList<>();
    private final List<RectangleRenderer> boxes = new ArrayList<>();
    private final List<Text> others = new ArrayList<>();

    // rect = {left, top, width, height} in units of the world
    public TextsZone(float[] rect) {
        area = new DemoZoneArea(rect);
    }

    public void launch() {
        area.launch();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 26).setText("Texts: padding, wrapping, sizes, pixel art font");

        float x = area.x();
        float y = area.y();
        padded(EDirection.LeftUp, ETextAlignment.Left, new Vector4f(0, 0, 0, 0), new Vector2f(x + 16, y + 80));
        padded(EDirection.LeftUp, ETextAlignment.Left, new Vector4f(20, 20, 20, 20), new Vector2f(x + 16, y + 240));
        padded(EDirection.None, ETextAlignment.Center, new Vector4f(60, 10, 0, 0), new Vector2f(x + 420, y + 150));
        padded(EDirection.RightDown, ETextAlignment.Right, new Vector4f(0, 0, 40, 30), new Vector2f(x + 680, y + 420));
        padded(EDirection.LeftUp, ETextAlignment.Left, new Vector4f(0, 0, 0, 0), new Vector2f(x + 300, y + 450))
                .setFontSize(30).setMaxWidth(400).setText(LONG_CONTENT);

        for (int i = 0; i < 4; ++i) {
            Text text = new Text();
            text.setFontSize(16 + i * 8)
                    .setReference(EDirection.LeftUp)
                    .setColor(new Color4f(1f, 0.85f - 0.15f * i, 0.4f + 0.15f * i, 1f))
                    .setPosition(new Vector2f(x + 800, y + 80 + i * 60))
                    .setText("Size " + (16 + i * 8) + ": AaBbQq 0123");
            others.add(text);
        }

        // Its size, then twice and three times it: the sizes where the pixel art font is sharp
        for (int i = 0; i < 3; ++i)
            pixelArt(EngineResources.PIXEL_FONT, 16 * (i + 1), new Vector2f(x + 800, y + 340 + i * i * 14 + i * 12));
        for (int i = 1; i < PIXEL_FONTS.size(); ++i)
            pixelArt(PIXEL_FONTS.get(i), 32, new Vector2f(x + 800, y + 440 + i * 48));
    }

    private void pixelArt(String font, float size, Vector2f position) {
        Text text = new Text();
        text.setFont(font)
                .setFontSize(size)
                .setReference(EDirection.LeftUp)
                .setColor(new Color4f(1, 1, 1, 1))
                .setPosition(position)
                .setText("Échap : pixel art");
        others.add(text);
    }

    private Text padded(EDirection reference, ETextAlignment alignment, Vector4f padding, Vector2f position) {
        Text text = new Text();
        text.setFontSize(40)
                .setReference(reference)
                .setAlignment(alignment)
                .setColor(new Color4f(1, 1, 1, 1))
                .setPadding(padding.x, padding.y, padding.z, padding.w)
                .setPosition(position)
                .setText(CONTENT);
        boxed.add(text);

        RectangleRenderer box = new RectangleRenderer("colorShape2D");
        box.setColorMode(BOX);
        boxes.add(box);
        return text;
    }

    public void display() {
        area.display();
        // The boxes follow the texts: the font may only be usable after the first frames
        for (int i = 0; i < boxed.size(); ++i) {
            Text text = boxed.get(i);
            RectangleRenderer box = boxes.get(i);
            box.setPosition(new Vector2f(text.leftUpPosition()));
            box.setSizePix(new Vector2f(text.size()));
            box.display();
            text.display();
        }
        for (Text text : others)
            text.display();
    }

    public void unload() {
        area.unload();
        for (Text text : boxed)
            text.unload();
        boxed.clear();
        for (RectangleRenderer box : boxes)
            box.unload();
        boxes.clear();
        for (Text text : others)
            text.unload();
        others.clear();
    }
}
