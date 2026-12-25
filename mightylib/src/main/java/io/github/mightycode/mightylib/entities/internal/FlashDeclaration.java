package io.github.mightycode.mightylib.entities.internal;

import io.github.mightycode.mightylib.entities.DeclaredFields;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityComponent;
import io.github.mightycode.mightylib.entities.FlashComponent;
import io.github.mightycode.mightylib.registry.ScriptingSection;
import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.scripting.ScriptFields;
import io.github.mightycode.mightylib.scripting.ScriptSignature;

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
        scripting.declarable("flash", FIELDS, FlashDeclaration::Make);
    }

    // The refusals of the flash (a time that is not more than 0) as errors of the script
    private static void Check(Runnable start, String where) {
        try {
            start.run();
        } catch (IllegalArgumentException e) {
            throw new ScriptException(where + ": " + e.getMessage());
        }
    }
}
