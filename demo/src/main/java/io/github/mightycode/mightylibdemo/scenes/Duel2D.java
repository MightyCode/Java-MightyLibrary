package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.inputs.IInputDevice;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.inputs.InputPlayers;
import io.github.mightycode.mightylib.main.utils.Clock;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.color.ColorList;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import io.github.mightycode.mightylibdemo.main.DemoPlugin;
import io.github.mightycode.mightylibdemo.main.SchemeId;
import io.github.mightycode.mightylibdemo.scenes.duel.DuelLevel;
import io.github.mightycode.mightylibdemo.scenes.duel.DuelSeats;
import io.github.mightycode.mightylibdemo.scenes.duel.DuelShell;
import io.github.mightycode.mightylibdemo.scenes.duel.DuelTank;
import io.github.mightycode.mightylibdemo.scenes.duel.EDuelPhase;
import org.joml.Vector2f;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_A;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_D;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_S;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_W;

/**
 * A duel of two tanks on one screen, the sample of the bricks of a game in Java: two players read the same actions, each
 * with the device they joined with (a half of the keyboard or a gamepad, {@link DuelSeats}); the phases of the scene ask
 * what comes later to their scheduler, and the impacts are effects of the world ({@link DuelLevel}). A device lost
 * during a round pauses the time of the game until a free one takes the seat. A fixed camera: the whole field is seen.
 * Check: python tools/scenario.py "scene Duel2D" wait-loaded "gamepad connect" "gamepad connect"
 * "gamepad 16 button SOUTH" "gamepad 17 button SOUTH" sleep:4 "gamepad 16 hold SOUTH" sleep:2 "?entities list"
 */
public class Duel2D extends Scene {
    // The window of 1280 x 720 virtual pixels shows the whole field
    private static final int PPU = 32;
    // Its own pause: the one of the console, or of a menu, neither lifts it nor is lifted by it
    private static final Identifier SEAT_LOST = Identifier.of(DemoPlugin.NAMESPACE, "seat_lost");
    private static final float WIDTH = DuelLevel.WIDTH * PPU, HEIGHT = DuelLevel.HEIGHT * PPU;
    private static final float TOP = DuelLevel.TOP * PPU;
    private static final float MARGIN = 24;

    private static final Color4f[] COLORS = {ColorList.Orange(), ColorList.Cyan()};
    private static final Color4f WRECK = ColorList.DarkGrey();
    private static final Color4f LINES = new Color4f(0.35f, 0.4f, 0.35f, 1f);

    private DuelSeats seats;
    private DuelLevel level;

    private DemoHelp demoHelp;
    private RectangleRenderer rectangle;
    private Label message;
    private Label score;
    private final Label[] names = new Label[DuelSeats.PLAYERS];

    @Override
    protected String[] getInvolvedBatch() {
        return new String[]{DuelLevel.BATCH};
    }

    @Override
    public void launch(String[] args) {
        demoHelp = DemoHelp.of(this);
        demoHelp.keys("Two players: each one joins with the fire of a half of the keyboard or of a gamepad",
                        "Left half: " + keysOf(SchemeId.DUEL_LEFT) + " (the last one fires)",
                        "Right half: " + keysOf(SchemeId.DUEL_RIGHT) + " (the last one fires)",
                        "Gamepad: left stick or DPAD, SOUTH fires",
                        "Unplugging a gamepad pauses the duel until a free device fires",
                        demoHelp.key(GLFW_KEY_ESCAPE) + " goes back to the menu")
                .commands("gamepad connect (a virtual gamepad, its id is given)",
                        "gamepad 16 button SOUTH",
                        "gamepad disconnect 16",
                        "input players",
                        "scheduler",
                        "combat",
                        "entities list");

        // Not DemoCamera.free: a game on one screen, whose players use the keys of the camera
        setClearColor(0.09f, 0.11f, 0.1f);
        camera2D().setPixelsPerUnit(PPU);
        camera2D().setViewCenter(DuelLevel.WIDTH / 2, DuelLevel.HEIGHT / 2);

        rectangle = new RectangleRenderer("colorShape2D");
        message = new Label(EDirection.None, ETextAlignment.Center, WIDTH / 2, (TOP + HEIGHT) / 2, 44);
        score = new Label(EDirection.Up, ETextAlignment.Center, WIDTH / 2, MARGIN, 52);
        names[0] = new Label(EDirection.LeftUp, ETextAlignment.Left, MARGIN, MARGIN, 22);
        names[1] = new Label(EDirection.RightUp, ETextAlignment.Right, WIDTH - MARGIN, MARGIN, 22);

        IInputManager inputs = context().getInputManager();
        level = new DuelLevel(phases(EDuelPhase.class),
                resources().getResource(AnimationSetData.class, DuelLevel.BURSTS), inputs.player(0), inputs.player(1),
                engine().random().game(), engine().random().effects());
        level.setPainter(new Painter());
        // Player 0 drives the tank 0: nothing for a player on the keyboard
        level.setHitListener(player -> inputs.getGamepadManager().rumble(player, 0.6f, 1f, 0.3f, 0.2f));
        seats = new DuelSeats(inputs);
        seats.open();
    }

    @Override
    public void update() {
        super.update();
        if (context().getInputManager().inputPressed(ActionId.ESCAPE)) {
            DemoScenes.OpenMenu(sceneManager());
            return;
        }

        // Called in a pause too, unlike the phases and the world: a device can take a seat back
        seats.join();
        int missing = seats.missing();
        if (missing == InputPlayers.NO_PLAYER)
            level.start();
        pauseWhile(missing != InputPlayers.NO_PLAYER && !phases(EDuelPhase.class).is(EDuelPhase.WAITING));
        level.update();

        showTexts(missing);
    }

    private void pauseWhile(boolean waiting) {
        Clock game = engine().time().game();
        if (waiting)
            game.pause(SEAT_LOST);
        else
            game.resume(SEAT_LOST);
    }

    private void showTexts(int missing) {
        message.show(missing != InputPlayers.NO_PLAYER && !phases(EDuelPhase.class).is(EDuelPhase.WAITING)
                ? "Player " + (missing + 1) + ": press fire to come back" : level.message());
        score.show(level.score(0) + " - " + level.score(1));
        for (int player = 0; player < names.length; ++player)
            names[player].show("Player " + (player + 1) + "\n" + describe(seats.device(player)));
    }

    private String describe(IInputDevice device) {
        if (device == null)
            return "no device";
        return device instanceof Gamepad ? ((Gamepad) device).getName() : keysOf(device);
    }

    // The keys of a half of the keyboard, the fire at the end
    private String keysOf(IInputDevice side) {
        if (!side.equals(SchemeId.DUEL_LEFT))
            return "arrows, " + demoHelp.key(GLFW_KEY_ENTER);
        return demoHelp.key(GLFW_KEY_W) + " " + demoHelp.key(GLFW_KEY_A) + " " + demoHelp.key(GLFW_KEY_S) + " "
                + demoHelp.key(GLFW_KEY_D) + ", " + demoHelp.key(GLFW_KEY_SPACE);
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();
        // The bottom of the scores, the border between the halves
        fill(0, TOP - 4, WIDTH, 4, LINES);
        fill(WIDTH / 2 - 2, TOP, 4, HEIGHT - TOP, LINES);
        level.world().draw();
        level.world().debugDraw(debugDraw());
        for (int player = 0; player < names.length; ++player) {
            showLives(player);
            names[player].text.display();
        }
        score.text.display();
        message.text.display();
        demoHelp.display();
        setAndDisplayRealScene();
    }

    // Beside the score, the ones lost in grey
    private void showLives(int player) {
        DuelTank tank = level.tank(player);
        for (int life = 0; life < DuelTank.LIVES; ++life) {
            float offset = 120 + life * 34;
            fill(WIDTH / 2 - tank.direction() * offset - 12, MARGIN + 16, 24, 24,
                    life < tank.lives() ? COLORS[player] : WRECK);
        }
    }

    // In virtual pixels, from the top left corner of the field
    private void fill(float x, float y, float width, float height, Color4f color) {
        rectangle.setColorMode(color);
        rectangle.setPosition(new Vector2f(x / PPU, y / PPU));
        rectangle.setSizePix(width, height);
        rectangle.display();
    }

    @Override
    public void unload() {
        super.unload();
        // Left before its launch, or in the middle of it: only what was made
        if (seats != null)
            seats.close();
        engine().time().game().resume(SEAT_LOST);
        if (level != null)
            level.close();
        if (rectangle != null)
            rectangle.unload();
        for (Label label : new Label[]{message, score, names[0], names[1]}) {
            if (label != null)
                label.text.unload();
        }
    }

    DuelLevel level() {
        return level;
    }

    DuelSeats seats() {
        return seats;
    }

    // A text of the screen, computed again only when its words change
    private final class Label {
        private final Text text = new Text();
        private String shown = "";

        Label(EDirection reference, ETextAlignment alignment, float x, float y, int size) {
            text.setReferenceCamera(screenCamera2D());
            text.setFontSize(size).setReference(reference).setAlignment(alignment).setColor(ColorList.White())
                    .setPosition(new Vector2f(x, y)).setText(shown);
        }

        void show(String words) {
            if (words.equals(shown))
                return;
            shown = words;
            text.setText(words);
        }
    }

    // Shapes, where the frame shows the entities: between two ticks
    private final class Painter implements DuelLevel.IPainter {
        private final Vector2f place = new Vector2f();

        @Override
        public void tank(DuelTank tank) {
            Color4f color = tank.isDestroyed() ? WRECK : COLORS[tank.side()];
            float size = tank.width() * PPU;
            place(tank);
            // The tracks, the body, the gun
            fill(place.x, place.y, size, size * 0.2f, WRECK);
            fill(place.x, place.y + size * 0.8f, size, size * 0.2f, WRECK);
            fill(place.x + size * 0.1f, place.y + size * 0.15f, size * 0.8f, size * 0.7f, color);
            float gun = size * 0.7f;
            fill(tank.direction() > 0 ? place.x + size * 0.5f : place.x + size * 0.5f - gun,
                    place.y + size * 0.42f, gun, size * 0.16f, LINES);
        }

        @Override
        public void shell(DuelShell shell) {
            place(shell);
            fill(place.x, place.y, shell.width() * PPU, shell.height() * PPU, ColorList.Yellow());
        }

        private void place(Entity entity) {
            entity.drawPosition(place).mul(PPU);
        }
    }
}
