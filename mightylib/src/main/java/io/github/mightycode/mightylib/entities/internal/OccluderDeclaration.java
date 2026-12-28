package io.github.mightycode.mightylib.entities.internal;

import io.github.mightycode.mightylib.entities.DeclaredFields;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityComponent;
import io.github.mightycode.mightylib.entities.Occluder2DComponent;
import io.github.mightycode.mightylib.registry.ScriptingSection;
import io.github.mightycode.mightylib.scripting.EScriptFieldType;
import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.scripting.ScriptFields;
import io.github.mightycode.mightylib.scripting.ScriptSignature;

/**
 * The occluder a script declares for its entities ({@code components = { occluder = { size = {1, 3} } }}): an
 * {@link Occluder2DComponent} that stops the light of the lights with shadows in the 2D lighting of its world.
 */
public final class OccluderDeclaration {
    /** The fields of the declarable {@code occluder}. */
    public static final ScriptFields FIELDS = ScriptFields.of("A rectangle that stops the light of the lights with "
                    + "shadows of the 2D lighting of the world (a door): self.occluder")
            .field("offset", EScriptFieldType.NUMBERS, "{x, y}: its top left corner at the top left corner of the "
                    + "entity plus this offset, units; {0, 0} by default")
            .field("size", EScriptFieldType.NUMBERS, "{width, height}: its size in units (0 or more); the size of "
                    + "the entity by default")
            .field("rotation", EScriptFieldType.NUMBER, "Its turn around its center, degrees; 0 by default")
            .field("enabled", EScriptFieldType.BOOLEAN, "Stops the light from the start, true by default");

    private OccluderDeclaration() {}

    /**
     * The reader of the declarable: the component, its values checked. Main thread.
     * @throws ScriptException for a value refused: at the line of the components of the script
     */
    public static EntityComponent Make(Entity entity, DeclaredFields fields) {
        Occluder2DComponent component = new Occluder2DComponent();
        double[] offset = fields.numbers("offset");
        if (offset != null) {
            if (offset.length != 2)
                throw new ScriptException("offset: 2 numbers {x, y}, got " + offset.length);
            if (!Finite(offset[0]) || !Finite(offset[1]))
                throw new ScriptException("offset: finite numbers");
            component.setOffset((float) offset[0], (float) offset[1]);
        }
        double[] size = fields.numbers("size");
        if (size != null) {
            if (size.length != 2)
                throw new ScriptException("size: 2 numbers {width, height}, got " + size.length);
            try {
                component.setSize((float) size[0], (float) size[1]);
            } catch (IllegalArgumentException e) {
                throw new ScriptException("size: " + e.getMessage());
            }
        }
        SetRotation(component, fields.number("rotation", 0), "rotation");
        return component.setEnabled(fields.bool("enabled", true));
    }

    // In degrees
    private static void SetRotation(Occluder2DComponent occluder, double degrees, String where) {
        float radians = (float) Math.toRadians(degrees);
        if (Float.isNaN(radians) || Float.isInfinite(radians))
            throw new ScriptException(where + ": a finite number of degrees, got " + degrees);
        occluder.setRotation(radians);
    }

    /** The methods of {@code self.occluder}, with the refusals of the declaration. */
    static void Register(ScriptingSection scripting) {
        scripting.component(Occluder2DComponent.class, "occluder")
                .function("setEnabled", ScriptSignature.of("Whether it stops the light (false: an open door)")
                                .argument("enabled", EScriptType.BOOLEAN),
                        (occluder, call) -> occluder.setEnabled(call.bool(0)))
                .function("isEnabled", ScriptSignature.of("It stops the light").returns("enabled",
                                EScriptType.BOOLEAN),
                        (occluder, call) -> call.result(occluder.isEnabled()))
                .function("setRotation", ScriptSignature.of("Its turn around its center, degrees")
                                .argument("degrees", EScriptType.NUMBER),
                        (occluder, call) -> SetRotation(occluder, call.number(0), "occluder:setRotation"))
                .function("rotation", ScriptSignature.of("Its turn around its center, degrees")
                                .returns("degrees", EScriptType.NUMBER),
                        (occluder, call) -> call.result((float) Math.toDegrees(occluder.rotation())));
        scripting.declarable("occluder", FIELDS, OccluderDeclaration::Make);
    }

    private static boolean Finite(double value) {
        return !Double.isNaN(value) && !Double.isInfinite(value);
    }
}
