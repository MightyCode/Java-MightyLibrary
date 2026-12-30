package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.graphics.particles.Particles2D;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.particles.ParticleEffectLoader;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.LogEntry;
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
import java.util.stream.Collectors;

import static io.github.mightycode.mightylib.entities.MapSoundFactoryTest.room;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The particle objects of a map made by the factory of the engine: properties read, defaults, the box filled at once
// when the room appears, an invalid or unknown property said and its default kept
@ExtendWith(BareEngineExtension.class)
class MapParticlesFactoryTest {
    private static final float TICK = 1 / 60f;

    @TempDir
    Path folder;

    private ScriptedWorldFixture fixture;

    @BeforeEach
    void setUp() throws IOException, InterruptedException {
        write("particles/dust.particles",
                "{\"emitters\": {\"dust\": {\"rate\": 1, \"regular\": true, \"warmUp\": 2, \"lifetime\": 2}}}");
        write("scripts/quiet.lua", "return {}\n");
        fixture = new ScriptedWorldFixture(folder, registry -> {}, List.of(new ParticleEffectLoader()));
        fixture.world.setFactories(EntityFactories.builder().add("Dust", new MapParticlesFactory()).build());
    }

    @AfterEach
    void tearDown() {
        fixture.close();
    }

    private void write(String path, String content) throws IOException {
        Path file = folder.resolve(path);
        Files.createDirectories(file.getParent());
        Files.write(file, content.getBytes(StandardCharsets.UTF_8));
    }

    private static MapObject.Builder object(int id) {
        return MapObject.builder(id).className("Dust");
    }

    private static MapProperties.Builder named(String effect) {
        return MapProperties.builder().string("Particles", effect);
    }

    private ParticleComponent particlesOf(int id) {
        Entity entity = fixture.world.find(new EntityId("room", id));
        assertNotNull(entity, "object " + id);
        return entity.component(ParticleComponent.class);
    }

    private Particles2D particles() {
        return fixture.world.particles();
    }

    private List<String> warnings() {
        return fixture.logs.stream().filter(entry -> entry.level() == ELogLevel.WARNING
                && entry.message().contains("Particles object")).map(LogEntry::message).collect(Collectors.toList());
    }

    @Test
    void anObjectWithOnlyItsEffectFillsItsBoxAsSoonAsTheRoomAppears() {
        fixture.world.spawnMap(fixture.world.instance(room(object(1).rectangle(16, 0, 20, 10).properties(named("dust").build()).build())),
                0, 0);
        ParticleComponent component = particlesOf(1);
        assertTrue(component.isFilling());
        assertEquals(1, component.rate());
        fixture.world.update(TICK);
        assertEquals(400, particles().aliveCount(), 5, "one per second and per square unit, 2 seconds of life");
        assertEquals(26, component.stream().x());
        for (int i = 0; i < 180; ++i)
            fixture.world.update(TICK);
        assertEquals(400, particles().aliveCount(), 5);
        assertEquals(0, particles().refusedCount());
        assertEquals(List.of(), warnings());
    }

    @Test
    void thePropertiesOfTheObjectMakeTheEmitter() {
        fixture.world.spawnMap(fixture.world.instance(room(
                object(1).rectangle(0, 0, 10, 10).properties(named("dust").decimal("Rate", 0.5).build()).build(),
                object(2).rectangle(0, 0, 10, 10).properties(named("dust").integer("Rate", 3).bool("Fill", false)
                        .build()).build(),
                object(3).point(5, 5).properties(named("dust").string("LuaScript", "quiet").build()).build())), 0, 0);
        assertEquals(0.5f, particlesOf(1).rate());
        assertTrue(particlesOf(1).isFilling());
        assertEquals(3, particlesOf(2).rate());
        assertFalse(particlesOf(2).isFilling());
        assertFalse(particlesOf(3).isFilling(), "a point: the shape of the effect");
        assertEquals(List.of(), warnings(), "its script too is a known property");
        fixture.world.update(TICK);
        assertEquals(5, particlesOf(3).stream().x());
        assertEquals(100 + 6 + 2, particles().aliveCount(), 3);
    }

    @Test
    void anObjectWithoutEffectIsAnEntityWithoutParticles() {
        fixture.world.spawnMap(fixture.world.instance(room(object(1).name("mute").rectangle(0, 0, 4, 4).build(),
                object(2).rectangle(0, 0, 4, 4).properties(named("").build()).build(),
                object(3).rectangle(0, 0, 4, 4).properties(MapProperties.builder().integer("Particles", 3).build())
                        .build(),
                object(4).rectangle(0, 0, 4, 4).properties(named("smoke").build()).build())), 0, 0);
        for (int id = 1; id <= 4; ++id)
            assertNull(particlesOf(id));
        assertEquals(4, warnings().size(), warnings().toString());
        assertTrue(warnings().get(0).startsWith("Particles object 1 (mute): no Particles"), warnings().get(0));
        assertTrue(warnings().get(3).endsWith("no particle effect 'smoke', nothing is born"), warnings().get(3));
    }

    @Test
    void anInvalidOrUnknownPropertyIsSaidAndItsDefaultKept() {
        fixture.world.spawnMap(fixture.world.instance(room(object(1).name("wrong").rectangle(0, 0, 4, 4).properties(named("dust")
                        .decimal("Rate", -1).string("Fill", "yes").integer("Density", 2).build()).build(),
                object(2).name("wrong").point(0, 0).properties(named("dust").string("Rate", "much").bool("Fill", true)
                        .build()).build())), 0, 0);
        assertEquals(1, particlesOf(1).rate());
        assertTrue(particlesOf(1).isFilling());
        assertEquals(1, particlesOf(2).rate());
        assertFalse(particlesOf(2).isFilling());
        List<String> warnings = warnings();
        String[] expected = {"1 (wrong): unknown property Density", "1 (wrong): Rate: ", "1 (wrong): Fill is not a bool",
                "2 (wrong): Rate is not a number", "2 (wrong): Fill needs a box"};
        for (String start : expected)
            assertEquals(1, warnings.stream().filter(line -> line.startsWith("Particles object " + start)).count(),
                    start + " in " + warnings);
        assertEquals(expected.length, warnings.size(), warnings.toString());
    }

    @Test
    void aShapeThatIsNotABoxIsSaid() {
        fixture.world.spawnMap(fixture.world.instance(room(
                object(1).rectangle(0, 0, 8, 4).rotation(30).properties(named("dust").build()).build(),
                object(2).polygon(0, 0, new float[]{0, 0, 8, 0, 8, 4}).properties(named("dust").build()).build(),
                object(3).ellipse(0, 0, 8, 4).properties(named("dust").build()).build())), 0, 0);
        assertEquals(3, warnings().size(), warnings().toString());
        fixture.world.update(TICK);
        assertEquals(3 * 64, particles().aliveCount(), 8);
    }
}
