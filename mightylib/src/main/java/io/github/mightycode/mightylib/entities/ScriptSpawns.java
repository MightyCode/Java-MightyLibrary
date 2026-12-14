package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.entities.internal.EntitiesAccess;
import io.github.mightycode.mightylib.resources.map.EPropertyType;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.script.ScriptData;
import io.github.mightycode.mightylib.scripting.IHostCall;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.scripting.ScriptTable;

/**
 * The entities a script creates (spawn): in the world of the calling entity, in its group (they leave with its room),
 * at its layer and depth unless the props say otherwise, without map id (nothing saved). The entity enters at the end
 * of the pass (of the next update outside of one); its table is made at once, so that the script that creates it
 * writes its fields before its init. Main thread.
 */
final class ScriptSpawns implements EntitiesAccess.IScriptSpawns {
    @Override
    public void spawn(IHostCall call, Entity caller, String script, float x, float y, ScriptTable props) {
        EntityWorld world = caller.world();
        if (world == null)
            throw new ScriptException("spawn: the calling entity is in no world");
        ScriptSource source = world.scriptSource() != null ? world.scriptSource() : ScriptSource.OfEngine();
        ScriptData data = source.data(script);
        if (data != null && data.hasFailed())
            throw new ScriptException("spawn: the script '" + script + "' failed to load");
        if (data == null || !data.isLoaded())
            throw new ScriptException("spawn: the script '" + script + "' is not loaded: write its name in the "
                    + "text of the script (spawn(\"" + script + "\", ...)) or load it in a batch");

        MapProperties values = props == null ? MapProperties.EMPTY : props.values();
        Entity entity = new Entity();
        entity.setBox(x, y, Size(values, "width"), Size(values, "height"));
        entity.setLayer(values.has("layer") ? Integer(values, "layer") : caller.layer());
        entity.setDepth(values.has("depth") ? Number(values, "depth") : caller.depth());

        MapProperties properties = values;
        if (props != null && props.entityCount() > 0) {
            // A property of type object per entity: self.props reads it as a link (Entity.link)
            MapProperties.Builder withLinks = MapProperties.builder().putAll(values);
            for (int index = 0; index < props.entityCount(); ++index) {
                Entity target = ScriptComponent.entity(call, props, index);
                withLinks.object(props.entityName(index), 0);
                entity.setLink(props.entityName(index), target);
            }
            properties = withLinks.build();
        }

        ScriptComponent component = entity.add(new ScriptComponent(script, properties));
        EntityGroup group = caller.group();
        if (group != null) {
            entity.setGroup(group);
            group.addEntity(entity);
        }
        world.addAtEndOfPass(entity);
        String refused = component.reserve();
        if (refused != null) {
            world.remove(entity);
            throw new ScriptException("spawn: " + refused);
        }
        ScriptComponent.result(call, entity);
    }

    // A size of the props, units: 0 by default
    private static float Size(MapProperties values, String name) {
        if (!values.has(name))
            return 0;
        float size = Number(values, name);
        if (!(size >= 0) || Float.isInfinite(size))
            throw new ScriptException("spawn: props." + name + ": 0 or more, got " + size);
        return size;
    }

    private static float Number(MapProperties values, String name) {
        EPropertyType type = values.type(name);
        if (type != EPropertyType.INT && type != EPropertyType.FLOAT)
            throw new ScriptException("spawn: props." + name + ": a number expected");
        return (float) values.getDouble(name, 0);
    }

    private static int Integer(MapProperties values, String name) {
        if (values.type(name) != EPropertyType.INT)
            throw new ScriptException("spawn: props." + name + ": an integer expected");
        long value = values.getLong(name, 0);
        if (value != (int) value)
            throw new ScriptException("spawn: props." + name + ": " + value + " is outside of the range of an int");
        return (int) value;
    }
}
