package io.github.mightycode.mightylib.entities.internal;

import io.github.mightycode.mightylib.entities.DeclaredFields;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityComponent;
import io.github.mightycode.mightylib.entities.FlashComponent;
import io.github.mightycode.mightylib.entities.IDeclaredState;
import io.github.mightycode.mightylib.graphics.renderer._2D.SpriteFlash;
import io.github.mightycode.mightylib.registry.ScriptingSection;
import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.ScriptFields;
import io.github.mightycode.mightylib.scripting.ScriptSignature;

import static io.github.mightycode.mightylib.entities.internal.ScriptChecks.Check;

/**
 * The flash a script declares for its entities ({@code components = { flash = {} }}): a {@link FlashComponent}, which
 * flashes their sprites and animations; its methods on {@code self.flash}.
 */
public final class FlashDeclaration {
    /** The fields of the declarable {@code flash}: none. */
    public static final ScriptFields FIELDS = ScriptFields.of("What flashes the sprites and the animations of the "
            + "entity in a color (a hit, an invincibility), without field: self.flash");

    private FlashDeclaration() {}

    /** The reader of the declarable. */
    public static EntityComponent Make(Entity entity, DeclaredFields fields) {
        return new FlashComponent();
    }

    // The flash going on, a blink without end included
    private static IDeclaredState Keep(FlashComponent previous, DeclaredFields before) {
        SpriteFlash flash = EntitiesAccess.componentStates().takeFlash(previous);
        return (component, fields) -> EntitiesAccess.componentStates().resumeFlash((FlashComponent) component, flash);
    }

    /** The methods of {@code self.flash}. */
    static void Register(ScriptingSection scripting) {
        scripting.component(FlashComponent.class, "flash")
                .function("play", ScriptSignature.of("Turns the drawings of the entity to a color during a time, "
                                + "instead of the flash going on").argument("color", EScriptType.STRING)
                                .argument("seconds", EScriptType.NUMBER),
                        (flash, call) -> Check(() -> flash.play(ScriptColors.Color(call.string(0), "flash:play"),
                                (float) call.number(1)), "flash:play"))
                .function("blink", ScriptSignature.of("Turns the drawings of the entity to a color during the first "
                                + "half of each period (seconds), during a time or until stop, instead of the flash "
                                + "going on").argument("color", EScriptType.STRING)
                                .argument("period", EScriptType.NUMBER).optional("seconds", EScriptType.NUMBER),
                        (flash, call) -> Check(() -> {
                            if (call.has(2))
                                flash.blink(ScriptColors.Color(call.string(0), "flash:blink"), (float) call.number(1),
                                        (float) call.number(2));
                            else
                                flash.blink(ScriptColors.Color(call.string(0), "flash:blink"), (float) call.number(1));
                        }, "flash:blink"))
                .function("stop", ScriptSignature.of("Ends the flash at once"), (flash, call) -> flash.stop())
                .function("isActive", ScriptSignature.of("A flash is going on, the normal half of its blinks included")
                                .returns("active", EScriptType.BOOLEAN),
                        (flash, call) -> call.result(flash.isActive()));
        scripting.declarable("flash", FIELDS,
                new KeepingReader<>(FlashDeclaration::Make, FlashComponent.class, FlashDeclaration::Keep));
    }
}
