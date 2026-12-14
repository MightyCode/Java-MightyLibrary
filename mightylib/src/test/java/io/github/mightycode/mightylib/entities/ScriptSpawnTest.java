package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.internal.EngineScriptModules;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.IScriptRef;
import io.github.mightycode.mightylib.utils.ELogLevel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/*
 * The entities a script creates (scripts of declared/scripts/spawn): self:spawn relative to the caller, entities.spawn
 * absolute, the props read in init (an entity as a link), the group, layer and depth of the caller, no map id, the
 * errors at the line (script not loaded, nested props, outside of a call of an entity).
 */
@ExtendWith(BareEngineExtension.class)
class ScriptSpawnTest {
    private ScriptedWorldFixture fixture;
    private EntityWorld world;

    @BeforeEach
    void setUp() throws InterruptedException {
        fixture = new ScriptedWorldFixture("declared",
                registry -> EngineScriptModules.Register(registry.scripting(), () -> null, null, () -> null));
        world = fixture.world;
    }

    @AfterEach
    void tearDown() {
        fixture.close();
    }

    // The spawner at (10, 20), in a group of the world, layer 2 and depth 0.5
    private Entity spawner(EntityGroup group) {
        Entity spawner = new Entity("spawner").setBox(10, 20, 8, 8);
        spawner.setLayer(2).setDepth(0.5f);
        if (group != null) {
            spawner.setGroup(group);
            group.addEntity(spawner);
        }
        spawner.add(new ScriptComponent("spawn/spawner", MapProperties.EMPTY));
        world.add(spawner);
        return spawner;
    }

    private List<Entity> shots() {
        return world.entities().stream().filter(entity -> {
            ScriptComponent script = entity.component(ScriptComponent.class);
            return script != null && script.script().equals("spawn/shot");
        }).collect(Collectors.toList());
    }

    @Test
    void relativeWithPropsAndAbsoluteWithout() {
        EntityGroup group = new EntityGroup(world, "room", null, 0, 0);
        Entity spawner = spawner(group);
        world.update(1 / 60f);
        List<Entity> shots = shots();
        assertEquals(2, shots.size(), fixture.errors());
        Entity made = shots.get(0);
        Entity absolute = shots.get(1);

        assertEquals(14, made.x());
        assertEquals(22, made.y());
        assertEquals(2, made.width());
        assertEquals(1, made.height());
        assertEquals(5, made.layer(), "the layer of the props");
        assertEquals(0.5f, made.depth(), "the depth of the caller");
        assertNull(made.id(), "no map id");
        assertSame(group, made.group());
        assertEquals(100, absolute.x());
        assertEquals(50, absolute.y());
        assertEquals(2, absolute.layer(), "the layer of the caller");

        IScriptCall seen = fixture.call(made, "seen");
        assertTrue(seen.invoke(3), fixture.errors());
        assertEquals(3, seen.integer(0));
        assertEquals("spawner", seen.string(1), "an entity of the props read as a link");
        assertEquals("fresh", seen.string(2), "a field written by the creator before init");

        assertFalse(fixture.call(made, "readSaved").invoke(1), "no saved state without map id");
        assertTrue(fixture.messages(ELogLevel.ERROR).stream().anyMatch(line -> line.contains("self.saved: the "
                + "entity has no map id")), fixture.errors());

        // Removed with its room; one removed before leaves the group
        absolute.removeFromWorld();
        assertFalse(group.entities().contains(absolute));
        world.removeGroup(group);
        assertFalse(made.isInWorld());
        assertFalse(spawner.isInWorld());
    }

    @Test
    void theErrorsAtTheLine() {
        Entity spawner = spawner(null);
        assertFalse(fixture.call(spawner, "missing").invoke());
        assertFalse(fixture.call(spawner, "nested").invoke());
        List<String> errors = fixture.messages(ELogLevel.ERROR);
        assertTrue(errors.stream().anyMatch(line -> line.contains("spawner.lua:14: spawn: the script 'spawn/nothere' "
                + "is not loaded: write its name in the text of the script (spawn(\"spawn/nothere\", ...)) or load "
                + "it in a batch")), errors.toString());
        assertTrue(errors.stream().anyMatch(line -> line.contains("spawner.lua:18: self:spawn: argument 4 (props): field "
                + "'inner'")), errors.toString());
        assertTrue(shots().isEmpty());

        IScriptRef outside = fixture.service.load("scripts/outside.lua",
                "return { run = function() entities.spawn('spawn/shot', 0, 0) end }".getBytes(StandardCharsets.UTF_8));
        assertFalse(outside.function("run").invoke());
        assertTrue(fixture.messages(ELogLevel.ERROR).stream().anyMatch(line -> line.contains("scripts/outside.lua:1: "
                + "no entity world here")), fixture.errors());
        outside.release();
    }

    private Entity looter(EntityGroup group, boolean tryEffect) {
        Entity looter = new Entity("looter").setBox(0, 0, 8, 8);
        if (group != null) {
            looter.setGroup(group);
            group.addEntity(looter);
        }
        looter.add(new ScriptComponent("spawn/looter", MapProperties.builder().bool("tryEffect", tryEffect).build()));
        world.add(looter);
        return looter;
    }

    // An entity destroyed leaves its loot; a room removed or a world cleared keeps nothing of what its onRemoved
    // creates (it would stay in the world after its room)
    @Test
    void nothingIsCreatedWhileTheRoomIsRemovedOrTheWorldCleared() {
        EntityGroup room = new EntityGroup(world, "room", null, 0, 0);
        looter(room, false).removeFromWorld();
        world.update(1 / 60f);
        assertEquals(1, shots().size(), "the loot of an entity destroyed");
        assertSame(room, shots().get(0).group());

        looter(room, true);
        world.removeGroup(room);
        world.update(1 / 60f);
        assertTrue(shots().isEmpty(), fixture.errors());
        assertEquals(0, world.size());
        assertTrue(room.entities().isEmpty());

        looter(null, true);
        looter(null, true);
        world.clear();
        world.update(1 / 60f);
        assertEquals(0, world.size(), fixture.errors());
        assertTrue(fixture.messages(ELogLevel.ERROR).isEmpty(), fixture.errors());
    }

    // An entity made outside of a pass waits for the end of the next update: its room removed meanwhile takes it
    @Test
    void anEntityWaitingToEnterLeavesWithItsRoom() {
        EntityGroup room = new EntityGroup(world, "room", null, 0, 0);
        Entity spawner = spawner(room);
        assertTrue(fixture.call(spawner, "makeOne").invoke(), fixture.errors());
        assertTrue(shots().isEmpty(), "not entered yet");
        assertEquals(2, room.entities().size());

        world.removeGroup(room);
        assertTrue(room.entities().isEmpty());
        world.update(1 / 60f);
        assertEquals(0, world.size());
    }

    // A script that creates itself in its init grows by one entity per update, each update ends
    @Test
    void aScriptCreatingItselfInItsInitGrowsByOnePerUpdate() {
        fixture.scripted("spawn/selfmaker", 0, 0, 1, 1, MapProperties.EMPTY);
        assertEquals(1, world.size());
        world.update(1 / 60f);
        assertEquals(2, world.size());
        world.update(1 / 60f);
        assertEquals(3, world.size());
        world.clear();
        assertEquals(0, world.size());
        world.update(1 / 60f);
        assertEquals(0, world.size(), "the one waiting for the next update left with the others");
        assertTrue(fixture.messages(ELogLevel.ERROR).isEmpty(), fixture.errors());
    }

    @Test
    void theValuesOfPropsAndPositionsRefused() {
        Entity spawner = spawner(null);
        for (String refused : new String[]{"badDepth", "badLayer", "farLayer", "badWidth", "badPosition"})
            assertFalse(fixture.call(spawner, refused).invoke(), refused);
        String errors = fixture.errors();
        assertTrue(errors.contains("spawn: props.depth: a finite number expected, got NaN"), errors);
        assertTrue(errors.contains("spawn: props.layer: an integer expected"), errors);
        assertTrue(errors.contains("spawn: props.layer: 1099511627776 is outside of the range of an int"), errors);
        assertTrue(errors.contains("spawn: props.width: 0 or more, got -1.0"), errors);
        assertTrue(errors.contains("spawn: a finite position expected, got NaN, 0.0"), errors);
        assertEquals(1, world.size(), "nothing made, nothing waiting");
        world.update(1 / 60f);
        assertEquals(3, world.size(), "only the two of the update of the spawner");
    }

    // The scripts of the folder scripted, one of them broken
    @Test
    void aScriptThatFailedToLoadIsRefused() throws InterruptedException {
        try (ScriptedWorldFixture scripted = new ScriptedWorldFixture("scripted",
                registry -> EngineScriptModules.Register(registry.scripting(), () -> null, null, () -> null))) {
            Entity caller = scripted.scripted("test/spawnsbroken", 0, 0, 8, 8, MapProperties.EMPTY);
            assertFalse(scripted.call(caller, "run").invoke());
            assertTrue(scripted.errors().contains("spawnsbroken.lua:5: spawn: the script 'broken/syntax' failed to "
                    + "load"), scripted.errors());
            assertEquals(1, scripted.world.size());
        }
    }

    @Test
    void anEffectOfAnUnknownSetIsRefusedBeforeAnythingIsMade() {
        Entity effecter = fixture.scripted("spawn/effecter", 0, 0, 8, 8, MapProperties.EMPTY);
        int size = world.size();
        assertFalse(fixture.call(effecter, "unknownSet").invoke());
        assertTrue(fixture.messages(ELogLevel.ERROR).stream().anyMatch(line -> line.contains("effecter.lua:5: effect: "
                + "no set of animations 'nope'")), fixture.errors());
        assertEquals(size, world.size(), "nothing made");
    }
}
