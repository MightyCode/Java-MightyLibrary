package io.github.mightycode.mightylibdemo.scenes.resources;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;

// The rectangle of a zone in the world (units), its dark background and the texts written in it
final class ZoneArea {
    private static final Color4f TEXT_COLOR = new Color4f(0.95f, 0.95f, 0.95f, 1f);
    private static final Color4f BACKGROUND = new Color4f(0.12f, 0.13f, 0.18f, 1f);
    static final float MARGIN = 16f;

    final float x;
    final float y;
    final float width;
    final float height;

    private RectangleRenderer background;
    private final List<Text> texts = new ArrayList<>();

    // rect = {left, top, width, height} in units of the world
    ZoneArea(float[] rect) {
        x = rect[0];
        y = rect[1];
        width = rect[2];
        height = rect[3];
    }

    float centerX() {
        return x + width / 2f;
    }

    float centerY() {
        return y + height / 2f;
    }

    // Creates the background (launch of the scene)
    void launch() {
        background = new RectangleRenderer("colorShape2D");
        background.setColorMode(BACKGROUND);
        background.setSizePix(width, height);
        background.setPosition(new Vector2f(x, y));
    }

    // A text of the world from (x + dx, y + dy), left top, cut at the width of the zone; unloaded with the area
    Text text(float dx, float dy, float size) {
        Text text = new Text();
        text.setFontSize(size)
                .setReference(EDirection.LeftUp)
                .setAlignment(ETextAlignment.Left)
                .setPosition(new Vector2f(x + dx, y + dy))
                .setColor(TEXT_COLOR)
                .setMaxWidth(width - dx - MARGIN)
                .setText(" ");
        texts.add(text);
        return text;
    }

    // The background, then the texts
    void display() {
        background.display();
        for (Text text : texts)
            text.display();
    }

    void unload() {
        background.unload();
        for (Text text : texts)
            text.unload();
        texts.clear();
    }
}
