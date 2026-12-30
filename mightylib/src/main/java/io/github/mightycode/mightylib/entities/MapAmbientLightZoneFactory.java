package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.resources.map.EMapObjectShape;
import io.github.mightycode.mightylib.resources.map.EPropertyType;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.math.color.Color4f;

import java.util.Set;

/**
 * Makes the objects of a map where the ambient light changes, registered by the game under the class name of its choice
 * ({@code registry.entities().register("Darkness", new MapAmbientLightZoneFactory())}): an entity at the box of the
 * object carrying an {@link AmbientLightZone2DComponent}. A rectangle is the zone, turned as in the editor; the box of
 * another shape is used (a WARNING), and a point makes no zone (a WARNING). Properties: {@code Color} (its ambient
 * light, black) or {@code Level} (the same as a gray, 0 to 1 in sRGB), {@code Order} (the largest wins where zones
 * overlap, 0), {@code EdgeFade} (how wide its four edges fade inward, in units, 0: sharp), {@code EdgeFadeLeft},
 * {@code EdgeFadeTop}, {@code EdgeFadeRight} and {@code EdgeFadeBottom} (one edge, instead of {@code EdgeFade}),
 * {@code Enabled} (true). An unknown or invalid property: a WARNING, its default kept.
 */
public final class MapAmbientLightZoneFactory implements IEntityFactory {
    private static final Set<String> KNOWN = Set.of("Color", "Level", "Order", "EdgeFade", "EdgeFadeLeft",
            "EdgeFadeTop", "EdgeFadeRight", "EdgeFadeBottom", "Enabled");

    @Override
    public Entity create(MapObject object, EntitySpawnContext context) {
        MapProperties properties = object.properties();
        for (String name : properties.names()) {
            if (!KNOWN.contains(name))
                warn(object, "unknown property " + name + ", ignored");
        }

        Entity entity = context.place(new Entity(object.name()));
        if (object.shape() == EMapObjectShape.POINT) {
            warn(object, "a point has no size, no zone");
            return entity;
        }
        if (object.shape() != EMapObjectShape.RECTANGLE)
            warn(object, "not a rectangle (" + object.shape() + "), its box is used");

        AmbientLightZone2DComponent zone = new AmbientLightZone2DComponent();
        if (object.rotation() != 0) {
            float[] offset = new float[2];
            MapObjectPoints.turnedOffset(object, context, offset);
            zone.setOffset(offset[0], offset[1]).setRotation((float) Math.toRadians(object.rotation()));
        }
        readColor(object, zone);
        if (properties.has("Order")) {
            if (properties.type("Order") == EPropertyType.INT)
                zone.setOrder(properties.getInt("Order", 0));
            else
                warn(object, "Order is not an integer, 0 kept");
        }
        float fade = fade(object, "EdgeFade", 0f);
        zone.setEdgeFade(fade(object, "EdgeFadeLeft", fade), fade(object, "EdgeFadeTop", fade),
                fade(object, "EdgeFadeRight", fade), fade(object, "EdgeFadeBottom", fade));
        if (properties.has("Enabled")) {
            if (properties.type("Enabled") == EPropertyType.BOOL)
                zone.setEnabled(properties.getBool("Enabled", true));
            else
                warn(object, "Enabled is not a boolean, true kept");
        }
        entity.add(zone);
        return entity;
    }

    // Color, or the gray of Level
    private static void readColor(MapObject object, AmbientLightZone2DComponent zone) {
        MapProperties properties = object.properties();
        if (properties.has("Color")) {
            Color4f color = new Color4f(0f, 0f, 0f, 1f);
            if (properties.type("Color") == EPropertyType.COLOR && properties.getColor("Color", color))
                zone.setColor(color);
            else
                warn(object, "Color is not a color, black kept");
            if (properties.has("Level"))
                warn(object, "Color and Level, Color kept");
        } else if (properties.has("Level")) {
            float level = number(properties, "Level");
            if (level >= 0f && level <= 1f)
                zone.setColor(new Color4f(level, level, level, 1f));
            else
                warn(object, "Level is not a number from 0 to 1, black kept");
        }
    }

    // A width of 0 or more, its default when absent or invalid (a WARNING)
    private static float fade(MapObject object, String name, float defaultValue) {
        if (!object.properties().has(name))
            return defaultValue;

        float value = number(object.properties(), name);
        if (value >= 0f && !Float.isInfinite(value))
            return value;
        warn(object, name + " is not a number of 0 or more, " + defaultValue + " kept");
        return defaultValue;
    }

    // NaN for another type
    private static float number(MapProperties properties, String name) {
        EPropertyType type = properties.type(name);
        return type == EPropertyType.FLOAT || type == EPropertyType.INT ? properties.getFloat(name, Float.NaN)
                : Float.NaN;
    }

    private static void warn(MapObject object, String message) {
        Logger.Warn(Logger.CATEGORY_ENTITIES, "Ambient light object " + object.id()
                + (object.name().isEmpty() ? "" : " (" + object.name() + ")") + ": " + message);
    }
}
