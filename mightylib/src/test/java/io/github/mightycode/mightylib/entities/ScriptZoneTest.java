package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.EArcadeRole;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.IScriptRef;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static io.github.mightycode.mightylib.physics.CollisionCategories.ACTOR_BIT;
import static io.github.mightycode.mightylib.physics.CollisionCategories.SOLID_BIT;
import static org.junit.jupiter.api.Assertions.*;

// The declarable zone of the scripts: its fields, self.zone, onZoneEnter and onZoneExit, the reload of the script
@ExtendWith(BareEngineExtension.class)
class ScriptZoneTest {
    private static final float TICK = 1 / 60f;

    // A zone that writes its version with what it is told
    private static String Version(String version, String zone) {
        return String.join("\n",
                "local Z = {}",
                "Z.components = { zone = " + zone + " }",
                "function Z:onZoneEnter(other) self.told = (self.told or '') .. '" + version + "+' .. other:name() .. ';' "
                        + "end",
                "function Z:onZoneExit(other) self.told = (self.told or '') .. '" + version + "-' .. (other and "
                        + "other:name() or 'nil') .. ';' end",
                "function Z:take() local told = self.told or '' self.told = nil return told end",
                "return Z", "");
    }

    @TempDir
    Path folder;

    private final ArcadeWorld2D physics = new ArcadeWorld2D();
    private ScriptedWorldFixture fixture;

    @AfterEach
    void tearDown() {
        if (fixture != null)
            fixture.close();
    }

    private void declared() throws InterruptedException {
        fixture = new ScriptedWorldFixture("declared", registry -> { });
        fixture.world.setPhysics(physics);
    }

    private Entity plate(String script) {
        return fixture.scripted(script, 0, 0, 16, 8, MapProperties.EMPTY);
    }

    private Entity body(String name, EArcadeRole role, float x) {
        Entity entity = new Entity(name).setBox(x, 0, 8, 8);
        entity.add(new ArcadeBodyComponent(physics, role));
        fixture.world.add(entity);
        return entity;
    }

    private static ArcadeBody bodyOf(Entity entity) {
        return entity.component(ArcadeBodyComponent.class).body();
    }

    private String told(Entity entity) {
        IScriptCall call = fixture.call(entity, "take");
        assertTrue(call.invoke(1), fixture.errors());
        return call.string(0);
    }

    // What the script was told by one tick
    private String tick(Entity entity) {
        physics.step(TICK);
        fixture.world.update(TICK);
        return told(entity);
    }

    @Test
    void theFieldsAndTheCallbacks() throws Exception {
        declared();
        Entity plate = plate("zone/plate");
        ArcadeZoneComponent zone = plate.component(ArcadeZoneComponent.class);
        assertNotNull(zone, fixture.errors());
        assertEquals(ACTOR_BIT | SOLID_BIT, zone.detects());
        assertEquals(-2, zone.zone().x());
        assertEquals(20, zone.zone().width());

        Entity a = body("a", EArcadeRole.ACTOR, 0);
        Entity crate = body("crate", EArcadeRole.KINEMATIC, 10);
        assertEquals("+a;+crate;", tick(plate));
        assertEquals("", tick(plate));
        bodyOf(crate).setPosition(100, 0);
        assertEquals("-crate;", tick(plate));
        // Gone from its world
        fixture.world.remove(a);
        assertEquals("-nil;", tick(plate));
    }

    @Test
    void theListenerOfTheGameBeforeTheScriptUntilTheEntityIsGone() throws Exception {
        declared();
        Entity plate = plate("zone/plate");
        Entity a = body("a", EArcadeRole.ACTOR, 0);
        plate.component(ArcadeZoneComponent.class).setListener(new IZoneListener() {
            @Override
            public void onZoneEnter(Entity other) { assertEquals("", told(plate)); }

            @Override
            public void onZoneExit(Entity other) { plate.removeFromWorld(); }
        });
        assertEquals("+a;", tick(plate));
        bodyOf(a).setPosition(100, 0);
        physics.step(TICK);
        fixture.world.update(TICK);
        assertNull(plate.world());
        assertEquals("[]", fixture.errors());
    }

    @Test
    void theSubObject() throws Exception {
        declared();
        Entity plate = plate("zone/plate");
        Entity a = body("a", EArcadeRole.ACTOR, 0);
        body("b", EArcadeRole.ACTOR, 9);
        tick(plate);
        IScriptRef table = plate.component(ScriptComponent.class).tableOf(a);
        IScriptCall read = fixture.call(plate, "read").arg(table);
        assertTrue(read.invoke(4), fixture.errors());
        assertEquals("a b ", read.string(0));
        assertEquals(2, read.number(1));
        assertTrue(read.bool(2));
        assertTrue(read.bool(3));
        table.release();

        assertTrue(fixture.call(plate, "box").arg(9.0).arg(0.0).arg(20.0).arg(8.0).invoke(), fixture.errors());
        assertEquals("-a;", tick(plate));
        assertTrue(fixture.call(plate, "switch").arg(false).invoke(), fixture.errors());
        assertEquals("-b;", tick(plate));
        assertFalse(plate.component(ArcadeZoneComponent.class).isEnabled());

        assertFalse(fixture.call(plate, "box").arg(0.0).arg(0.0).arg(0.0).arg(8.0).invoke());
        assertTrue(fixture.errors().contains("zone:setBox: The size of a zone is more than 0"), fixture.errors());
    }

    @Test
    void withoutBoxNorCallback() throws Exception {
        declared();
        Entity off = plate("zone/off");
        ArcadeZoneComponent zone = off.component(ArcadeZoneComponent.class);
        assertNotNull(zone, fixture.errors());
        assertFalse(zone.isEnabled());
        assertEquals(ACTOR_BIT, zone.detects());
        assertEquals(16, zone.zone().width());
        Entity a = body("a", EArcadeRole.ACTOR, 0);
        zone.setEnabled(true);
        physics.step(TICK);
        fixture.world.update(TICK);
        assertEquals(List.of(a), zone.entities());
        assertEquals("[]", fixture.errors());
    }

    @Test
    void refusedAtTheLineOfComponents() throws Exception {
        declared();
        String at = ".lua:2: components.zone: ";
        fixture.assertDisabled(plate("zone/badbox"), "scripts/zone/badbox" + at + "box: 4 numbers {x, y, width, "
                + "height}, got 3");
        fixture.assertDisabled(plate("zone/flat"), "scripts/zone/flat" + at + "box: at least one pixel wide and high");
        fixture.assertDisabled(plate("zone/baddetects"), "scripts/zone/baddetects" + at + "detects: unknown collision "
                + "category 'ghost' (categories: ");
        // An entity of a point, without box
        fixture.assertDisabled(fixture.scripted("zone/off", 0, 0, 0, 0, MapProperties.EMPTY), "scripts/zone/off" + at
                + "box: at least one pixel wide and high, got 0.0 x 0.0 units (the box of the entity)");
        fixture.world.setPhysics(null);
        fixture.assertDisabled(plate("zone/off"), "scripts/zone/off" + at + "no physics world");
        assertTrue(physics.zones().isEmpty());
    }

    private void write(String script) throws Exception {
        Files.createDirectories(folder.resolve("scripts"));
        Files.write(folder.resolve("scripts/z.lua"), script.getBytes(StandardCharsets.UTF_8));
    }

    private void reload(String script) throws Exception {
        write(script);
        fixture.reload("z");
    }

    // The sight of an enemy: declared with its body, it follows it to the end of the step, after a reload too
    @Test
    void besideADeclaredBody() throws Exception {
        String sight = "{ box = { 8, 0, 20, 8 } }, body = { gravity = 0, %s }";
        write(Version("1", String.format(sight, "")));
        fixture = new ScriptedWorldFixture(folder, registry -> { });
        fixture.world.setPhysics(physics);
        Entity enemy = plate("z");
        assertNotNull(enemy.component(ArcadeZoneComponent.class), fixture.errors());
        body("a", EArcadeRole.ACTOR, 40);
        assertEquals("", tick(enemy));
        bodyOf(enemy).setVelocity(60 * 13, 0);
        assertEquals("1+a;", tick(enemy));
        assertSame(bodyOf(enemy), enemy.component(ArcadeZoneComponent.class).zone().attachedTo());

        bodyOf(enemy).setVelocity(0, 0);
        reload(Version("2", String.format(sight, "pushable = true")));
        fixture.world.update(TICK);
        assertEquals("", tick(enemy));
        assertSame(bodyOf(enemy), enemy.component(ArcadeZoneComponent.class).zone().attachedTo());
        bodyOf(enemy).setPosition(100, 0);
        assertEquals("2-a;", tick(enemy));
    }

    // Seen by a zone updated after it, an entity whose reload makes its body again did not leave
    @Test
    void anEntityWhoseBodyIsMadeAgainNeverLeft() throws Exception {
        write("local Z = {} Z.components = { body = { gravity = 0 } } return Z");
        fixture = new ScriptedWorldFixture(folder, registry -> { });
        fixture.world.setPhysics(physics);
        Entity walker = plate("z");
        List<String> events = new ArrayList<>();
        Entity owner = new Entity("zone").setBox(0, 0, 50, 8);
        ArcadeZoneComponent zone = owner.add(new ArcadeZoneComponent());
        zone.setListener(new IZoneListener() {
            @Override
            public void onZoneEnter(Entity other) { events.add("+"); }

            @Override
            public void onZoneExit(Entity other) { events.add("-"); }
        });
        fixture.world.add(owner);
        physics.step(TICK);
        fixture.world.update(TICK);
        ArcadeBody first = bodyOf(walker);
        reload("local Z = {} Z.components = { body = { gravity = 0, pushable = true } } return Z");
        for (int i = 0; i < 3; ++i) {
            physics.step(TICK);
            fixture.world.update(TICK);
        }
        assertNotSame(first, bodyOf(walker), fixture.errors());
        assertEquals(List.of("+"), events);
        assertEquals(List.of(walker), zone.entities());
    }

    @Test
    void nobodyEntersAgainAtAReload() throws Exception {
        write(Version("1", "{ box = { 0, 0, 50, 8 } }"));
        fixture = new ScriptedWorldFixture(folder, registry -> { });
        fixture.world.setPhysics(physics);
        Entity plate = plate("z");
        Entity a = body("a", EArcadeRole.ACTOR, 0);
        Entity b = body("b", EArcadeRole.ACTOR, 20);
        assertEquals("1+a;1+b;", tick(plate));
        ArcadeZoneComponent first = plate.component(ArcadeZoneComponent.class);

        // A new zone, without b: updated before a step, it does not know yet
        reload(Version("2", "{ box = { 0, 0, 15, 8 } }"));
        fixture.world.update(TICK);
        assertNotSame(first, plate.component(ArcadeZoneComponent.class));
        assertEquals("", told(plate));
        assertEquals("2-b;", tick(plate));

        // Refused twice, a gone meanwhile and b back: one exit, one entry
        for (int i = 0; i < 2; ++i) {
            reload(Version("3", "{ box = 5 }"));
            fixture.world.update(TICK);
            assertNull(plate.component(ArcadeZoneComponent.class));
        }
        bodyOf(a).setPosition(100, 0);
        bodyOf(b).setPosition(0, 0);
        reload(Version("4", "{ box = { 0, 0, 50, 8 } }"));
        fixture.world.update(TICK);
        assertEquals("", told(plate));
        assertEquals("4-a;4+b;", tick(plate));
        assertEquals(1, physics.zones().size());
    }
}
