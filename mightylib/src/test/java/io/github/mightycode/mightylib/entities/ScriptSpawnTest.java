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
