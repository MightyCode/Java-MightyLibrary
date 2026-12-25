package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.inputs.GamepadManager;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.inputs.InputScheme;
import io.github.mightycode.mightylib.main.utils.Clock;
import io.github.mightycode.mightylib.random.RandomStreams;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.color.ColorList;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import io.github.mightycode.mightylibdemo.main.DemoPlugin;
import io.github.mightycode.mightylibdemo.scenes.throwing.EThrowPhase;
import io.github.mightycode.mightylibdemo.scenes.throwing.ThrowHud;
import io.github.mightycode.mightylibdemo.scenes.throwing.ThrowLevel;
import io.github.mightycode.mightylibdemo.scenes.throwing.ThrowMenus;
import org.joml.Vector2f;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_DOWN;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_UP;

/**
 * A throwing contest from its menu to its result, the acceptance test of the bricks of a small game: one to four
 * players throw in turn, in a wind and over a ground drawn from the seed of the game, which "Same wind again" plays
 * again ({@link ThrowLevel}, without GL). The players share the keyboard, handed to the one whose turn it is; a player
 * who has a gamepad throws with it. A fixed camera: what the projectile flies over goes by under it.
 * Check: python tools/scenario.py "scene Throw2D" wait-loaded "input press demo:throw" "random" "?gl text"
 */
public class Throw2D extends Scene {
    // The window of 1280 x 720 virtual pixels
    private static final int PPU = 32;
    private static final int WIDTH = 40 * PPU, HEIGHT = 720;
    // Of the thrower on the screen, on the flat ground
    private static final float THROWER_X = 4, GROUND_Y = 19;

    // Seconds the throw is held for its greatest strength
    static final float FULL = 1.5f;
    private static final float GAUGE_WIDTH = 4;

    // Seconds without input before the turn is said to end, then before it does
    static final float WARN_AFTER = 5, PASS_AFTER = 15;

    // Its own pause: the one of the console neither lifts it nor is lifted by it
    private static final Identifier PAUSE = Identifier.of(DemoPlugin.NAMESPACE, "throw_pause");
    // Its own stream of draws: the ground of a seed stays the same whatever the winds draw
    private static final Identifier GROUND = Identifier.of(DemoPlugin.NAMESPACE, "throw_ground");
    // Short enough to be read and told
    private static final int SEEDS = 1_000_000;

    private static final Color4f EARTH = new Color4f(0.36f, 0.26f, 0.18f, 1f);
    private static final Color4f GRASS = new Color4f(0.3f, 0.55f, 0.25f, 1f);
    private static final Color4f SHADE = new Color4f(0, 0, 0, 0.6f);
    private static final Color4f[] COLORS = {ColorList.Orange(), ColorList.Cyan(), ColorList.Magenta(),
            ColorList.Yellow()};

    private ThrowLevel level;
    private ThrowMenus menus;
    private ThrowHud hud;
    private DemoHelp demoHelp;
    private RectangleRenderer rectangle;
    private long seed;
    // The phase of the last tick, and the seconds without input in a phase that waits for the player
    private EThrowPhase waitedIn;
    private float idle;

    @Override
    protected String[] getInvolvedBatch() {
        return new String[]{"throw"};
    }

    @Override
    public void launch(String[] args) {
        demoHelp = DemoHelp.of(this);
        demoHelp.keys(demoHelp.key(GLFW_KEY_UP) + " " + demoHelp.key(GLFW_KEY_DOWN) + " and "
                                + demoHelp.key(GLFW_KEY_SPACE) + " or " + demoHelp.key(GLFW_KEY_ENTER)
                                + " choose in the menus",
                        demoHelp.key(GLFW_KEY_SPACE) + " held gives the strength of the throw: it goes up, then down",
                        "Gamepad: left stick or DPAD, SOUTH; a player without gamepad has the keyboard in their turn",
                        demoHelp.key(GLFW_KEY_ESCAPE) + " pauses the game, goes back from a menu")
                .commands("random (the seed and the draws of each stream)",
                        "input press demo:throw 40",
                        "time (who pauses the game)",
                        "scheduler");

        // Not DemoCamera.free: a game on one screen
        setClearColor(0.45f, 0.68f, 0.85f);
        camera2D().setPixelsPerUnit(PPU);
        camera2D().setViewCenter(WIDTH / 2f / PPU, HEIGHT / 2f / PPU);

        rectangle = new RectangleRenderer("colorShape2D");
        hud = new ThrowHud(screenCamera2D(), WIDTH, HEIGHT);
        RandomStreams random = engine().random();
        IInputManager inputs = context().getInputManager();
        level = new ThrowLevel(phases(EThrowPhase.class), inputs::player, random.game(), random.stream(GROUND));
        menus = new ThrowMenus(context(), resources(), WIDTH, new Choices());
    }

    @Override
    public void update() {
        super.update();
        if (context().getInputManager().inputPressed(ActionId.ESCAPE)) {
            if (level.phase() == EThrowPhase.MENU) {
                DemoScenes.OpenMenu(sceneManager());
                return;
            }
            if (level.phase() == EThrowPhase.RESULT)
                level.toMenu();
            else
                pause(!isPaused());
        }

        handTheKeyboard();
        menus.update(level, isPaused());
        charge();
        waitForThePlayer();
        hud.update(level, seed, idle < WARN_AFTER ? ThrowHud.NO_WARNING : PASS_AFTER - idle);
    }

    // A player who does nothing in their turn is warned, then passes it. The time counted is the real one, of the whole
    // window: it starts with each wait, and again after a pause, whoever lifts it
    private void waitForThePlayer() {
        IInputManager inputs = context().getInputManager();
        EThrowPhase phase = level.phase();
        boolean waiting = phase == EThrowPhase.CHOICE || phase == EThrowPhase.AIM;
        if (phase != waitedIn || engine().time().game().isPaused())
            inputs.resetIdleTime();
        waitedIn = phase;
        idle = waiting ? inputs.idleTime() : 0;
        if (idle >= PASS_AFTER) {
            level.pass();
            idle = 0;
        }
    }

    // The key held fills the gauge, which goes up then down again. It counts the real time: in a pause, from here or
    // from the console, it would go on, so the charge is forgotten and the key has to be pressed again
    private void charge() {
        if (!level.isCharging())
            return;
        if (engine().time().game().isPaused())
            level.cancelCharge();
        else
            level.setStrength(gauge(context().getInputManager().player(level.player()).heldTime(ActionId.THROW)));
    }

    /** The strength of a throw held this long, in seconds: full after {@link #FULL}, back to none after twice this. */
    static float gauge(float held) {
        float turns = held / FULL % 2;
        return turns <= 1 ? turns : 2 - turns;
    }

    private void pause(boolean paused) {
        Clock game = engine().time().game();
        if (paused)
            game.pause(PAUSE);
        else
            game.resume(PAUSE);
    }

    private boolean isPaused() {
        return engine().time().game().isPausedBy(PAUSE);
    }

    // To the player whose turn it is, or to the first one without gamepad: it moves nothing in the turn of the others.
    // At each tick: a gamepad can be unplugged
    private void handTheKeyboard() {
        IInputManager inputs = context().getInputManager();
        GamepadManager gamepads = inputs.getGamepadManager();
        int owner = level.player();
        for (int player = 0; player < level.playerCount() && gamepads.getPlayerGamepad(owner) != null; ++player) {
            if (gamepads.getPlayerGamepad(player) == null)
                owner = player;
        }
        inputs.players().assign(InputScheme.KEYBOARD_MOUSE, owner);
    }

    // Every stream at its start: the same seed and the same players give the same winds and the same ground
    private void play(int players, long seed) {
        this.seed = seed;
        engine().random().setSeed(seed);
        level.start(players);
    }

    private long otherSeed() {
        return engine().random().game().nextInt(SEEDS);
    }

    private final class Choices implements ThrowMenus.IChoices {
        @Override
        public void play(int players) {
            Throw2D.this.play(players, otherSeed());
        }

        @Override
        public void playAgain() {
            Throw2D.this.play(level.playerCount(), seed);
        }

        @Override
        public void playOther() {
            Throw2D.this.play(level.playerCount(), otherSeed());
        }

        @Override
        public void choose(boolean heavy) {
            level.choose(heavy);
        }

        @Override
        public void resume() {
            pause(false);
        }

        @Override
        public void toMenu() {
            pause(false);
            level.toMenu();
        }

        @Override
        public void leave() {
            DemoScenes.OpenMenu(sceneManager());
        }
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();
        showGround();
        if (level.phase() != EThrowPhase.MENU && level.phase() != EThrowPhase.RESULT)
            showThrow();
        hud.display();
        if (isPaused())
            fill(0, 0, (float) WIDTH / PPU, (float) HEIGHT / PPU, SHADE);
        menus.display();
        demoHelp.display();
        setAndDisplayRealScene();
    }

    private void showGround() {
        for (float x = -THROWER_X; x < (float) WIDTH / PPU; x += ThrowLevel.BUMP_WIDTH) {
            float top = GROUND_Y - level.ground(x);
            fill(THROWER_X + x, top, ThrowLevel.BUMP_WIDTH, (float) HEIGHT / PPU - top, EARTH);
            fill(THROWER_X + x, top, ThrowLevel.BUMP_WIDTH, 0.25f, GRASS);
        }
    }

    private void showThrow() {
        Color4f color = COLORS[level.player()];
        fill(THROWER_X - 0.4f, GROUND_Y - 1.5f, 0.8f, 1.5f, color);
        if (level.isCharging()) {
            fill(THROWER_X - GAUGE_WIDTH / 2, GROUND_Y - 3.5f, GAUGE_WIDTH, 0.5f, SHADE);
            fill(THROWER_X - GAUGE_WIDTH / 2, GROUND_Y - 3.5f, GAUGE_WIDTH * level.strength(), 0.5f, color);
        }
        float side = level.isHeavy() ? 0.8f : 0.5f;
        fill(THROWER_X + level.x() - side / 2, GROUND_Y - level.height() - side, side, side, color);
    }

    // In units, from the top left corner
    private void fill(float x, float y, float width, float height, Color4f color) {
        rectangle.setColorMode(color);
        rectangle.setPosition(new Vector2f(x, y));
        rectangle.setSizePix(width * PPU, height * PPU);
        rectangle.display();
    }

    @Override
    public void unload() {
        super.unload();
        pause(false);
        // The keyboard back to its first player, as the other scenes expect it
        context().getInputManager().players().reset();
        // Left before its launch, or in the middle of it: only what was made
        if (rectangle != null)
            rectangle.unload();
        if (hud != null)
            hud.unload();
        if (menus != null)
            menus.unload();
    }

    ThrowLevel level() {
        return level;
    }

    ThrowMenus menus() {
        return menus;
    }

    long seed() {
        return seed;
    }
}
