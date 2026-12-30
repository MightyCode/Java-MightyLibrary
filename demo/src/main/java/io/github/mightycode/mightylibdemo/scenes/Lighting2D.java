package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.entities.EntityFactories;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.MapAmbientLightZoneFactory;
import io.github.mightycode.mightylib.entities.MapLightFactory;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoCamera;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import io.github.mightycode.mightylibdemo.main.DemoZones;
import io.github.mightycode.mightylibdemo.main.TextPlate;
import io.github.mightycode.mightylibdemo.main.WorldView;
import io.github.mightycode.mightylibdemo.scenes.lighting.CutoutRoom;
import io.github.mightycode.mightylibdemo.scenes.lighting.CustomLightsZone;
import io.github.mightycode.mightylibdemo.scenes.lighting.CutoutZone;
import io.github.mightycode.mightylibdemo.scenes.lighting.EdgesZone;
import io.github.mightycode.mightylibdemo.scenes.lighting.GlowZone;
import io.github.mightycode.mightylibdemo.scenes.lighting.MapLightsZone;
import io.github.mightycode.mightylibdemo.scenes.lighting.PointsZone;
import io.github.mightycode.mightylibdemo.scenes.lighting.ReceptionsZone;
import io.github.mightycode.mightylibdemo.scenes.lighting.ScaleZone;
import io.github.mightycode.mightylibdemo.scenes.lighting.ScriptsZone;
import io.github.mightycode.mightylibdemo.scenes.lighting.ShadowsZone;
import io.github.mightycode.mightylibdemo.scenes.lighting.Torches;
import io.github.mightycode.mightylibdemo.scenes.lighting.ZoneShapes;
import org.joml.Vector2f;

import java.util.Locale;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_1;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_2;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_3;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_4;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_B;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_C;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_E;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_F;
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
import static org.lwjgl.glfw.GLFW.GLFW_KEY_Q;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_R;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_T;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_U;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_V;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_X;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_Y;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_Z;

/**
 * The 2D lighting, zones of one world (DemoZones), each made by its class of the package lighting: an ambient and
 * point lights (radial falloff, a textured pattern, an intensity above 1, overlapping colors), the receptions side by
 * side (FULL, AMBIENT, NONE) under a moving light and a fixed text on the screen camera never darkened, the glow of
 * lights in the air on black with the dither, and the light objects of a map with a lamp carried by a moving platform,
 * and the shadows of torches stopped by the walls of a map (a door, a moving platform, a tile changed), and a hollow
 * wall and a bridge cut by a circle carried by an actor (CutoutRoom), the same pixels drawn, shadowed and solid, a
 * foreground erased around the circle with a dithered edge, an actor caught by the stone moved away or shrunk moved out
 * to the nearest free place (or the change refused), planks that carry the actor where the circle opens a hollow floor,
 * a dark room of the map behind the hollow wall (a zone of ambient light), and a room whose entities are all in Lua,
 * and what a game writes on the hooks of the lighting (a cone of light, a turned occluder, a free drawing into the
 * light image, an animated pattern, a lit shader of the demo), and hundreds of torches with shadows over ten screens made by code (the cost at
 * the scale of a game), and one shape turned by the mouse in front of one light, to look at the pixels where the light
 * stops (EdgesZone). The scene keeps the camera, the help, the keys and the text of the measures. ESCAPE goes back to
 * the menu.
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
    public static final int CONE = GLFW_KEY_V;
    // The zone edges, without effect out of it
    public static final int EDGES_SHAPE = GLFW_KEY_F;
    public static final int EDGES_LOOK = GLFW_KEY_X;
    public static final int EDGES_LIGHT = GLFW_KEY_E;
    public static final int EDGES_SOURCE = GLFW_KEY_Z;
    public static final int EDGES_DEPTH = GLFW_KEY_Q;
    public static final int EDGES_BACK = GLFW_KEY_1;
    public static final int EDGES_FORTH = GLFW_KEY_2;
    public static final int EDGES_CAMERA = GLFW_KEY_3;
    public static final int EDGES_EDGE = GLFW_KEY_4;

    // The rectangles of the zones in the world: {left, top, width, height}
    private static final float[] POINTS = {40, 90, PointsZone.WIDTH, PointsZone.HEIGHT};
    private static final float[] RECEPTIONS = {700, 90, ReceptionsZone.WIDTH, ReceptionsZone.HEIGHT};
    private static final float[] GLOW = {40, 550, GlowZone.WIDTH, GlowZone.HEIGHT};
    private static final float[] MAP = {700, 550, MapLightsZone.WIDTH, MapLightsZone.HEIGHT};
    private static final float[] SHADOWS = {40, 1010, ShadowsZone.WIDTH, ShadowsZone.HEIGHT};
    private static final float[] CUTOUT = {40, 1790, CutoutZone.WIDTH, CutoutZone.HEIGHT};
    private static final float[] SCRIPTS = {740, 1790, ScriptsZone.WIDTH, ScriptsZone.HEIGHT};
    private static final float[] CUSTOM = {1360, 90, CustomLightsZone.WIDTH, CustomLightsZone.HEIGHT};
    private static final float[] EDGES = {1360, 550, EdgesZone.WIDTH, EdgesZone.HEIGHT};
    // Ten screens made by code, under the other zones; framed on its first four screens (framed whole, the lights
    // with shadows of the view would reach farther than the occlusion image allows)
    private static final float[] SCALE = {40, 2170, ScaleZone.WIDTH, ScaleZone.HEIGHT};
    private static final float[] SCALE_FRAME = {SCALE[0], SCALE[1], 2560, 1440};

    private static final Color4f AMBIENT = new Color4f(0.32f, 0.32f, 0.4f, 1f);
    // In the zones of the shadows, the scripts, the custom lights and the edges: a dark room lit by its lights
    private static final Color4f DARK = new Color4f(0.04f, 0.04f, 0.07f, 1f);
    // In the zone cutout: dim, its dark room is darker
    private static final Color4f DIM = new Color4f(0.2f, 0.2f, 0.28f, 1f);

    private io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D lighting;
    private ZoneShapes shapes;
    private Torches torches;
    private EntityWorld world;
    private ReceptionsZone receptions;
    private ShadowsZone shadows;
    private CutoutZone cutout;
    private ScriptsZone scripts;
    private CustomLightsZone custom;
    private EdgesZone edges;
    private ScaleZone scale;
    private boolean airDrawn = true;
    private Color4f ambient = AMBIENT;
    private float time;
    private final WorldView worldView = new WorldView();

    private Text status;
    // The reaction of the zone cutout to an actor caught in the grid, and the actors caught
    private Text cutoutStatus;
    // What the zone edges shows
    private Text edgesStatus;
    // Under the texts of the screen, black: the zones behind them are dark
    private TextPlate screenPlate;
    private float statusTimer;
    private DemoHelp demoHelp;
    private DemoZones zones;

    // The maps of the shadows, the cutout and the scripts, the tile set of the shadows; the sets of animations
    @Override
    protected String[] getInvolvedBatch() {
        return new String[]{"shadows", "anim"};
    }

    @Override
    public void launch(String[] args) {
        zones = DemoZones.of(this, DemoCamera.free(this)).titlesOnPlates();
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
                        demoHelp.key(STONE) + " puts the stone down or picks it up, the left click moves it (cutout)",
                        demoHelp.key(RADIUS) + " radius, " + demoHelp.key(SHAPE) + " circle or rectangle, "
                                + demoHelp.key(EDGE) + " dithered edge, seen on the foreground (cutout)",
                        demoHelp.key(REACTION) + " moves the actor caught in the wall out, or refuses to move the "
                                + "stone (cutout)",
                        demoHelp.key(LEVER) + " pulls the lever: the lamp, the door and the torch (scripts)",
                        demoHelp.key(ROOM_AGAIN) + " leaves the room and enters it again, its state kept (scripts)",
                        demoHelp.key(CONE) + " held turns the cone of light (custom)",
                        "the left button turns the shape, " + demoHelp.key(EDGES_BACK) + " " + demoHelp.key(EDGES_FORTH)
                                + " by half a degree, " + demoHelp.key(EDGES_SHAPE) + " next shape (edges)",
                        demoHelp.key(EDGES_LOOK) + " shape faded, dark or lit, " + demoHelp.key(EDGES_DEPTH)
                                + " depth, " + demoHelp.key(EDGES_LIGHT) + " cone or point, "
                                + demoHelp.key(EDGES_SOURCE) + " source of the point (edges)",
                        demoHelp.key(EDGES_EDGE) + " edge of the shadow hard or smooth (edges)",
                        demoHelp.key(EDGES_CAMERA) + " turns and zooms the camera around the shape, or stops (edges)")
                .commands("light", "light ambient 0.1 0.1 0.15", "light dither on", "light shadows off",
                        "light edge smooth", "light show occlusion", "cutout", "cutout show", "physics", "stats",
                        "tweak set demo:lighting.scale_torches 1000", "tweak set demo:lighting.scale_view_only true");
        setClearColor(0.55f, 0.55f, 0.6f, 1f);

        lighting = enableLighting2D();
        lighting.setAmbient(AMBIENT);
        shapes = new ZoneShapes();
        torches = new Torches(lighting, shapes);
        world = new EntityWorld("lights")
                .setFactories(EntityFactories.builder().add("Light", new MapLightFactory())
                        .add("Darkness", new MapAmbientLightZoneFactory()).build());
        world.setLighting2D(lighting);

        PointsZone.create(lighting, shapes, POINTS[0], POINTS[1]);
        receptions = new ReceptionsZone(lighting, shapes, RECEPTIONS[0], RECEPTIONS[1]);
        GlowZone.create(lighting, shapes, GLOW[0], GLOW[1]);
        MapLightsZone.create(world, shapes, MAP[0], MAP[1]);
        shadows = new ShadowsZone(lighting, world, shapes, torches,
                resources().getResource(TileMap.class, ShadowsZone.MAP), SHADOWS[0], SHADOWS[1]);
        cutout = new CutoutZone(lighting, world, shapes, torches,
                resources().getResource(TileMap.class, CutoutZone.MAP), enableCutout2D(),
                (int) CUTOUT[0], (int) CUTOUT[1]);
        scripts = new ScriptsZone(world, shapes, resources().getResource(TileMap.class, ScriptsZone.MAP),
                SCRIPTS[0], SCRIPTS[1]);
        custom = new CustomLightsZone(lighting, world, shapes, resources(), CUSTOM[0], CUSTOM[1]);
        edges = new EdgesZone(lighting, shapes, EDGES[0], EDGES[1]);
        scale = new ScaleZone(lighting, world, shapes, cutout.room().set(), (int) SCALE[0], (int) SCALE[1]);
        place("points", POINTS);
        place("receptions", RECEPTIONS);
        place("glow", GLOW);
        place("map", MAP);
        place("shadows", SHADOWS);
        place("cutout", CUTOUT);
        place("scripts", SCRIPTS);
        place("custom", CUSTOM);
        place("edges", EDGES);
        place("scale", SCALE_FRAME);

        screenPlate = new TextPlate(screenCamera2D());
        status = new Text();
        status.setReferenceCamera(screenCamera2D());
        status.setFontSize(16)
                .setReference(EDirection.Up)
                .setAlignment(ETextAlignment.Center)
                .setPosition(new Vector2f(640, 680));
        cutoutStatus = zoneStatus();
        edgesStatus = zoneStatus();
    }

    // The text of one zone, at the top of the screen
    private Text zoneStatus() {
        Text text = new Text();
        text.setReferenceCamera(screenCamera2D());
        text.setFontSize(16)
                .setReference(EDirection.Up)
                .setAlignment(ETextAlignment.Center)
                .setPosition(new Vector2f(640, 20));
        return text;
    }

    private void place(String name, float[] rect) {
        zones.place(name, rect[0], rect[1], rect[2], rect[3]);
    }

    // The keys of the zone cutout: the actor (the step of the physics), the stone, the shape of the zone, its edge.
    // The mouse carries the stone while the view is on the zone: the zone edges uses the same click
    private void cutoutKeys(KeyboardManager keyboard, boolean inCutout) {
        cutout.step(keyboard.getKeyState(ACTOR_LEFT), keyboard.getKeyState(ACTOR_RIGHT),
                keyboard.getKeyState(ACTOR_JUMP));
        if (keyboard.keyPressed(STONE))
            cutout.switchStone();
        if (keyboard.keyPressed(REACTION))
            cutout.switchReaction();
        if (inCutout && context().getInputManager().getState(ActionId.LEFT_CLICK))
            cutout.moveStone(camera2D().transformPosition(context().getMouseManager().pos()));
        cutout.changeShape(keyboard.keyPressed(RADIUS), keyboard.keyPressed(SHAPE));
        if (keyboard.keyPressed(EDGE))
            cutout.nextEdge();
    }

    // The keys and the mouse of the zone edges, while the view is on it
    private void edgesKeys(KeyboardManager keyboard) {
        if (context().getInputManager().getState(ActionId.LEFT_CLICK))
            edges.turnTo(camera2D().transformPosition(context().getMouseManager().pos()));
        if (keyboard.keyPressed(EDGES_BACK))
            edges.turnBy(-0.5f);
        if (keyboard.keyPressed(EDGES_FORTH))
            edges.turnBy(0.5f);
        if (keyboard.keyPressed(EDGES_SHAPE))
            edges.nextShape();
        if (keyboard.keyPressed(EDGES_LOOK))
            edges.nextLook();
        if (keyboard.keyPressed(EDGES_DEPTH))
            edges.nextDepth();
        if (keyboard.keyPressed(EDGES_LIGHT))
            edges.switchLight();
        if (keyboard.keyPressed(EDGES_SOURCE))
            edges.nextSource();
        if (keyboard.keyPressed(EDGES_CAMERA))
            edges.switchCamera(camera2D());
        if (keyboard.keyPressed(EDGES_EDGE))
            edges.nextEdge();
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
            shadows.switchDoor();
        if (keyboard.keyPressed(TILE_CHANGE))
            shadows.switchTile();
        if (keyboard.keyPressed(MORE_TORCHES))
            shadows.moreTorches();
        if (keyboard.keyPressed(LEVER))
            scripts.pullLever();
        if (keyboard.keyPressed(ROOM_AGAIN))
            scripts.enterAgain();
        worldView.read(camera2D());
        Vector2f viewCenter = worldView.center();
        boolean inCutout = inside(CUTOUT, viewCenter);
        // The step of the physics before the update of the entities: the zone carried is the one of the step
        cutoutKeys(keyboard, inCutout);
        scale.step();

        // A dark ambient in the rooms of the shadows, the scripts, the custom lights, the edges and the scale, a dim
        // one in the cutout
        boolean inEdges = inside(EDGES, viewCenter);
        boolean inShadows = inEdges || inside(SHADOWS, viewCenter)
                || inside(SCRIPTS, viewCenter) || inside(CUSTOM, viewCenter) || inside(SCALE, viewCenter);
        Color4f asked = inShadows ? DARK : inCutout ? DIM : AMBIENT;
        if (asked != ambient) {
            ambient = asked;
            lighting.setAmbient(ambient);
        }

        time += GameTime.DeltaTime();
        if (inEdges) {
            edgesKeys(keyboard);
            edgesStatus.setText(edges.describe());
        }
        edges.update(GameTime.DeltaTime(), camera2D(), inEdges);
        cutout.update();
        receptions.update(time);
        custom.update(GameTime.DeltaTime(), keyboard.getKeyState(CONE));
        scale.update(GameTime.DeltaTime(), camera2D());
        world.update();
        shadows.update();

        statusTimer -= GameTime.DeltaTime();
        if (statusTimer <= 0) {
            statusTimer = 0.5f;
            status.setText(String.format(Locale.ROOT, "lighting %s   lights %d (drawn %d)   dither %s   air %s   "
                            + "torches %d (shadowed %d)   image %.3f ms CPU (placing %.3f) %.3f ms GPU",
                    lighting.isEnabled() ? "on" : "off", lighting.lightCount(), lighting.lastDrawnLights(),
                    lighting.isDither() ? "on" : "off", airDrawn ? "on" : "off", torches.count() + scale.torchCount(),
                    lighting.lastShadowLights(), lighting.lastImageMillis(), lighting.lastPlaceMillis(),
                    lighting.lastImageGpuMillis()));
            CutoutRoom room = cutout.room();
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

        shapes.display();
        shadows.display();
        cutout.display();
        custom.display(batch2D(), camera2D());
        edges.display(batch2D(), camera2D());
        scale.display(batch2D(), camera2D());
        world.draw();
        // In front of the entities
        cutout.displayFront();
        // After the world, before what is drawn on the screen
        if (airDrawn)
            lighting.drawAir();
        zones.display();

        // On the screen camera: never darkened
        screenPlate.display(status);
        if (inside(CUTOUT, worldView.center()))
            screenPlate.display(cutoutStatus);
        if (inside(EDGES, worldView.center()))
            screenPlate.display(edgesStatus);
        super.display();
        demoHelp.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();

        if (world != null)
            world.clear();
        if (shapes != null)
            shapes.unload();
        if (screenPlate != null)
            screenPlate.unload();
        if (status != null)
            status.unload();
        if (cutoutStatus != null)
            cutoutStatus.unload();
        if (edgesStatus != null)
            edgesStatus.unload();
        if (shadows != null)
            shadows.unload();
        if (cutout != null)
            cutout.unload();
        if (custom != null)
            custom.unload();
        if (edges != null)
            edges.unload();
        if (scale != null)
            scale.unload();
    }
}
