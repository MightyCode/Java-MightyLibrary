package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.ArrayArcadeGrid;
import io.github.mightycode.mightylib.physics.arcade.EArcadeCell;
import io.github.mightycode.mightylib.physics.arcade.EArcadeRole;
import io.github.mightycode.mightylib.physics.arcade.EArcadeSide;
import io.github.mightycode.mightylib.physics.arcade.IArcadeListener;
import io.github.mightycode.mightylib.resources.map.MapProperties;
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

import static org.junit.jupiter.api.Assertions.*;

// The events of the body of an entity, told during its update: the listener of the component in Java, the callbacks
// onBodyHit, onLand, onLeaveGround, onCrush and onEmbed of a script
@ExtendWith(BareEngineExtension.class)
class EntityBodyEventsTest {
    private static final float TICK = 1 / 60f;

    // Writes what it is told; its name for the other entities
    private static final String CRATE = String.join("\n",
            "local S = {}",
            "S.components = { body = {} }",
            "local function add(self, text) self.told = (self.told or '') .. text .. ';' end",
            "local function name(e) return e and e:name() or 'nil' end",
            "function S:onBodyHit(side, speed, other)",
            "  add(self, 'hit ' .. side .. ' ' .. math.floor(speed) .. ' ' .. name(other))",
            "end",
            "function S:onLand() add(self, 'land') if self.jumps then self.body:move(0, -4) end end",
            "function S:onLeaveGround() add(self, 'leave') end",
            "function S:onCrush(solid) add(self, 'crush ' .. name(solid)) end",
            "function S:onEmbed() add(self, 'embed') end",
            "function S:jumpy() self.jumps = true end",
            "function S:take() local told = self.told or '' self.told = nil return told end",
            "return S", "");

    @TempDir
    Path folder;

    private final ArcadeWorld2D physics = new ArcadeWorld2D();
    private final List<String> log = new ArrayList<>();
    private ScriptedWorldFixture fixture;
    private EntityWorld world;

    @BeforeEach
    void setUp() throws IOException, InterruptedException {
        Files.createDirectories(folder.resolve("scripts"));
        Files.write(folder.resolve("scripts/crate.lua"), CRATE.getBytes(StandardCharsets.UTF_8));
        // Without any callback: nothing to call
        Files.write(folder.resolve("scripts/mute.lua"), "return { components = { body = {} } }\n"
                .getBytes(StandardCharsets.UTF_8));
        fixture = new ScriptedWorldFixture(folder, registry -> { });
        world = fixture.world;
        world.setPhysics(physics);
    }

    @AfterEach
    void tearDown() {
        fixture.close();
    }

    private Entity crate(String script, float x, float y) {
        Entity crate = fixture.scripted(script, x, y, 8, 8, MapProperties.EMPTY);
        assertNotNull(crate.component(ArcadeBodyComponent.class), fixture.errors());
        return crate;
    }

    private static ArcadeBody bodyOf(Entity entity) {
        return entity.component(ArcadeBodyComponent.class).body();
    }

    private Entity solid(String name, float x, float y, float width, float height) {
        Entity solid = new Entity(name).setBox(x, y, width, height);
        solid.add(new ArcadeBodyComponent(physics, EArcadeRole.KINEMATIC));
        world.add(solid);
        return solid;
    }

    private String told(Entity entity) {
        IScriptCall call = fixture.call(entity, "take");
        assertTrue(call.invoke(1), fixture.errors());
        return call.string(0);
    }

    private void tick() {
        physics.step(TICK);
        world.update(TICK);
    }

    // Notes the events, with the place of the entity when it is told
    private IArcadeListener listener(Entity entity) {
        return new IArcadeListener() {
            @Override
            public void onHit(ArcadeBody body, EArcadeSide side, float speed, ArcadeBody other, int column, int row) {
                log.add("hit " + side + " at " + entity.x());
            }

            @Override
            public void onLand(ArcadeBody body) {
                log.add("land");
            }

            @Override
            public void onLeaveGround(ArcadeBody body) {
                log.add("leave");
            }
        };
    }

    @Test
    void theScriptIsToldAtTheUpdateAfterTheStep() {
        solid("wall", 20, 0, 8, 8);
        Entity crate = crate("crate", 0, 0);
        bodyOf(crate).setVelocityX(1200);
        physics.step(TICK);
        assertEquals("", told(crate), "during the step, nothing yet");
        world.update(TICK);
        assertEquals("hit right 1200 wall;", told(crate), fixture.errors());
        tick();
        assertEquals("", told(crate), "once");
    }

    @Test
    void aTileLandingAndLeavingTheGround() {
        ArrayArcadeGrid grid = new ArrayArcadeGrid(10, 10, 16);
        grid.fill(0, 2, 10, 1, EArcadeCell.SOLID);
        physics.setGrid(grid).setGravity(0, 600);
        Entity crate = crate("crate", 20, 20);
        for (int i = 0; i < 30; ++i)
            tick();
        String landed = told(crate);
        assertTrue(landed.startsWith("hit bottom ") && landed.endsWith(" nil;land;"), landed);

        bodyOf(crate).setVelocityY(-200);
        tick();
        assertEquals("leave;", told(crate));
    }

    @Test
    void aCallbackMayMoveTheBody() {
        ArrayArcadeGrid grid = new ArrayArcadeGrid(10, 10, 16);
        grid.fill(0, 2, 10, 1, EArcadeCell.SOLID);
        physics.setGrid(grid);
        Entity crate = crate("crate", 20, 24);
        assertTrue(fixture.call(crate, "jumpy").invoke(), fixture.errors());
        tick();
        assertEquals("land;", told(crate), "on the ground at its first step: " + fixture.errors());
        assertEquals(20, crate.y(), "moved by its callback, refused during a step");
    }

    @Test
    void crushedAndCaughtInTheGrid() {
        ArrayArcadeGrid grid = new ArrayArcadeGrid(10, 10, 16);
        grid.fill(4, 0, 1, 3, EArcadeCell.SOLID);
        physics.setGrid(grid);
        Entity crate = crate("crate", 54, 20);
        Entity press = solid("press", 40, 16, 12, 16);
        bodyOf(press).moveBy(8, 0);
        tick();
        assertTrue(told(crate).contains("crush press;"), fixture.errors());

        Entity other = crate("crate", 100, 100);
        tick();
        told(other);
        grid.set(6, 6, EArcadeCell.SOLID);
        tick();
        assertEquals("embed;", told(other));
    }

    @Test
    void theListenerOfTheComponentAndTheOneOfTheWorld() {
        solid("wall", 20, 0, 8, 8);
        Entity crate = new Entity("java").setBox(0, 0, 8, 8);
        ArcadeBodyComponent component = crate.add(new ArcadeBodyComponent(physics, EArcadeRole.ACTOR));
        assertSame(component, component.setListener(listener(crate)));
        world.add(crate);
        physics.setListener(new IArcadeListener() {
            @Override
            public void onHit(ArcadeBody body, EArcadeSide side, float speed, ArcadeBody other, int column, int row) {
                log.add("world");
            }
        });
        component.body().setVelocityX(1200);
        tick();
        assertEquals(List.of("world", "hit RIGHT at 12.0"), log, "the entity is at the place of the step");

        component.setListener(null);
        component.body().setPosition(0, 0);
        tick();
        component.body().setVelocityX(1200);
        tick();
        assertEquals(List.of("world", "hit RIGHT at 12.0", "world"), log);
    }

    @Test
    void outOfTheActiveAreaNothingIsTold() {
        solid("wall", 220, 0, 8, 8);
        Entity crate = crate("crate", 200, 0);
        world.setActiveArea(0, 0, 100, 100);
        tick();
        bodyOf(crate).setVelocityX(1200);
        tick();
        world.setActiveArea(150, 0, 100, 100);
        tick();
        assertEquals("", told(crate), "hit while it was asleep");
    }

    @Test
    void removedByItsListenerItIsToldNothingMore() {
        ArrayArcadeGrid grid = new ArrayArcadeGrid(10, 10, 16);
        grid.fill(0, 2, 10, 1, EArcadeCell.SOLID);
        physics.setGrid(grid);
        Entity crate = new Entity("java").setBox(20, 20, 8, 8);
        ArcadeBodyComponent component = crate.add(new ArcadeBodyComponent(physics, EArcadeRole.ACTOR));
        component.setListener(new IArcadeListener() {
            @Override
            public void onHit(ArcadeBody body, EArcadeSide side, float speed, ArcadeBody other, int column, int row) {
                log.add("hit");
                world.remove(crate);
            }

            @Override
            public void onLand(ArcadeBody body) {
                log.add("land");
            }
        });
        world.add(crate);
        component.body().setVelocityY(1200);
        tick();
        assertEquals(List.of("hit"), log);
        assertNull(crate.world());

        // Back in the world: what was left is forgotten
        crate.setPosition(20, 0);
        world.add(crate);
        world.update(TICK);
        assertEquals(List.of("hit"), log);
    }

    @Test
    void aWorldOfEntitiesNotUpdatedKeepsABoundedCount() {
        Entity crate = new Entity("java").setBox(0, 0, 8, 8);
        ArcadeBodyComponent component = crate.add(new ArcadeBodyComponent(physics, EArcadeRole.ACTOR));
        component.setListener(listener(crate));
        world.add(crate);
        ArrayArcadeGrid grid = new ArrayArcadeGrid(4, 4, 8);
        grid.fill(0, 1, 4, 1, EArcadeCell.SOLID);
        physics.setGrid(grid);
        for (int i = 0; i < 200; ++i) {
            component.body().setPosition(0, i % 2 == 0 ? 0 : -20);
            physics.step(TICK);
        }
        world.update(TICK);
        assertEquals(64, log.size());
        assertEquals("land", log.get(0));
        assertEquals("leave", log.get(1));
    }

    @Test
    void aScriptWithoutCallback() {
        solid("wall", 20, 0, 8, 8);
        Entity crate = crate("mute", 0, 0);
        bodyOf(crate).setVelocityX(1200);
        tick();
        assertEquals(12, crate.x());
        assertEquals("[]", fixture.errors());
    }
}
