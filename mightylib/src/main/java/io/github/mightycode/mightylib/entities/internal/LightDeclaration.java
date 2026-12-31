package io.github.mightycode.mightylib.entities.internal;

import io.github.mightycode.mightylib.entities.DeclaredFields;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityComponent;
import io.github.mightycode.mightylib.entities.IDeclaredState;
import io.github.mightycode.mightylib.entities.Light2DComponent;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.EOccluderLight2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.EShadowEdge2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Light2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.PointLight2D;
import io.github.mightycode.mightylib.registry.ScriptingSection;
import io.github.mightycode.mightylib.resources.animation.Animator;
import io.github.mightycode.mightylib.scripting.EScriptFieldType;
import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.IHostCall;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.scripting.ScriptFields;
import io.github.mightycode.mightylib.scripting.ScriptSignature;

import java.util.Locale;

import static io.github.mightycode.mightylib.entities.internal.ScriptChecks.Check;

/**
 * The light a script declares for its entities ({@code components = { light = { radius = 3, color = "#ffcc88" } }}):
 * a {@link Light2DComponent} carrying a {@link PointLight2D} in the 2D lighting of its world, its pattern a texture or
 * a clip of a set of animations; its methods on {@code self.light}. The angles of the scripts are in degrees.
 */
public final class LightDeclaration {
    /** The fields of the declarable {@code light}. */
    public static final ScriptFields FIELDS = ScriptFields.of("A point light carried by the entity in the 2D "
                    + "lighting of the world (a lamp, a torch): self.light")
            .field("radius", EScriptFieldType.NUMBER, "A circle of this radius, units (more than 0); radius or size "
                    + "is required, not both")
            .field("size", EScriptFieldType.NUMBERS, "{width, height}: the rectangle it brightens, units (more than "
                    + "0), not with radius")
            .field("offset", EScriptFieldType.NUMBERS, "{x, y}: its center at the top left corner of the entity "
                    + "plus this offset, units; the middle of the entity by default")
            .field("color", EScriptFieldType.STRING, "\"#rrggbb\" in sRGB, white by default")
            .field("intensity", EScriptFieldType.NUMBER, "What its color is multiplied by (0 or more), 1 by default")
            .field("air", EScriptFieldType.NUMBER, "Its intensity in the air of the lighting (0 or more), 0 by "
                    + "default")
            .field("enabled", EScriptFieldType.BOOLEAN, "Lit from the start, true by default")
            .field("shadows", EScriptFieldType.BOOLEAN, "Stopped by the occluders, false by default")
            .field("shadowDepth", EScriptFieldType.NUMBER, "How deep its light goes into an occluder, pixels at "
                    + "zoom 1 (0 or more); that of the lighting by default")
            .field("occluderLight", EScriptFieldType.STRING, "Its look in the occluders: \"fade\" (from the lit "
                    + "face to the shadow depth), \"dark\" (nothing enters) or \"lit\" (the first one met is lit "
                    + "whole); that of the lighting by default")
            .field("shadowEdge", EScriptFieldType.STRING, "The edge of its shadows: \"hard\" (each pixel lit or not) "
                    + "or \"smooth\" (anti-aliased); that of the lighting by default")
            .field("falloff", EScriptFieldType.NUMBER, "How it fades from its center to its edge: "
                    + "(1 - distance)^falloff (0 or more, 0: none); 2 by default, 0 with a texture or a set (the "
                    + "pattern alone, as a light of Tiled)")
            .field("source", EScriptFieldType.NUMBERS, "{width, height}: the size of what gives the light, units (0 or "
                    + "more), a disc or an oval with round ends, full over all of it, faded from its edge, its shadows "
                    + "soft; a point by default")
            .field("rotation", EScriptFieldType.NUMBER, "Its turn around its center, degrees; 0 by default")
            .field("texture", EScriptFieldType.STRING, "The texture of its pattern, multiplied by its color (not "
                    + "with set)")
            .field("set", EScriptFieldType.STRING, "A set of animations whose frames are its pattern (a flame), "
                    + "played at the time of the world")
            .field("clip", EScriptFieldType.STRING, "The clip of the set played at first: the first of the set by "
                    + "default")
            .field("speed", EScriptFieldType.NUMBER, "Multiplies the time of every clip of the set, negative: "
                    + "backwards; 1 by default");

    private LightDeclaration() {}

    /**
     * The reader of the declarable: the component, its values checked, its set read in the resources the scripts of
     * the world of the entity are read in. Main thread.
     * @throws ScriptException for a value refused, a set or a clip unknown: at the line of the components of the script
     */
    public static EntityComponent Make(Entity entity, DeclaredFields fields) {
        boolean circle = fields.has("radius");
        boolean sized = fields.has("size");
        if (circle && sized)
            throw new ScriptException("radius or size: not both");
        if (!circle && !sized)
            throw new ScriptException("radius or size: one of them is required");
        if (fields.has("texture") && fields.has("set"))
            throw new ScriptException("texture or set: not both");
        if (!fields.has("set") && (fields.has("clip") || fields.has("speed")))
            throw new ScriptException((fields.has("clip") ? "clip" : "speed") + ": for a light with a set");

        PointLight2D light = new PointLight2D();
        Light2DComponent component = new Light2DComponent(light);
        if (circle) {
            SetRadius(light, fields.number("radius", 1), "radius");
        } else {
            double[] size = fields.numbers("size");
            if (size.length != 2)
                throw new ScriptException("size: 2 numbers {width, height}, got " + size.length);
            SetSize(light, size[0], size[1], "size");
        }
        double[] offset = fields.numbers("offset");
        if (offset != null) {
            if (offset.length != 2)
                throw new ScriptException("offset: 2 numbers {x, y}, got " + offset.length);
            SetOffset(component, offset[0], offset[1], "offset");
        }
        if (fields.has("color"))
            light.setColor(ScriptColors.Color(fields.string("color", null), "color"));
        Check(() -> light.setIntensity((float) fields.number("intensity", 1)), "intensity");
        Check(() -> light.setAirIntensity((float) fields.number("air", 0)), "air");
        light.setEnabled(fields.bool("enabled", true));
        light.setShadows(fields.bool("shadows", false));
        if (fields.has("shadowDepth"))
            SetShadowDepth(light, fields.number("shadowDepth", 0), "shadowDepth");
        if (fields.has("occluderLight"))
            light.setOccluderLight(Look(fields.string("occluderLight", null), "occluderLight"));
        if (fields.has("shadowEdge"))
            light.setShadowEdge(Edge(fields.string("shadowEdge", null), "shadowEdge"));
        boolean patterned = fields.has("texture") || fields.has("set");
        Check(() -> light.setFalloff((float) fields.number("falloff", patterned ? 0 : 2)), "falloff");
        double[] source = fields.numbers("source");
        if (source != null) {
            if (source.length != 2)
                throw new ScriptException("source: 2 numbers {width, height}, got " + source.length);
            SetSource(light, source[0], source[1], "source");
        }
        SetRotation(light, fields.number("rotation", 0), "rotation");
        if (fields.has("texture"))
            light.setTexture(TextureName(fields.string("texture", null), "texture"));
        if (fields.has("set"))
            component.setPattern(Pattern(entity, fields));
        return component;
    }

    // What the script did with the light, except the values its new version declares anew
    private static IDeclaredState Keep(Light2DComponent previous, DeclaredFields before) {
        PointLight2D from = (PointLight2D) previous.light();
        ClipState clip = previous.pattern() == null ? null : new ClipState(previous.pattern());
        return (component, fields) -> {
            Light2DComponent next = (Light2DComponent) component;
            PointLight2D light = (PointLight2D) next.light();
            if (fields.isSame(before, "radius", "size"))
                light.setSize(from.getWidth(), from.getHeight());
            if (fields.isSame(before, "offset") && !previous.isCenteredOnEntity())
                next.setOffset(previous.offsetX(), previous.offsetY());
            else if (fields.isSame(before, "offset"))
                next.centerOnEntity();
            if (fields.isSame(before, "color"))
                light.setColor(from.getColor());
            if (fields.isSame(before, "intensity"))
                light.setIntensity(from.getIntensity());
            if (fields.isSame(before, "air"))
                light.setAirIntensity(from.getAirIntensity());
            if (fields.isSame(before, "enabled"))
                light.setEnabled(from.isEnabled());
            if (fields.isSame(before, "shadows"))
                light.setShadows(from.castsShadows());
            if (fields.isSame(before, "shadowDepth"))
                light.setShadowDepth(from.getShadowDepth());
            if (fields.isSame(before, "occluderLight"))
                light.setOccluderLight(from.getOccluderLight());
            if (fields.isSame(before, "shadowEdge"))
                light.setShadowEdge(from.getShadowEdge());
            // Its default depends on the pattern
            if (fields.isSame(before, "falloff", "texture", "set"))
                light.setFalloff(from.getFalloff());
            if (fields.isSame(before, "source"))
                light.setSource(from.getSourceWidth(), from.getSourceHeight());
            if (fields.isSame(before, "rotation"))
                light.setRotation(from.getRotation());
            if (clip != null && next.pattern() != null)
                clip.restore(next.pattern(), before, fields);
            else if (clip == null && fields.isSame(before, "texture", "set"))
                light.setTexture(from.getTexture());
        };
    }

    // The animator of the set and clip declared, at its speed
    private static Animator Pattern(Entity entity, DeclaredFields fields) {
        String set = fields.string("set", null);
        if (set.isEmpty())
            throw new ScriptException("set: the name of a set of animations is required");
        String clip = fields.string("clip", null);
        if (clip != null && clip.isEmpty())
            throw new ScriptException("clip: an empty name");
        double speed = fields.number("speed", 1);
        if (!FiniteFloat(speed))
            throw new ScriptException("speed: a finite number, got " + speed);
        return AnimationDeclaration.DeclaredAnimator(entity, set, clip, (float) speed);
    }

    /** The methods of {@code self.light}, with the refusals of the declaration. */
    static void Register(ScriptingSection scripting) {
        scripting.component(Light2DComponent.class, "light")
                .function("setEnabled", ScriptSignature.of("Lights or turns off the light")
                                .argument("enabled", EScriptType.BOOLEAN),
                        (light, call) -> light.light().setEnabled(call.bool(0)))
                .function("isEnabled", ScriptSignature.of("The light is lit").returns("enabled",
                                EScriptType.BOOLEAN),
                        (light, call) -> call.result(light.light().isEnabled()))
                .function("setColor", ScriptSignature.of("Its color, \"#rrggbb\" in sRGB")
                                .argument("color", EScriptType.STRING),
                        (light, call) -> light.light().setColor(ScriptColors.Color(call.string(0), "light:setColor")))
                .function("color", ScriptSignature.of("Its color, \"#rrggbb\" in sRGB")
                                .returns("color", EScriptType.STRING),
                        (light, call) -> call.result(ScriptColors.Hex(light.light().getColor())))
                .function("setIntensity", ScriptSignature.of("What its color is multiplied by (0 or more)")
                                .argument("intensity", EScriptType.NUMBER),
                        (light, call) -> Check(() -> light.light().setIntensity((float) call.number(0)),
                                "light:setIntensity"))
                .function("intensity", ScriptSignature.of("What its color is multiplied by")
                                .returns("intensity", EScriptType.NUMBER),
                        (light, call) -> call.result(light.light().getIntensity()))
                .function("setAir", ScriptSignature.of("Its intensity in the air of the lighting (0 or more)")
                                .argument("intensity", EScriptType.NUMBER),
                        (light, call) -> Check(() -> light.light().setAirIntensity((float) call.number(0)),
                                "light:setAir"))
                .function("air", ScriptSignature.of("Its intensity in the air of the lighting")
                                .returns("intensity", EScriptType.NUMBER),
                        (light, call) -> call.result(light.light().getAirIntensity()))
                .function("setRadius", ScriptSignature.of("A circle of this radius, units (more than 0)")
                                .argument("radius", EScriptType.NUMBER),
                        (light, call) -> SetRadius(Point(light, "setRadius"), call.number(0), "light:setRadius"))
                .function("setSize", ScriptSignature.of("The rectangle it brightens, units (more than 0)")
                                .argument("width", EScriptType.NUMBER).argument("height", EScriptType.NUMBER),
                        (light, call) -> SetSize(Point(light, "setSize"), call.number(0), call.number(1),
                                "light:setSize"))
                .function("width", ScriptSignature.of("The width of the rectangle it brightens, units")
                                .returns("width", EScriptType.NUMBER),
                        (light, call) -> call.result(Point(light, "width").getWidth()))
                .function("height", ScriptSignature.of("The height of the rectangle it brightens, units")
                                .returns("height", EScriptType.NUMBER),
                        (light, call) -> call.result(Point(light, "height").getHeight()))
                .function("setOffset", ScriptSignature.of("Its center at the top left corner of the entity plus "
                                + "this offset, units").argument("x", EScriptType.NUMBER)
                                .argument("y", EScriptType.NUMBER),
                        (light, call) -> SetOffset(light, call.number(0), call.number(1), "light:setOffset"))
                .function("centerOnEntity", ScriptSignature.of("Its center at the middle of the entity again"),
                        (light, call) -> light.centerOnEntity())
                .function("offset", ScriptSignature.of("Its center from the top left corner of the entity, units "
                                + "(the middle of the entity when centered)").returns("x", EScriptType.NUMBER)
                                .returns("y", EScriptType.NUMBER),
                        LightDeclaration::Offset)
                .function("setRotation", ScriptSignature.of("Its turn around its center, degrees")
                                .argument("degrees", EScriptType.NUMBER),
                        (light, call) -> SetRotation(Point(light, "setRotation"), call.number(0),
                                "light:setRotation"))
                .function("rotation", ScriptSignature.of("Its turn around its center, degrees")
                                .returns("degrees", EScriptType.NUMBER),
                        (light, call) -> call.result(
                                (float) Math.toDegrees(Point(light, "rotation").getRotation())))
                .function("setFalloff", ScriptSignature.of("How it fades from its center to its edge (0 or more, "
                                + "0: none)").argument("falloff", EScriptType.NUMBER),
                        (light, call) -> Check(() -> Point(light, "setFalloff").setFalloff((float) call.number(0)),
                                "light:setFalloff"))
                .function("falloff", ScriptSignature.of("How it fades from its center to its edge")
                                .returns("falloff", EScriptType.NUMBER),
                        (light, call) -> call.result(Point(light, "falloff").getFalloff()))
                .function("setSource", ScriptSignature.of("The size of what gives the light, units (0 or more; 0, 0: a "
                                + "point): a disc or an oval with round ends")
                                .argument("width", EScriptType.NUMBER).argument("height", EScriptType.NUMBER),
                        (light, call) -> SetSource(Point(light, "setSource"), call.number(0), call.number(1),
                                "light:setSource"))
                .function("source", ScriptSignature.of("The size of what gives the light, units (0, 0: a point)")
                                .returns("width", EScriptType.NUMBER).returns("height", EScriptType.NUMBER),
                        (light, call) -> {
                            PointLight2D point = Point(light, "source");
                            call.result(point.getSourceWidth());
                            call.result(point.getSourceHeight());
                        })
                .function("setShadows", ScriptSignature.of("Whether the occluders stop its light")
                                .argument("shadows", EScriptType.BOOLEAN),
                        (light, call) -> light.light().setShadows(call.bool(0)))
                .function("castsShadows", ScriptSignature.of("The occluders stop its light")
                                .returns("shadows", EScriptType.BOOLEAN),
                        (light, call) -> call.result(light.light().castsShadows()))
                .function("setShadowDepth", ScriptSignature.of("How deep its light goes into an occluder, pixels "
                                + "at zoom 1 (0 or more); without it, that of the lighting")
                                .optional("depth", EScriptType.NUMBER),
                        (light, call) -> {
                            if (call.has(0))
                                SetShadowDepth(light.light(), call.number(0), "light:setShadowDepth");
                            else
                                light.light().setShadowDepth(-1f);
                        })
                .function("shadowDepth", ScriptSignature.of("Its own shadow depth, pixels at zoom 1; nil "
                                + "when it takes that of the lighting").returnsOptional("depth", EScriptType.NUMBER),
                        (light, call) -> {
                            float depth = light.light().getShadowDepth();
                            if (depth < 0f)
                                call.resultNone();
                            else
                                call.result(depth);
                        })
                .function("setOccluderLight", ScriptSignature.of("Its look in the occluders: \"fade\", \"dark\" or "
                                + "\"lit\"; without it, that of the lighting").optional("look", EScriptType.STRING),
                        (light, call) -> light.light().setOccluderLight(
                                call.has(0) ? Look(call.string(0), "light:setOccluderLight") : null))
                .function("occluderLight", ScriptSignature.of("Its own look in the occluders; nil when it takes that "
                                + "of the lighting").returnsOptional("look", EScriptType.STRING),
                        (light, call) -> {
                            EOccluderLight2D look = light.light().getOccluderLight();
                            if (look == null)
                                call.resultNone();
                            else
                                call.result(look.name().toLowerCase(Locale.ROOT));
                        })
                .function("setShadowEdge", ScriptSignature.of("The edge of its shadows: \"hard\" or \"smooth\"; "
                                + "without it, that of the lighting").optional("edge", EScriptType.STRING),
                        (light, call) -> light.light().setShadowEdge(
                                call.has(0) ? Edge(call.string(0), "light:setShadowEdge") : null))
                .function("shadowEdge", ScriptSignature.of("Its own edge of shadow; nil when it takes that of the "
                                + "lighting").returnsOptional("edge", EScriptType.STRING),
                        (light, call) -> {
                            EShadowEdge2D edge = light.light().getShadowEdge();
                            if (edge == null)
                                call.resultNone();
                            else
                                call.result(edge.name().toLowerCase(Locale.ROOT));
                        })
                .function("setTexture", ScriptSignature.of("The texture of its pattern (nil: none), for a light "
                                + "without set").optional("texture", EScriptType.STRING),
                        (light, call) -> {
                            PointLight2D point = Point(light, "setTexture");
                            if (light.pattern() != null)
                                throw new ScriptException("light:setTexture: the light has a set of animations");
                            point.setTexture(call.has(0) ? TextureName(call.string(0), "light:setTexture") : null);
                        })
                .function("texture", ScriptSignature.of("The texture of its pattern (that of its set), nil for "
                                + "none").returnsOptional("texture", EScriptType.STRING),
                        (light, call) -> {
                            String texture = Point(light, "texture").getTexture();
                            if (texture == null)
                                call.resultNone();
                            else
                                call.result(texture);
                        })
                .function("play", ScriptSignature.of("Plays a clip of its set: from its start unless it is the "
                                + "current one (restart: from its start anyway)").argument("clip", EScriptType.SYMBOL)
                                .optional("restart", EScriptType.BOOLEAN),
                        (light, call) -> Pattern(light, "play").play(Clip(light, call, "play"), call.bool(1, false)))
                .function("show", ScriptSignature.of("Shows a clip of its set posed at a frame, from 0 (its last one "
                                + "by default): a state restored").argument("clip", EScriptType.SYMBOL)
                                .optional("frame", EScriptType.INTEGER),
                        (light, call) -> {
                            String clip = Clip(light, call, "show");
                            try {
                                light.pattern().show(clip, call.intValue(1, -1));
                            } catch (IndexOutOfBoundsException e) {
                                throw new ScriptException("light:show: " + e.getMessage());
                            }
                        })
                .function("clip", ScriptSignature.of("The name of the clip of its set played")
                                .returnsOptional("clip", EScriptType.STRING),
                        (light, call) -> call.result(Pattern(light, "clip").getCurrentName()))
                .function("setSpeed", ScriptSignature.of("Multiplies the time of every clip of its set, negative: "
                                + "backwards").argument("speed", EScriptType.NUMBER),
                        (light, call) -> {
                            Animator pattern = Pattern(light, "setSpeed");
                            double speed = call.number(0);
                            if (!FiniteFloat(speed))
                                throw new ScriptException("light:setSpeed: a finite number, got " + speed);
                            pattern.setAllAnimationSpeed((float) speed);
                        })
                .function("speed", ScriptSignature.of("The speed of the clips of its set")
                                .returns("speed", EScriptType.NUMBER),
                        (light, call) -> call.result(Pattern(light, "speed").getCurrentAnimationSpeed()));
        scripting.declarable("light", FIELDS,
                new KeepingReader<>(LightDeclaration::Make, Light2DComponent.class, LightDeclaration::Keep));
    }

    private static void Offset(Light2DComponent light, IHostCall call) {
        Entity entity = light.entity();
        if (light.isCenteredOnEntity()) {
            call.result(entity == null ? 0.0 : entity.width() * 0.5);
            call.result(entity == null ? 0.0 : entity.height() * 0.5);
        } else {
            call.result(light.offsetX());
            call.result(light.offsetY());
        }
    }

    private static String Clip(Light2DComponent light, IHostCall call, String function) {
        Animator pattern = Pattern(light, function);
        String clip = call.service().symbolName(call.symbol(0));
        if (!pattern.has(clip))
            throw new ScriptException("light:" + function + ": no clip '" + clip + "' in its set");
        return clip;
    }

    private static Animator Pattern(Light2DComponent light, String function) {
        Animator pattern = light.pattern();
        if (pattern == null)
            throw new ScriptException("light:" + function + ": no set (the light declares none)");
        return pattern;
    }

    private static PointLight2D Point(Light2DComponent component, String function) {
        Light2D light = component.light();
        if (!(light instanceof PointLight2D))
            throw new ScriptException("light:" + function + ": not a point light");
        return (PointLight2D) light;
    }

    private static void SetRadius(PointLight2D light, double radius, String where) {
        if (!(radius > 0) || Double.isInfinite(radius))
            throw new ScriptException(where + ": a radius above 0, got " + radius);
        SetSize(light, radius * 2, radius * 2, where);
    }

    private static void SetSize(PointLight2D light, double width, double height, String where) {
        Check(() -> light.setSize((float) width, (float) height), where);
    }

    private static void SetSource(PointLight2D light, double width, double height, String where) {
        Check(() -> light.setSource((float) width, (float) height), where);
    }

    private static void SetOffset(Light2DComponent component, double x, double y, String where) {
        if (!FiniteFloat(x) || !FiniteFloat(y))
            throw new ScriptException(where + ": finite numbers, got " + x + ", " + y);
        component.setOffset((float) x, (float) y);
    }

    private static void SetRotation(PointLight2D light, double degrees, String where) {
        if (!FiniteFloat(Math.toRadians(degrees)))
            throw new ScriptException(where + ": a finite number of degrees, got " + degrees);
        light.setRotation((float) Math.toRadians(degrees));
    }

    private static void SetShadowDepth(Light2D light, double depth, String where) {
        if (!(depth >= 0) || !FiniteFloat(depth))
            throw new ScriptException(where + ": 0 or more, got " + depth);
        light.setShadowDepth((float) depth);
    }

    private static EOccluderLight2D Look(String name, String where) {
        for (EOccluderLight2D look : EOccluderLight2D.values()) {
            if (look.name().toLowerCase(Locale.ROOT).equals(name))
                return look;
        }
        throw new ScriptException(where + ": \"fade\", \"dark\" or \"lit\", got \"" + name + "\"");
    }

    private static EShadowEdge2D Edge(String name, String where) {
        for (EShadowEdge2D edge : EShadowEdge2D.values()) {
            if (edge.name().toLowerCase(Locale.ROOT).equals(name))
                return edge;
        }
        throw new ScriptException(where + ": \"hard\" or \"smooth\", got \"" + name + "\"");
    }

    private static String TextureName(String name, String where) {
        if (name == null || name.isEmpty())
            throw new ScriptException(where + ": the name of a texture is required");
        return name;
    }

    // Finite once read as the float of the light (1e39 is a finite double but an infinite float)
    private static boolean FiniteFloat(double value) {
        return Float.isFinite((float) value);
    }
}
