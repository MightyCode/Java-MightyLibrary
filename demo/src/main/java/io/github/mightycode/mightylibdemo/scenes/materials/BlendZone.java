package io.github.mightycode.mightylibdemo.scenes.materials;

import io.github.mightycode.mightylib.graphics.renderer.EBlendMode;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;

/**
 * The five blend modes (EBlendMode) of the same half transparent blue over the same orange background.
 */
public final class BlendZone {
    private static final float SAMPLE_WIDTH = 90;
    private static final float STEP = 113;

    private final DemoZoneArea area;

    private RectangleRenderer background;
    private final List<RectangleRenderer> samples = new ArrayList<>();
    private final List<Text> labels = new ArrayList<>();

    // rect = {left, top, width, height} in units of the world
    public BlendZone(float[] rect) {
        area = new DemoZoneArea(rect);
    }

    public void launch() {
        area.launch();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 26).setText("The five blend modes");

        float left = area.x() + DemoZoneArea.MARGIN;
        float top = area.y() + 70;
        background = new RectangleRenderer("colorShape2D");
        background.setColorMode(new Color4f(0.85f, 0.6f, 0.2f, 1f));
        background.setSizePix(580, 190);
        background.setPosition(new Vector2f(left, top));

        EBlendMode[] modes = EBlendMode.values();
        for (int i = 0; i < modes.length; ++i) {
            RectangleRenderer sample = new RectangleRenderer("colorShape2D");
            sample.setColorMode(new Color4f(0.3f, 0.6f, 0.95f, 0.5f));
            sample.setSizePix(SAMPLE_WIDTH, 110);
            sample.setPosition(new Vector2f(left + 10 + i * STEP, top + 20));
            sample.setBlendMode(modes[i]);
            samples.add(sample);

            Text label = new Text();
            label.setFontSize(14)
                    .setReference(EDirection.Up)
                    .setAlignment(ETextAlignment.Center)
                    .setPosition(new Vector2f(left + 10 + SAMPLE_WIDTH / 2f + i * STEP, top + 142))
                    .setText(modes[i].name());
            labels.add(label);
        }
    }

    public void display() {
        area.display();
        background.display();
        for (RectangleRenderer sample : samples)
            sample.display();
        for (Text label : labels)
            label.display();
    }

    public void unload() {
        area.unload();
        if (background != null)
            background.unload();
        for (RectangleRenderer sample : samples)
            sample.unload();
        samples.clear();
        for (Text label : labels)
            label.unload();
        labels.clear();
    }
}
