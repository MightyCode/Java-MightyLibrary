package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.resources.map.MapLayer;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.map.ObjectLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.sounds.ESoundPriority;
import io.github.mightycode.mightylib.sounds.ISound;
import io.github.mightycode.mightylib.sounds.SoundBenchEngine;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import org.joml.Vector2f;
import org.joml.Vector2i;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

import static io.github.mightycode.mightylib.sounds.SoundBenchEngine.*;
import static org.junit.jupiter.api.Assertions.*;

// The sound objects of a map made by the factory of the engine: properties read, defaults, the extent given by the
// shape, an invalid or unknown property said and its default kept
@ExtendWith(BareEngineExtension.class)
class MapSoundFactoryTest {
    @TempDir
    Path folder;

    private final List<LogEntry> logs = new CopyOnWriteArrayList<>();
    private final ILogListener listener = logs::add;
    private SoundBenchEngine sounds;
    private final EntityWorld world = new EntityWorld()
            .setFactories(EntityFactories.builder().add("Sound", new MapSoundFactory()).build());

    @BeforeEach
    void setUp() throws IOException {
        sounds = new SoundBenchEngine(folder, 4);
        Engine.current().log().addListener(listener);
    }

    @AfterEach
    void tearDown() {
        Engine.current().log().removeListener(listener);
        world.clear();
        sounds.close();
    }

    // A map of 4 x 2 tiles of 16 pixels at 1 pixel per unit, its objects in one layer
    static TileMap room(MapObject... objects) {
        TileMap map = new TileMap("room", "room.tmj");
        map.setLayers(new Vector2i(4, 2), List.of(new ObjectLayer(new MapLayer.Attributes().id(1).name("Sounds"),
                List.of(objects))));
        return map;
    }

    private static MapObject.Builder object(int id) {
        return MapObject.builder(id).className("Sound");
    }

    private static MapProperties.Builder named(String sound) {
        return MapProperties.builder().string("Sound", sound);
    }

    private SoundComponent soundOf(int id) {
        Entity entity = world.find(new EntityId("room", id));
        assertNotNull(entity, "object " + id);
        return entity.component(SoundComponent.class);
    }

    private List<String> warnings() {
        return logs.stream().filter(e -> e.level() == ELogLevel.WARNING && e.message().contains("Sound object"))
                .map(LogEntry::message).collect(Collectors.toList());
    }

    private static Vector2f position(ISound sound) {
        return sound.position(new Vector2f());
    }

    @Test
    void anObjectWithOnlyItsSoundIsAnAmbience() {
        world.spawnMap(world.instance(room(object(1).point(8, 6).properties(named(LONG).build()).build())), 0, 0);
        SoundComponent component = soundOf(1);
        ISound sound = component.sound();
        assertTrue(component.isPlaying());
        assertEquals(LONG, sound.name());
        assertTrue(sound.isLooping());
        assertEquals(1, sound.volume());
        assertEquals(1, sound.pitch());
        assertEquals("global", sound.node(), "the root: this tree has no sfx");
        assertEquals(ESoundPriority.NORMAL, sound.priority());
        assertEquals(100, sound.range(), "the view");
        assertEquals(0, sound.fullVolumeRadius());
        assertEquals(new Vector2f(8, 6), position(sound));
        assertEquals(0, sound.width());
        assertEquals(List.of(), warnings());
    }

    @Test
    void thePropertiesOfTheObjectMakeTheSound() {
        world.spawnMap(world.instance(room(object(1).rectangle(16, 0, 32, 16).properties(named(LONG).decimal("Volume", 0.5)
                        .decimal("Pitch", 1.5).bool("Loop", true).bool("AutoPlay", false).integer("Range", 12)
                        .decimal("FullVolumeRadius", 2.5).string("Node", "music").string("Priority", "high").build())
                        .build(),
                object(2).ellipse(0, 0, 8, 4).properties(named(SECOND).bool("Loop", false).build()).build(),
                object(3).point(0, 0).properties(named(SECOND).bool("Loop", false).bool("AutoPlay", true).build())
                        .build())), 0, 0);
        SoundComponent component = soundOf(1);
        assertFalse(component.isPlaying());
        component.play();
        ISound sound = component.sound();
        assertEquals(0.5f, sound.volume());
        assertEquals(1.5f, sound.pitch());
        assertEquals(12, sound.range());
        assertEquals(2.5f, sound.fullVolumeRadius());
        assertEquals("music", sound.node());
        assertEquals(ESoundPriority.HIGH, sound.priority());
        assertEquals(32, sound.width());
        assertEquals(16, sound.height());
        assertEquals(new Vector2f(32, 8), position(sound));

        assertFalse(soundOf(2).isPlaying(), "it does not loop: it waits");
        soundOf(2).play();
        assertEquals(8, soundOf(2).sound().width(), "the box of the ellipse");
        assertTrue(soundOf(3).isPlaying());
        assertFalse(soundOf(3).sound().isLooping());
        assertEquals(List.of(), warnings());
    }

    @Test
    void anObjectWithoutSoundIsAnEntityWithoutSound() {
        world.spawnMap(world.instance(room(object(1).name("mute").point(0, 0).build(),
                object(2).point(0, 0).properties(named("").build()).build(),
                object(3).point(0, 0).properties(MapProperties.builder().integer("Sound", 3).build()).build(),
                object(4).point(0, 0).properties(MapProperties.builder().file("Sound", LONG).build()).build())), 0, 0);
        for (int id = 1; id <= 4; ++id)
            assertNull(soundOf(id));
        assertEquals(4, warnings().size(), warnings().toString());
        assertTrue(warnings().get(0).startsWith("Sound object 1 (mute): no Sound"), warnings().get(0));
    }

    @Test
    void anInvalidOrUnknownPropertyIsSaidAndItsDefaultKept() {
        world.spawnMap(world.instance(room(object(1).name("wrong").point(0, 0).properties(named(LONG).decimal("Volume", -1)
                .integer("Pitch", 0).integer("Loop", 1).string("AutoPlay", "yes").integer("Range", 0)
                .string("FullVolumeRadius", "far").string("Node", "nodes").string("Priority", "HIGHEST")
                .bool("Echo", true).build()).build())), 0, 0);
        SoundComponent component = soundOf(1);
        assertTrue(component.isPlaying());
        ISound sound = component.sound();
        assertEquals(1, sound.volume());
        assertEquals(1, sound.pitch());
        assertTrue(sound.isLooping());
        assertEquals(100, sound.range());
        assertEquals(0, sound.fullVolumeRadius());
        assertEquals("global", sound.node());
        assertEquals(ESoundPriority.NORMAL, sound.priority());
        List<String> warnings = warnings();
        for (String name : new String[]{"Volume", "Pitch", "Loop", "AutoPlay", "Range", "FullVolumeRadius", "Node",
                "Priority", "unknown property Echo"})
            assertEquals(1, warnings.stream().filter(line -> line.startsWith("Sound object 1 (wrong): " + name))
                    .count(), name + " in " + warnings);
        assertEquals(9, warnings.size());
    }

    @Test
    void aShapeThatIsNotABoxIsSaid() {
        world.spawnMap(world.instance(room(object(1).rectangle(0, 0, 8, 4).rotation(30).properties(named(LONG).build()).build(),
                object(2).polygon(0, 0, new float[]{0, 0, 8, 0, 8, 4}).properties(named(LONG).build()).build())), 0, 0);
        assertEquals(8, soundOf(1).sound().width());
        assertEquals(4, soundOf(1).sound().height());
        assertEquals(8, soundOf(2).sound().width());
        assertEquals(4, soundOf(2).sound().height());
        assertEquals(2, warnings().size(), warnings().toString());
    }
}
