package io.github.mightycode.mightylib.entities.internal;

import io.github.mightycode.mightylib.entities.DeclaredFields;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityComponent;
import io.github.mightycode.mightylib.entities.IDeclaredState;
import io.github.mightycode.mightylib.entities.ParticleComponent;
import io.github.mightycode.mightylib.graphics.particles.EParticleSpace;
import io.github.mightycode.mightylib.graphics.particles.ParticleEffect;
import io.github.mightycode.mightylib.registry.ScriptingSection;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.particles.ParticleEffectData;
import io.github.mightycode.mightylib.scripting.EScriptFieldType;
import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.scripting.ScriptFields;
import io.github.mightycode.mightylib.scripting.ScriptSignature;

import static io.github.mightycode.mightylib.entities.internal.ScriptChecks.Check;

/**
 * The particle effect a script declares for its entities ({@code components = { particles = { effect = "smoke" } }}):
 * a {@link ParticleComponent}, whose emitter follows the entity; its methods on {@code self.particles}.
 */
public final class ParticlesDeclaration {
    /** The fields of the declarable {@code particles}. */
    public static final ScriptFields FIELDS = ScriptFields.of("A particle effect that emits from the entity and "
                    + "follows it (a smoke, a trail), at its layer and its depth: self.particles; for an effect "
                    + "played once, self:burst")
            .field("effect", EScriptFieldType.STRING, "The name of the particle effect (required), loaded with the "
                    + "script")
            .field("offset", EScriptFieldType.NUMBERS, "{x, y}: its emitter at the top left corner of the entity "
                    + "plus this offset, units; the middle of the entity by default")
            .field("fill", EScriptFieldType.BOOLEAN, "Its particles are born all over the box of the entity, the "
                    + "rates and the bursts of the effect counting for one square unit, without offset; false by default")
            .field("rate", EScriptFieldType.NUMBER, "Multiplies the rates of the emitters of the effect (0 or more), "
                    + "1 by default: the density of an effect that fills")
            .field("emitting", EScriptFieldType.BOOLEAN, "It emits from the start, true by default");

    private ParticlesDeclaration() {}

    /**
     * The reader of the declarable: the component, its values checked, its effect known of the resources the scripts
     * of the world of the entity are read in. Main thread.
     * @throws ScriptException for a value refused or an effect unknown: at the line of the components of the script
     */
    public static EntityComponent Make(Entity entity, DeclaredFields fields) {
        String effect = fields.string("effect", "");
        if (effect.isEmpty())
            throw new ScriptException("effect: the name of a particle effect is required");
        Resources resources = EntitiesAccess.scriptSpawns().resourcesOf(entity);
        if (resources == null || !resources.isExistingResource(ParticleEffectData.class, effect))
            throw new ScriptException("effect: no particle effect '" + effect + "'");

        ParticleEffectData data = resources.getResource(ParticleEffectData.class, effect);
        // Not read yet: refused by its component, which tells it
        ParticleEffect read = data.effect();
        for (int i = 0; read != null && i < read.emitterCount(); ++i) {
            if (read.emitter(i).space() == EParticleSpace.FRAME)
                throw new ScriptException("effect: '" + effect + "' places particles in a frame, which only Java "
                        + "gives (emitter " + read.name(i) + ")");
        }

        ParticleComponent component = new ParticleComponent(data);
        if (fields.has("offset")) {
            double[] offset = fields.numbers("offset");
            if (offset.length != 2 || !Float.isFinite((float) offset[0]) || !Float.isFinite((float) offset[1]))
                throw new ScriptException("offset: {x, y}, two finite numbers, expected");
            if (fields.bool("fill", false))
                throw new ScriptException("fill: the whole box of the entity, no offset with it");
            component.setOffset((float) offset[0], (float) offset[1]);
        }
        component.setFill(fields.bool("fill", false));
        Check(() -> component.setRate((float) fields.number("rate", 1)), "rate");
        if (!fields.bool("emitting", true))
            component.stop();
        return component;
    }

    // Emitting or not, at its rate: its stream is another one, the particles alive end their life
    private static IDeclaredState Keep(ParticleComponent previous, DeclaredFields before) {
        return (component, fields) -> {
            ParticleComponent next = (ParticleComponent) component;
            if (fields.isSame(before, "rate"))
                next.setRate(previous.rate());
            if (!fields.isSame(before, "emitting"))
                return;
            if (previous.isEmitting())
                next.start();
            else
                next.stop();
        };
    }

    /** The methods of {@code self.particles}. */
    static void Register(ScriptingSection scripting) {
        scripting.component(ParticleComponent.class, "particles")
                .function("start", ScriptSignature.of("Emits again after a stop: the bursts of its emitters are born "
                                + "again; nothing while it emits"),
                        (particles, call) -> particles.start())
                .function("stop", ScriptSignature.of("Nothing more is born; the particles alive end their life"),
                        (particles, call) -> particles.stop())
                .function("isEmitting", ScriptSignature.of("It was not stopped").returns("emitting",
                                EScriptType.BOOLEAN),
                        (particles, call) -> call.result(particles.isEmitting()))
                .function("setRate", ScriptSignature.of("Multiplies the rates of the emitters of the effect (0 or "
                                + "more, 1: those of the effect)").argument("scale", EScriptType.NUMBER),
                        (particles, call) -> Check(() -> particles.setRate((float) call.number(0)),
                                "particles:setRate"))
                .function("rate", ScriptSignature.of("What multiplies the rates of the emitters of the effect")
                                .returns("scale", EScriptType.NUMBER),
                        (particles, call) -> call.result(particles.rate()));
        scripting.declarable("particles", FIELDS,
                new KeepingReader<>(ParticlesDeclaration::Make, ParticleComponent.class, ParticlesDeclaration::Keep));
    }
}
