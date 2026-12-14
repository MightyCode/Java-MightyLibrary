package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityGroup;
import io.github.mightycode.mightylib.entities.EntityId;
import io.github.mightycode.mightylib.entities.EntityState;
import io.github.mightycode.mightylib.entities.EntityStates;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.graphics.game.SlicedTileMapRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scripting.IScriptFunction;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoCamera;
import org.joml.Vector2f;
import org.joml.Vector2i;

import java.util.concurrent.CompletableFuture;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_1;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_2;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_3;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_G;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_R;

/**
 * Levers and doors driven by Lua scripts (scripts/demo/lever.lua, door.lua), objects of a map of Tiled
 * (luaEntitiesRoom.tmj) whose property LuaScript names their script: no Java class, no factory. A lever of the kind
 * toggle opens and closes its door, one of the kind once opens it for good; the door slides in its update. Their
 * state is in self.saved, written in the data of the player (luaEntities.json): a room found again is as it was left.
 * The third lever is broken: its script fails at the update after it is pulled, it is disabled and the scene goes on.
 * EntitiesScene2D does the same in Java.
 */
public class LuaEntities2D extends Scene {
    static final String MAP = "luaEntitiesRoom";
    static final String SAVE_PATH = "luaEntities.json";
    // The objects of the levers in the map, pulled by the keys 1, 2, 3
    private static final int[] LEVERS = {1, 2, 5};
    private static final int[] KEYS = {GLFW_KEY_1, GLFW_KEY_2, GLFW_KEY_3};

    private static final Color4f LEVER_OFF = new Color4f(0.45f, 0.5f, 0.65f, 1f);
    private static final Color4f LEVER_ON = new Color4f(1f, 0.85f, 0.25f, 1f);
    private static final Color4f DOOR = new Color4f(0.6f, 0.38f, 0.2f, 1f);
    private static final Color4f DISABLED = new Color4f(0.85f, 0.2f, 0.2f, 1f);

    private TileMap map;
    private float pixelsPerUnit;
    private EntityStates states;
    private EntityWorld world;
    private EntityGroup group;
    private SlicedTileMapRenderer slices;
    private RectangleRenderer rectangle;
    private final Vector2f position = new Vector2f();
    private Text help;
    private Text status;
    private String statusShown = "";
    private boolean drawing;

    @Override
    protected String[] getInvolvedBatch() {
        return new String[]{"luaentities"};
    }

    @Override
    public void launch(String[] args) {
        DemoCamera.free(this);
        setClearColor(24, 26, 36, 1f);

        map = resources().getResource(TileMap.class, MAP);
        pixelsPerUnit = map.pixelsPerUnit();
        PlayerData data = engine().playerData();
        states = data == null ? new EntityStates() : EntityStates.Load(data, SAVE_PATH);
        world = new EntityWorld("lua").setStates(states);
        group = world.spawnMap(MAP, map, 0, 0);

        slices = new SlicedTileMapRenderer(EngineResources.TEXTURE_2D, false);
        slices.setTileMap(map);
        rectangle = new RectangleRenderer("colorShape2D");

        // The whole room on the screen
        camera2D().setPixelsPerUnit(pixelsPerUnit);
        Vector2i screen = context().getWindow().getInfo().getVirtualSizeCopy();
        float width = map.mapWidth() * map.tileWidth() / pixelsPerUnit;
        float height = map.mapHeight() * map.tileHeight() / pixelsPerUnit;
        float zoom = Math.min(screen.x / (width * pixelsPerUnit), screen.y / (height * pixelsPerUnit)) * 0.9f;
        camera2D().setZoomLevel(zoom);
        camera2D().setPos(width * 0.5f - screen.x * 0.5f / (zoom * pixelsPerUnit),
                height * 0.5f - screen.y * 0.5f / (zoom * pixelsPerUnit));

        Color4f white = new Color4f(1f, 1f, 1f, 1f);
        help = new Text();
        help.setReferenceCamera(screenCamera2D());
        help.setFontSize(20).setReference(EDirection.LeftUp).setAlignment(ETextAlignment.Left).setColor(white)
                .setPosition(new Vector2f(20, 20))
                .setText("Levers and doors in Lua (scripts/demo/lever.lua, door.lua): no Java class, the map names "
                        + "the scripts\n1: toggle lever   2: once lever   3: broken lever (its script is disabled)\n"
                        + "R: the room as new   G: draw the entities   ZQSD / arrows, right drag, wheel: camera   "
                        + "ESC: menu\nCommands: entities list --map " + MAP + ", entities info " + MAP
                        + "#1, lua info");
        status = new Text();
        status.setReferenceCamera(screenCamera2D());
        status.setFontSize(18).setReference(EDirection.LeftUp).setAlignment(ETextAlignment.Left).setColor(white)
                .setPosition(new Vector2f(20, 120));
    }

    @Override
    public void update() {
        super.update();

        KeyboardManager keyboard = context().getKeyboardManager();
        if (context().getInputManager().inputPressed(ActionId.ESCAPE)) {
            sceneManager().setNewScene(new MenuScene(), new String[]{});
            return;
        }
        for (int i = 0; i < KEYS.length; ++i) {
            if (keyboard.keyPressed(KEYS[i]))
                pull(LEVERS[i]);
        }
        if (keyboard.keyPressed(GLFW_KEY_R))
            reset();
        if (keyboard.keyPressed(GLFW_KEY_G)) {
            drawing = !drawing;
            world.setDebugDrawEnabled(drawing);
        }

        world.update(GameTime.DeltaTime());
        world.debugDraw(debugDraw());
        slices.update();

        String text = describe();
        if (!text.equals(statusShown)) {
            statusShown = text;
            status.setText(text);
        }
    }

    // A function of the script of the lever, called by the game with self: pull(self)
    private void pull(int object) {
        Entity lever = world.find(new EntityId(MAP, object));
        if (lever == null)
            return;
        ScriptComponent script = lever.component(ScriptComponent.class);
        IScriptFunction function = script.function("pull");
        // Null when the script is disabled
        if (function != null)
            function.call().arg(script.self()).invoke();
    }

    // The map as new: its states forgotten, its entities made again
    private void reset() {
        world.removeGroup(group);
        states.resetMap(MAP);
        group = world.spawnMap(MAP, map, 0, 0);
        save();
    }

    private void save() {
        PlayerData data = engine().playerData();
        if (data == null)
            return;
        // A failure is reported by the data of the player (WARNING): nothing to wait for here
        CompletableFuture<Void> ignored = states.save(data, SAVE_PATH);
    }

    private String describe() {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < LEVERS.length; ++i) {
            Entity lever = world.find(new EntityId(MAP, LEVERS[i]));
            if (lever == null)
                continue;
            ScriptComponent script = lever.component(ScriptComponent.class);
            text.append(i + 1).append(" ").append(lever.name()).append(": ");
            if (script.isDisabled())
                text.append("disabled (").append(script.failure()).append(")");
            else
                text.append(lever.state().getBool("on", false) ? "on" : "off");
            text.append("\n");
        }
        return text.toString();
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();
        slices.display();
        for (Entity entity : world.entities())
            paint(entity);
        help.display();
        status.display();
        setAndDisplayRealScene();
    }

    // In the units of the world; the size of the rectangle in pixels
    private void paint(Entity entity) {
        ScriptComponent script = entity.component(ScriptComponent.class);
        Color4f color;
        if (script == null || script.isDisabled())
            color = DISABLED;
        else if (script.script().endsWith("door"))
            color = DOOR;
        else
            color = entity.state().getBool("on", false) ? LEVER_ON : LEVER_OFF;
        rectangle.setColorMode(color);
        rectangle.setPosition(position.set(entity.x(), entity.y()));
        rectangle.setSizePix(entity.width() * pixelsPerUnit, entity.height() * pixelsPerUnit);
        rectangle.display();
    }

    // Read by the tests: the state kept of an object of the map
    EntityState state(int object) {
        return states.of(new EntityId(MAP, object));
    }

    @Override
    public void unload() {
        super.unload();
        if (world != null) {
            // Cleared first: what a script writes in self.saved at its onRemoved is saved too
            world.clear();
            save();
            world.unregister();
        }
        if (slices != null)
            slices.unload();
        if (rectangle != null)
            rectangle.unload();
        if (help != null)
            help.unload();
        if (status != null)
            status.unload();
    }
}
