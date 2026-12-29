package io.github.mightycode.mightylibdemo.scenes.sound;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityFactories;
import io.github.mightycode.mightylib.entities.EntityGroup;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.MapSoundFactory;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.scripting.IScriptFunction;

/**
 * The room of the zone entities of Sound2D, without GL: a map of Tiled (soundRoom.tmj, a unit per pixel) of two sound
 * objects made by the factory of the engine (a river, heard from its whole box, and a spring, a point) and of entities
 * in Lua (scripts/demo/sound): a lever that switches a machine on and off, a walker that carries a sound, a visitor the
 * sounds are heard from. Made on the main thread, the map loaded.
 */
public final class SoundRoom implements AutoCloseable {
    public static final String MAP = "soundRoom";

    private final EntityWorld world;
    private final TileMap map;
    private final float x;
    private final float y;
    // Null while the room is left
    private EntityGroup group;
    private boolean visited;

    /**
     * The room entered.
     *
     * @param map the map {@link #MAP}
     * @param x   the left of the room, in units of the world
     * @param y   the top of the room, in units of the world
     */
    public SoundRoom(TileMap map, float x, float y) {
        this.map = map;
        this.x = x;
        this.y = y;
        world = new EntityWorld("sounds")
                .setFactories(EntityFactories.builder().add("Sound", new MapSoundFactory()).build());
        enter();
    }

    private void enter() {
        group = world.spawnMap(world.instance(map), x, y);
        listen();
    }

    /** Leaves the room (its sounds fade out), or enters it again. */
    public void leaveOrEnter() {
        if (group == null) {
            enter();
            return;
        }
        world.removeGroup(group);
        group = null;
    }

    public boolean isIn() {
        return group != null;
    }

    /** The sounds of the scene heard from the visitor, moved by the move keys, or the visitor left alone. */
    public void setVisited(boolean visited) {
        this.visited = visited;
        listen();
    }

    private void listen() {
        Entity visitor = world.find("visitor");
        ScriptComponent script = visitor == null ? null : visitor.component(ScriptComponent.class);
        IScriptFunction listen = script == null || script.isDisabled() ? null : script.function("listen");
        if (listen != null)
            listen.call().arg(script.self()).arg(visited).invoke();
    }

    public void pullLever() {
        call("lever", "toggle");
    }

    public void killWalker() {
        call("walker", "die");
    }

    // A function of the script of an entity, nothing without it
    private void call(String name, String function) {
        Entity entity = world.find(name);
        ScriptComponent script = entity == null ? null : entity.component(ScriptComponent.class);
        IScriptFunction called = script == null || script.isDisabled() ? null : script.function(function);
        if (called != null)
            called.call().arg(script.self()).invoke();
    }

    public void update() {
        world.update();
    }

    public EntityWorld world() {
        return world;
    }

    @Override
    public void close() {
        world.clear();
        world.unregister();
    }
}
