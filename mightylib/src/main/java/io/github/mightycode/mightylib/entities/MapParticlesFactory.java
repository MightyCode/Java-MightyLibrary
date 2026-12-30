package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.map.EMapObjectShape;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.resources.particles.ParticleEffectData;

import java.util.Set;

/**
 * Makes the particle objects of a map, registered by the game under the class name of its choice
 * ({@code registry.entities().register("Particles", new MapParticlesFactory())}): an entity at the box of the object
 * carrying a {@link ParticleComponent}. Properties: {@code Particles} (the name of the effect, required, loaded with
 * the map), {@code Rate} (how likely a birth is at each moment: multiplies the rates of the effect, 1), {@code Fill}
 * (the particles are born all over the box, the rates and the bursts of the effect counting for one square unit,
 * {@link ParticleComponent#setFill}; true, but for a point, where the effect plays in its own shape). An unknown or
 * invalid property: a WARNING, its default kept.
 */
public final class MapParticlesFactory implements IEntityFactory {
    /** The property of the object that names its effect: the effect is loaded with the map, whatever the class. */
    public static final String PROPERTY = "Particles";

    // The script too: added by the world to the entity of any class
    private static final Set<String> KNOWN = Set.of(PROPERTY, "Rate", "Fill", ScriptComponent.PROPERTY);

    @Override
    public Entity create(MapObject object, EntitySpawnContext context) {
        MapObjectProperties properties = new MapObjectProperties("Particles", object, KNOWN);
        Entity entity = context.place(new Entity(object.name()));
        String effect = properties.text(PROPERTY);
        if (effect == null) {
            properties.warn("no " + PROPERTY + " (a string: the name of a particle effect), nothing is born");
            return entity;
        }
        Resources resources = ResourcesOf(context.world());
        if (resources == null || !resources.isExistingResource(ParticleEffectData.class, effect)) {
            properties.warn("no particle effect '" + effect + "', nothing is born");
            return entity;
        }

        ParticleComponent component = new ParticleComponent(
                resources.getResource(ParticleEffectData.class, effect));
        properties.number("Rate", component::setRate);
        boolean area = context.width() > 0 && context.height() > 0;
        boolean fills = properties.bool("Fill", area);
        if (fills && !area) {
            properties.warn("Fill needs a box with an area, false kept");
            fills = false;
        }
        if (fills) {
            if (object.shape() != EMapObjectShape.RECTANGLE)
                properties.warn("the particles fill a box: the one around the object is taken");
            if (object.rotation() != 0)
                properties.warn("the box of the particles is not turned: its rotation is ignored");
        }
        entity.add(component.setFill(fills));
        return entity;
    }

    // Those the scripts of the world are read in, else those of the engine; null for none
    private static Resources ResourcesOf(EntityWorld world) {
        ScriptSource source = world.scriptSource();
        if (source != null)
            return source.resources();
        Engine engine = Engine.currentOrNull();
        return engine == null ? null : engine.resources();
    }
}
