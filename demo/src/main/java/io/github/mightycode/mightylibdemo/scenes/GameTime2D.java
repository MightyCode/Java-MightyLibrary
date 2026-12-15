package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.entities.ArcadeBodyComponent;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.entities.SpriteComponent;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.GamepadManager;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.main.utils.Clock;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.EArcadeRole;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.sounds.ISoundSource;
import io.github.mightycode.mightylib.sounds.SoundSourceCreationInfo;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoCamera;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.lwjgl.glfw.GLFW.*;

/**
 * The time of the game: ESC opens a pause menu (the worlds, the ticking sound under the gain node noise and the rumble
 * stop; the menu pulses in real time, the music and the free camera go on); a click on a crate freezes the game for
 * 0.1 s and rumbles; 1 2 3 4 set the scale of the game (0.25, 0.5, 1, 2: the crates jump as high, saccaded at a low
 * scale, the physics stepping at a fixed rate); P pauses the bottom row alone, a world whose clock is a child of the
 * time of the game. The crates jump at each wait of their script (scripts/demo/timejumper.lua), the blue blocks swing in
 * their update (timeswing.lua). Commands: time, time pause, time step 3, time scale 0.5, time freeze 0.5, physics.
 */
public class GameTime2D extends Scene {
    private static final float PIXELS_PER_UNIT = 16f;
    private static final float WIDTH = 40f;
    private static final float FLOOR = 12f;
    private static final float ROW_FLOOR = 20f;
    private static final float GRAVITY = 30f;
    private static final float FREEZE_SECONDS = 0.1f;
    private static final float[] SCALES = {0.25f, 0.5f, 1f, 2f};
    // The node of the gain tree of the sounds of the world, paused with the game
    private static final String WORLD_SOUNDS = "noise";

    private ArcadeWorld2D physics;
    private EntityWorld world;
    // The bottom row: its own clock, a child of the time of the game
    private Clock rowClock;
    private ArcadeWorld2D rowPhysics;
    private EntityWorld rowWorld;
    private final List<Entity> clicked = new ArrayList<>();

    private ISoundSource music;
    private ISoundSource ticking;

    private Text help;
    private Text status;
    private Text pauseMenu;
    private String statusShown = "";
    private final Color4f pauseColor = new Color4f(1f, 1f, 1f, 1f);

    @Override
    protected String[] getInvolvedBatch() {
        return new String[]{"gametime"};
    }

    private DemoHelp demoHelp;

    @Override
    public void launch(String[] args) {
        demoHelp = DemoHelp.of(this)
                .keys("ESC opens the pause menu",
                        "A click on a crate freezes the game for 0.1 s and rumbles",
                        "1 2 3 4 set the scale of the game to 0.25, 0.5, 1, 2",
                        "P pauses the green row alone")
                .commands("time",
                        "time pause",
                        "time step 3",
                        "time scale 0.5",
                        "time freeze 0.5",
                        "physics");

        DemoCamera.free(this);
        setClearColor(20, 24, 30, 1f);
        camera2D().setPixelsPerUnit(PIXELS_PER_UNIT);
        camera2D().setPos(-1f, -4f);

        physics = new ArcadeWorld2D("gametime").setPixelsPerUnit(PIXELS_PER_UNIT).setGravity(0, GRAVITY);
        world = new EntityWorld("gametime");
        world.setPhysics(physics);
        floor(world, physics, FLOOR);
        for (int i = 0; i < 6; ++i)
            crate(world, 3 + i * 6, FLOOR - 1, new Color4f(0.8f, 0.6f, 0.3f, 1f));
        swing(world, 10, FLOOR - 6);
        swing(world, 28, FLOOR - 7);

        rowClock = engine().time().game().child();
        rowPhysics = new ArcadeWorld2D("gametime-row").setPixelsPerUnit(PIXELS_PER_UNIT).setGravity(0, GRAVITY)
                .setClock(rowClock);
        rowWorld = new EntityWorld("gametime-row").setClock(rowClock);
        rowWorld.setPhysics(rowPhysics);
        floor(rowWorld, rowPhysics, ROW_FLOOR);
        for (int i = 0; i < 8; ++i)
            crate(rowWorld, 2 + i * 4.5f, ROW_FLOOR - 1, new Color4f(0.4f, 0.75f, 0.5f, 1f));

        engine().sound().setNodeFollowsGameTime(WORLD_SOUNDS, true);
        music = engine().sound().createSoundSource(loop("chime", "music", 0.4f));
        ticking = engine().sound().createSoundSource(loop("selectogg", WORLD_SOUNDS, 0.5f));

        Color4f white = new Color4f(1f, 1f, 1f, 1f);
        help = text(new Vector2f(20, 20), 18, white).setText("The time of the game: ESC pause menu   click a crate: "
                + "freeze 0.1 s and rumble   1 2 3 4: scale 0.25 0.5 1 2   P: pause the green row alone\n"
                + "The ticking (node noise) pauses with the game, the music goes on   ZQSD / arrows, right drag, wheel:"
                + " camera\nCommands: time, time pause, time step 3, time scale 0.5, time freeze 0.5, physics");
        status = text(new Vector2f(20, 90), 18, white);
        pauseMenu = text(new Vector2f(20, 140), 40, white).setText("PAUSE   ESC: resume   M: back to the menu");
    }

    private Text text(Vector2f position, int size, Color4f color) {
        Text text = new Text();
        text.setReferenceCamera(screenCamera2D());
        text.setFontSize(size).setReference(EDirection.LeftUp).setAlignment(ETextAlignment.Left).setColor(color)
                .setPosition(position);
        return text;
    }

    private static SoundSourceCreationInfo loop(String sound, String node, float gain) {
        SoundSourceCreationInfo info = new SoundSourceCreationInfo();
        info.name = sound;
        info.gainNode = node;
        info.gain = gain;
        info.loop = true;
        info.owned = true;
        info.relative = true;
        return info;
    }

    private SpriteComponent sprite(float width, float height, Color4f color) {
        RectangleRenderer renderer = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
        renderer.setReferenceDirection(EDirection.LeftUp);
        renderer.setColorMode(color);
        renderer.setSizePix(width * PIXELS_PER_UNIT, height * PIXELS_PER_UNIT);
        return new SpriteComponent(renderer);
    }

    private void floor(EntityWorld target, ArcadeWorld2D bodies, float y) {
        Entity floor = new Entity("floor").setBox(0, y, WIDTH, 1);
        floor.add(new ArcadeBodyComponent(bodies, EArcadeRole.KINEMATIC));
        floor.add(sprite(WIDTH, 1, new Color4f(0.3f, 0.32f, 0.4f, 1f)));
        target.add(floor);
    }

    private void crate(EntityWorld target, float x, float y, Color4f color) {
        Entity crate = new Entity("crate").setBox(x, y, 1, 1);
        crate.add(sprite(1, 1, color));
        crate.add(new ScriptComponent("demo/timejumper"));
        target.add(crate);
    }

    private void swing(EntityWorld target, float x, float y) {
        Entity block = new Entity("swing").setBox(x, y, 1, 1);
        block.add(sprite(1, 1, new Color4f(0.35f, 0.55f, 0.95f, 1f)));
        block.add(new ScriptComponent("demo/timeswing"));
        target.add(block);
    }

    @Override
    public void update() {
        super.update();
        IInputManager inputs = context().getInputManager();
        KeyboardManager keyboard = context().getKeyboardManager();
        Clock game = engine().time().game();
        if (inputs.inputPressed(ActionId.ESCAPE)) {
            if (game.isPaused())
                game.resume();
            else
                game.pause();
        }
        if (game.isPaused() && keyboard.keyPressed(GLFW_KEY_M)) {
            sceneManager().setNewScene(new MenuScene(), new String[]{});
            return;
        }
        for (int i = 0; i < SCALES.length; ++i) {
            if (keyboard.keyPressed(GLFW_KEY_1 + i))
                game.setScale(SCALES[i]);
        }
        if (keyboard.keyPressed(GLFW_KEY_P)) {
            if (rowClock.isPaused())
                rowClock.resume();
            else
                rowClock.pause();
        }
        if (inputs.inputPressed(ActionId.LEFT_CLICK) && !game.isPaused())
            hit(inputs);

        physics.step();
        world.update();
        rowPhysics.step();
        rowWorld.update();

        // The menu pulses in real time: it moves in the pause
        pauseColor.setA(0.65f + 0.35f * (float) Math.sin(GameTime.RealTime() * 4));
        pauseMenu.setColor(pauseColor);

        String text = String.format(Locale.ROOT, "Game: %.1f s, scale %s%s%s   real: %.1f s   green row: %s",
                GameTime.CurrentTime(), game.scale(), game.isPaused() ? ", paused" : "",
                game.isFrozen() ? ", frozen" : "", GameTime.RealTime(), rowClock.isPaused() ? "paused" : "running");
        if (!text.equals(statusShown)) {
            statusShown = text;
            status.setText(text);
        }
    }

    // A click on a crate: a short stop of the game and a rumble
    private void hit(IInputManager inputs) {
        Vector2f position = camera2D().transformPosition(inputs.getMouseManager().pos());
        world.findIn(position.x, position.y, 0.01f, 0.01f, clicked);
        rowWorld.findIn(position.x, position.y, 0.01f, 0.01f, clicked);
        boolean crate = false;
        for (int i = 0; i < clicked.size(); ++i)
            crate |= "crate".equals(clicked.get(i).name());
        clicked.clear();
        if (!crate)
            return;
        engine().time().game().freeze(FREEZE_SECONDS);
        inputs.getGamepadManager().rumble(GamepadManager.ANY_PLAYER, 0.7f, 0.7f, 0.15f, 0);
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();
        world.draw();
        rowWorld.draw();
        help.display();
        status.display();
        if (engine().time().game().isPaused())
            pauseMenu.display();
        demoHelp.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();
        // The time of the game is the one of the engine: the next scene finds it as it was
        Clock game = engine().time().game();
        game.resume();
        game.setScale(1);
        game.unfreeze();
        engine().sound().setNodeFollowsGameTime(WORLD_SOUNDS, false);
        if (music != null)
            music.release();
        if (ticking != null)
            ticking.release();
        for (EntityWorld target : new EntityWorld[]{world, rowWorld}) {
            if (target != null) {
                target.clear();
                target.unregister();
            }
        }
        if (physics != null)
            physics.unregister();
        if (rowPhysics != null)
            rowPhysics.unregister();
        if (help != null)
            help.unload();
        if (status != null)
            status.unload();
        if (pauseMenu != null)
            pauseMenu.unload();
    }
}
