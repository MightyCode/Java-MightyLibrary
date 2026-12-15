package io.github.mightycode.mightylibdemo.scenes.tweaks;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.tweaks.ColorTweak;
import io.github.mightycode.mightylib.tweaks.FloatTweak;
import io.github.mightycode.mightylib.tweaks.IntTweak;
import io.github.mightycode.mightylib.tweaks.TweakGroup;
import io.github.mightycode.mightylib.tweaks.Tweaks;
import io.github.mightycode.mightylib.tweaks.Vector2Tweak;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;

/**
 * The zone "inspector" of Tweaks2D, what the inspector of the tweaks (command tweak window) shows: global settings on
 * several levels ({@code demo:inspector.physics.gravity}, {@code demo:inspector.look.color}...) and squares that
 * bounce in the box of the zone, each with its own group {@code entities.mover} ({@code #2}, {@code #3}...): values
 * (start speed, size), monitors (position, velocity, bounces, frozen) and buttons (respawn, freeze); a group
 * {@code level} with the button reload and the monitor of the number of movers.
 */
public final class InspectorZone {
    private static final FloatTweak GRAVITY = Tweaks.floatValue("demo:inspector.physics.gravity", 600f)
            .range(-2000f, 2000f).step(10f).describe("Pull on the squares, pixels per second squared");
    private static final FloatTweak BOUNCE = Tweaks.floatValue("demo:inspector.physics.bounce", 0.85f)
            .range(0f, 1.2f).step(0.05f).describe("Speed kept at each bounce (1 = no loss)");
    private static final ColorTweak COLOR = Tweaks.colorValue("demo:inspector.look.color", 1f, 0.6f, 0.2f, 1f)
            .describe("Color of the squares");
    private static final ColorTweak FROZEN_COLOR = Tweaks.colorValue("demo:inspector.look.frozen_color",
            0.5f, 0.7f, 1f, 1f).describe("Color of a square frozen");
    private static final IntTweak MOVERS = Tweaks.intValue("demo:inspector.level.movers", 3).range(1, 8)
            .describe("Squares made by the button reload of the group level");

    private static final Color4f BOX_COLOR = new Color4f(0.16f, 0.16f, 0.21f, 1f);
    private static final Color4f TEXT_COLOR = new Color4f(0.95f, 0.95f, 0.95f, 1f);
    private static final float MARGIN = 16f;
    private static final String HINT = "In the inspector (command tweak window): the settings under demo > inspector"
            + " (physics, look, level), these squares under entities > mover, mover#2... (buttons respawn, freeze)"
            + " and the group level (button reload)";

    // The box the squares bounce in: the rectangle of the zone, the positions from its center
    private final float[] rect;
    private final float halfWidth;
    private final float halfHeight;
    private final Vector2f center = new Vector2f();

    private final List<Mover> movers = new ArrayList<>();
    private TweakGroup level;
    private RectangleRenderer box;
    private Text hint;

    /** rect = {left, top, width, height} in units of the world: the box of the squares. */
    public InspectorZone(float[] rect) {
        this.rect = rect.clone();
        halfWidth = rect[2] / 2f;
        halfHeight = rect[3] / 2f;
        center.set(rect[0] + halfWidth, rect[1] + halfHeight);
    }

    /** Opens the group level, creates the box and the movers: launch of the scene. */
    public void launch() {
        level = Tweaks.group("level");
        level.watchInt("movers", movers::size).describe("Squares in the box");
        level.button("reload", this::reload).describe("Makes the squares again: demo:inspector.level.movers of them");

        box = new RectangleRenderer("colorShape2D");
        box.setColorMode(BOX_COLOR);
        box.setSizePix(rect[2], rect[3]);
        box.setPosition(new Vector2f(rect[0], rect[1]));
        hint = new Text();
        hint.setFontSize(18)
                .setReference(EDirection.LeftUp)
                .setAlignment(ETextAlignment.Left)
                .setPosition(new Vector2f(rect[0] + MARGIN, rect[1] + MARGIN))
                .setColor(TEXT_COLOR)
                .setMaxWidth(rect[2] - 2 * MARGIN)
                .setText(HINT);

        reload();
    }

    // The movers closed then made again (their groups closed: their names free again)
    private void reload() {
        for (Mover mover : movers)
            mover.unload();
        movers.clear();
        for (int i = 0; i < MOVERS.get(); ++i)
            movers.add(new Mover(i));
    }

    /** Moves the squares that are not frozen. */
    public void update(float seconds) {
        for (Mover mover : movers)
            mover.update(seconds);
    }

    /** Draws the box, the squares, then the text over them, in the world. */
    public void display() {
        box.display();
        for (Mover mover : movers)
            mover.display();
        hint.display();
    }

    /** Closes the groups and frees what the launch created. */
    public void unload() {
        for (Mover mover : movers)
            mover.unload();
        movers.clear();
        level.close();
        box.unload();
        hint.unload();
    }

    // A square that bounces in the box, its values, monitors and buttons in its own group
    private final class Mover {
        final TweakGroup group;
        final Vector2Tweak startSpeed;
        final FloatTweak size;
        final Vector2f position = new Vector2f();
        final Vector2f velocity = new Vector2f();
        final Vector2f corner = new Vector2f();
        final Color4f color = new Color4f();
        final RectangleRenderer square = new RectangleRenderer("colorShape2D");
        final float startX;
        int bounces;
        boolean frozen;

        Mover(int index) {
            group = Tweaks.group("entities.mover");
            startSpeed = group.vector2Value("start_speed", 120f + 60f * index, -200f)
                    .describe("Velocity given at the respawn, pixels per second");
            size = group.floatValue("size", 40f).range(8f, 160f).step(1f).describe("Side of the square, pixels");
            group.watchVector2("position", position).describe("Center, pixels from the center of the box");
            group.watchVector2("velocity", velocity).describe("Pixels per second");
            group.watchInt("bounces", () -> bounces).describe("Bounces since the respawn");
            group.watchBool("frozen", () -> frozen);
            group.button("respawn", this::respawn).describe("Back to its start with its start speed");
            group.button("freeze", () -> frozen = !frozen).describe("Stops or restarts the square");
            startX = -halfWidth * 0.6f + index * 120f;
            respawn();
        }

        void respawn() {
            position.set(startX, 0);
            startSpeed.get(velocity);
            bounces = 0;
        }

        void update(float seconds) {
            if (frozen)
                return;
            velocity.y += GRAVITY.get() * seconds;
            position.fma(seconds, velocity);

            float half = size.get() / 2f;
            float restitution = BOUNCE.get();
            if (Math.abs(position.x) > halfWidth - half) {
                position.x = Math.copySign(halfWidth - half, position.x);
                velocity.x = -velocity.x * restitution;
                ++bounces;
            }
            if (Math.abs(position.y) > halfHeight - half) {
                position.y = Math.copySign(halfHeight - half, position.y);
                velocity.y = -velocity.y * restitution;
                ++bounces;
            }
        }

        void display() {
            float side = size.get();
            square.setColorMode(frozen ? FROZEN_COLOR.get(color) : COLOR.get(color));
            square.setSizePix(side, side);
            square.setPosition(corner.set(center.x + position.x - side / 2, center.y + position.y - side / 2));
            square.display();
        }

        void unload() {
            group.close();
            square.unload();
        }
    }
}
