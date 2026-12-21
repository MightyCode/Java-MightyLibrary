package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.entities.ArcadeBodyComponent;
import io.github.mightycode.mightylib.entities.Cutout2DComponent;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityFactories;
import io.github.mightycode.mightylib.entities.EntityGroup;
import io.github.mightycode.mightylib.entities.EntityId;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.Light2DComponent;
import io.github.mightycode.mightylib.entities.MapLightFactory;
import io.github.mightycode.mightylib.entities.Occluder2DComponent;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.entities.SpriteComponent;
import io.github.mightycode.mightylib.graphics.game.SlicedTileMapRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.cutout.Cutout2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.CutoutOccluderGrid;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.ELightReception2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Occluder2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.OccluderGrids;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.PointLight2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.TileMapOccluderGrid;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.EArcadeCell;
import io.github.mightycode.mightylib.physics.arcade.TileMapArcadeGrid;
import io.github.mightycode.mightylib.physics.cutout.ECutoutSide;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.map.MapLayer;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.map.ObjectLayer;
import io.github.mightycode.mightylib.resources.map.TileLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scripting.IScriptFunction;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoCamera;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import io.github.mightycode.mightylibdemo.main.DemoZones;
import io.github.mightycode.mightylibdemo.scenes.lighting.CutoutRoom;
import org.joml.Vector2f;
import org.joml.Vector2i;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_B;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_C;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_G;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_H;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_I;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_J;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_K;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_L;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_M;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_N;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_O;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_P;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_R;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_T;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_U;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_Y;

/**
 * The 2D lighting, zones of one world (DemoZones): an ambient and point lights (radial falloff, a textured pattern, an
 * intensity above 1, overlapping colors), the receptions side by side (FULL, AMBIENT, NONE) under a moving light and
 * a fixed text on the screen camera never darkened, the glow of lights in the air on black with the dither, and the
 * light objects of a map with a lamp carried by a moving platform, and the shadows of torches stopped by the walls of a
 * map (a door, a moving platform, a tile changed), and a hollow wall and a bridge cut by a circle carried by an actor
 * (CutoutRoom), the same pixels drawn, shadowed and solid, an actor caught by the stone moved away or shrunk moved
 * out to the nearest free place (or the change refused). ESCAPE goes back to the menu.
 * Check: python tools/scenario.py "scene Lighting2D" wait-loaded "?light" "?gl summary" "input key hold D" "?camera"
 */
public class Lighting2D extends Scene {
    public static final int DITHER = GLFW_KEY_T;
    public static final int LIGHTING = GLFW_KEY_L;
    public static final int AIR = GLFW_KEY_G;
    public static final int DOOR = GLFW_KEY_O;
    public static final int TILE_CHANGE = GLFW_KEY_B;
    public static final int MORE_TORCHES = GLFW_KEY_N;
    public static final int ACTOR_LEFT = GLFW_KEY_H;
    public static final int ACTOR_RIGHT = GLFW_KEY_J;
    public static final int ACTOR_JUMP = GLFW_KEY_U;
    public static final int STONE = GLFW_KEY_P;
    public static final int RADIUS = GLFW_KEY_R;
    public static final int EDGE = GLFW_KEY_Y;
    public static final int SHAPE = GLFW_KEY_C;
    public static final int REACTION = GLFW_KEY_M;
    public static final int LEVER = GLFW_KEY_K;
    public static final int ROOM_AGAIN = GLFW_KEY_I;

    // The rectangles of the zones in the world: {left, top, width, height}
    private static final float[] POINTS = {40, 90, 600, 400};
    private static final float[] RECEPTIONS = {700, 90, 600, 400};
    private static final float[] GLOW = {40, 550, 600, 400};
    private static final float[] MAP = {700, 550, 600, 400};
    // A map of several screens: 120 x 45 tiles of 16 pixels (shadowsRoom.tmj, at 1 pixel per unit like the scene)
    private static final float[] SHADOWS = {40, 1010, 1920, 720};
    private static final String SHADOWS_MAP = "shadowsRoom";
    // A room of 40 x 20 tiles (cutoutRoom.tmj): a hollow wall and a bridge cut by a circle
    private static final float[] CUTOUT = {40, 1790, CutoutRoom.COLUMNS * 16, CutoutRoom.ROWS * 16};
    private static final String CUTOUT_MAP = "cutoutRoom";
    // A room of 36 x 20 tiles whose entities are all in Lua (lightScripts.tmj): lever, lamp, door, torch, stone
    private static final float[] SCRIPTS = {740, 1790, 36 * 16, 20 * 16};
    private static final String SCRIPTS_MAP = "lightScripts";
    private static final int[] RADII = {24, 40, 56};
    private static final int[] EDGES = {0, 2, 4};
    private static final int TILE = 16;
    // The tile switched by TILE_CHANGE, in the middle room
    private static final int CHANGED_COLUMN = 60;
    private static final int CHANGED_ROW = 22;

    private static final Color4f AMBIENT = new Color4f(0.32f, 0.32f, 0.4f, 1f);
    // In the zone of the shadows: a dark room lit by its torches
    private static final Color4f DARK = new Color4f(0.04f, 0.04f, 0.07f, 1f);
    private static final Color4f TORCH = new Color4f(1f, 0.75f, 0.45f, 1f);

    private io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D lighting;
    private final List<RectangleRenderer> rectangles = new ArrayList<>();
    private final List<Text> texts = new ArrayList<>();
    private PointLight2D moving;
    private EntityWorld world;
    private boolean airDrawn = true;
    private float time;

    private Text status;
    // The reaction of the zone cutout to an actor caught in the grid, and the actors caught
    private Text cutoutStatus;
    private float statusTimer;
    private DemoHelp demoHelp;
    private DemoZones zones;

    private TileMap shadowMap;
    private SlicedTileMapRenderer walls;
    private Occluder2D door;
    private RectangleRenderer doorRectangle;
    private int wallType;
    private int torches;
    private boolean dark;
    private final Random torchPlaces = new Random(7);
    private final Vector2f viewCenter = new Vector2f();

    private SlicedTileMapRenderer cutoutLayers;
    private CutoutRoom room;
    private Cutout2D cutout;
    private Cutout2DComponent carried;
    private Cutout2DComponent dropped;
    private Entity stone;
    private int radius = 1;
    private int edge;
    private boolean rectangleShape;

    private TileMap scriptsMap;
    private EntityGroup scriptsRoom;

    // The maps of the shadows, the cutout and the scripts, the tile set of the shadows; the sets of animations
    @Override
    protected String[] getInvolvedBatch() {
        return new String[]{"shadows", "anim"};
    }

    @Override
    public void launch(String[] args) {
        zones = DemoZones.of(this, DemoCamera.free(this));
        demoHelp = DemoHelp.of(this);
        demoHelp.keys("ESCAPE goes back to the menu",
                        demoHelp.key(LIGHTING) + " turns the lighting off and on, to compare",
                        demoHelp.key(DITHER) + " switches the dither of the lit draws (glow)",
                        demoHelp.key(AIR) + " switches the glow of the lights in the air (glow)",
                        demoHelp.key(DOOR) + " opens and closes the door (shadows)",
                        demoHelp.key(TILE_CHANGE) + " adds or removes a wall tile (shadows)",
                        demoHelp.key(MORE_TORCHES) + " adds 10 torches with shadows (shadows)",
                        demoHelp.key(ACTOR_LEFT) + " " + demoHelp.key(ACTOR_RIGHT) + " walk, " + demoHelp.key(ACTOR_JUMP)
                                + " jumps (cutout)",
                        demoHelp.key(STONE) + " drops or takes the stone, the left click moves it (cutout)",
                        demoHelp.key(RADIUS) + " radius, " + demoHelp.key(SHAPE) + " circle or rectangle, "
                                + demoHelp.key(EDGE) + " dithered edge (cutout)",
                        demoHelp.key(REACTION) + " moves the actor caught in the wall out, or refuses to move the "
                                + "stone (cutout)",
                        demoHelp.key(LEVER) + " pulls the lever: the lamp, the door and the torch (scripts)",
                        demoHelp.key(ROOM_AGAIN) + " leaves the room and enters it again, its state kept (scripts)")
                .commands("light", "light ambient 0.1 0.1 0.15", "light dither on", "light shadows off",
                        "light show occlusion", "cutout", "cutout show", "physics", "stats");
        setClearColor(0.55f, 0.55f, 0.6f, 1f);

        lighting = enableLighting2D();
        lighting.setAmbient(AMBIENT);

        pointsZone();
        receptionsZone();
        glowZone();
        mapZone();
        shadowsZone();
        cutoutZone();
        scriptsZone();
        place("points", POINTS);
        place("receptions", RECEPTIONS);
        place("glow", GLOW);
        place("map", MAP);
        place("shadows", SHADOWS);
        place("cutout", CUTOUT);
        place("scripts", SCRIPTS);

        status = new Text();
        status.setReferenceCamera(screenCamera2D());
        status.setFontSize(16)
                .setReference(EDirection.Up)
                .setAlignment(ETextAlignment.Center)
                .setPosition(new Vector2f(640, 680));
        cutoutStatus = new Text();
        cutoutStatus.setReferenceCamera(screenCamera2D());
        cutoutStatus.setFontSize(16)
                .setReference(EDirection.Up)
                .setAlignment(ETextAlignment.Center)
                .setPosition(new Vector2f(640, 20));
    }

    private void place(String name, float[] rect) {
        zones.place(name, rect[0], rect[1], rect[2], rect[3]);
    }

    private RectangleRenderer rectangle(float x, float y, float width, float height, Color4f color) {
        RectangleRenderer rectangle = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
        rectangle.setColorMode(color);
        rectangle.setSizePix(width, height);
        rectangle.setPosition(new Vector2f(x, y));
        rectangles.add(rectangle);
        return rectangle;
    }

    private Text label(String text, float x, float y) {
        Text label = new Text();
        label.setFontSize(18).setReference(EDirection.Up).setAlignment(ETextAlignment.Center)
                .setPosition(new Vector2f(x, y));
        label.setText(text);
        texts.add(label);
        return label;
    }

    // A checker of colors, lit by a white light, a strong orange one, a textured pattern and two overlapping colors
    private void pointsZone() {
        float x = POINTS[0];
        float y = POINTS[1];
        Color4f[] colors = {new Color4f(0.85f, 0.85f, 0.8f, 1f), new Color4f(0.4f, 0.6f, 0.85f, 1f),
                new Color4f(0.8f, 0.45f, 0.4f, 1f), new Color4f(0.5f, 0.75f, 0.45f, 1f)};
        for (int row = 0; row < 8; ++row) {
            for (int column = 0; column < 12; ++column)
                rectangle(x + column * 50, y + row * 50, 50, 50, colors[(row + column) % colors.length]);
        }

        lighting.add(new PointLight2D(220, 220).setPosition(x + 110, y + 110));
        lighting.add(new PointLight2D(180, 180).setIntensity(2.5f).setColor(new Color4f(1f, 0.6f, 0.2f, 1f))
                .setPosition(x + 300, y + 300));
        lighting.add(new PointLight2D(160, 160).setTexture("hexagon").setFalloff(0f)
                .setPosition(x + 480, y + 110));
        lighting.add(new PointLight2D(200, 200).setColor(new Color4f(1f, 0.2f, 0.2f, 1f))
                .setPosition(x + 440, y + 300));
        lighting.add(new PointLight2D(200, 200).setColor(new Color4f(0.2f, 0.3f, 1f, 1f))
                .setPosition(x + 520, y + 330));
    }

    // FULL, AMBIENT and NONE side by side under a light that moves across them
    private void receptionsZone() {
        float x = RECEPTIONS[0];
        float y = RECEPTIONS[1];
        ELightReception2D[] receptions = {ELightReception2D.FULL, ELightReception2D.AMBIENT,
                ELightReception2D.NONE};
        String[] names = {"FULL", "AMBIENT", "NONE (emissive)"};
        for (int i = 0; i < receptions.length; ++i) {
            rectangle(x + 20 + i * 195, y + 40, 170, 320, new Color4f(0.85f, 0.75f, 0.45f, 1f))
                    .setLightReception(receptions[i]);
            label(names[i], x + 105 + i * 195, y + 10);
        }
        moving = new PointLight2D(260, 260);
        moving.setIntensity(1.5f).setPosition(x + 300, y + 200);
        lighting.add(moving);
    }

    // A black background, lights whose glow is drawn in the air, and a dark gradient for the dither
    private void glowZone() {
        float x = GLOW[0];
        float y = GLOW[1];
        rectangle(x, y, GLOW[2], GLOW[3], new Color4f(0f, 0f, 0f, 1f));
        rectangle(x + 20, y + 300, 560, 80, new Color4f(0.6f, 0.6f, 0.6f, 1f));
        lighting.add(new PointLight2D(240, 240).setColor(new Color4f(1f, 0.85f, 0.5f, 1f)).setAirIntensity(0.35f)
                .setPosition(x + 150, y + 150));
        lighting.add(new PointLight2D(240, 240).setColor(new Color4f(0.4f, 0.8f, 1f, 1f)).setAirIntensity(0.6f)
                .setPosition(x + 430, y + 150));
        // Dark and wide over the grey band: the steps of its gradient show without the dither
        lighting.add(new PointLight2D(1000, 300).setFalloff(1f).setIntensity(0.15f).setPosition(x + 300, y + 340));
    }

    // Light objects of a map made by the factory of the engine, and a lamp on a moving platform
    private void mapZone() {
        float x = MAP[0];
        float y = MAP[1];
        rectangle(x, y + 340, MAP[2], 60, new Color4f(0.45f, 0.4f, 0.35f, 1f));
        for (int i = 0; i < 4; ++i)
            rectangle(x + 40 + i * 140, y + 120, 80, 220, new Color4f(0.6f, 0.65f, 0.7f, 1f));

        world = new EntityWorld("lights")
                .setFactories(EntityFactories.builder().add("Light", new MapLightFactory()).build());
        world.setLighting2D(lighting);
        world.spawnMap(map(), x, y);

        Entity platform = new Platform(x + 60, x + 460).setBox(x + 60, y + 300, 80, 12);
        platform.add(new SpriteComponent(rectangleOf(80, 12, new Color4f(0.3f, 0.3f, 0.35f, 1f))))
                .setOwnsRenderer(true);
        Entity lamp = new Entity("lamp").setSize(12, 12);
        RectangleRenderer bulb = rectangleOf(12, 12, new Color4f(1f, 0.9f, 0.6f, 1f));
        bulb.setLightReception(ELightReception2D.NONE);
        lamp.add(new SpriteComponent(bulb)).setOwnsRenderer(true);
        lamp.add(new Light2DComponent(new PointLight2D(180, 180).setColor(new Color4f(1f, 0.8f, 0.5f, 1f))
                .setIntensity(1.6f)));
        world.add(platform);
        world.add(lamp);
        lamp.attachTo(platform, 34, -12);
    }

    // Torches with shadows in the rooms of a map whose walls (tiles with the property Opaque) stop their light; their
    // light lights the face of the walls on one tile. A torch inside a wall, a door, a moving platform that carries
    // an occluder, a tile changed by a key
    private void shadowsZone() {
        float x = SHADOWS[0];
        float y = SHADOWS[1];
        rectangle(x, y, SHADOWS[2], SHADOWS[3], new Color4f(0.55f, 0.5f, 0.45f, 1f));
        shadowMap = resources().getResource(TileMap.class, SHADOWS_MAP);
        wallType = shadowMap.getTileType(0, 0, 0);
        walls = new SlicedTileMapRenderer(EngineResources.TEXTURE_2D, false);
        walls.setTileMap(shadowMap);
        walls.setPosition(new Vector3f(x, y, 0f));
        lighting.addOccluderGrid(TileMapOccluderGrid.ofProperty(shadowMap, TILE, "Opaque", 0)
                .setOrigin((int) x, (int) y));
        lighting.setShadowDepth(TILE);

        // A torch every 10 tiles where the map has no wall, and one inside the wall between the first two rooms
        for (int row = 4; row < shadowMap.mapHeight(); row += 9) {
            for (int column = 5; column < shadowMap.mapWidth(); column += 10) {
                if (shadowMap.getTileType(0, column, row) < 0)
                    torch(column, row);
            }
        }
        torch(40, 4);

        // The door in the wall between the first two rooms (rows 21 to 23), closed at first
        door = new Occluder2D(TILE, 3 * TILE).setPosition(x + 40 * TILE + TILE * 0.5f, y + 21 * TILE + 1.5f * TILE);
        lighting.addOccluder(door);
        doorRectangle = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
        doorRectangle.setColorMode(new Color4f(0.45f, 0.3f, 0.15f, 1f));
        doorRectangle.setSizePix(TILE, 3 * TILE);
        doorRectangle.setPosition(new Vector2f(x + 40 * TILE, y + 21 * TILE));

        // A platform that carries its shadow across the middle room
        Entity platform = new Platform(x + 46 * TILE, x + 72 * TILE).setBox(x + 46 * TILE, y + 38 * TILE, 48, 12);
        platform.add(new SpriteComponent(rectangleOf(48, 12, new Color4f(0.3f, 0.3f, 0.35f, 1f))))
                .setOwnsRenderer(true);
        platform.add(new Occluder2DComponent());
        world.add(platform);
    }

    // A room whose hollow wall exists outside the zones of a set and whose bridge exists only inside them, the same
    // pixels in the drawing (slices of the map cut by the cutout image), the shadows (a torch behind the wall) and the
    // collisions (an actor with a step height). The zone is carried by the actor, or dropped as a stone
    private void cutoutZone() {
        int x = (int) CUTOUT[0];
        int y = (int) CUTOUT[1];
        rectangle(x, y, CUTOUT[2], CUTOUT[3], new Color4f(0.5f, 0.47f, 0.42f, 1f));
        TileMap map = resources().getResource(TileMap.class, CUTOUT_MAP);
        TileMapArcadeGrid walls = layerGrid(map, 0).setOrigin(x, y);
        TileMapArcadeGrid hollow = layerGrid(map, 1).setOrigin(x, y);
        TileMapArcadeGrid bridge = layerGrid(map, 2).setOrigin(x, y);
        ArcadeWorld2D physics = new ArcadeWorld2D("cutout").setPixelsPerUnit(1);
        room = new CutoutRoom(walls, hollow, bridge, physics);
        cutout = enableCutout2D().setSet(room.set());

        // One slice per layer (object layers between them): the hollow wall outside the zones, the bridge inside
        cutoutLayers = new SlicedTileMapRenderer(EngineResources.TEXTURE_2D, false);
        cutoutLayers.setTileMap(map);
        cutoutLayers.setPosition(new Vector3f(x, y, 0f));
        cutoutLayers.setCutout(1, ECutoutSide.OUTSIDE);
        cutoutLayers.setCutout(2, ECutoutSide.INSIDE);
        lighting.addOccluderGrid(TileMapOccluderGrid.ofProperty(map, TILE, "Opaque", 0).setOrigin(x, y));
        lighting.addOccluderGrid(new CutoutOccluderGrid(OccluderGrids.of(hollow, 1f), room.set(),
                ECutoutSide.OUTSIDE));
        torch(x + 21 * TILE + TILE * 0.5f, y + 9 * TILE + TILE * 0.5f);

        // The zone carried by the actor, at the pixels of its body; the stone carries it once dropped
        world.setCutouts(room.set());
        Entity actor = new Entity("cutout actor");
        actor.add(new ArcadeBodyComponent(room.actor()));
        actor.add(new SpriteComponent(rectangleOf(CutoutRoom.ACTOR_WIDTH, CutoutRoom.ACTOR_HEIGHT,
                new Color4f(0.85f, 0.85f, 0.95f, 1f)))).setOwnsRenderer(true);
        carried = actor.add(new Cutout2DComponent(RADII[radius]));
        stone = new Entity("stone").setSize(6, 6);
        stone.setPosition(x + 6 * TILE, y + 10 * TILE);
        stone.add(new SpriteComponent(rectangleOf(6, 6, new Color4f(0.6f, 0.9f, 1f, 1f)))).setOwnsRenderer(true);
        dropped = stone.add(new Cutout2DComponent(RADII[radius]).setEnabled(false));
        world.add(actor);
        world.add(stone);
    }

    // A tile layer of the map as an arcade grid: any tile is solid
    private static TileMapArcadeGrid layerGrid(TileMap map, int layer) {
        return new TileMapArcadeGrid(map, TileLayer.DEFAULT_CATEGORY_NAME, layer, TILE,
                number -> number >= 0 ? EArcadeCell.SOLID : EArcadeCell.EMPTY);
    }

    // The keys of the zone cutout: the actor, the stone, the shape of the zone, its edge
    private void cutoutKeys(KeyboardManager keyboard) {
        ArcadeWorld2D physics = room.world();
        if (physics.willStep())
            room.input(keyboard.getKeyState(ACTOR_LEFT), keyboard.getKeyState(ACTOR_RIGHT),
                    keyboard.getKeyState(ACTOR_JUMP), CutoutRoom.STEP_HEIGHT.get());
        physics.step();

        if (keyboard.keyPressed(STONE)) {
            boolean drop = carried.isEnabled();
            carried.setEnabled(!drop);
            dropped.setEnabled(drop);
            if (drop)
                stone.setPosition(room.actor().x() + 2, room.actor().y() + 4);
        }
        if (keyboard.keyPressed(REACTION))
            room.setReaction(room.reaction() == CutoutRoom.EEmbedReaction.MOVE_OUT
                    ? CutoutRoom.EEmbedReaction.REFUSE : CutoutRoom.EEmbedReaction.MOVE_OUT);
        if (dropped.isEnabled() && context().getInputManager().getState(ActionId.LEFT_CLICK)) {
            Vector2f mouse = camera2D().transformPosition(context().getMouseManager().pos());
            float oldX = stone.x();
            float oldY = stone.y();
            room.beginChange();
            stone.setPosition(mouse.x - 3, mouse.y - 3);
            // The zone at the stone now: the room refuses a place that closes the wall on the actor
            dropped.place();
            if (!room.accepts()) {
                stone.setPosition(oldX, oldY);
                dropped.place();
            }
        }
        int oldRadius = radius;
        boolean oldRectangle = rectangleShape;
        if (keyboard.keyPressed(RADIUS))
            radius = (radius + 1) % RADII.length;
        if (keyboard.keyPressed(SHAPE))
            rectangleShape = !rectangleShape;
        if (radius != oldRadius || rectangleShape != oldRectangle) {
            room.beginChange();
            shapeZones();
            if (!room.accepts()) {
                radius = oldRadius;
                rectangleShape = oldRectangle;
                shapeZones();
            }
        }
        if (keyboard.keyPressed(EDGE)) {
            edge = (edge + 1) % EDGES.length;
            cutout.setEdge(EDGES[edge]);
        }
    }

    // The radius and the shape of the zones of the cutout, carried and dropped
    private void shapeZones() {
        for (Cutout2DComponent zone : new Cutout2DComponent[]{carried, dropped}) {
            if (rectangleShape)
                zone.setSize(2 * RADII[radius], 2 * RADII[radius]);
            else
                zone.setRadius(RADII[radius]);
        }
    }

    // A room whose entities are all scripts in Lua (resources/scripts/demo/lighting): a lever that lights a lamp with
    // shadows, opens a door (a declared occluder) and lowers a torch whose light is a clip of a set of animations, a
    // stone that carries a declared cutout zone; the room left and entered again finds their saved state
    private void scriptsZone() {
        float x = SCRIPTS[0];
        float y = SCRIPTS[1];
        rectangle(x, y, SCRIPTS[2], SCRIPTS[3], new Color4f(0.5f, 0.47f, 0.42f, 1f));
        rectangle(x, y + 272, SCRIPTS[2], 48, new Color4f(0.35f, 0.3f, 0.27f, 1f));
        scriptsMap = resources().getResource(TileMap.class, SCRIPTS_MAP);
        scriptsRoom = world.spawnMap(scriptsMap, x, y);
    }

    // The lever of the zone scripts, by its script (toggle)
    private void pullLever() {
        Entity lever = world.find(new EntityId(SCRIPTS_MAP, 1));
        ScriptComponent script = lever == null ? null : lever.component(ScriptComponent.class);
        IScriptFunction toggle = script == null || script.isDisabled() ? null : script.function("toggle");
        if (toggle != null)
            toggle.call().arg(script.self()).invoke();
    }

    // A torch with shadows at the middle of a tile of the map, its flame drawn unlit
    private void torch(int column, int row) {
        torch(SHADOWS[0] + column * TILE + TILE * 0.5f, SHADOWS[1] + row * TILE + TILE * 0.5f);
    }

    // A torch with shadows at this point of the world, its flame drawn unlit
    private void torch(float centerX, float centerY) {
        lighting.add(new PointLight2D(220, 220).setColor(TORCH).setIntensity(1.3f).setShadows(true)
                .setPosition(centerX, centerY));
        rectangle(centerX - 3, centerY - 3, 6, 6, new Color4f(1f, 0.85f, 0.5f, 1f))
                .setLightReception(ELightReception2D.NONE);
        ++torches;
    }

    // Ten torches more where the map has no wall (to measure the cost of the shadows)
    private void moreTorches() {
        for (int added = 0; added < 10; ) {
            int column = 1 + torchPlaces.nextInt(shadowMap.mapWidth() - 2);
            int row = 1 + torchPlaces.nextInt(shadowMap.mapHeight() - 2);
            if (shadowMap.getTileType(0, column, row) >= 0)
                continue;
            torch(column, row);
            ++added;
        }
    }

    // A rectangle owned by its sprite (unloaded with its entity)
    private static RectangleRenderer rectangleOf(float width, float height, Color4f color) {
        RectangleRenderer rectangle = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
        rectangle.setColorMode(color);
        rectangle.setSizePix(width, height);
        return rectangle;
    }

    // A map built in Java: an object layer of three light objects (two points, an ellipse), at 1 pixel per unit
    private static TileMap map() {
        Vector2i size = new Vector2i(1, 1);
        TileMap map = new TileMap("lights", "lights.tmj");
        MapObject cold = MapObject.builder(1).className("Light").name("cold").point(110, 60)
                .properties(MapProperties.builder().color("Color", 0xFF80B0FF).integer("Width", 200)
                        .integer("Height", 200).build()).build();
        MapObject warm = MapObject.builder(2).className("Light").name("warm").point(390, 60)
                .properties(MapProperties.builder().color("Color", 0xFFFFB060).decimal("Intensity", 1.4)
                        .integer("Width", 200).integer("Height", 200).build()).build();
        MapObject wide = MapObject.builder(3).className("Light").name("wide").ellipse(150, 140, 300, 120)
                .properties(MapProperties.builder().color("Color", 0xFFB0FFB0).decimal("Intensity", 0.8)
                        .decimal("Air", 0.2).build()).build();
        map.setLayers(size, List.of(new ObjectLayer(new MapLayer.Attributes().id(1).name("Lights"),
                List.of(cold, warm, wide))));
        return map;
    }

    // Goes from left to right and back: what it carries follows it between two updates
    private static final class Platform extends Entity {
        private final float left;
        private final float right;
        private float speed = 90f;

        Platform(float left, float right) {
            super("platform");
            this.left = left;
            this.right = right;
        }

        @Override
        protected void update(float seconds) {
            if ((x() >= right && speed > 0) || (x() <= left && speed < 0))
                speed = -speed;
            moveBy(speed * seconds, 0f);
        }
    }

    @Override
    public void update() {
        super.update();

        if (context().getInputManager().inputPressed(ActionId.ESCAPE)) {
            DemoScenes.OpenMenu(sceneManager());
            return;
        }

        KeyboardManager keyboard = context().getKeyboardManager();
        if (keyboard.keyPressed(LIGHTING))
            lighting.setEnabled(!lighting.isEnabled());
        if (keyboard.keyPressed(DITHER))
            lighting.setDither(!lighting.isDither());
        if (keyboard.keyPressed(AIR))
            airDrawn = !airDrawn;
        if (keyboard.keyPressed(DOOR))
            door.setEnabled(!door.isEnabled());
        if (keyboard.keyPressed(TILE_CHANGE)) {
            boolean wall = shadowMap.getTileType(0, CHANGED_COLUMN, CHANGED_ROW) >= 0;
            shadowMap.setTileType(0, CHANGED_COLUMN, CHANGED_ROW, wall ? -1 : wallType);
        }
        if (keyboard.keyPressed(MORE_TORCHES))
            moreTorches();
        if (keyboard.keyPressed(LEVER))
            pullLever();
        if (keyboard.keyPressed(ROOM_AGAIN)) {
            world.removeGroup(scriptsRoom);
            scriptsRoom = world.spawnMap(scriptsMap, SCRIPTS[0], SCRIPTS[1]);
        }
        // The step of the physics before the update of the entities: the zone carried is the one of the step
        cutoutKeys(keyboard);

        // A dark ambient in the rooms of the shadows and of the cutout
        camera2D().getViewCenter(viewCenter);
        boolean inShadows = inside(SHADOWS, viewCenter) || inside(CUTOUT, viewCenter) || inside(SCRIPTS, viewCenter);
        if (inShadows != dark) {
            dark = inShadows;
            lighting.setAmbient(dark ? DARK : AMBIENT);
        }

        time += GameTime.DeltaTime();
        cutoutLayers.update();
        moving.setPosition(RECEPTIONS[0] + 300 + 260 * (float) Math.sin(time * 0.8f), RECEPTIONS[1] + 200);
        world.update();
        walls.update();

        statusTimer -= GameTime.DeltaTime();
        if (statusTimer <= 0) {
            statusTimer = 0.5f;
            status.setText(String.format(Locale.ROOT, "lighting %s   lights %d (drawn %d)   dither %s   air %s   "
                            + "torches %d (shadowed %d)   image %.3f ms CPU %.3f ms GPU",
                    lighting.isEnabled() ? "on" : "off", lighting.lightCount(), lighting.lastDrawnLights(),
                    lighting.isDither() ? "on" : "off", airDrawn ? "on" : "off", torches,
                    lighting.lastShadowLights(), lighting.lastImageMillis(), lighting.lastImageGpuMillis()));
            cutoutStatus.setText(String.format(Locale.ROOT, "cutout: an actor caught in the wall is %s   caught %d",
                    room.reaction() == CutoutRoom.EEmbedReaction.MOVE_OUT ? "moved out" : "never (change refused)",
                    room.embeds()));
        }
    }

    private static boolean inside(float[] rect, Vector2f point) {
        return point.x >= rect[0] && point.x <= rect[0] + rect[2] && point.y >= rect[1] && point.y <= rect[1] + rect[3];
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();

        for (RectangleRenderer rectangle : rectangles)
            rectangle.display();
        for (Text text : texts)
            text.display();
        walls.display();
        cutoutLayers.display();
        if (door.isEnabled())
            doorRectangle.display();
        world.draw();
        // After the world, before what is drawn on the screen
        if (airDrawn)
            lighting.drawAir();
        zones.display();

        // On the screen camera: never darkened
        status.display();
        if (inside(CUTOUT, viewCenter))
            cutoutStatus.display();
        super.display();
        demoHelp.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();

        if (world != null)
            world.clear();
        for (RectangleRenderer rectangle : rectangles)
            rectangle.unload();
        for (Text text : texts)
            text.unload();
        if (status != null)
            status.unload();
        if (cutoutStatus != null)
            cutoutStatus.unload();
        if (walls != null)
            walls.unload();
        if (cutoutLayers != null)
            cutoutLayers.unload();
        if (room != null)
            room.world().unregister();
        if (doorRectangle != null)
            doorRectangle.unload();
    }
}
