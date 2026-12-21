package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityStates;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.graphics.game.SlicedTileMapRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.main.utils.Clock;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.script.ScriptData;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.cameraComponents.FollowCamera2DComponent;
import io.github.mightycode.mightylib.sounds.ISoundSource;
import io.github.mightycode.mightylib.sounds.SoundSourceCreationInfo;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import io.github.mightycode.mightylibdemo.main.DemoPlugin;
import io.github.mightycode.mightylibdemo.scenes.platformer.CounterComponent;
import io.github.mightycode.mightylibdemo.scenes.platformer.PlatformerLevel;
import org.joml.Vector2f;

import java.util.Locale;
import java.util.concurrent.CompletableFuture;

import static org.lwjgl.glfw.GLFW.*;

/**
 * The sample game of the entities in Lua: a room of Tiled (luaPlatformerRoom.tmj) whose every object is an entity of a
 * script named by its class (scripts/demo/platformer), the player included, its logic in {@link PlatformerLevel}. The
 * player runs, jumps, pulls the levers (onInteract, Lua to Lua) and strikes on its side, upward or downward in the air;
 * a strike that lands freezes the time of the game for a moment (time.freeze), one downward bounces; the player and the
 * enemy blink while invincible, a training dummy strikes with the boxes of its frames. A lever opens its door, which
 * plays its transition, lets the player through once open and says so to the enemy behind it, which starts its
 * patrol. ESC pauses the time of the game (a menu that pulses in real time; the music goes on, the sounds of the
 * scripts, node sfx, pause), 1 2 3 set its scale; the level takes at most one step per tick. The gate
 * lever and the gate keep their state (property Saved, written in luaPlatformer.json): the exit makes the room again,
 * they are found as they were left without any animation, sound or signal; the other lever and door start again. Edit
 * scripts/demo/platformer/lever.lua while the scene runs: the levers keep their state and run the new code (its
 * version shown). Also in the room: a turret whose shots end in a spark (self:spawn, self:effect; a monitor and a
 * button in the tweak window), a crate the player pushes, a zone that counts the entities in it into a component of
 * the demo, a platform on a route of the map (a list of points, one with a pause) that carries the player, stopped and
 * started again by its lever and found as it was left, and the command brokenlever of the player script, which makes
 * a lever whose script fails (disabled, shown).
 */
public class LuaPlatformer2D extends Scene {
    static final String SAVE_PATH = "luaPlatformer.json";
    private static final String LEVER = "demo/platformer/lever";
    // The room is 38 tiles wide: the camera shows about 27 of them and follows the player
    private static final float ZOOM = 3f;
    // The scales of the time of the game of the keys 1 2 3; none above 1: the level takes at most one step per tick
    private static final float[] SCALES = {0.25f, 0.5f, 1f};
    // The node of the gain tree of the sounds of the scripts (sound.play without node), paused with the game
    private static final String SCRIPT_SOUNDS = "sfx";

    private PlatformerLevel level;
    private FollowCamera2DComponent follow;
    private SlicedTileMapRenderer slices;
    private Text status;
    private Text pauseMenu;
    private final Color4f pauseColor = new Color4f(1f, 1f, 1f, 1f);
    private ISoundSource music;
    private String statusShown = "";
    private int savedVisits = 1;
    private boolean drawing;

    @Override
    protected String[] getInvolvedBatch() {
        return new String[]{PlatformerLevel.BATCH};
    }

    private DemoHelp demoHelp;

    @Override
    public void launch(String[] args) {
        demoHelp = DemoHelp.of(this);
        demoHelp.keys(demoHelp.key(GLFW_KEY_A) + " " + demoHelp.key(GLFW_KEY_D) + " or the arrows run, "
                                + demoHelp.key(GLFW_KEY_SPACE) + " jumps, " + demoHelp.key(GLFW_KEY_E)
                                + " pulls a lever",
                        demoHelp.key(GLFW_KEY_X) + " strikes on the side faced, upward with " + demoHelp.key(GLFW_KEY_W)
                                + " or up held, downward with " + demoHelp.key(GLFW_KEY_S) + " or down held in the air",
                        demoHelp.key(GLFW_KEY_R) + " makes the room new, " + demoHelp.key(GLFW_KEY_G)
                                + " draws the entities and the bodies",
                        demoHelp.key(GLFW_KEY_ESCAPE) + " pauses the game (" + demoHelp.key(GLFW_KEY_M)
                                + " in the pause: back to the menu), 1 2 3 set the scale of its time to 0.25, 0.5, 1",
                        "Edit scripts/demo/platformer/lever.lua while it runs: the levers keep their state and run "
                                + "the new code (its version shown)",
                        "The lever beside the moving platform stops it and starts it again")
                .commands("time",
                        "time scale 0.5",
                        "time freeze 0.5",
                        "combat",
                        "combat hit enemy 1 1 0 (a hit simulated: damage, direction)",
                        "brokenlever (makes a lever whose script fails when pulled)",
                        "lua reload demo/platformer/lever",
                        "tweak window",
                        "entities list",
                        "lua info");

        // Not DemoCamera.free: the camera follows the player, who uses the arrows
        setClearColor(24, 26, 36, 1f);

        TileMap map = resources().getResource(TileMap.class, PlatformerLevel.MAP);
        PlayerData data = engine().playerData();
        level = new PlatformerLevel(map, data == null ? new EntityStates() : EntityStates.Load(data, SAVE_PATH));

        float pixelsPerUnit = map.pixelsPerUnit();
        camera2D().setPixelsPerUnit(pixelsPerUnit);
        camera2D().setZoomLevel(ZOOM);
        follow = new FollowCamera2DComponent(camera2D()).setSmoothing(0.15f).setDeadZone(0.1f, 0.2f)
                .setOffset(0, -1f);
        follow.setTarget(out -> {
            Entity player = level.find("player");
            if (player != null)
                out.set(player.centerX(), player.centerY());
        });
        follow.setBounds(0, 0, map.mapWidth() * map.tileWidth() / pixelsPerUnit,
                map.mapHeight() * map.tileHeight() / pixelsPerUnit).snapToTarget();
        // The follow component (an updatable) follows in postUpdate, after the step of the level
        addUpdatable(follow);

        slices = new SlicedTileMapRenderer(EngineResources.TEXTURE_2D, false);
        slices.setTileMap(map);

        Color4f white = new Color4f(1f, 1f, 1f, 1f);
        status = text(new Vector2f(20, 20), 18, white);
        pauseMenu = text(new Vector2f(20, 140), 40, white).setText("PAUSE   "
                + demoHelp.key(GLFW_KEY_ESCAPE) + ": resume   " + demoHelp.key(GLFW_KEY_M) + ": back to the menu");

        // The sounds of the scripts pause with the game, the music goes on
        if (!engine().sound().setNodeFollowsGameTime(SCRIPT_SOUNDS, true))
            Logger.Warn(DemoPlugin.CATEGORY, "LuaPlatformer2D: no gain node '" + SCRIPT_SOUNDS
                    + "' (sounds.gaintree), the sounds of the scripts do not pause with the game");
        SoundSourceCreationInfo info = new SoundSourceCreationInfo();
        info.name = "chime";
        info.gainNode = "music";
        info.gain = 0.3f;
        info.loop = true;
        info.owned = true;
        info.relative = true;
        music = engine().sound().createSoundSource(info);
    }

    private Text text(Vector2f position, int size, Color4f color) {
        Text text = new Text();
        text.setReferenceCamera(screenCamera2D());
        text.setFontSize(size).setReference(EDirection.LeftUp).setAlignment(ETextAlignment.Left).setColor(color)
                .setPosition(position);
        return text;
    }

    @Override
    public void update() {
        super.update();
        KeyboardManager keyboard = context().getKeyboardManager();
        Clock game = engine().time().game();
        if (context().getInputManager().inputPressed(ActionId.ESCAPE)) {
            if (game.isPaused())
                game.resume();
            else
                game.pause();
        }
        if (game.isPaused() && keyboard.keyPressed(GLFW_KEY_M)) {
            DemoScenes.OpenMenu(sceneManager());
            return;
        }
        for (int i = 0; i < SCALES.length; ++i) {
            if (keyboard.keyPressed(GLFW_KEY_1 + i))
                game.setScale(SCALES[i]);
        }
        if (keyboard.keyPressed(GLFW_KEY_R)) {
            level.resetMap();
            save();
        }
        if (keyboard.keyPressed(GLFW_KEY_G)) {
            drawing = !drawing;
            level.world().setDebugDrawEnabled(drawing);
            level.physics().setDebugDrawEnabled(drawing);
        }

        // A step when the time of the game grants one (none in a pause nor a freeze, one tick out of four at the scale
        // 0.25), at most one per tick: an action pressed is seen once by the scripts, so a scale above 1 is not followed
        if (level.physics().stepsDue() > 0)
            level.step();
        // A room left and entered again: what it keeps is written
        if (level.visits() != savedVisits) {
            savedVisits = level.visits();
            save();
        }

        // The menu pulses in real time: it moves in the pause
        pauseColor.setA(0.65f + 0.35f * (float) Math.sin(GameTime.RealTime() * 4));
        pauseMenu.setColor(pauseColor);

        String text = describe(game);
        if (!text.equals(statusShown)) {
            statusShown = text;
            status.setText(text);
        }
    }

    @Override
    public void postUpdate() {
        // The camera follows here, after the step of the level
        super.postUpdate();
        slices.update();
    }

    private void save() {
        PlayerData data = engine().playerData();
        if (data == null)
            return;
        // A failure is reported by the data of the player (WARNING): nothing to wait for here
        CompletableFuture<Void> ignored = level.states().save(data, SAVE_PATH);
    }

    private String describe(Clock game) {
        return String.format(Locale.ROOT, "Time of the game: scale %s%s%s", game.scale(),
                game.isPaused() ? ", paused" : "", game.isFrozen() ? ", frozen" : "")
                + "\nGate lever: " + (level.ask("gateLever", "isOn") ? "on" : "off")
                + "   gate: " + (level.ask("gate", "isOpen") ? "open" : "closed")
                + "   once lever: " + (level.ask("onceLever", "isOn") ? "on" : "off")
                + "   shutter: " + (level.ask("shutter", "isOpen") ? "open" : "closed")
                + "\nEnemy: " + (level.ask("enemy", "isPatrolling") ? "patrols" : "waits")
                + "   in the zone: " + inZone() + "   visits of the room: " + level.visits()
                + "\nVersion of lever.lua: " + version(LEVER) + disabled();
    }

    // The entities the zone counts (its script), 0 without it
    private long inZone() {
        Entity zone = level.find("zone");
        CounterComponent counter = zone == null ? null : zone.component(CounterComponent.class);
        return counter == null ? 0 : counter.value();
    }

    private String version(String script) {
        ScriptData data = resources().getResource(ScriptData.class, script);
        return data == null ? "-" : Long.toString(data.getVersion());
    }

    // The entities whose script is disabled, and why
    private String disabled() {
        StringBuilder text = new StringBuilder();
        for (Entity entity : level.world().entities()) {
            ScriptComponent script = entity.component(ScriptComponent.class);
            if (script != null && script.isDisabled())
                text.append('\n').append(entity.name()).append(" disabled: ").append(script.failure());
        }
        return text.toString();
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();
        // Drawn at each frame: the boxes stay on what is drawn between two ticks
        level.world().debugDraw(debugDraw());
        level.physics().debugDraw(debugDraw());
        level.world().draw(slices);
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
        engine().sound().setNodeFollowsGameTime(SCRIPT_SOUNDS, false);
        if (music != null) {
            music.release();
            music = null;
        }
        if (level != null) {
            // Closed first: what a script writes in self.saved at its onRemoved is saved too
            level.close();
            save();
        }
        if (slices != null)
            slices.unload();
        if (status != null)
            status.unload();
        if (pauseMenu != null)
            pauseMenu.unload();
    }
}
