package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.physics.route.ERouteMode;
import io.github.mightycode.mightylib.physics.route.ERouteShape;
import io.github.mightycode.mightylib.physics.route.Route;
import io.github.mightycode.mightylib.resources.map.EMapObjectShape;
import io.github.mightycode.mightylib.resources.map.EPropertyType;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.map.MapPropertyList;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.utils.Logger;

import java.util.Locale;

/**
 * Reads the routes of the objects of a map, in units of the world (pixels of the map over its pixels per unit, plus
 * the offset of the group, turned by the rotation of each object as in Tiled). A property of an object gives its route
 * in one of two ways: a list of objects (points in practice: the order of the list is the route; each one may carry
 * {@code Wait} and {@code Speed}, its pause in seconds and its speed up to the next point), or an object that is a
 * polyline (an open route) or a polygon (a closed one). The objects pointed at need not be entities.
 * <p>
 * The other properties of the object set the route: {@code <prefix>Shape} ({@code linear}, {@code smooth}) read with
 * it, then by {@link #configure} {@code <prefix>Speed}, {@code Duration}, {@code Wait}, {@code Mode} ({@code pingpong},
 * {@code loop}, {@code once}), {@code Acceleration}, {@code Start} (the start point, from 1) and {@code AutoStart}. A
 * missing object, a list of less than two points or a value not valid is reported (WARNING with the object and the
 * map) and left out.
 */
public final class MapRoutes {
    /** The property of the route and the prefix of its settings when the game names none: {@code Route}. */
    public static final String DEFAULT_PROPERTY = "Route";
    /** The property of an object of a list for its pause, in seconds. */
    public static final String POINT_WAIT = "Wait";
    /** The property of an object of a list for its speed up to the next point, in units per second. */
    public static final String POINT_SPEED = "Speed";

    private MapRoutes() {
    }

    /**
     * The route of the property of the map object of the entity, {@code null} for an entity without object or an
     * object without the property (or a route not valid, reported).
     */
    public static Route read(Entity entity, String property) {
        MapObject object = entity.mapObject();
        EntityGroup group = entity.group();
        if (object == null || group == null)
            return null;
        return read(group.map(), object, property, group.offsetX(), group.offsetY());
    }

    /**
     * The route of the property of the object being spawned, {@code null} for none (see
     * {@link #read(Entity, String)}).
     */
    public static Route read(EntitySpawnContext context, String property) {
        EntityGroup group = context.group();
        return read(group.map(), context.object(), property, group.offsetX(), group.offsetY());
    }

    /**
     * The route of the property of an object of the map, its points moved by the offset (units), {@code null} for an
     * object without the property (or a route not valid, reported).
     */
    public static Route read(TileMap map, MapObject object, String property, float offsetX, float offsetY) {
        MapProperties properties = object.properties();
        if (!properties.has(property))
            return null;
        float ppu = map.pixelsPerUnit();
        ERouteShape shape = readShape(properties.getString(property + "Shape", "linear"), map, object, property);
        Route.Builder builder = Route.builder().shape(shape);
        float[] point = new float[2];
        EPropertyType type = properties.type(property);
        if (type == EPropertyType.LIST) {
            MapPropertyList list = properties.getList(property);
            int count = 0;
            for (int i = 0; i < list.size(); ++i) {
                MapObject target = list.type(i) == EPropertyType.OBJECT ? map.object(list.getInt(i, 0)) : null;
                if (target == null) {
                    warn(map, object, "the element " + (i + 1) + " of " + property + " is not an object of the map");
                    continue;
                }
                MapObjectPoints.anchor(target, ppu, offsetX, offsetY, point);
                builder.point(point[0], point[1], pointValue(map, target, POINT_WAIT, 0),
                        pointValue(map, target, POINT_SPEED, Float.MIN_VALUE));
                ++count;
            }
            if (count < 2) {
                warn(map, object, property + " holds " + count + " point(s), a route needs two");
                return null;
            }
            return builder.build();
        }
        if (type != EPropertyType.OBJECT) {
            warn(map, object, property + " is neither a list of objects nor an object");
            return null;
        }
        MapObject target = map.object(properties.getObject(property, 0));
        if (target == null) {
            warn(map, object, property + " points at no object of the map");
            return null;
        }
        if (target.shape() != EMapObjectShape.POLYLINE && target.shape() != EMapObjectShape.POLYGON) {
            warn(map, object, property + " points at " + target + ", neither a polyline nor a polygon");
            return null;
        }
        if (target.pointCount() < 2) {
            warn(map, object, property + " points at " + target + ", of less than two points");
            return null;
        }
        for (int i = 0; i < target.pointCount(); ++i) {
            MapObjectPoints.point(target, i, ppu, offsetX, offsetY, point);
            builder.point(point[0], point[1]);
        }
        return builder.closed(target.shape() == EMapObjectShape.POLYGON).build();
    }

    /**
     * Applies the settings of the map object of the entity to the component: {@code <prefix>Speed}, {@code Duration},
     * {@code Wait}, {@code Mode}, {@code Acceleration}, {@code Start}, {@code AutoStart}, over what the code or the
     * script set. Does nothing for an entity without object.
     */
    public static void configure(RouteComponent component, Entity entity, String prefix) {
        MapObject object = entity.mapObject();
        EntityGroup group = entity.group();
        if (object == null || group == null)
            return;
        configure(component, object.properties(), prefix, group.map().getDataName() + ", object " + describe(object));
    }

    /**
     * Applies the settings of these properties to the component (see
     * {@link #configure(RouteComponent, Entity, String)}).
     */
    public static void configure(RouteComponent component, MapProperties properties, String prefix) {
        configure(component, properties, prefix, "properties");
    }

    private static void configure(RouteComponent component, MapProperties properties, String prefix, String where) {
        float speed = number(properties, prefix + "Speed", where, false);
        if (!Float.isNaN(speed))
            component.setSpeed(speed);
        float duration = number(properties, prefix + "Duration", where, true);
        if (!Float.isNaN(duration)) {
            if (!Float.isNaN(speed))
                Logger.Warn(Logger.CATEGORY_ENTITIES, where + ": " + prefix + "Speed and " + prefix
                        + "Duration both given, the duration gives the speed");
            component.setDuration(duration);
        }
        float wait = number(properties, prefix + "Wait", where, false);
        if (!Float.isNaN(wait))
            component.setWait(wait);
        float acceleration = number(properties, prefix + "Acceleration", where, false);
        if (!Float.isNaN(acceleration))
            component.setAcceleration(acceleration);
        String modeName = prefix + "Mode";
        if (properties.has(modeName)) {
            ERouteMode mode = modeOf(properties.getString(modeName, ""));
            if (mode == null)
                Logger.Warn(Logger.CATEGORY_ENTITIES, where + ": " + modeName + " is pingpong, loop or once, not "
                        + properties.getString(modeName, properties.type(modeName).name()));
            else
                component.setMode(mode);
        }
        String startName = prefix + "Start";
        if (properties.has(startName)) {
            int start = properties.type(startName) == EPropertyType.INT ? properties.getInt(startName, 0) : 0;
            if (start < 1 || start > component.route().pointCount())
                Logger.Warn(Logger.CATEGORY_ENTITIES, where + ": " + startName + " is a point from 1 to "
                        + component.route().pointCount());
            else
                component.setStartPoint(start - 1);
        }
        String autoStartName = prefix + "AutoStart";
        if (properties.has(autoStartName)) {
            if (properties.type(autoStartName) == EPropertyType.BOOL)
                component.setAutoStart(properties.getBool(autoStartName, true));
            else
                Logger.Warn(Logger.CATEGORY_ENTITIES, where + ": " + autoStartName + " is a bool");
        }
    }

    /** The mode of a name: {@code pingpong} (or {@code ping_pong}), {@code loop}, {@code once}, any case; else null. */
    public static ERouteMode modeOf(String name) {
        switch (name.toLowerCase(Locale.ROOT)) {
            case "pingpong":
            case "ping_pong":
                return ERouteMode.PING_PONG;
            case "loop":
                return ERouteMode.LOOP;
            case "once":
                return ERouteMode.ONCE;
            default:
                return null;
        }
    }

    /** The shape of a name: {@code linear} or {@code smooth}, any case; else null. */
    public static ERouteShape shapeOf(String name) {
        switch (name.toLowerCase(Locale.ROOT)) {
            case "linear":
                return ERouteShape.LINEAR;
            case "smooth":
                return ERouteShape.SMOOTH;
            default:
                return null;
        }
    }

    private static ERouteShape readShape(String name, TileMap map, MapObject object, String property) {
        ERouteShape shape = shapeOf(name);
        if (shape != null)
            return shape;
        warn(map, object, property + "Shape is linear or smooth, not " + name);
        return ERouteShape.LINEAR;
    }

    // A number of the properties from the minimum (above 0 if strictly), NaN when absent or not valid (reported)
    private static float number(MapProperties properties, String name, String where, boolean strictlyPositive) {
        if (!properties.has(name))
            return Float.NaN;
        EPropertyType type = properties.type(name);
        float value = type == EPropertyType.FLOAT || type == EPropertyType.INT ? properties.getFloat(name, Float.NaN)
                : Float.NaN;
        boolean valid = Float.isFinite(value) && (strictlyPositive ? value > 0 : value >= 0);
        if (!valid) {
            Logger.Warn(Logger.CATEGORY_ENTITIES, where + ": " + name + " is a number from 0"
                    + (strictlyPositive ? " (not 0)" : "") + ", not "
                    + properties.getString(name, String.valueOf(value)));
            return Float.NaN;
        }
        return value;
    }

    // The pause or the speed of an object of a list, NaN when it has none or one not valid (reported); at least min
    private static float pointValue(TileMap map, MapObject object, String name, float min) {
        MapProperties properties = object.properties();
        if (!properties.has(name))
            return Float.NaN;
        EPropertyType type = properties.type(name);
        float value = type == EPropertyType.FLOAT || type == EPropertyType.INT ? properties.getFloat(name, Float.NaN)
                : Float.NaN;
        if (!Float.isFinite(value) || value < min) {
            warn(map, object, name + " is a number " + (min > 0 ? "above 0" : "from 0") + ", not "
                    + properties.getString(name, String.valueOf(value)));
            return Float.NaN;
        }
        return value;
    }

    private static void warn(TileMap map, MapObject object, String message) {
        Logger.Warn(Logger.CATEGORY_ENTITIES, map.getDataName() + ", object " + describe(object) + ": " + message);
    }

    // The id and the name of an object, for the messages
    static String describe(MapObject object) {
        return object.id() + (object.name().isEmpty() ? "" : " (" + object.name() + ")");
    }
}
