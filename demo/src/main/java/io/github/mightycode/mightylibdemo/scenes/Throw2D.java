package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.inputs.GamepadManager;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.inputs.InputScheme;
import io.github.mightycode.mightylib.main.utils.Clock;
import io.github.mightycode.mightylib.random.RandomStreams;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import io.github.mightycode.mightylibdemo.main.DemoPlugin;
import io.github.mightycode.mightylibdemo.scenes.throwing.EThrowPhase;
import io.github.mightycode.mightylibdemo.scenes.throwing.ThrowField;
import io.github.mightycode.mightylibdemo.scenes.throwing.ThrowHud;
import io.github.mightycode.mightylibdemo.scenes.throwing.ThrowLevel;
import io.github.mightycode.mightylibdemo.scenes.throwing.ThrowMenus;
import io.github.mightycode.mightylibdemo.scenes.throwing.ThrowSounds;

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
    private static final int WIDTH = 1280, HEIGHT = 720;

    // Seconds the throw is held for its greatest strength
    static final float FULL = 1.5f;

    // Seconds without input before the turn is said to end, then before it does
    static final float WARN_AFTER = 5, PASS_AFTER = 15;

    // Its own pause: the one of the console neither lifts it nor is lifted by it
    private static final Identifier PAUSE = Identifier.of(DemoPlugin.NAMESPACE, "throw_pause");
    // Its own stream of draws: the ground of a seed stays the same whatever the winds draw
    private static final Identifier GROUND = Identifier.of(DemoPlugin.NAMESPACE, "throw_ground");
    // Short enough to be read and told
    private static final int SEEDS = 1_000_000;

    private ThrowLevel level;
    private ThrowMenus menus;
    private ThrowHud hud;
    private DemoHelp demoHelp;
    private ThrowField field;
    private ThrowSounds sounds;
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
        setClearColor(0.2f, 0.36f, 0.55f);
        camera2D().setPixelsPerUnit(ThrowField.PPU);
        camera2D().setViewCenter(ThrowField.WIDTH / 2, ThrowField.HEIGHT / 2);

        field = new ThrowField(engine().time());
        sounds = new ThrowSounds(engine().sound(), resources());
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
        field.update(level);
        sounds.update(level, field, engine().time().game().isPaused());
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

    // Every stream at its start: the same seed and the same players give the same winds and the same ground. The seed
    // stays when the scene ends: the one of before would put its draws back, and give the same first game each time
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
        field.display(level);
        hud.display();
        if (isPaused())
            field.shade();
        menus.display();
        demoHelp.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();
        pause(false);
        // The keyboard back to its first player, as the other scenes expect it
        context().getInputManager().players().reset();
        // Left before its launch, or in the middle of it: only what was made
        if (sounds != null)
            sounds.stop();
        if (field != null)
            field.unload();
        if (hud != null)
            hud.unload();
        if (menus != null)
            menus.unload();
    }

    ThrowLevel level() {
        return level;
    }

    ThrowField field() {
        return field;
    }

    ThrowSounds sounds() {
        return sounds;
    }

    ThrowMenus menus() {
        return menus;
    }

    long seed() {
        return seed;
    }
}
