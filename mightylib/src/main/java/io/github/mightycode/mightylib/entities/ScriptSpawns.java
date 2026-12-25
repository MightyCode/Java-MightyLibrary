package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.entities.internal.EntitiesAccess;
import io.github.mightycode.mightylib.entities.internal.ScriptColors;
import io.github.mightycode.mightylib.graphics.particles.ParticleOptions;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.map.EPropertyType;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.particles.ParticleEffectData;
import io.github.mightycode.mightylib.resources.script.ScriptData;
import io.github.mightycode.mightylib.scripting.IHostCall;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.scripting.ScriptTable;

/**
 * What a script creates (spawn, effect, burst): in the world of the calling entity, in its group (they leave with its
 * room), at its layer and depth, without map id (nothing saved). An entity of a script enters at the end of the pass
 * (of the next update outside of one); its table is made at once, so that the script that creates it writes its
 * fields before its init. An effect is an entity without script that plays a clip once and leaves; the particles of a
 * burst are in no group, they end their life after its room has left. Nothing is created while the room of the caller
 * is removed or its world cleared (spawn gives nil). Main thread.
 */
final class ScriptSpawns implements EntitiesAccess.IScriptSpawns {
    // Where a refused field is: the start of its message
    private static final String SPAWN_PROPS = "spawn: props.";
    private static final String EFFECT_OPTIONS = "effect: options.";
    private static final String EFFECT_OPTION_NAMES = "scale, scaleX, scaleY, flipX, flipY, layer, depth, speed, "
            + "velocityX, velocityY, attachTo";
    private static final String BURST_OPTIONS = "burst: options.";
    private static final String BURST_OPTION_NAMES = "layer, depth, rotation, scale, scaleX, scaleY, tint, clip, region, "
            + "velocityX, velocityY";

    @Override
    public void spawn(IHostCall call, Entity caller, String script, float x, float y, ScriptTable props) {
        EntityWorld world = caller.world();
        if (world == null)
            throw new ScriptException("spawn: the calling entity is in no world");
        if (!world.takesCreatedBy(caller)) {
            ScriptComponent.result(call, null);
            return;
        }
        ScriptSource source = world.scriptSource() != null ? world.scriptSource() : ScriptSource.OfEngine();
        ScriptData data = source.data(script);
        if (data != null && data.hasFailed())
            throw new ScriptException("spawn: the script '" + script + "' failed to load");
        if (data == null || !data.isLoaded())
            throw new ScriptException("spawn: the script '" + script + "' is not loaded: write its name in the "
                    + "text of the script (spawn(\"" + script + "\", ...)) or load it in a batch");

        if (!Float.isFinite(x) || !Float.isFinite(y))
            throw new ScriptException("spawn: a finite position expected, got " + x + ", " + y);

        MapProperties values = props == null ? MapProperties.EMPTY : props.values();
        Entity entity = new Entity();
        entity.setBox(x, y, Size(values, "width"), Size(values, "height"));
        entity.setLayer(values.has("layer") ? Integer(values, "layer", SPAWN_PROPS) : caller.layer());
        entity.setDepth(values.has("depth") ? Depth(values) : caller.depth());

        MapProperties properties = values;
        if (props != null && props.entityCount() > 0) {
            // A property of type object per entity: self.props reads it as a link (Entity.link)
            MapProperties.Builder withLinks = MapProperties.builder().putAll(values);
            for (int index = 0; index < props.entityCount(); ++index) {
                Entity target = ScriptComponent.entity(call, props, index);
                withLinks.object(props.entityName(index), 0);
                entity.addLink(props.entityName(index), target);
            }
            properties = withLinks.build();
        }

        ScriptComponent component = entity.add(new ScriptComponent(script, properties));
        JoinGroup(entity, caller);
        world.addAtEndOfPass(entity);
        String refused = component.reserve();
        if (refused != null) {
            world.remove(entity);
            throw new ScriptException("spawn: " + refused);
        }
        ScriptComponent.result(call, entity);
    }

    @Override
    public void effect(IHostCall call, Entity caller, String set, String clip, float x, float y,
                       ScriptTable options) {
        EntityWorld world = caller.world();
        if (world == null)
            throw new ScriptException("effect: the calling entity is in no world");
        if (!world.takesCreatedBy(caller))
            return;
        Resources resources = resourcesOf(caller);
        if (resources == null || !resources.isExistingResource(AnimationSetData.class, set))
            throw new ScriptException("effect: no set of animations '" + set + "'");
        AnimationSetData data = resources.getResource(AnimationSetData.class, set);
        if (data.hasFailed())
            throw new ScriptException("effect: the set of animations '" + set + "' failed to load");
        if (!data.isLoaded())
            throw new ScriptException("effect: the set of animations '" + set + "' is not loaded: write its name in "
                    + "the text of the script (effect(\"" + set + "\", ...)) or load it in a batch");

        EffectOptions read = Options(call, caller, options);
        try {
            world.effect(resources, data, clip, x, y, read);
        } catch (IllegalArgumentException | IllegalStateException e) {
            throw new ScriptException("effect: " + e.getMessage());
        }
    }

    // The options of an effect of a script: made by the caller, then the fields of the table, each one refused by its
    // name (an unknown one too: a misspelled option would be silently ignored)
    private static EffectOptions Options(IHostCall call, Entity caller, ScriptTable table) {
        EffectOptions options = new EffectOptions().createdBy(caller);
        if (table == null)
            return options;
        MapProperties values = table.values();
        // Read first: the fields of a table come in no order, and scaleX and scaleY win over it
        float scaleX = values.has("scale") ? Number(values, "scale", EFFECT_OPTIONS) : 1f;
        float scaleY = scaleX;
        boolean flipX = false;
        boolean flipY = false;
        float velocityX = 0f;
        float velocityY = 0f;
        for (String name : values.names()) {
            try {
                switch (name) {
                    case "scale":
                        break;
                    case "scaleX":
                        scaleX = Number(values, name, EFFECT_OPTIONS);
                        break;
                    case "scaleY":
                        scaleY = Number(values, name, EFFECT_OPTIONS);
                        break;
                    case "flipX":
                        flipX = Bool(values, name);
                        break;
                    case "flipY":
                        flipY = Bool(values, name);
                        break;
                    case "layer":
                        options.layer(Integer(values, name, EFFECT_OPTIONS));
                        break;
                    case "depth":
                        options.depth(Number(values, name, EFFECT_OPTIONS));
                        break;
                    case "speed":
                        options.speed(Number(values, name, EFFECT_OPTIONS));
                        break;
                    case "velocityX":
                        velocityX = Number(values, name, EFFECT_OPTIONS);
                        break;
                    case "velocityY":
                        velocityY = Number(values, name, EFFECT_OPTIONS);
                        break;
                    case "attachTo":
                        throw new ScriptException(EFFECT_OPTIONS + name + ": an entity expected");
                    default:
                        throw new ScriptException(EFFECT_OPTIONS + name + ": unknown option (" + EFFECT_OPTION_NAMES
                                + ")");
                }
            } catch (IllegalArgumentException e) {
                throw new ScriptException(EFFECT_OPTIONS + name + ": " + e.getMessage());
            }
        }
        try {
            options.scale(scaleX, scaleY).flip(flipX, flipY).velocity(velocityX, velocityY);
        } catch (IllegalArgumentException e) {
            throw new ScriptException("effect: options: " + e.getMessage());
        }
        for (int index = 0; index < table.entityCount(); ++index) {
            if (!"attachTo".equals(table.entityName(index)))
                throw new ScriptException(EFFECT_OPTIONS + table.entityName(index) + ": unknown option ("
                        + EFFECT_OPTION_NAMES + ")");
            options.attachTo(ScriptComponent.entity(call, table, index));
        }
        return options;
    }

    @Override
    public void burst(Entity caller, String effect, float x, float y, ScriptTable options) {
        EntityWorld world = caller.world();
        if (world == null)
            throw new ScriptException("burst: the calling entity is in no world");
        if (!world.takesCreatedBy(caller))
            return;
        Resources resources = resourcesOf(caller);
        if (resources == null || !resources.isExistingResource(ParticleEffectData.class, effect))
            throw new ScriptException("burst: no particle effect '" + effect + "'");
        ParticleEffectData data = resources.getResource(ParticleEffectData.class, effect);
        if (!data.hasFailed() && data.effect() == null)
            throw new ScriptException("burst: the particle effect '" + effect + "' is not loaded: write its name in "
                    + "the text of the script (burst(\"" + effect + "\", ...)) or load it in a batch");

        ParticleOptions read = BurstOptions(caller, options);
        try {
            world.particles().burst(data, x, y, read);
        } catch (IllegalArgumentException e) {
            throw new ScriptException("burst: " + e.getMessage());
        }
    }

    // The options of a burst of a script: at the layer and the depth of the caller, then the fields of the table, an
    // unknown one refused
    private static ParticleOptions BurstOptions(Entity caller, ScriptTable table) {
        ParticleOptions options = new ParticleOptions().layer(caller.layer()).depth(caller.depth());
        if (table == null)
            return options;
        if (table.entityCount() > 0)
            throw new ScriptException(BURST_OPTIONS + table.entityName(0) + ": unknown option (" + BURST_OPTION_NAMES
                    + ")");
        MapProperties values = table.values();
        // Read first: the fields of a table come in no order, and scaleX and scaleY win over it
        float scaleX = values.has("scale") ? Number(values, "scale", BURST_OPTIONS) : 1f;
        float scaleY = scaleX;
        float velocityX = 0f;
        float velocityY = 0f;
        for (String name : values.names()) {
            try {
                switch (name) {
                    case "scale":
                        break;
                    case "scaleX":
                        scaleX = Number(values, name, BURST_OPTIONS);
                        break;
                    case "scaleY":
                        scaleY = Number(values, name, BURST_OPTIONS);
                        break;
                    case "layer":
                        options.layer(Integer(values, name, BURST_OPTIONS));
                        break;
                    case "depth":
                        options.depth(Number(values, name, BURST_OPTIONS));
                        break;
                    case "rotation":
                        options.rotation((float) Math.toRadians(Number(values, name, BURST_OPTIONS)));
                        break;
                    case "tint":
                        if (values.type(name) != EPropertyType.STRING)
                            throw new ScriptException(BURST_OPTIONS + "tint: \"#rrggbb\" expected");
                        options.tint(ScriptColors.Color(values.getString(name, ""), BURST_OPTIONS + "tint"));
                        break;
                    case "clip":
                        if (values.type(name) != EPropertyType.STRING)
                            throw new ScriptException(BURST_OPTIONS + "clip: the name of a clip expected");
                        options.clip(values.getString(name, ""));
                        break;
                    case "region":
                        options.region(Integer(values, name, BURST_OPTIONS));
                        break;
                    case "velocityX":
                        velocityX = Number(values, name, BURST_OPTIONS);
                        break;
                    case "velocityY":
                        velocityY = Number(values, name, BURST_OPTIONS);
                        break;
                    default:
                        throw new ScriptException(BURST_OPTIONS + name + ": unknown option (" + BURST_OPTION_NAMES
                                + ")");
                }
            } catch (IllegalArgumentException e) {
                throw new ScriptException(BURST_OPTIONS + name + ": " + e.getMessage());
            }
        }
        try {
            return options.scale(scaleX, scaleY).velocity(velocityX, velocityY);
        } catch (IllegalArgumentException e) {
            throw new ScriptException("burst: options: " + e.getMessage());
        }
    }

    @Override
    public Resources resourcesOf(Entity entity) {
        EntityWorld world = entity.world();
        ScriptSource source = world != null && world.scriptSource() != null ? world.scriptSource()
                : ScriptSource.OfEngine();
        return source.resources();
    }

    @Override
    public boolean takesCreatedBy(Entity caller) {
        EntityWorld world = caller.world();
        return world != null && world.takesCreatedBy(caller);
    }

    // In the group of the caller: removed with its room
    static void JoinGroup(Entity entity, Entity caller) {
        EntityGroup group = caller.group();
        if (group != null) {
            entity.setGroup(group);
            group.addEntity(entity);
        }
    }

    // A size of the props, units: 0 by default
    private static float Size(MapProperties values, String name) {
        if (!values.has(name))
            return 0;
        float size = Number(values, name, SPAWN_PROPS);
        if (!(size >= 0) || Float.isInfinite(size))
            throw new ScriptException(SPAWN_PROPS + name + ": 0 or more, got " + size);
        return size;
    }

    private static float Depth(MapProperties values) {
        float depth = Number(values, "depth", SPAWN_PROPS);
        if (!Float.isFinite(depth))
            throw new ScriptException(SPAWN_PROPS + "depth: a finite number expected, got " + depth);
        return depth;
    }

    private static float Number(MapProperties values, String name, String where) {
        EPropertyType type = values.type(name);
        if (type != EPropertyType.INT && type != EPropertyType.FLOAT)
            throw new ScriptException(where + name + ": a number expected");
        return (float) values.getDouble(name, 0);
    }

    private static int Integer(MapProperties values, String name, String where) {
        if (values.type(name) != EPropertyType.INT)
            throw new ScriptException(where + name + ": an integer expected");
        long value = values.getLong(name, 0);
        if (value != (int) value)
            throw new ScriptException(where + name + ": " + value + " is outside of the range of an int");
        return (int) value;
    }

    private static boolean Bool(MapProperties values, String name) {
        if (values.type(name) != EPropertyType.BOOL)
            throw new ScriptException(EFFECT_OPTIONS + name + ": a boolean expected");
        return values.getBool(name, false);
    }
}
