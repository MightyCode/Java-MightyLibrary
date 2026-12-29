package io.github.mightycode.mightylibdemo.scenes.sound;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityFactories;
import io.github.mightycode.mightylib.entities.EntityGroup;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.MapSoundFactory;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.entities.SoundComponent;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.scripting.IScriptFunction;
import io.github.mightycode.mightylib.sounds.ISound;
import io.github.mightycode.mightylib.sounds.ISoundListener;
import io.github.mightycode.mightylib.sounds.ISoundService;
import io.github.mightycode.mightylib.sounds.SoundSettings;
import io.github.mightycode.mightylib.utils.math.geometry.ITarget2D;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;

/**
 * What sounds in SoundMap2D, without GL: the objects of a map of Tiled (soundMap.tmj: three rivers heard from their
 * whole box, fires, gusts of wind), its entities in Lua (scripts/demo/sound: walkers that carry a sound, a machine and
 * its lever), two fires of the code to compare their falloffs (FalloffPair), then sounds launched by the code up to a
 * total, and what they are heard from. Made on the main thread,
 * the map loaded.
 */
public final class SoundMapRoom implements AutoCloseable {
    public static final String MAP = "soundMap";

    /** What the placed sounds of the scene are heard from. */
    public enum EListener {
        CHARACTER("the character"),
        CAMERA("the center of the camera"),
        WALKER("a walker in Lua");

        private final String label;

        EListener(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }

        EListener next() {
            return values()[(ordinal() + 1) % values().length];
        }
    }

    private static final String LISTENING_WALKER = "walker1";
    private static final float VOLUME = 0.3f;
    // One in so many is a gust of wind, the others are fires
    private static final int WIND = 5;
    // Seconds between the starts of two sounds that follow each other, in their loop: never the same wave twice
    private static final float START_STEP = 0.37f;
    private static final float LOOP_SECONDS = 2;
    private static final float FADE = 0.3f;

    private final ISoundService sounds;
    private final TileMap map;
    private final EntityWorld world;
    private final SoundMapPlaces places = new SoundMapPlaces();
    // Launched by the code, in the order of their places
    private final List<ISound> launched = new ArrayList<>();
    private final Vector2f character = new Vector2f(700, 340);
    private final ITarget2D characterTarget = out -> out.set(character);
    // Null while the total is 0
    private EntityGroup group;
    private FalloffPair falloffs;
    private int mapSounds;
    private EListener listener = EListener.CHARACTER;

    /** Silent until its first update; the map is {@link #MAP}. */
    public SoundMapRoom(ISoundService sounds, TileMap map) {
        this.sounds = sounds;
        this.map = map;
        world = new EntityWorld("sound map")
                .setFactories(EntityFactories.builder().add("Sound", new MapSoundFactory()).build());
        listen(listener);
    }

    /**
     * Updates the entities, and gives the scene its sounds that last: the ones of the map and the two of the falloffs
     * first, all of them, then as many launched by the code as it takes.
     *
     * @param total at most {@link SoundMapPlaces#MAX_SOUNDS}; 0 leaves the map too
     */
    public void update(int total) {
        boolean entered = total > 0 && group == null;
        if (entered) {
            group = world.spawnMap(world.instance(map), 0, 0);
            falloffs = new FalloffPair(sounds);
        } else if (total <= 0 && group != null) {
            world.removeGroup(group);
            group = null;
            falloffs.stop();
            falloffs = null;
        }
        // The entities of the map come in here
        world.update();
        if (entered || group == null)
            mapSounds = countMapSounds();
        if (entered && listener == EListener.WALKER)
            listen(listener);

        int count = Math.max(0, Math.min(SoundMapPlaces.MAX_SOUNDS, total) - mapSounds);
        while (launched.size() < count)
            launched.add(launch(launched.size()));
        while (launched.size() > count)
            launched.remove(launched.size() - 1).stop(FADE);
    }

    private int countMapSounds() {
        int count = falloffs == null ? 0 : FalloffPair.SOUNDS;
        for (Entity entity : world.entities()) {
            if (entity.component(SoundComponent.class) != null)
                ++count;
        }
        return count;
    }

    private ISound launch(int index) {
        return sounds.play(new SoundSettings(index % WIND == WIND - 1 ? "breeze" : "campfire")
                .position(places.x(index), places.y(index)).range(SoundMapPlaces.RANGE).volume(VOLUME)
                .startAt(index * START_STEP % LOOP_SECONDS).loop());
    }

    /** The sounds of the map, of its entities and of the falloffs. */
    public int mapSounds() {
        return mapSounds;
    }

    /** The sounds launched by the code. */
    public int launchedSounds() {
        return launched.size();
    }

    /** The two sounds of the zone curve, null while the map is left. */
    public FalloffPair falloffs() {
        return falloffs;
    }

    public EListener listener() {
        return listener;
    }

    /** The character, the center of the camera, a walker in Lua (while the map is there). */
    public void nextListener() {
        listen(listener.next());
    }

    private void listen(EListener next) {
        listener = next;
        ISoundListener ears = sounds.getListener();
        if (next == EListener.CHARACTER)
            ears.follow(characterTarget);
        else if (next == EListener.CAMERA)
            ears.followCamera();
        else
            // Its script takes the listener
            call(LISTENING_WALKER, "listen");
    }

    /** Moves the character, kept in the map. */
    public void walk(float dx, float dy) {
        character.set(Math.max(0, Math.min(SoundMapPlaces.WIDTH, character.x + dx)),
                Math.max(0, Math.min(SoundMapPlaces.HEIGHT, character.y + dy)));
    }

    public float characterX() {
        return character.x;
    }

    public float characterY() {
        return character.y;
    }

    public void pullLever() {
        call("lever", "toggle");
    }

    // A function of the script of an entity, nothing without it
    private void call(String name, String function) {
        Entity entity = world.find(name);
        ScriptComponent script = entity == null ? null : entity.component(ScriptComponent.class);
        IScriptFunction called = script == null || script.isDisabled() ? null : script.function(function);
        if (called != null)
            called.call().arg(script.self()).invoke();
    }

    public EntityWorld world() {
        return world;
    }

    @Override
    public void close() {
        for (ISound sound : launched)
            sound.stop();
        launched.clear();
        world.clear();
        world.unregister();
    }
}
