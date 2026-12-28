package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.graphics.renderer._2D.light.EOccluderLight2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.EShadowEdge2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.PointLight2D;
import io.github.mightycode.mightylib.resources.map.EMapObjectShape;
import io.github.mightycode.mightylib.resources.map.EPropertyType;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.math.color.Color4f;

import java.util.Set;

/**
 * Makes the light objects of a map, registered by the game under the class name of its choice
 * ({@code registry.entities().register("Light", new MapLightFactory())}): an entity at the box of the object carrying
 * a {@link PointLight2D} ({@link Light2DComponent}, centered). Properties: {@code Color} (white), {@code Intensity}
 * (1), {@code Texture} (a texture name; none: a radial falloff), {@code Air} (intensity in the air, 0),
 * {@code Enabled} (true), {@code Shadows} (stopped by the occluders of the lighting, false), {@code ShadowDepth}
 * (its depth in the occluders in pixels at zoom 1; absent: the one of the lighting), {@code OccluderLight} (its look in
 * the occluders, the name of an {@link EOccluderLight2D} in small or capital letters; absent: the one of the lighting),
 * {@code ShadowEdge} (the edge of its shadows, the name of an {@link EShadowEdge2D}, the same way), {@code SourceWidth}
 * and {@code SourceHeight} (the size of what gives the light in units, a disc or an oval, {@link
 * PointLight2D#setSource}; only one given: a disc; 0, a point). Its size: the box of a rectangle or an ellipse; for a
 * point, {@code Width} and {@code Height} in units (2 by default). An unknown or invalid property: a WARNING, its
 * default kept.
 */
public final class MapLightFactory implements IEntityFactory {
    private static final Set<String> KNOWN = Set.of("Color", "Intensity", "Texture", "Air", "Enabled", "Shadows",
            "ShadowDepth", "OccluderLight", "ShadowEdge", "Width", "Height", "SourceWidth", "SourceHeight");
    private static final float POINT_SIZE = 2f;

    @Override
    public Entity create(MapObject object, EntitySpawnContext context) {
        MapProperties properties = object.properties();
        for (String name : properties.names()) {
            if (!KNOWN.contains(name))
                warn(object, "unknown property " + name + ", ignored");
        }

        boolean point = object.shape() == EMapObjectShape.POINT || context.width() <= 0f || context.height() <= 0f;
        float width = point ? number(object, "Width", POINT_SIZE, true) : context.width();
        float height = point ? number(object, "Height", POINT_SIZE, true) : context.height();
        PointLight2D light = new PointLight2D(width, height);
        // One of the two alone: a disc
        float sourceWidth = number(object, "SourceWidth", 0f, false);
        float sourceHeight = number(object, "SourceHeight", 0f, false);
        light.setSource(properties.has("SourceWidth") ? sourceWidth : sourceHeight,
                properties.has("SourceHeight") ? sourceHeight : sourceWidth);

        Color4f color = new Color4f(1f, 1f, 1f, 1f);
        if (properties.has("Color")) {
            if (properties.type("Color") != EPropertyType.COLOR || !properties.getColor("Color", color))
                warn(object, "Color is not a color, white kept");
        }
        light.setColor(color);
        light.setIntensity(number(object, "Intensity", 1f, false));
        light.setAirIntensity(number(object, "Air", 0f, false));
        if (properties.has("Texture")) {
            EPropertyType type = properties.type("Texture");
            String texture = type == EPropertyType.STRING || type == EPropertyType.FILE
                    ? properties.getString("Texture", "") : "";
            if (texture.isEmpty())
                warn(object, "Texture is not a texture name, radial falloff kept");
            else
                light.setTexture(texture).setFalloff(0f);
        }
        if (properties.has("Enabled")) {
            if (properties.type("Enabled") == EPropertyType.BOOL)
                light.setEnabled(properties.getBool("Enabled", true));
            else
                warn(object, "Enabled is not a boolean, true kept");
        }
        if (properties.has("Shadows")) {
            if (properties.type("Shadows") == EPropertyType.BOOL)
                light.setShadows(properties.getBool("Shadows", false));
            else
                warn(object, "Shadows is not a boolean, false kept");
        }
        if (properties.has("ShadowDepth")) {
            EPropertyType type = properties.type("ShadowDepth");
            float depth = type == EPropertyType.FLOAT || type == EPropertyType.INT
                    ? properties.getFloat("ShadowDepth", Float.NaN) : Float.NaN;
            if (depth >= 0f && !Float.isInfinite(depth))
                light.setShadowDepth(depth);
            else
                warn(object, "ShadowDepth is not a number of 0 or more, the depth of the lighting kept");
        }
        if (properties.has("OccluderLight")) {
            EOccluderLight2D look = OccluderLight(properties.getString("OccluderLight", ""));
            if (look != null)
                light.setOccluderLight(look);
            else
                warn(object, "OccluderLight is not fade, dark or lit, the look of the lighting kept");
        }
        if (properties.has("ShadowEdge")) {
            EShadowEdge2D edge = ShadowEdge(properties.getString("ShadowEdge", ""));
            if (edge != null)
                light.setShadowEdge(edge);
            else
                warn(object, "ShadowEdge is not hard or smooth, the edge of the lighting kept");
        }

        Entity entity = context.place(new Entity(object.name()));
        entity.add(new Light2DComponent(light));
        return entity;
    }

    // A number of 0 or more (above 0 when positive), its default when absent or invalid (a WARNING)
    private static float number(MapObject object, String name, float defaultValue, boolean positive) {
        MapProperties properties = object.properties();
        if (!properties.has(name))
            return defaultValue;

        EPropertyType type = properties.type(name);
        float value = type == EPropertyType.FLOAT || type == EPropertyType.INT
                ? properties.getFloat(name, Float.NaN) : Float.NaN;
        boolean valid = positive ? value > 0f : value >= 0f;
        if (!valid || Float.isInfinite(value)) {
            warn(object, name + " is not a number " + (positive ? "above 0" : "of 0 or more") + ", " + defaultValue
                    + " kept");
            return defaultValue;
        }
        return value;
    }

    // Null for an unknown name
    private static EOccluderLight2D OccluderLight(String name) {
        for (EOccluderLight2D look : EOccluderLight2D.values()) {
            if (look.name().equalsIgnoreCase(name))
                return look;
        }
        return null;
    }

    // Null for an unknown name
    private static EShadowEdge2D ShadowEdge(String name) {
        for (EShadowEdge2D edge : EShadowEdge2D.values()) {
            if (edge.name().equalsIgnoreCase(name))
                return edge;
        }
        return null;
    }

    private static void warn(MapObject object, String message) {
        Logger.Warn(Logger.CATEGORY_ENTITIES, "Light object " + object.id()
                + (object.name().isEmpty() ? "" : " (" + object.name() + ")") + ": " + message);
    }
}
