package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapLoader;
import io.github.mightycode.mightylib.resources.map.tiled.Tiled;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.IScriptFunction;

/**
 * The example of the page about entity scripts: levers and doors of a room of Tiled (assets/scripted/tiled) driven by
 * Lua scripts (assets/scripted/scripts), without any Java class: the classes of the project of Tiled name the scripts.
 */
public final class LuaLevers {
    private LuaLevers() {}

    /** The settings of the game. */
    public static EngineConfig config() {
        return new EngineConfig().addPlugin(new ScriptedPlugin());
    }

    // @start region=plugin
    // The files of the game in its jar (src/main/resources/assets/scripted/), the loader of the maps and the classes
    // of the project of Tiled. No entity factory: an object whose property LuaScript names a script is an entity
    private static final class ScriptedPlugin implements IPlugin {
        @Override
        public String namespace() {
            return "scripted";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.resources().classpath().add(new TileMapLoader());
            Tiled.register(registry, "tiled/scripted.tiled-project");
        }
    }
    // @end

    // @start region=world
    /** The room: an entity with its ScriptComponent for each object that names a script. */
    public static EntityWorld enter(TileMap map) {
        EntityWorld world = new EntityWorld("scripted-room");
        // The scripts of the map were loaded with it: init(self) of each script runs here
        world.spawnMap(map, 0, 0);
        world.update(0);
        return world;
    }
    // @end

    // @start region=call
    /** The player pulls a lever: a function of its script, called with self. */
    public static boolean pull(EntityWorld world, String lever) {
        ScriptComponent script = world.find(lever).component(ScriptComponent.class);
        IScriptFunction pull = script.function("pull");
        // null when the script does not define pull, or is disabled
        if (pull == null)
            return false;
        IScriptCall call = pull.call().arg(script.self());
        return call.invoke(1) && call.bool(0);
    }
    // @end

    /** What the script of a door says of it. */
    public static boolean isOpen(EntityWorld world, String door) {
        ScriptComponent script = world.find(door).component(ScriptComponent.class);
        IScriptFunction isOpen = script.function("isOpen");
        if (isOpen == null)
            return false;
        IScriptCall call = isOpen.call().arg(script.self());
        return call.invoke(1) && call.bool(0);
    }

    // @start region=failure
    /** Why the script of an entity does not run, null when it runs. */
    public static String failure(Entity entity) {
        ScriptComponent script = entity.component(ScriptComponent.class);
        return script == null || !script.isDisabled() ? null : script.failure();
    }
    // @end
}
