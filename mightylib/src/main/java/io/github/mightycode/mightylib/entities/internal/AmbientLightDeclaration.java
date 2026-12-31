package io.github.mightycode.mightylib.entities.internal;

import io.github.mightycode.mightylib.entities.AmbientLightZone2DComponent;
import io.github.mightycode.mightylib.entities.DeclaredFields;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityComponent;
import io.github.mightycode.mightylib.entities.IDeclaredState;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.AmbientLightZone2D;
import io.github.mightycode.mightylib.registry.ScriptingSection;
import io.github.mightycode.mightylib.scripting.EScriptFieldType;
import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.scripting.ScriptFields;
import io.github.mightycode.mightylib.scripting.ScriptSignature;

/**
 * The zone of ambient light a script declares for its entities
 * ({@code components = { ambientLight = { color = "#101018", edgeFade = {0, 0, 2, 0} } }}): an
 * {@link AmbientLightZone2DComponent} that replaces the ambient light of the 2D lighting of its world.
 */
public final class AmbientLightDeclaration {
    /** The fields of the declarable {@code ambientLight}. */
    public static final ScriptFields FIELDS = ScriptFields.of("A rectangle where the ambient light of the 2D "
                    + "lighting of the world is another one (a dark room): self.ambientLight")
            .field("color", EScriptFieldType.STRING, "Its ambient light, \"#rrggbb\" in sRGB; black by default")
            .field("offset", EScriptFieldType.NUMBERS, "{x, y}: its top left corner at the top left corner of the "
                    + "entity plus this offset, units; {0, 0} by default")
            .field("size", EScriptFieldType.NUMBERS, "{width, height}: its size in units (0 or more); the size of "
                    + "the entity by default")
            .field("rotation", EScriptFieldType.NUMBER, "Its turn around its center, degrees; 0 by default")
            .field("order", EScriptFieldType.INTEGER, "Where zones overlap, the largest wins, then the last added; "
                    + "0 by default")
            .field("edgeFade", EScriptFieldType.NUMBERS, "{left, top, right, bottom}: how wide each edge fades "
                    + "inward, units (0 or more), or {width} for the four; 0, sharp, by default")
            .field("enabled", EScriptFieldType.BOOLEAN, "Changes the ambient light from the start, true by default");

    private AmbientLightDeclaration() {}

    /**
     * The reader of the declarable: the component, its values checked. Main thread.
     * @throws ScriptException for a value refused: at the line of the components of the script
     */
    public static EntityComponent Make(Entity entity, DeclaredFields fields) {
        AmbientLightZone2DComponent component = new AmbientLightZone2DComponent();
        if (fields.has("color"))
            component.setColor(ScriptColors.Color(fields.string("color", null), "color"));
        double[] offset = fields.numbers("offset");
        if (offset != null) {
            if (offset.length != 2)
                throw new ScriptException("offset: 2 numbers {x, y}, got " + offset.length);
            float x = (float) offset[0];
            float y = (float) offset[1];
            if (!Finite(x) || !Finite(y))
                throw new ScriptException("offset: finite numbers");
            component.setOffset(x, y);
        }
        double[] size = fields.numbers("size");
        if (size != null) {
            if (size.length != 2)
                throw new ScriptException("size: 2 numbers {width, height}, got " + size.length);
            Check(() -> component.setSize((float) size[0], (float) size[1]), "size");
        }
        SetRotation(component, fields.number("rotation", 0), "rotation");
        SetOrder(component, fields.integer("order", 0), "order");
        double[] fade = fields.numbers("edgeFade");
        if (fade != null) {
            if (fade.length == 1)
                SetEdgeFade(component, fade[0], fade[0], fade[0], fade[0], "edgeFade");
            else if (fade.length == 4)
                SetEdgeFade(component, fade[0], fade[1], fade[2], fade[3], "edgeFade");
            else
                throw new ScriptException("edgeFade: 4 numbers {left, top, right, bottom} or 1 for the four edges, got "
                        + fade.length);
        }
        return component.setEnabled(fields.bool("enabled", true));
    }

    // In degrees
    private static void SetRotation(AmbientLightZone2DComponent component, double degrees, String where) {
        float radians = (float) Math.toRadians(degrees);
        if (!Finite(radians))
            throw new ScriptException(where + ": a finite number of degrees, got " + degrees);
        component.setRotation(radians);
    }

    private static void SetOrder(AmbientLightZone2DComponent component, long order, String where) {
        if (order != (int) order)
            throw new ScriptException(where + ": an integer of 32 bits, got " + order);
        component.setOrder((int) order);
    }

    private static void SetEdgeFade(AmbientLightZone2DComponent component, double left, double top, double right,
                                    double bottom, String where) {
        Check(() -> component.setEdgeFade((float) left, (float) top, (float) right, (float) bottom), where);
    }

    // The refusals of the zone, said at the place of the script
    private static void Check(Runnable set, String where) {
        try {
            set.run();
        } catch (IllegalArgumentException e) {
            throw new ScriptException(where + ": " + e.getMessage());
        }
    }

    private static IDeclaredState Keep(AmbientLightZone2DComponent previous, DeclaredFields before) {
        AmbientLightZone2D from = previous.zone();
        return (component, fields) -> {
            AmbientLightZone2DComponent next = (AmbientLightZone2DComponent) component;
            if (fields.isSame(before, "color"))
                next.setColor(from.getColor());
            if (fields.isSame(before, "order"))
                next.setOrder(from.getOrder());
            if (fields.isSame(before, "edgeFade"))
                next.setEdgeFade(from.getEdgeFadeLeft(), from.getEdgeFadeTop(), from.getEdgeFadeRight(),
                        from.getEdgeFadeBottom());
            if (fields.isSame(before, "rotation"))
                next.setRotation(previous.rotation());
            if (fields.isSame(before, "enabled"))
                next.setEnabled(previous.isEnabled());
        };
    }

    /** The methods of {@code self.ambientLight}, with the refusals of the declaration. */
    static void Register(ScriptingSection scripting) {
        scripting.component(AmbientLightZone2DComponent.class, "ambientLight")
                .function("setColor", ScriptSignature.of("Its ambient light, \"#rrggbb\" in sRGB")
                                .argument("color", EScriptType.STRING),
                        (zone, call) -> zone.setColor(ScriptColors.Color(call.string(0), "ambientLight:setColor")))
                .function("color", ScriptSignature.of("Its ambient light, \"#rrggbb\" in sRGB")
                                .returns("color", EScriptType.STRING),
                        (zone, call) -> call.result(ScriptColors.Hex(zone.zone().getColor())))
                .function("setOrder", ScriptSignature.of("Where zones overlap, the largest wins, then the last added")
                                .argument("order", EScriptType.INTEGER),
                        (zone, call) -> SetOrder(zone, call.integer(0), "ambientLight:setOrder"))
                .function("order", ScriptSignature.of("Its order among the zones that overlap")
                                .returns("order", EScriptType.INTEGER),
                        (zone, call) -> call.result((long) zone.zone().getOrder()))
                .function("setEdgeFade", ScriptSignature.of("How wide each edge fades inward, units (0 or more); one "
                                + "width alone: the four edges").argument("left", EScriptType.NUMBER)
                                .optional("top", EScriptType.NUMBER).optional("right", EScriptType.NUMBER)
                                .optional("bottom", EScriptType.NUMBER),
                        (zone, call) -> {
                            double left = call.number(0);
                            boolean one = !call.has(1) && !call.has(2) && !call.has(3);
                            if (!one && !(call.has(1) && call.has(2) && call.has(3)))
                                throw new ScriptException("ambientLight:setEdgeFade: left, top, right and bottom, or "
                                        + "one width for the four edges");
                            SetEdgeFade(zone, left, one ? left : call.number(1), one ? left : call.number(2),
                                    one ? left : call.number(3), "ambientLight:setEdgeFade");
                        })
                .function("edgeFade", ScriptSignature.of("How wide each edge fades, units")
                                .returns("left", EScriptType.NUMBER).returns("top", EScriptType.NUMBER)
                                .returns("right", EScriptType.NUMBER).returns("bottom", EScriptType.NUMBER),
                        (zone, call) -> {
                            AmbientLightZone2D carried = zone.zone();
                            call.result(carried.getEdgeFadeLeft());
                            call.result(carried.getEdgeFadeTop());
                            call.result(carried.getEdgeFadeRight());
                            call.result(carried.getEdgeFadeBottom());
                        })
                .function("setRotation", ScriptSignature.of("Its turn around its center, degrees")
                                .argument("degrees", EScriptType.NUMBER),
                        (zone, call) -> SetRotation(zone, call.number(0), "ambientLight:setRotation"))
                .function("rotation", ScriptSignature.of("Its turn around its center, degrees")
                                .returns("degrees", EScriptType.NUMBER),
                        (zone, call) -> call.result((float) Math.toDegrees(zone.rotation())))
                .function("setEnabled", ScriptSignature.of("Whether it changes the ambient light (false: a room whose "
                                + "lamp is on)").argument("enabled", EScriptType.BOOLEAN),
                        (zone, call) -> zone.setEnabled(call.bool(0)))
                .function("isEnabled", ScriptSignature.of("It changes the ambient light")
                                .returns("enabled", EScriptType.BOOLEAN),
                        (zone, call) -> call.result(zone.isEnabled()));
        scripting.declarable("ambientLight", FIELDS,
                new KeepingReader<>(AmbientLightDeclaration::Make, AmbientLightZone2DComponent.class, AmbientLightDeclaration::Keep));
    }

    private static boolean Finite(float value) {
        return !Float.isNaN(value) && !Float.isInfinite(value);
    }
}
