package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.graphics.particles.Particles2D;
import io.github.mightycode.mightylib.graphics.particles.Particles2DTestAccess;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.particles.ParticleEffectLoader;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The particles of the scripts: self:burst with its options (entities.burst: ParticleScriptTest of the kit), the
// declarable particles and self.particles, what is refused as an error of the script
@ExtendWith(BareEngineExtension.class)
class ScriptParticlesTest {
    private static final float TICK = 0.1f;

    @TempDir
    Path folder;

    private ScriptedWorldFixture fixture;
    private Entity entity;
    private final List<String> drawn = new ArrayList<>();

    @BeforeEach
    void setUp() throws IOException, InterruptedException {
        write("particles/spark.particles", "{\"emitters\": {\"spark\": {\"burst\": 3, \"lifetime\": 100}}}");
        write("particles/smoke.particles", "{\"emitters\": {\"smoke\": {\"rate\": 10, \"regular\": true, "
                + "\"lifetime\": 100}}}");
        write("particles/mark.particles",
                "{\"emitters\": {\"mark\": {\"burst\": 1, \"space\": \"frame\"}}}");
        write("scripts/bomb.lua", "local Bomb = {}\n"
                + "function Bomb:own(dx, dy) self:burst(\"spark\", dx, dy) end\n"
                + "function Bomb:optioned(dx, dy) self:burst(\"spark\", dx, dy, { layer = 7, depth = 2.5, "
                + "rotation = 90, scale = 2, scaleY = 3, tint = \"#ff0000\", velocityX = 5, velocityY = -5 }) end\n"
                + "function Bomb:named(name) self:burst(name, 0, 0) end\n"
                + "function Bomb:unknown() self:burst(\"spark\", 0, 0, { colour = 1 }) end\n"
                + "function Bomb:badTint() self:burst(\"spark\", 0, 0, { tint = \"red\" }) end\n"
                + "function Bomb:badScale() self:burst(\"spark\", 0, 0, { scale = 0 }) end\n"
                + "function Bomb:follow() self:burst(\"spark\", 0, 0, { attachTo = self }) end\n"
                + "return Bomb\n");
        write("scripts/torch.lua", "local Torch = {}\n"
                + "Torch.components = { particles = { effect = \"smoke\", offset = {1, 2}, rate = 2 } }\n"
                + "function Torch:start() self.particles:start() end\n"
                + "function Torch:stop() self.particles:stop() end\n"
                + "function Torch:setRate(rate) self.particles:setRate(rate) end\n"
                + "function Torch:state() return self.particles:isEmitting(), self.particles:rate() end\n"
                + "return Torch\n");
        write("scripts/dusty.lua", "local Dusty = {}\n"
                + "Dusty.components = function(props) return { particles = { effect = props.Particles, fill = true, "
                + "rate = 0.5 } } end\nreturn Dusty\n");
        for (String[] wrong : new String[][]{{"none", ""}, {"absent", "effect = \"nope\""},
                {"offset", "effect = \"smoke\", offset = {1}"}, {"rate", "effect = \"smoke\", rate = -1"},
                {"field", "effect = \"smoke\", colour = 1"}, {"frame", "effect = \"mark\""},
                {"fill", "effect = \"smoke\", fill = true, offset = {1, 2}"},
                {"fillType", "effect = \"smoke\", fill = 3"}})
            write("scripts/wrong/" + wrong[0] + ".lua", "local Wrong = {}\n"
                    + "Wrong.components = { particles = { " + wrong[1] + " } }\nreturn Wrong\n");
        fixture = new ScriptedWorldFixture(folder, registry -> {}, List.of(new ParticleEffectLoader()));
        Particles2DTestAccess.onGroupDrawn(particles(), drawn::add);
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

    private Particles2D particles() {
        return fixture.world.particles();
    }

    private void bomb() {
        entity = fixture.scripted("bomb", 100, 50, 4, 4, MapProperties.EMPTY);
        entity.setLayer(3);
        entity.setDepth(1);
        fixture.world.update(TICK);
    }

    private void refused(String function, String expected) {
        assertFalse(fixture.call(entity, function).invoke(), function);
        assertTrue(fixture.errors().contains(expected), fixture.errors());
        assertEquals(0, particles().aliveCount(), "nothing born");
    }

    @Test
    void aBurstIsBornAtAnOffsetAtTheLayerAndTheDepthOfItsEntity() {
        bomb();
        assertTrue(fixture.call(entity, "own").arg(2.0).arg(0.0).invoke(), fixture.errors());
        assertEquals(3, particles().aliveCount());
        assertEquals(102, Particles2DTestAccess.newestX(particles(), "spark"));
        fixture.world.draw();
        assertEquals(List.of("spark 3/1.0"), drawn);
        fixture.world.remove(entity);
        fixture.world.update(TICK);
        assertEquals(3, particles().aliveCount(), "in no group: they end their life");
    }

    @Test
    void theOptionsOfABurst() {
        bomb();
        assertTrue(fixture.call(entity, "optioned").arg(-80.0).arg(-20.0).invoke(), fixture.errors());
        assertEquals(20, Particles2DTestAccess.newestX(particles(), "spark"));
        fixture.world.draw();
        assertEquals(List.of("spark 7/2.5"), drawn);
        fixture.world.update(TICK);
        assertEquals(20.5f, Particles2DTestAccess.newestX(particles(), "spark"), 1e-4f, "its velocity");
        assertEquals("[]", fixture.errors());
    }

    @Test
    void aRefusedBurstIsAnErrorOfTheScript() {
        bomb();
        refused("unknown", "burst: options.colour: unknown option (layer, depth,");
        refused("follow", "burst: options.attachTo: unknown option");
        refused("badTint", "burst: options.tint: \"#rrggbb\"");
        refused("badScale", "a scale above 0 expected");
        for (String[] named : new String[][]{{"nope", "burst: no particle effect 'nope'"},
                {"smoke", "emits without end"}, {"mark", "in a frame"}}) {
            assertFalse(fixture.call(entity, "named").arg(named[0]).invoke(), named[0]);
            assertTrue(fixture.errors().contains(named[1]), fixture.errors());
        }
        assertTrue(fixture.errors().contains("scripts/bomb.lua:5: "), "at its line: " + fixture.errors());
        assertEquals(0, particles().aliveCount());
    }

    @Test
    void theDeclaredParticlesFollowTheirEntity() {
        entity = fixture.scripted("torch", 10, 20, 4, 4, MapProperties.EMPTY);
        ParticleComponent component = entity.component(ParticleComponent.class);
        assertNotNull(component, fixture.errors());
        fixture.world.update(TICK);
        assertNotNull(component.stream());
        assertEquals(11, component.stream().x());
        assertEquals(22, component.stream().y());
        for (int i = 0; i < 9; ++i)
            fixture.world.update(TICK);
        assertEquals(20, particles().aliveCount(), 1, "twice the rate of the effect");

        assertTrue(fixture.call(entity, "stop").invoke(), fixture.errors());
        int alive = particles().aliveCount();
        fixture.world.update(1);
        assertEquals(alive, particles().aliveCount());
        assertTrue(fixture.call(entity, "setRate").arg(1.0).invoke(), fixture.errors());
        assertTrue(fixture.call(entity, "start").invoke(), fixture.errors());
        fixture.world.update(1);
        assertEquals(alive + 10, particles().aliveCount(), 1);

        IScriptCall state = fixture.call(entity, "state");
        assertTrue(state.invoke(2), fixture.errors());
        assertTrue(state.bool(0));
        assertEquals(1, state.number(1));
        assertFalse(fixture.call(entity, "setRate").arg(-1.0).invoke());
        assertTrue(fixture.errors().contains("particles:setRate: a rate scale of 0 or more expected"),
                fixture.errors());
    }

    @Test
    void theDeclaredParticlesFillTheBoxOfTheirEntity() {
        entity = fixture.scripted("dusty", 10, 20, 4, 5, MapProperties.builder().string("Particles", "smoke").build());
        ParticleComponent component = entity.component(ParticleComponent.class);
        assertNotNull(component, fixture.errors());
        assertTrue(component.isFilling());
        for (int i = 0; i < 10; ++i)
            fixture.world.update(TICK);
        assertEquals(12, component.stream().x(), "its middle");
        assertEquals(100, particles().aliveCount(), 1, "10 per second and per square unit, at half its rate");
        assertEquals("[]", fixture.errors());
    }

    @Test
    void aWrongDeclarationDisablesTheScriptAtItsLine() {
        for (String[] wrong : new String[][]{{"none", "effect: the name of a particle effect is required"},
                {"absent", "effect: no particle effect 'nope'"}, {"offset", "offset: {x, y}"},
                {"rate", "rate: a rate scale of 0 or more"}, {"field", "colour: unknown field"},
                {"frame", "effect: 'mark' places particles in a frame"},
                {"fill", "fill: the whole box of the entity, no offset"}, {"fillType", "fill: "}}) {
            Entity made = fixture.scripted("wrong/" + wrong[0], 0, 0, 1, 1, MapProperties.EMPTY);
            ScriptComponent script = made.component(ScriptComponent.class);
            assertTrue(script.isDisabled(), wrong[0]);
            assertTrue(script.failure().startsWith("scripts/wrong/" + wrong[0] + ".lua:2: components.particles"),
                    script.failure());
            assertTrue(script.failure().contains(wrong[1]), script.failure());
        }
    }
}
