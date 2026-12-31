package io.github.mightycode.mightylib.entities.internal;

import io.github.mightycode.mightylib.entities.DeclaredFields;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityComponent;
import io.github.mightycode.mightylib.entities.IDeclaredState;
import io.github.mightycode.mightylib.entities.MapRoutes;
import io.github.mightycode.mightylib.entities.RouteComponent;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.physics.route.ERouteMode;
import io.github.mightycode.mightylib.physics.route.ERouteShape;
import io.github.mightycode.mightylib.physics.route.Route;
import io.github.mightycode.mightylib.physics.route.RouteFollower;
import io.github.mightycode.mightylib.scripting.EScriptFieldType;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.scripting.ScriptFields;

/**
 * The route a script declares for its entities ({@code components = { route = { speed = 3 } }}): a
 * {@link RouteComponent} on the route of the object of the map ({@code from}, the property {@code Route} by default)
 * or on points given by the script, the properties of the object of the map over the values of the script; the
 * callback {@code onRoutePoint(i)} of the script at each point reached.
 */
public final class RouteDeclaration {
    /** The callback of the script at each point reached, its index from 1. */
    public static final String CALLBACK = "onRoutePoint";

    /** The fields of the declarable {@code route}. */
    public static final ScriptFields FIELDS = ScriptFields.of("The entity follows a route of the map or of the "
                    + "script, by its kinematic body or by itself: self.route, the callback onRoutePoint(i)")
            .field("from", EScriptFieldType.STRING, "The property of the object of the map that gives the route "
                    + "(a list of objects, or a polyline or a polygon); Route by default (not with points)")
            .field("points", EScriptFieldType.NUMBERS, "{x0, y0, x1, y1, ...}: a route given by the script, from "
                    + "the place of the anchor of the entity when it is made, units (not with from)")
            .field("shape", EScriptFieldType.STRING, "linear (default) or smooth, for points")
            .field("closed", EScriptFieldType.BOOLEAN, "The route of points goes back to its first point, false by "
                    + "default")
            .field("speed", EScriptFieldType.NUMBER, "Units per second, 1 by default")
            .field("duration", EScriptFieldType.NUMBER, "Seconds of a whole way, pauses not counted: gives the "
                    + "speed (not with speed)")
            .field("wait", EScriptFieldType.NUMBER, "The pause at each point, seconds, 0 by default")
            .field("mode", EScriptFieldType.STRING, "pingpong (the default of an open route), loop (of a closed "
                    + "one) or once")
            .field("acceleration", EScriptFieldType.NUMBER, "Units per second squared at the stops, 0 (full speed "
                    + "at once) by default")
            .field("anchor", EScriptFieldType.NUMBERS, "{fx, fy}: the point of the entity on the route, a fraction "
                    + "of its box; {0.5, 0.5} (its center) by default, {0.5, 0} the middle of its top")
            .field("start", EScriptFieldType.INTEGER, "The start point, from 1; 1 by default")
            .field("autoStart", EScriptFieldType.BOOLEAN, "Starts when the entity enters its world, true by "
                    + "default")
            .field("prefix", EScriptFieldType.STRING, "The prefix of the properties of the object of the map that "
                    + "set the route over the script (<prefix>Speed, Duration, Wait, Mode, Acceleration, Start, "
                    + "AutoStart); the value of from by default");

    private RouteDeclaration() {}

    /**
     * The reader of the declarable: the component, its values checked, the properties of the object of the map over
     * them. Main thread.
     * @throws ScriptException for a value refused: at the line of the components of the script
     */
    public static EntityComponent Make(Entity entity, DeclaredFields fields) {
        if (fields.has("from") && fields.has("points"))
            throw new ScriptException("from or points: not both");
        if (fields.has("speed") && fields.has("duration"))
            throw new ScriptException("speed or duration: not both");
        double[] anchor = fields.numbers("anchor");
        if (anchor != null && (anchor.length != 2 || !Finite(anchor[0]) || !Finite(anchor[1])))
            throw new ScriptException("anchor: 2 finite numbers {fx, fy}");
        float anchorX = anchor == null ? 0.5f : (float) anchor[0];
        float anchorY = anchor == null ? 0.5f : (float) anchor[1];

        String from = fields.string("from", MapRoutes.DEFAULT_PROPERTY);
        Route route = fields.has("points") ? pointsOf(entity, fields, anchorX, anchorY) : MapRoutes.read(entity, from);
        if (route == null)
            throw new ScriptException(entity.mapObject() == null
                    ? "no route: the entity has no object of a map (give points)"
                    : "no route: the object has no valid property " + from + " (give points)");

        RouteComponent component = new RouteComponent(route).setAnchor(anchorX, anchorY);
        try {
            if (fields.has("speed"))
                component.setSpeed((float) fields.number("speed", 1));
            if (fields.has("duration"))
                component.setDuration((float) fields.number("duration", 1));
            component.setWait((float) fields.number("wait", 0));
            component.setAcceleration((float) fields.number("acceleration", 0));
        } catch (IllegalArgumentException e) {
            throw new ScriptException(e.getMessage());
        }
        if (fields.has("mode")) {
            ERouteMode mode = MapRoutes.modeOf(fields.string("mode", ""));
            if (mode == null)
                throw new ScriptException("mode: pingpong, loop or once, not " + fields.string("mode", ""));
            component.setMode(mode);
        }
        long start = fields.integer("start", 1);
        if (start < 1 || start > route.pointCount())
            throw new ScriptException("start: a point from 1 to " + route.pointCount() + ", not " + start);
        component.setStartPoint((int) start - 1);
        component.setAutoStart(fields.bool("autoStart", true));

        // The object of the map over the script
        MapRoutes.configure(component, entity, fields.string("prefix", from));
        component.setListener(RouteDeclaration::reached);
        return component;
    }

    // The route of the points of the script, from the place of the anchor of the entity
    private static Route pointsOf(Entity entity, DeclaredFields fields, float anchorX, float anchorY) {
        double[] points = fields.numbers("points");
        if (points.length < 2 || points.length % 2 != 0)
            throw new ScriptException("points: pairs of numbers {x0, y0, x1, y1, ...}, got " + points.length);
        ERouteShape shape = MapRoutes.shapeOf(fields.string("shape", "linear"));
        if (shape == null)
            throw new ScriptException("shape: linear or smooth, not " + fields.string("shape", ""));
        float originX = entity.x() + anchorX * entity.width();
        float originY = entity.y() + anchorY * entity.height();
        Route.Builder builder = Route.builder().shape(shape).closed(fields.bool("closed", false));
        try {
            for (int i = 0; i < points.length; i += 2)
                builder.point(originX + (float) points[i], originY + (float) points[i + 1]);
        } catch (IllegalArgumentException e) {
            throw new ScriptException("points: " + e.getMessage());
        }
        return builder.build();
    }

    // Where the entity is on its route, and what the script changed of its course
    static IDeclaredState Keep(RouteComponent previous, DeclaredFields before) {
        // Before the entity is awake, the route has not started: the new one starts with it
        boolean awoken = EntitiesAccess.componentStates().isAwoken(previous);
        return (component, fields) -> {
            RouteComponent next = (RouteComponent) component;
            RouteFollower from = previous.follower();
            if (fields.isSame(before, "speed", "duration")) {
                if (Float.isNaN(from.duration()))
                    next.setSpeed(from.speed());
                else
                    next.setDuration(from.duration());
            }
            if (fields.isSame(before, "wait"))
                next.setWait(from.waitTime());
            // Its default depends on the route, closed or not
            if (fields.isSame(before, "mode", "closed", "from"))
                next.setMode(from.mode());
            // Points declared by the script start where the entity is: once it moved, another route, from its start
            if (awoken && fields.isSame(before, "start") && IsSame(previous.route(), next.route()))
                next.restore(fields.isSame(before, "autoStart") ? previous.isRunning() : next.isRunning(),
                        previous.direction(), previous.progress(), previous.waitLeft());
        };
    }

    private static boolean IsSame(Route route, Route other) {
        if (route.shape() != other.shape() || route.isClosed() != other.isClosed()
                || route.pointCount() != other.pointCount())
            return false;
        for (int i = 0; i < route.pointCount(); ++i) {
            if (route.pointX(i) != other.pointX(i) || route.pointY(i) != other.pointY(i))
                return false;
        }
        return true;
    }

    // The callback of the script of the entity, the point from 1
    private static void reached(Entity entity, int point) {
        ScriptComponent script = entity.component(ScriptComponent.class);
        if (script == null)
            return;
        IScriptCall call = script.call(CALLBACK);
        if (call != null)
            call.arg((long) point + 1).invoke();
    }

    private static boolean Finite(double value) {
        return !Double.isNaN(value) && !Double.isInfinite(value);
    }
}
