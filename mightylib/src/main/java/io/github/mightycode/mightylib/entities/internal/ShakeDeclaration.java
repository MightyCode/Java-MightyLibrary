package io.github.mightycode.mightylib.entities.internal;

import io.github.mightycode.mightylib.entities.DeclaredFields;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityComponent;
import io.github.mightycode.mightylib.entities.IDeclaredState;
import io.github.mightycode.mightylib.entities.ShakeComponent;
import io.github.mightycode.mightylib.graphics.utils.Shaking2D;
import io.github.mightycode.mightylib.registry.ScriptingSection;
import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.ScriptFields;
import io.github.mightycode.mightylib.scripting.ScriptSignature;

import static io.github.mightycode.mightylib.entities.internal.ScriptChecks.Check;

/**
 * The shake a script declares for its entities ({@code components = { shake = {} }}): a {@link ShakeComponent}, which
 * shakes their sprites and animations; its methods on {@code self.shake}.
 */
public final class ShakeDeclaration {
    /** The fields of the declarable {@code shake}: none. */
    public static final ScriptFields FIELDS = ScriptFields.of("What shakes the drawing of the sprites and the "
            + "animations of the entity (a hit), without field: self.shake");

    private ShakeDeclaration() {}

    /** The reader of the declarable. */
    public static EntityComponent Make(Entity entity, DeclaredFields fields) {
        return new ShakeComponent();
    }

    private static IDeclaredState Keep(ShakeComponent previous, DeclaredFields before) {
        Shaking2D shaking = EntitiesAccess.componentStates().shaking(previous);
        return shaking == null ? null : (component, fields) -> ((ShakeComponent) component).shake(shaking);
    }

    /** The methods of {@code self.shake}. */
    static void Register(ScriptingSection scripting) {
        scripting.component(ShakeComponent.class, "shake")
                .function("play", ScriptSignature.of("Shakes the drawings of the entity during a time, from an "
                                + "amplitude (units, the same on both axes unless amplitudeY is given) down to 0, "
                                + "instead of the shake going on").argument("seconds", EScriptType.NUMBER)
                                .argument("amplitudeX", EScriptType.NUMBER)
                                .optional("amplitudeY", EScriptType.NUMBER),
                        (shake, call) -> Check(() -> shake.shake((float) call.number(0), (float) call.number(1),
                                (float) call.number(call.has(2) ? 2 : 1)), "shake:play"))
                .function("stop", ScriptSignature.of("Ends the shake at once"), (shake, call) -> shake.stop())
                .function("isActive", ScriptSignature.of("A shake is going on")
                                .returns("active", EScriptType.BOOLEAN),
                        (shake, call) -> call.result(shake.isShaking()));
        scripting.declarable("shake", FIELDS,
                new KeepingReader<>(ShakeDeclaration::Make, ShakeComponent.class, ShakeDeclaration::Keep));
    }
}
