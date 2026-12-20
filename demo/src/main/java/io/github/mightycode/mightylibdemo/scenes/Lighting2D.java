package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityFactories;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.Light2DComponent;
import io.github.mightycode.mightylib.entities.MapLightFactory;
import io.github.mightycode.mightylib.entities.SpriteComponent;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.ELightReception2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.PointLight2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.map.MapLayer;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.map.ObjectLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoCamera;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import io.github.mightycode.mightylibdemo.main.DemoZones;
import org.joml.Vector2f;
import org.joml.Vector2i;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_G;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_L;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_T;

/**
 * The 2D lighting, zones of one world (DemoZones): an ambient and point lights (radial falloff, a textured pattern, an
 * intensity above 1, overlapping colors), the receptions side by side (FULL, AMBIENT, NONE) under a moving light and
 * a fixed text on the screen camera never darkened, the glow of lights in the air on black with the dither, and the
 * light objects of a map with a lamp carried by a moving platform. ESCAPE goes back to the menu.
 * Check: python tools/scenario.py "scene Lighting2D" wait-loaded "?light" "?gl summary" "input key hold D" "?camera"
 */
public class Lighting2D extends Scene {
    public static final int DITHER = GLFW_KEY_T;
    public static final int LIGHTING = GLFW_KEY_L;
    public static final int AIR = GLFW_KEY_G;

    // The rectangles of the zones in the world: {left, top, width, height}
    private static final float[] POINTS = {40, 90, 600, 400};
    private static final float[] RECEPTIONS = {700, 90, 600, 400};
    private static final float[] GLOW = {40, 550, 600, 400};
    private static final float[] MAP = {700, 550, 600, 400};

    private static final Color4f AMBIENT = new Color4f(0.32f, 0.32f, 0.4f, 1f);

    private io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D lighting;
    private final List<RectangleRenderer> rectangles = new ArrayList<>();
    private final List<Text> texts = new ArrayList<>();
    private PointLight2D moving;
    private EntityWorld world;
    private boolean airDrawn = true;
    private float time;

    private Text status;
    private float statusTimer;
    private DemoHelp demoHelp;
    private DemoZones zones;

    @Override
    public void launch(String[] args) {
        zones = DemoZones.of(this, DemoCamera.free(this));
        demoHelp = DemoHelp.of(this);
        demoHelp.keys("ESCAPE goes back to the menu",
                        demoHelp.key(LIGHTING) + " turns the lighting off and on, to compare",
                        demoHelp.key(DITHER) + " switches the dither of the lit draws (glow)",
                        demoHelp.key(AIR) + " switches the glow of the lights in the air (glow)")
                .commands("light", "light ambient 0.1 0.1 0.15", "light dither on", "stats");
        setClearColor(0.55f, 0.55f, 0.6f, 1f);

        lighting = enableLighting2D();
        lighting.setAmbient(AMBIENT);

        pointsZone();
        receptionsZone();
        glowZone();
        mapZone();
        place("points", POINTS);
        place("receptions", RECEPTIONS);
        place("glow", GLOW);
        place("map", MAP);

        status = new Text();
        status.setReferenceCamera(screenCamera2D());
        status.setFontSize(16)
                .setReference(EDirection.Up)
                .setAlignment(ETextAlignment.Center)
                .setPosition(new Vector2f(640, 680));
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

        time += GameTime.DeltaTime();
        moving.setPosition(RECEPTIONS[0] + 300 + 260 * (float) Math.sin(time * 0.8f), RECEPTIONS[1] + 200);
        world.update();

        statusTimer -= GameTime.DeltaTime();
        if (statusTimer <= 0) {
            statusTimer = 0.5f;
            status.setText(String.format(Locale.ROOT, "lighting %s   lights %d (drawn %d)   dither %s   air %s   "
                            + "image %.3f ms", lighting.isEnabled() ? "on" : "off", lighting.lightCount(),
                    lighting.lastDrawnLights(), lighting.isDither() ? "on" : "off", airDrawn ? "on" : "off",
                    lighting.lastImageMillis()));
        }
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();

        for (RectangleRenderer rectangle : rectangles)
            rectangle.display();
        for (Text text : texts)
            text.display();
        world.draw();
        // After the world, before what is drawn on the screen
        if (airDrawn)
            lighting.drawAir();
        zones.display();

        // On the screen camera: never darkened
        status.display();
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
    }
}
