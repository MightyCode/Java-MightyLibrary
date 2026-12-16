package io.github.mightycode.mightylibdemo.scenes.vector;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EPointShape;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.PointsRenderer;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;
import org.joml.Vector2f;

import java.util.List;

/**
 * Points in one draw each: round ones, square ones with a stroke, and a wave of points moved at each frame.
 */
public final class PointsZone {
    private static final int WAVE_POINTS = 60;
    private static final float WAVE_STEP = 12f;
    // World units above and below the line of the wave
    private static final float WAVE_HEIGHT = 25f;

    private final DemoZoneArea area;
    private final VectorHover hover;
    private final VectorStyle style;
    private PointsRenderer round;
    private PointsRenderer square;
    private PointsRenderer wave;
    private float time;

    // rect = {left, top, width, height} in units of the world
    public PointsZone(float[] rect, VectorHover hover, VectorStyle style) {
        area = new DemoZoneArea(rect);
        this.hover = hover;
        this.style = style;
    }

    public void launch() {
        area.launch();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 22)
                .setText("Points: round, square with a stroke, a wave moved at each frame");

        round = new PointsRenderer();
        square = new PointsRenderer();
        square.setPointShape(EPointShape.SQUARE);
        for (int i = 0; i < 8; ++i) {
            round.addPoint(new Vector2f(i * 30f, 0f));
            square.addPoint(new Vector2f(i * 30f, 40f));
        }
        round.setPointSize(14f);
        round.setColorMode(VectorStyle.FILL);
        square.setPointSize(14f);
        square.setColorMode(VectorStyle.NONE);
        for (PointsRenderer points : List.of(round, square))
            points.setPosition(new Vector2f(area.x() + 60f, area.y() + 80f));
        style.add(round);
        style.stroke(square, 2f, 1f, VectorStyle.STROKE);

        wave = new PointsRenderer();
        for (int i = 0; i < WAVE_POINTS; ++i)
            wave.addPoint(new Vector2f(i * WAVE_STEP, 0f));
        wave.setPointSize(7f);
        wave.setColorMode(VectorStyle.STROKE);
        wave.setPosition(new Vector2f(area.x() + 380f, area.y() + 100f));
        style.add(wave);

        hover.add(round);
        hover.add(square);
        hover.add(wave, WAVE_HEIGHT + 5f);
    }

    public void update(float delta) {
        time += delta;
        for (int i = 0; i < wave.pointCount(); ++i)
            wave.setPoint(i, new Vector2f(i * WAVE_STEP, (float) Math.sin(time * 2 + i * 0.25) * WAVE_HEIGHT));
    }

    public void display() {
        area.display();
        round.display();
        square.display();
        wave.display();
    }

    public void unload() {
        area.unload();
        for (PointsRenderer points : new PointsRenderer[]{round, square, wave}) {
            if (points != null)
                points.unload();
        }
        round = square = wave = null;
    }
}
