package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.internal.EngineScriptModules;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.resources.sound.SoundLoader;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.sounds.ESoundPriority;
import io.github.mightycode.mightylib.sounds.ESoundState;
import io.github.mightycode.mightylib.sounds.ISound;
import io.github.mightycode.mightylib.sounds.ISoundListener;
import io.github.mightycode.mightylib.sounds.ISoundService;
import io.github.mightycode.mightylib.sounds.SoundBenchEngine;
import org.joml.Vector2f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static io.github.mightycode.mightylib.sounds.SoundBenchEngine.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * The sounds of a script of entities: the declarable sound (its fields, refused at the line of the components, its
 * methods on self.sound, reached from another entity), self:playSound, sound.listen(entity), and what a reload does to
 * a sound; on a service without output.
 */
@ExtendWith(BareEngineExtension.class)
class SoundDeclarationTest {
    private static final float TICK = 1f / 64;
    private static final float EPSILON = 1e-5f;

    @TempDir
    Path folder;

    private SoundBenchEngine sounds;
    private ScriptedWorldFixture fixture;

    @BeforeEach
    void setUp() throws IOException {
        sounds = new SoundBenchEngine(folder, 4, "described", "{\"variants\": [\"long\", \"second\"]}");
    }

    @AfterEach
    void tearDown() {
        if (fixture != null)
            fixture.close();
        sounds.close();
    }

    private void write(String script, String source) throws IOException {
        Path file = folder.resolve("bench/scripts/" + script + ".lua");
        Files.createDirectories(file.getParent());
        Files.write(file, source.getBytes(StandardCharsets.UTF_8));
    }

    // The scripts written before are read, with the files of the bench: the sounds the declarations name
    private void start() throws InterruptedException {
        EngineScriptModules.ISounds played = new EngineScriptModules.ISounds() {
            @Override
            public ISoundService service() {
                return sounds.service();
            }

            @Override
            public SoundData find(String name) {
                return sounds.data(name);
            }
        };
        fixture = new ScriptedWorldFixture(folder.resolve("bench"), registry -> EngineScriptModules.Register(
                registry.scripting(), () -> null, played, () -> null), List.of(new SoundLoader()),
                sounds.service());
    }

    private static String declaring(String fields, String lines) {
        return "local Source = {}\nSource.components = { sound = { " + fields + " } }\n" + lines + "\nreturn Source\n";
    }

    // An entity of 2 x 2 units whose middle is at (3, 4), of a script that declares this sound
    private Entity source(String fields, String lines) throws Exception {
        write("source", declaring(fields, lines));
        start();
        return fixture.scripted("source", 2, 3, 2, 2, MapProperties.EMPTY);
    }

    private SoundComponent soundOf(Entity entity) {
        SoundComponent sound = entity.component(SoundComponent.class);
        assertNotNull(sound, fixture.errors());
        return sound;
    }

    private IScriptCall invoke(Entity entity, String function, int results) {
        IScriptCall call = fixture.call(entity, function);
        assertTrue(call.invoke(results), fixture.errors());
        return call;
    }

    private static Vector2f position(ISound sound) {
        return sound.position(new Vector2f());
    }

    // ---- The declaration ----

    @Test
    void theFieldsOfTheSound() throws Exception {
        SoundComponent component = soundOf(source("name = \"long\", volume = 0.5, pitch = 1.5, loop = true, "
                + "autoPlay = false, range = 12, fullVolumeRadius = 2, size = {4, 6}, offset = {1, 0.5}, "
                + "node = \"music\", priority = \"high\", fadeOut = 1, finishesAlone = true", ""));
        assertFalse(component.isPlaying());
        assertEquals(1, component.fadeOut());
        assertTrue(component.finishesAlone());
        component.play();
        ISound sound = component.sound();
        assertEquals(LONG, sound.name());
        assertEquals(0.5f, sound.volume());
        assertEquals(1.5f, sound.pitch());
        assertTrue(sound.isLooping());
        assertEquals(12, sound.range());
        assertEquals(2, sound.fullVolumeRadius());
        assertEquals(4, sound.width());
        assertEquals(6, sound.height());
        assertEquals(new Vector2f(3, 3.5f), position(sound));
        assertEquals("music", sound.node());
        assertEquals(ESoundPriority.HIGH, sound.priority());
    }

    @Test
    void onlyTheNameIsRequired() throws Exception {
        SoundComponent component = soundOf(source("name = \"second\"", ""));
        assertFalse(component.isPlaying(), "it does not loop: it waits");
        assertEquals(SoundComponent.DEFAULT_FADE_OUT, component.fadeOut());
        assertFalse(component.finishesAlone());
        component.play();
        ISound sound = component.sound();
        assertFalse(sound.isLooping());
        assertEquals(1, sound.volume());
        assertEquals("global", sound.node());
        assertEquals(new Vector2f(3, 4), position(sound), "the middle of the entity");
        assertEquals(ESoundPriority.NORMAL, sound.priority());
    }

    @Test
    void aWrongFieldIsRefusedAtTheLineOfTheComponents() throws Exception {
        String[][] refusals = {
                {"loop = true", "name: the name of a sound is required"},
                {"name = \"absent\"", "name: no sound 'absent'"},
                {"name = \"long\", volume = -1", "volume: "},
                {"name = \"long\", pitch = 0", "pitch: "},
                {"name = \"long\", range = 0", "range: "},
                {"name = \"long\", range = 1e39", "range: "},
                {"name = \"long\", fullVolumeRadius = -1", "fullVolumeRadius: "},
                {"name = \"long\", size = {1}", "size: 2 numbers {width, height}, got 1"},
                {"name = \"long\", size = {1, -1}", "size: "},
                {"name = \"long\", offset = {1, 2, 3}", "offset: 2 numbers {x, y}, got 3"},
                {"name = \"long\", offset = {1e39, 0}", "offset: finite numbers"},
                {"name = \"long\", node = \"nodes\"", "node: unknown gain node nodes"},
                {"name = \"long\", priority = \"top\"", "priority: low, normal, high or always, got \"top\""},
                {"name = \"long\", fadeOut = -1", "fadeOut: "},
        };
        for (int i = 0; i < refusals.length; ++i)
            write("wrong" + i, declaring(refusals[i][0], ""));
        start();
        for (int i = 0; i < refusals.length; ++i) {
            Entity entity = fixture.scripted("wrong" + i, 0, 0, 1, 1, MapProperties.EMPTY);
            ScriptComponent script = entity.component(ScriptComponent.class);
            assertTrue(script.isDisabled(), refusals[i][0]);
            assertTrue(script.failure().contains("scripts/wrong" + i + ".lua:2"), script.failure());
            assertTrue(script.failure().contains(refusals[i][1]), script.failure());
        }
    }

    // ---- self.sound ----

    @Test
    void theScriptPlaysAndStopsItsSound() throws Exception {
        Entity entity = source("name = \"long\", loop = true, fadeOut = 0.5",
                "function Source:read() return self.sound:isPlaying(), self.sound:volume(), self.sound:pitch() end\n"
                        + "function Source:change() self.sound:setVolume(0.5); self.sound:setPitch(2) end\n"
                        + "function Source:stop(seconds) self.sound:stop(seconds) end\n"
                        + "function Source:play() self.sound:play() end\n"
                        + "function Source:restart() self.sound:restart() end\n"
                        + "function Source:wrong() self.sound:setPitch(0) end");
        SoundComponent component = soundOf(entity);
        invoke(entity, "change", 0);
        sounds.tick(TICK);
        IScriptCall read = invoke(entity, "read", 3);
        assertTrue(read.bool(0));
        assertEquals(0.5, read.number(1));
        assertEquals(2.0, read.number(2));
        assertEquals(2, sounds.pitch(0));

        invoke(entity, "stop", 0);
        assertFalse(invoke(entity, "read", 3).bool(0));
        sounds.tick(0.25f);
        assertEquals(ESoundState.PLAYING, component.sound().state(), "its fadeOut");
        invoke(entity, "play", 0);
        assertTrue(component.isPlaying());
        invoke(entity, "restart", 0);
        assertTrue(component.isPlaying());
        sounds.tick(TICK);
        assertTrue(fixture.call(entity, "stop").arg(0.0).invoke(), fixture.errors());
        assertEquals(ESoundState.ENDED, component.sound().state());

        assertFalse(fixture.call(entity, "wrong").invoke());
        assertTrue(fixture.errors().contains("sound:setPitch: "), fixture.errors());
        assertEquals(2, component.pitch());
    }

    @Test
    void aSoundStoppedByInitIsNeverHeard() throws Exception {
        Entity entity = source("name = \"long\", loop = true", "function Source:init() self.sound:stop() end");
        assertFalse(soundOf(entity).isPlaying(), fixture.errors());
        sounds.tick(TICK);
        assertEquals(0, sounds.plays());
        assertEquals("[]", fixture.errors());
    }

    @Test
    void aLeverPlaysTheSoundOfAnObjectOfTheMap() throws Exception {
        write("lever", "local Lever = {}\nfunction Lever:init() self.props.Machine.sound:stop() end\n"
                + "function Lever:pull() self.props.Machine.sound:play() end\nreturn Lever\n");
        start();
        fixture.world.setFactories(EntityFactories.builder().add("Lever", (object, context) -> {
            Entity entity = context.place(new Entity(object.name()));
            entity.add(new ScriptComponent("lever", object.properties()));
            return entity;
        }).add("Sound", new MapSoundFactory()).build());
        // The lever is awake before the machine
        fixture.world.spawnMap(fixture.world.instance(MapSoundFactoryTest.room(
                MapObject.builder(1).className("Lever").name("lever").rectangle(0, 0, 1, 1)
                        .properties(MapProperties.builder().object("Machine", 2).build()).build(),
                MapObject.builder(2).className("Sound").name("machine").point(5, 0)
                        .properties(MapProperties.builder().string("Sound", LONG).build()).build())), 0, 0);
        SoundComponent machine = soundOf(fixture.world.find("machine"));
        assertFalse(machine.isPlaying(), fixture.errors());
        sounds.tick(TICK);
        assertEquals(0, sounds.plays());
        invoke(fixture.world.find("lever"), "pull", 0);
        assertTrue(machine.isPlaying());
    }

    // ---- self:playSound ----

    @Test
    void aSoundPlayedByAnEntityIsHeardWhereItWasAndOutlivesIt() throws Exception {
        write("coin", "local Coin = {}\nfunction Coin:take() self:playSound(\"second\", 0.5, 2); self:destroy() end\n"
                + "function Coin:onRemoved() self:playSound(\"short\") end\n"
                + "function Coin:unknown() self:playSound(\"absent\") end\nreturn Coin\n");
        start();
        Entity coin = fixture.scripted("coin", 24, -1, 2, 2, MapProperties.EMPTY);
        assertFalse(fixture.call(coin, "unknown").invoke());
        assertTrue(fixture.errors().contains("playSound: the sound absent is unknown"), fixture.errors());
        invoke(coin, "take", 0);
        assertNull(coin.world());
        coin.setPosition(0, 0);
        sounds.tick(TICK);
        assertEquals(2, sounds.service().getUsedVoices(), "one of its take, one of its onRemoved");
        // 25 units away, in a view of 100, under the gain of global (0.7); its own volume 0.5 or 1
        assertEquals(0.5f, sounds.pan(0), EPSILON);
        assertEquals(0.5f, sounds.pan(1), EPSILON);
        assertEquals(0.75f * 0.7f * 1.5f, sounds.volume(0) + sounds.volume(1), EPSILON);
        assertEquals(3, sounds.pitch(0) + sounds.pitch(1));
        sounds.tick(0.25f);
        assertEquals(2, sounds.service().getUsedVoices(), "heard to their end");
        sounds.tick(0.3f);
        assertEquals(0, sounds.service().getUsedVoices());
    }

    @Test
    void anEntityThatLeavesWithItsRoomPlaysNothing() throws Exception {
        write("coin", "local Coin = {}\nfunction Coin:onRemoved() self:playSound(\"short\") end\nreturn Coin\n");
        start();
        fixture.scripted("coin", 0, 0, 2, 2, MapProperties.EMPTY);
        fixture.world.clear();
        sounds.tick(TICK);
        assertEquals(0, sounds.plays());

        fixture.world.setFactories(EntityFactories.builder().add("Coin", (object, context) -> {
            Entity entity = context.place(new Entity(object.name()));
            entity.add(new ScriptComponent("coin", object.properties()));
            return entity;
        }).build());
        EntityGroup room = fixture.world.spawnMap(fixture.world.instance(MapSoundFactoryTest.room(
                MapObject.builder(1).className("Coin").name("left").point(0, 0).build(),
                MapObject.builder(2).className("Coin").name("taken").point(0, 0).build())), 0, 0);
        fixture.world.remove(fixture.world.find("taken"));
        sounds.tick(TICK);
        assertEquals(1, sounds.plays(), "taken in its room");
        fixture.world.removeGroup(room);
        sounds.tick(TICK);
        assertEquals(1, sounds.plays(), "left with it");
        assertEquals("[]", fixture.errors());
    }

    @Test
    void aSoundPlayedAtEachUpdateAllocatesNothing() throws Exception {
        write("steps", "local Steps = {}\nfunction Steps:update() self:playSound(\"short\", 0.5, nil, \"noise\") end\n"
                + "return Steps\n");
        start();
        fixture.scripted("steps", 0, 0, 2, 2, MapProperties.EMPTY);
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i) {
                fixture.world.update(TICK);
                sounds.tick(TICK);
            }
        }, 1000);
        assertEquals("[]", fixture.errors());
    }

    // ---- sound.listen ----

    @Test
    void theListenerIsOnAnEntityUntilItLeaves() throws Exception {
        write("player", "local Player = {}\nfunction Player:update() sound.listen(self) end\n"
                + "function Player:leave() sound.listen() end\nreturn Player\n");
        start();
        Entity player = fixture.scripted("player", 9, 4, 2, 2, MapProperties.EMPTY);
        ISoundListener listener = sounds.service().getListener();
        fixture.world.update(TICK);
        assertFalse(listener.isOnCamera(), fixture.errors());
        Object target = listener.target();
        sounds.tick(TICK);
        assertEquals(new Vector2f(10, 5), listener.position(new Vector2f()));
        fixture.world.update(TICK);
        assertSame(target, listener.target(), "asked again: nothing made");

        fixture.world.remove(player);
        player.setPosition(100, 100);
        sounds.tick(TICK);
        assertEquals(new Vector2f(10, 5), listener.position(new Vector2f()), "its last point");

        fixture.world.add(player);
        invoke(player, "leave", 0);
        assertTrue(listener.isOnCamera());
    }

    // ---- Reload ----

    private void reload(String fields) throws Exception {
        write("source", declaring(fields, ""));
        fixture.reload("source");
        fixture.world.update(TICK);
        assertEquals("[]", fixture.errors());
    }

    @Test
    void aSoundThatPlayedPlaysItsNewDeclaration() throws Exception {
        Entity entity = source("name = \"long\", loop = true, finishesAlone = true", "");
        SoundComponent before = soundOf(entity);
        sounds.tick(TICK);
        sounds.tick(1);
        ISound old = before.sound();

        // The same declaration: nothing changes
        reload("name = \"long\", loop = true, finishesAlone = true");
        assertSame(before, soundOf(entity));
        assertEquals(ESoundState.PLAYING, old.state());

        reload("name = \"long\", loop = true, volume = 0.5, autoPlay = false");
        SoundComponent after = soundOf(entity);
        assertNotSame(before, after);
        assertEquals(ESoundState.ENDED, old.state(), "cut");
        assertTrue(after.isPlaying(), "whatever its autoPlay");
        assertEquals(1, after.playedSeconds(), "the same sound, on from its position");
        sounds.tick(TICK);
        assertEquals(1, after.sound().playedSeconds());
        assertEquals(0.5f, after.sound().volume());
        assertEquals(1, sounds.service().getUsedVoices());
    }

    @Test
    void anotherSoundPlaysFromItsStartAfterAReload() throws Exception {
        Entity entity = source("name = \"long\", loop = true", "");
        sounds.tick(TICK);
        sounds.tick(0.75f);
        reload("name = \"second\", loop = true");
        assertTrue(soundOf(entity).isPlaying());
        sounds.tick(TICK);
        assertEquals("second", soundOf(entity).sound().name());
        assertEquals(0, soundOf(entity).playedSeconds());
    }

    // The position in a variant says nothing of the next one, that may be shorter
    @Test
    void aDescribedSoundPlaysItsNewVariantFromItsStartAfterAReload() throws Exception {
        Entity entity = source("name = \"described\", loop = true", "");
        sounds.tick(TICK);
        sounds.tick(0.5f);
        String before = soundOf(entity).sound().variant();
        assertNotNull(before);
        assertEquals(0.5f, soundOf(entity).playedSeconds(), EPSILON);
        reload("name = \"described\", loop = true, volume = 0.5");
        assertTrue(soundOf(entity).isPlaying());
        sounds.tick(TICK);
        assertNotEquals(before, soundOf(entity).sound().variant());
        assertEquals(0, soundOf(entity).playedSeconds());
    }

    @Test
    void theScriptGoesToAPositionInItsSound() throws Exception {
        Entity entity = source("name = \"long\", loop = true",
                "function Source:init() self.sound:seek(4) end\n"
                        + "function Source:read() return self.sound:position() end\n"
                        + "function Source:seek(seconds) self.sound:seek(seconds) end");
        sounds.tick(TICK);
        assertEquals(4, invoke(entity, "read", 1).number(0));
        sounds.tick(0.5f);
        assertEquals(4.5, invoke(entity, "read", 1).number(0));
        assertTrue(fixture.call(entity, "seek").arg(8.5).invoke(), fixture.errors());
        assertEquals(8.5, invoke(entity, "read", 1).number(0));
        assertTrue(fixture.call(entity, "seek").arg(11.0).invoke(), fixture.errors());
        assertEquals(1, invoke(entity, "read", 1).number(0), "it loops");

        assertFalse(fixture.call(entity, "seek").arg(-1.0).invoke());
        assertTrue(fixture.errors().contains("sound:seek: "), fixture.errors());
    }

    @Test
    void aSoundThatDidNotPlayStaysSilentAfterAReload() throws Exception {
        Entity entity = source("name = \"long\", loop = true", "");
        sounds.tick(TICK);
        // It still fades out
        soundOf(entity).stop();
        reload("name = \"long\", loop = true, volume = 0.5");
        assertFalse(soundOf(entity).isPlaying());
        sounds.tick(TICK);
        assertEquals(1, sounds.plays(), "the first version only");
        assertTrue(sounds.service().getSounds().isEmpty());
    }

    // The file saved with a wrong value, then corrected
    private void reloadRefusedThen(String fields) throws Exception {
        write("source", declaring("name = \"long\", volume = -1", ""));
        fixture.reload("source");
        fixture.world.update(TICK);
        assertTrue(fixture.errors().contains("volume"), fixture.errors());
        write("source", declaring(fields, ""));
        fixture.reload("source");
        fixture.world.update(TICK);
    }

    @Test
    void aSoundThatDidNotPlayStaysSilentAfterARefusedDeclaration() throws Exception {
        Entity entity = source("name = \"long\", loop = true", "");
        sounds.tick(TICK);
        soundOf(entity).stop();
        reloadRefusedThen("name = \"long\", loop = true, volume = 0.5");
        assertFalse(soundOf(entity).isPlaying());
    }

    @Test
    void aSoundThatPlayedPlaysAgainAfterARefusedDeclaration() throws Exception {
        Entity entity = source("name = \"long\", loop = true, autoPlay = false", "");
        soundOf(entity).play();
        sounds.tick(TICK);
        reloadRefusedThen("name = \"long\", loop = true, autoPlay = false, volume = 0.5");
        assertTrue(soundOf(entity).isPlaying());
    }

    @Test
    void aVersionAcceptedWithoutSoundForgetsTheOneReplaced() throws Exception {
        Entity entity = source("name = \"long\", loop = true", "");
        sounds.tick(TICK);
        soundOf(entity).stop();
        write("source", declaring("name = \"long\", volume = -1", ""));
        fixture.reload("source");
        fixture.world.update(TICK);
        write("source", "local Source = {}\nreturn Source\n");
        fixture.reload("source");
        fixture.world.update(TICK);
        write("source", declaring("name = \"long\", loop = true", ""));
        fixture.reload("source");
        fixture.world.update(TICK);
        assertTrue(soundOf(entity).isPlaying(), "a new sound, which starts");
    }

    @Test
    void aSoundDeclaredByTheNewVersionStarts() throws Exception {
        write("source", "local Source = {}\nreturn Source\n");
        start();
        Entity entity = fixture.scripted("source", 2, 3, 2, 2, MapProperties.EMPTY);
        fixture.world.update(TICK);
        reload("name = \"long\", loop = true");
        assertTrue(soundOf(entity).isPlaying());
    }
}
