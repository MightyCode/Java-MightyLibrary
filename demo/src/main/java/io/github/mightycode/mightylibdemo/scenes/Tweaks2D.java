package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.tweaks.BoolTweak;
import io.github.mightycode.mightylib.tweaks.ColorTweak;
import io.github.mightycode.mightylib.tweaks.EnumTweak;
import io.github.mightycode.mightylib.tweaks.FloatTweak;
import io.github.mightycode.mightylib.tweaks.StringTweak;
import io.github.mightycode.mightylib.tweaks.TweakGroup;
import io.github.mightycode.mightylib.tweaks.Tweaks;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoCamera;
import org.joml.Vector2f;

/**
 * Tweakable values in game: a square moved by the scene, whose speed, size, color and motion are global tweaks
 * ({@code demo:tweaks.*}) and whose label is a tweak of its own group ({@code mover.label}). Change them with the
 * command tweak in the console (key left of 1, debug mode); the values changed are written to data/tweaks.txt with the
 * line of their declaration, and are back at the next start. ESCAPE goes back to the menu.
 * Check: python tools/scenario.py "scene Tweaks2D" wait-loaded "?tweak list demo:tweaks"
 * "tweak set demo:tweaks.motion circle" "tweak set mover.label Hello" "?tweak changes"
 */
public class Tweaks2D extends Scene {
    /** How the square moves. */
    public enum EMotion { BOUNCE, CIRCLE, STILL }

    private static final FloatTweak SPEED = Tweaks.floatValue("demo:tweaks.speed", 300f).range(0f, 2000f).step(10f)
            .describe("Speed of the square, pixels per second");
    private static final FloatTweak SIZE = Tweaks.floatValue("demo:tweaks.size", 80f).range(4f, 400f).step(1f)
            .describe("Side of the square, pixels");
    private static final ColorTweak COLOR = Tweaks.colorValue("demo:tweaks.color", 0.3f, 0.7f, 1f, 1f)
            .describe("Color of the square");
    private static final EnumTweak<EMotion> MOTION = Tweaks.enumValue("demo:tweaks.motion", EMotion.BOUNCE)
            .describe("How the square moves");
    private static final BoolTweak SHOW_HELP = Tweaks.boolValue("demo:tweaks.show_help", true)
            .describe("Shows the help on the screen");

    // Half the width of the bounce and the radius of the circle, pixels
    private static final float RANGE = 400f;

    private static final String HELP = "Tweakable values: open the console (key left of 1) and type\n"
            + "  tweak list demo:tweaks          tweak set demo:tweaks.speed 600\n"
            + "  tweak set demo:tweaks.motion circle      tweak set demo:tweaks.color #ff8800\n"
            + "  tweak set mover.label Hello     tweak reset --all     tweak changes\n"
            + "The values changed go to data/tweaks.txt and are back at the next start (debug mode). ESCAPE: menu";

    private TweakGroup mover;
    private StringTweak label;
    private RectangleRenderer square;
    private Text name;
    private Text help;
    private String shownLabel;

    private final Color4f color = new Color4f();
    private final Vector2f center = new Vector2f();
    private final Vector2f position = new Vector2f();
    // Given to the square and the label at each frame, without allocation
    private final Vector2f squareCorner = new Vector2f();
    private final Vector2f labelPosition = new Vector2f();
    private float offset;
    private float direction = 1;
    private float angle;

    @Override
    public void launch(String[] args) {
        DemoCamera.free(this);
        setClearColor(0.1f, 0.1f, 0.14f);
        center.set(context().getWindow().getInfo().getVirtualSizeRef()).mul(0.5f);

        // The values of this object: listed while it lives, as mover (mover#2 for a second one)
        mover = Tweaks.group("mover");
        label = mover.stringValue("label", "Tweak me").describe("Text written above the square");

        square = new RectangleRenderer("colorShape2D");
        name = new Text();
        name.setFontSize(28).setReference(EDirection.Down).setAlignment(ETextAlignment.Center)
                .setColor(new Color4f(1f)).setText(" ");
        help = new Text();
        help.setFontSize(20).setReference(EDirection.LeftUp).setAlignment(ETextAlignment.Left)
                .setPosition(new Vector2f(20, 20)).setColor(new Color4f(0.9f, 0.9f, 0.9f, 1f)).setText(HELP);
        help.setReferenceCamera(screenCamera2D());
    }

    @Override
    public void update() {
        super.update();

        if (context().getInputManager().inputPressed(ActionId.ESCAPE)) {
            sceneManager().setNewScene(new MenuScene(), new String[]{});
            return;
        }

        float seconds = GameTime.DeltaTime();
        switch (MOTION.get()) {
            case BOUNCE:
                offset += direction * SPEED.get() * seconds;
                if (Math.abs(offset) > RANGE) {
                    offset = Math.copySign(RANGE, offset);
                    direction = -direction;
                }
                position.set(center.x + offset, center.y);
                break;
            case CIRCLE:
                angle += SPEED.get() / RANGE * seconds;
                position.set(center.x + (float) Math.cos(angle) * RANGE * 0.5f,
                        center.y + (float) Math.sin(angle) * RANGE * 0.5f);
                break;
            case STILL:
            default:
                position.set(center.x + offset, center.y);
                break;
        }

        // Written again only when the value changes
        String text = label.get();
        if (!text.equals(shownLabel)) {
            shownLabel = text;
            name.setText(text.isEmpty() ? " " : text);
        }
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();

        float size = SIZE.get();
        square.setColorMode(COLOR.get(color));
        square.setSizePix(size, size);
        square.setPosition(squareCorner.set(position.x - size / 2, position.y - size / 2));
        square.display();

        name.setPosition(labelPosition.set(position.x, position.y - size / 2 - 8));
        name.display();
        if (SHOW_HELP.get())
            help.display();

        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();

        mover.close();
        square.unload();
        name.unload();
        help.unload();
    }
}
