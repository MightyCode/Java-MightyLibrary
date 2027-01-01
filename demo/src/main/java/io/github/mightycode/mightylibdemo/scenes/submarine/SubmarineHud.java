package io.github.mightycode.mightylibdemo.scenes.submarine;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.GaugeRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.color.ColorList;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;

/**
 * The texts of Submarine2D over the game: the lives, the score, the strength of the large enemy, the result. In the
 * pixel art font of the engine, at the size where it is sharp, in virtual pixels of the screen.
 */
public final class SubmarineHud {
    /** Of the texts and of the menus: the size the font is drawn at. */
    static final int SIZE = 16;
    private static final int WIDTH = SubmarineLevel.WIDTH, MARGIN = 8;
    private static final Color4f SHADE = new Color4f(0, 0, 0, 0.6f);
    private static final Color4f STRENGTH = new Color4f(0.95f, 0.35f, 0.4f, 1f);

    private final Text lives;
    private final Text score;
    private final Text title;
    private final GaugeRenderer strength;
    private final RectangleRenderer shade;
    private boolean bossShown;

    public SubmarineHud(Camera2D screen) {
        lives = text(screen, EDirection.LeftUp, ETextAlignment.Left, MARGIN, MARGIN);
        score = text(screen, EDirection.RightUp, ETextAlignment.Right, WIDTH - MARGIN, MARGIN);
        title = text(screen, EDirection.Up, ETextAlignment.Center, WIDTH / 2, 72);
        strength = new GaugeRenderer(EngineResources.COLOR_SHAPE_2D);
        strength.setReferenceCamera(screen);
        strength.setSize(160, 6).setColors(STRENGTH, SHADE).setPosition(WIDTH / 2f - 80, 12);
        shade = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
        shade.setReferenceCamera(screen);
        shade.setColorMode(SHADE);
        shade.setSizePix(WIDTH, SubmarineLevel.HEIGHT);
    }

    private static Text text(Camera2D screen, EDirection reference, ETextAlignment alignment, int x, int y) {
        Text text = new Text();
        text.setReferenceCamera(screen);
        text.setFont(EngineResources.PIXEL_FONT).setFontSize(SIZE).setReference(reference).setAlignment(alignment)
                .setColor(ColorList.White()).setPosition(new Vector2f(x, y));
        return text;
    }

    public void update(SubmarineLevel level, boolean paused) {
        EDivePhase phase = level.phase();
        lives.setText("Lives " + level.lives());
        score.setText("Score " + level.score());
        if (paused)
            title.setText("Pause");
        else if (phase == EDivePhase.RESULT)
            title.setText(level.isWon() ? "The dive is over, well done" : "The submarine is lost");
        else
            title.setText(phase == EDivePhase.READY ? "Ready" : "");
        bossShown = phase == EDivePhase.BOSS;
        strength.setValue(level.boss().strengthPart());
    }

    /** The shade darkens the game under a menu. */
    public void display(boolean shaded) {
        if (shaded)
            shade.display();
        lives.display();
        score.display();
        title.display();
        if (bossShown)
            strength.display();
    }

    public void unload() {
        lives.unload();
        score.unload();
        title.unload();
        strength.unload();
        shade.unload();
    }
}
