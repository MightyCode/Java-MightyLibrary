package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityStates;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.graphics.game.SlicedTileMapRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.script.ScriptData;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.cameraComponents.FollowCamera2DComponent;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import io.github.mightycode.mightylibdemo.scenes.platformer.CounterComponent;
import io.github.mightycode.mightylibdemo.scenes.platformer.PlatformerLevel;
import org.joml.Vector2f;

import java.util.concurrent.CompletableFuture;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_G;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_R;

/**
 * The sample game of the entities in Lua: a room of Tiled (luaPlatformerRoom.tmj) whose every object is an entity of a
 * script named by its class (scripts/demo/platformer), the player included, its logic in {@link PlatformerLevel}. The
 * player runs, jumps, strikes and pulls the levers (onInteract, Lua to Lua); a lever opens its door, which plays its
 * transition, lets the player through once open and says so to the enemy behind it, which starts its patrol. The gate
 * lever and the gate keep their state (property Saved, written in luaPlatformer.json): the exit makes the room again,
 * they are found as they were left without any animation, sound or signal; the other lever and door start again. Edit
 * scripts/demo/platformer/lever.lua while the scene runs: the levers keep their state and run the new code (its
 * version shown). Also in the room: a turret whose shots end in a spark (self:spawn, self:effect; a monitor and a
 * button in the tweak window), a crate the player pushes, a zone that counts the entities in it into a component of
 * the demo, and the command brokenlever of the player script, which makes a lever whose script fails (disabled, shown).
 */
public class LuaPlatformer2D extends Scene {
    static final String SAVE_PATH = "luaPlatformer.json";
    private static final String LEVER = "demo/platformer/lever";
    // The room is 30 tiles wide: the camera shows about 27 of them and follows the player
    private static final float ZOOM = 3f;

    private PlatformerLevel level;
    private FollowCamera2DComponent follow;
    private SlicedTileMapRenderer slices;
    private Text help;
    private Text status;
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
        demoHelp = DemoHelp.of(this)
                .keys("A D or the arrows run, Space jumps, E pulls a lever, X strikes",
                        "R makes the room new",
                        "G draws the entities and the bodies",
                        "Edit scripts/demo/platformer/lever.lua while it runs: the levers keep their state and run "
                                + "the new code (its version shown)")
                .commands("brokenlever (makes a lever whose script fails when pulled)",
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
        help = new Text();
        help.setReferenceCamera(screenCamera2D());
        help.setFontSize(20).setReference(EDirection.LeftUp).setAlignment(ETextAlignment.Left).setColor(white)
                .setPosition(new Vector2f(20, 20))
                .setText("A room of a platformer written only in Lua (scripts/demo/platformer): player, levers, "
                        + "doors, enemy, exit, turret, crate, zone\nA D / arrows: run   space: jump   E: pull a "
                        + "lever   X: strike   R: the room as new   G: draw the entities   ESC: menu\nThe gate lever "
                        + "and the gate are kept (Saved): take the exit on the right, they are found as left, "
                        + "without animation\nEdit lever.lua while it runs (lua reload demo/platformer/lever)   "
                        + "brokenlever: a lever whose script fails   tweak window   entities list   lua info");
        status = new Text();
        status.setReferenceCamera(screenCamera2D());
        status.setFontSize(18).setReference(EDirection.LeftUp).setAlignment(ETextAlignment.Left).setColor(white)
                .setPosition(new Vector2f(20, 140));
    }

    @Override
    public void update() {
        super.update();
        if (context().getInputManager().inputPressed(ActionId.ESCAPE)) {
            sceneManager().setNewScene(new MenuScene(), new String[]{});
            return;
        }
        KeyboardManager keyboard = context().getKeyboardManager();
        if (keyboard.keyPressed(GLFW_KEY_R)) {
            level.resetMap();
            save();
        }
        if (keyboard.keyPressed(GLFW_KEY_G)) {
            drawing = !drawing;
            level.world().setDebugDrawEnabled(drawing);
            level.physics().setDebugDrawEnabled(drawing);
        }

        // A step when the time of the game grants one (none in a pause), at most one per tick: an action pressed is
        // seen once by the scripts, so a speed above 1 is not followed
        if (level.physics().stepsDue() > 0)
            level.step();
        // A room left and entered again: what it keeps is written
        if (level.visits() != savedVisits) {
            savedVisits = level.visits();
            save();
        }

        String text = describe();
        if (!text.equals(statusShown)) {
            statusShown = text;
            status.setText(text);
        }
    }

    @Override
    public void postUpdate() {
        // The camera follows here, after the step of the level
        super.postUpdate();
        level.world().debugDraw(debugDraw());
        level.physics().debugDraw(debugDraw());
        slices.update();
    }

    private void save() {
        PlayerData data = engine().playerData();
        if (data == null)
            return;
        // A failure is reported by the data of the player (WARNING): nothing to wait for here
        CompletableFuture<Void> ignored = level.states().save(data, SAVE_PATH);
    }

    private String describe() {
        return "Gate lever: " + (level.ask("gateLever", "isOn") ? "on" : "off")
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
        level.world().draw(slices);
        help.display();
        status.display();
        demoHelp.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();
        if (level != null) {
            // Closed first: what a script writes in self.saved at its onRemoved is saved too
            level.close();
            save();
        }
        if (slices != null)
            slices.unload();
        if (help != null)
            help.unload();
        if (status != null)
            status.unload();
    }
}
