package io.github.mightycode.mightylibdemo.scenes.lighting;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.Light2DComponent;
import io.github.mightycode.mightylib.entities.SpriteComponent;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.ELightReception2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.PointLight2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.resources.map.MapLayer;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.map.ObjectLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2i;

import java.util.List;

/**
 * The zone map of Lighting2D: light objects of a map made by the factory of the engine (MapLightFactory, set on the
 * world by the scene), and a lamp on a moving platform.
 */
public final class MapLightsZone {
    public static final float WIDTH = 600;
    public static final float HEIGHT = 400;

    private MapLightsZone() {
    }

    /** The ground, the pillars, the lights of the map and the lamp, the top left corner of the zone at (x, y). */
    public static void create(EntityWorld world, ZoneShapes shapes, float x, float y) {
        shapes.rectangle(x, y + 340, WIDTH, 60, new Color4f(0.45f, 0.4f, 0.35f, 1f));
        for (int i = 0; i < 4; ++i)
            shapes.rectangle(x + 40 + i * 140, y + 120, 80, 220, new Color4f(0.6f, 0.65f, 0.7f, 1f));

        world.spawnMap(map(), x, y);

        Entity platform = new MovingPlatform(x + 60, x + 460).setBox(x + 60, y + 300, 80, 12);
        platform.add(new SpriteComponent(ZoneShapes.rectangleOf(80, 12, new Color4f(0.3f, 0.3f, 0.35f, 1f))))
                .setOwnsRenderer(true);
        Entity lamp = new Entity("lamp").setSize(12, 12);
        RectangleRenderer bulb = ZoneShapes.rectangleOf(12, 12, new Color4f(1f, 0.9f, 0.6f, 1f));
        bulb.setLightReception(ELightReception2D.NONE);
        lamp.add(new SpriteComponent(bulb)).setOwnsRenderer(true);
        lamp.add(new Light2DComponent(new PointLight2D(180, 180).setColor(new Color4f(1f, 0.8f, 0.5f, 1f))
                .setIntensity(1.6f)));
        world.add(platform);
        world.add(lamp);
        lamp.attachTo(platform, 34, -12);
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
}
