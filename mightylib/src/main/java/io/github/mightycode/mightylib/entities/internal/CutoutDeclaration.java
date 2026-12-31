package io.github.mightycode.mightylib.entities.internal;

import io.github.mightycode.mightylib.entities.Cutout2DComponent;
import io.github.mightycode.mightylib.entities.DeclaredFields;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityComponent;
import io.github.mightycode.mightylib.entities.IDeclaredState;
import io.github.mightycode.mightylib.scripting.EScriptFieldType;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.scripting.ScriptFields;

/**
 * The cutout zone a script declares for its entities ({@code components = { cutout = { radius = 3 } }}): a
 * {@link Cutout2DComponent} in the cutout set of its world, which cuts the layers that read it in the collisions,
 * the shadows and the drawing.
 */
public final class CutoutDeclaration {
    /** The fields of the declarable {@code cutout}. */
    public static final ScriptFields FIELDS = ScriptFields.of("A zone carried by the entity that cuts the layers "
                    + "reading the cutout set of the world (a hollow wall opened by an object carried): self.cutout")
            .field("radius", EScriptFieldType.NUMBER, "A circle of this radius, units; 1 by default")
            .field("width", EScriptFieldType.NUMBER, "A rectangle of this width, units, with height (not with "
                    + "radius)")
            .field("height", EScriptFieldType.NUMBER, "A rectangle of this height, units, with width")
            .field("offset", EScriptFieldType.NUMBERS, "{x, y}: its center at the top left corner of the body of "
                    + "the entity (of the entity without body) plus this offset, units; the middle of it by default")
            .field("enabled", EScriptFieldType.BOOLEAN, "Cuts from the start, true by default");

    private CutoutDeclaration() {}

    /**
     * The reader of the declarable: the component, its values checked. Main thread.
     * @throws ScriptException for a value refused: at the line of the components of the script
     */
    public static EntityComponent Make(Entity entity, DeclaredFields fields) {
        boolean circle = fields.has("radius");
        boolean sized = fields.has("width") || fields.has("height");
        if (circle && sized)
            throw new ScriptException("radius, or width and height: not both");
        if (sized && !(fields.has("width") && fields.has("height")))
            throw new ScriptException("width and height go together");

        Cutout2DComponent component;
        try {
            component = new Cutout2DComponent((float) fields.number("radius", 1));
            if (sized)
                component.setSize((float) fields.number("width", 1), (float) fields.number("height", 1));
        } catch (IllegalArgumentException e) {
            throw new ScriptException(e.getMessage());
        }

        double[] offset = fields.numbers("offset");
        if (offset != null) {
            if (offset.length != 2)
                throw new ScriptException("offset: 2 numbers {x, y}, got " + offset.length);
            if (!Finite(offset[0]) || !Finite(offset[1]))
                throw new ScriptException("offset: finite numbers");
            component.setOffset((float) offset[0], (float) offset[1]);
        }
        return component.setEnabled(fields.bool("enabled", true));
    }

    static IDeclaredState Keep(Cutout2DComponent previous, DeclaredFields before) {
        return (component, fields) -> {
            Cutout2DComponent next = (Cutout2DComponent) component;
            if (fields.isSame(before, "radius", "width", "height") && !previous.isRectangle())
                next.setRadius(previous.radius());
            if (fields.isSame(before, "enabled"))
                next.setEnabled(previous.isEnabled());
        };
    }

    private static boolean Finite(double value) {
        return !Double.isNaN(value) && !Double.isInfinite(value);
    }
}
