package io.github.mightycode.mightylib.entities.internal;

import io.github.mightycode.mightylib.entities.DeclaredFields;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityComponent;
import io.github.mightycode.mightylib.entities.Occluder2DComponent;
import io.github.mightycode.mightylib.scripting.EScriptFieldType;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.scripting.ScriptFields;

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
        return component.setEnabled(fields.bool("enabled", true));
    }

    private static boolean Finite(double value) {
        return !Double.isNaN(value) && !Double.isInfinite(value);
    }
}
