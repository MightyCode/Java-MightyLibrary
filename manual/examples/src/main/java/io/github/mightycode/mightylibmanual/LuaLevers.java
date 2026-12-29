package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.inputType.EInputType;
import io.github.mightycode.mightylib.inputs.inputType.InputSimple;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapLoader;
import io.github.mightycode.mightylib.resources.map.TileSetLoader;
import io.github.mightycode.mightylib.resources.map.tiled.Tiled;
import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.IScriptFunction;
import io.github.mightycode.mightylib.scripting.ScriptSignature;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_E;

/**
 * The example of the page about entity scripts: a player, levers and doors of a room of Tiled (assets/scripted/tiled)
 * driven by Lua scripts (assets/scripted/scripts), without any Java class: the classes of the project of Tiled name the
 * scripts. The player script calls the callback onInteract of the lever it reaches.
 */
public final class LuaLevers {
    /** The key the player script reads to use what it reaches: E. */
    public static final InputAction USE = InputAction.of("scripted:use");

    private LuaLevers() {}

    /** The settings of the game. */
    public static EngineConfig config() {
        return new EngineConfig().addPlugin(new ScriptedPlugin());
    }

    // @start region=plugin
    // The files of the game in its jar (src/main/resources/assets/scripted/), the loaders of the maps and of the tile
    // sets, the classes of the project of Tiled, the callback onInteract, the key of the player. No entity factory: an
    // object whose property LuaScript names a script is an entity
    private static final class ScriptedPlugin implements IPlugin {
        @Override
        public String namespace() {
            return "scripted";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.resources().classpath().add(new TileSetLoader()).add(new TileMapLoader());
            Tiled.register(registry, "tiled/scripted.tiled-project");
            registry.scripting().callback("onInteract", ScriptSignature.of("The player uses the entity")
                    .argument("who", EScriptType.ENTITY).returns("done", EScriptType.BOOLEAN));
            registry.inputs().action(USE, new InputSimple(GLFW_KEY_E, EInputType.Keyboard));
        }
    }
    // @end

    // @start region=world
    /** The room: an entity with its ScriptComponent for each object that names a script. */
    public static EntityWorld enter(TileMap map) {
        EntityWorld world = new EntityWorld("scripted-room");
        // The scripts of the map were loaded with it: init(self) of each script runs here
        world.spawnMap(world.instance(map), 0, 0);
        world.update(0);
        return world;
    }
    // @end

    // @start region=call
    /** The player uses what it reaches, as its key does: a function of its script, called with self. */
    public static boolean use(EntityWorld world) {
        ScriptComponent script = world.find("player").component(ScriptComponent.class);
        IScriptFunction use = script.function("use");
        // null when the script does not define use, or is disabled
        if (use == null)
            return false;
        IScriptCall call = use.call().arg(script.self());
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
