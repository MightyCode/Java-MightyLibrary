package io.github.mightycode.mightylibdemo.scenes.tweaks;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.tweaks.BoolTweak;
import io.github.mightycode.mightylib.tweaks.ColorTweak;
import io.github.mightycode.mightylib.tweaks.EnumTweak;
import io.github.mightycode.mightylib.tweaks.FloatTweak;
import io.github.mightycode.mightylib.tweaks.StringTweak;
import io.github.mightycode.mightylib.tweaks.TweakGroup;
import io.github.mightycode.mightylib.tweaks.Tweaks;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;

/**
 * The zone "values" of Tweaks2D: a square whose speed, size, color and motion are global tweaks
 * ({@code demo:tweaks.*}) and whose label is a tweak of its own group ({@code mover.label}). The values changed by the
 * command tweak are written to data/tweaks.txt with the line of their declaration, and are back at the next start.
 */
public final class ValuesZone {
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
            .describe("Shows the help of the scene (its reminder, its panel)");

    private static final Color4f BACKGROUND = new Color4f(0.1f, 0.1f, 0.14f, 1f);
    // Largest half width of the bounce and twice the largest radius of the circle, units of the world
    private static final float RANGE = 400f;
    // Space kept between the square (and its label) and the sides of the zone, units of the world
    private static final float MARGIN = 16f;
    private static final float LABEL_SPACE = 36f;

    private final float[] rect;
    private final Vector2f center = new Vector2f();

    private TweakGroup mover;
    private StringTweak label;
    private RectangleRenderer background;
    private RectangleRenderer square;
    private Text name;
    private String shownLabel;

    private final Color4f color = new Color4f();
    private final Vector2f position = new Vector2f();
    // Given to the square and the label at each frame, without allocation
    private final Vector2f squareCorner = new Vector2f();
    private final Vector2f labelPosition = new Vector2f();
    private float offset;
    private float direction = 1;
    private float angle;

    /** rect = {left, top, width, height} in units of the world; the square moves around its center. */
    public ValuesZone(float[] rect) {
        this.rect = rect.clone();
        center.set(rect[0] + rect[2] / 2f, rect[1] + rect[3] / 2f + 20f);
    }

    /** The tweak demo:tweaks.show_help: the scene draws its help only when it is true. */
    public static boolean ShowHelp() {
        return SHOW_HELP.get();
    }

    /** Opens the group of the label and creates the renderers: launch of the scene. */
    public void launch() {
        // The values of this object: listed while it lives, as mover (mover#2 for a second one)
        mover = Tweaks.group("mover");
        label = mover.stringValue("label", "Tweak me").describe("Text written above the square");

        background = new RectangleRenderer("colorShape2D");
        background.setColorMode(BACKGROUND);
        background.setSizePix(rect[2], rect[3]);
        background.setPosition(new Vector2f(rect[0], rect[1]));
        square = new RectangleRenderer("colorShape2D");
        name = new Text();
        name.setFontSize(28).setReference(EDirection.Down).setAlignment(ETextAlignment.Center)
                .setColor(new Color4f(1f)).setText(" ");
    }

    /** Moves the square as the tweaks say. */
    public void update(float seconds) {
        // The square and its label stay in the zone whatever their size
        float half = SIZE.get() / 2f;
        float halfWidth = Math.max(0f, Math.min(RANGE, rect[2] / 2f - half - MARGIN));
        switch (MOTION.get()) {
            case BOUNCE:
                offset += direction * SPEED.get() * seconds;
                if (Math.abs(offset) > halfWidth) {
                    offset = Math.copySign(halfWidth, offset);
                    direction = -direction;
                }
                position.set(center.x + offset, center.y);
                break;
            case CIRCLE: {
                float above = center.y - rect[1] - half - LABEL_SPACE - MARGIN;
                float below = rect[1] + rect[3] - center.y - half - MARGIN;
                float radius = Math.max(0f, Math.min(Math.min(RANGE * 0.5f, halfWidth), Math.min(above, below)));
                angle += SPEED.get() / RANGE * seconds;
                position.set(center.x + (float) Math.cos(angle) * radius,
                        center.y + (float) Math.sin(angle) * radius);
                break;
            }
            case STILL:
            default:
                offset = Math.copySign(Math.min(Math.abs(offset), halfWidth), offset);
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

    /** Draws the zone, in the world. */
    public void display() {
        background.display();

        float size = SIZE.get();
        square.setColorMode(COLOR.get(color));
        square.setSizePix(size, size);
        square.setPosition(squareCorner.set(position.x - size / 2, position.y - size / 2));
        square.display();

        name.setPosition(labelPosition.set(position.x, position.y - size / 2 - 8));
        name.display();
    }

    /** Closes the group and frees what the launch created. */
    public void unload() {
        mover.close();
        background.unload();
        square.unload();
        name.unload();
    }
}
