package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.physics.CollisionCategories;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.ArrayArcadeGrid;
import io.github.mightycode.mightylib.physics.arcade.EArcadeCell;
import io.github.mightycode.mightylib.physics.arcade.EArcadeRole;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.IScriptRef;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

// The sub-object body of the engine (ArcadeBodyComponent) in a script: velocity, impulse, on the ground, solid or not
@ExtendWith(BareEngineExtension.class)
class ScriptBodyTest {
    private static final float TICK = 1 / 60f;
    private static final String HELPERS = String.join("\n",
            "return {",
            "  push = function(e) e.body:setVelocity(30, 0) e.body:impulse(10, -5) local vx, vy = e.body:velocity() "
                    + "return vx, vy end,",
            "  grounded = function(e) return e.body:isOnGround() end,",
            "  embedded = function(e) return e.body:isEmbedded() end,",
            "  solid = function(e, solid) e.body:setSolid(solid) end,",
            "}");

    private ScriptedWorldFixture fixture;
    private EntityScripts scripts;
    private IScriptRef helpers;
    private EntityWorld world;
    private final ArcadeWorld2D physics = new ArcadeWorld2D();
    private int enemy;

    @BeforeEach
    void setUp() throws InterruptedException {
        fixture = new ScriptedWorldFixture("declared", registry -> registry.physics().category("enemy"));
        scripts = fixture.scripts;
        world = fixture.world;
        physics.setCollisionCategories(fixture.registrations.collisionCategories());
        world.setPhysics(physics);
        enemy = physics.collisionCategories().bit("enemy");
        helpers = fixture.service.load("scripts/helpers.lua", HELPERS.getBytes(StandardCharsets.UTF_8));
    }

    @AfterEach
    void tearDown() {
        fixture.close();
    }

    private String errors() {
        return fixture.errors();
    }

    private Entity declared(String script, float x, float y, float width, float height) {
        return fixture.scripted("body/" + script, x, y, width, height, MapProperties.EMPTY);
    }

    private static ArcadeBody bodyOf(Entity entity) {
        ArcadeBodyComponent component = entity.component(ArcadeBodyComponent.class);
        assertNotNull(component, "a body");
        return component.body();
    }

    private IScriptCall call(String helper, Entity entity) {
        IScriptRef table = scripts.table(entity);
        IScriptCall call = helpers.function(helper).call().arg(table);
        table.release();
        return call;
    }

    private Entity body(EArcadeRole role, float x, float y, float width, float height) {
        Entity entity = new Entity("body").setBox(x, y, width, height);
        entity.add(new ArcadeBodyComponent(physics, role));
        world.add(entity);
        return entity;
    }

    @Test
    void theVelocityAndTheGround() {
        physics.setGravity(0, 600);
        body(EArcadeRole.KINEMATIC, 0, 40, 200, 16);
        Entity crate = body(EArcadeRole.ACTOR, 10, 0, 8, 8);

        IScriptCall push = call("push", crate);
        assertTrue(push.invoke(2), errors());
        assertEquals(40, push.number(0));
        assertEquals(-5, push.number(1));

        IScriptCall grounded = call("grounded", crate);
        assertTrue(grounded.invoke(1));
        assertFalse(grounded.bool(0));
        for (int tick = 0; tick < 60; ++tick) {
            physics.step(TICK);
            world.update(TICK);
        }
        grounded = call("grounded", crate);
        assertTrue(grounded.invoke(1), errors());
        assertTrue(grounded.bool(0), "on the floor after a second");
    }

    @Test
    void caughtInTheGrid() {
        ArrayArcadeGrid grid = new ArrayArcadeGrid(10, 10, 16);
        physics.setGrid(grid);
        Entity crate = body(EArcadeRole.ACTOR, 20, 20, 8, 8);
        physics.step(TICK);
        IScriptCall embedded = call("embedded", crate);
        assertTrue(embedded.invoke(1), errors());
        assertFalse(embedded.bool(0));

        grid.set(1, 1, EArcadeCell.SOLID);
        physics.step(TICK);
        embedded = call("embedded", crate);
        assertTrue(embedded.invoke(1), errors());
        assertTrue(embedded.bool(0), "a cell set on it");
    }

    @Test
    void notSolidTheBodyLeavesThePhysicsAndComesBackAtTheEntity() {
        Entity door = body(EArcadeRole.KINEMATIC, 20, 0, 8, 32);
        ArcadeBody body = door.component(ArcadeBodyComponent.class).body();
        assertTrue(call("solid", door).arg(false).invoke(), errors());
        assertFalse(body.isInWorld());
        assertFalse(door.component(ArcadeBodyComponent.class).isSolid());

        // The entity no longer follows its body: it moves alone, the body comes back where it is
        door.setPosition(50, 10);
        physics.step(TICK);
        world.update(TICK);
        assertEquals(50, door.x());
        assertTrue(call("solid", door).arg(true).invoke(), errors());
        assertTrue(body.isInWorld());
        assertEquals(50, body.x());
        assertEquals(10, body.y());

        // Kept while the entity leaves its world and comes back
        door.component(ArcadeBodyComponent.class).setSolid(false);
        world.remove(door);
        world.add(door);
        assertFalse(body.isInWorld());
    }

    // Declared by the script (components.body)

    @Test
    void aBodyDeclaredAtTheBoxOfTheObject() {
        Entity entity = declared("enemy", 10, 20, 8, 12);
        ArcadeBody body = bodyOf(entity);
        assertTrue(body.isInWorld(), errors());
        assertSame(physics, body.world());
        assertEquals(EArcadeRole.ACTOR, body.role());
        assertEquals(10, body.x());
        assertEquals(20, body.y());
        assertEquals(8, body.width());
        assertEquals(12, body.height());
        assertEquals(enemy, body.categories(), "by name");
        assertEquals(CollisionCategories.SOLID_BIT, body.mask());
        assertEquals(0, body.gravityScale());
        assertSame(entity, body.userData());
        assertFalse(entity.component(ScriptComponent.class).isDisabled());
    }

    @Test
    void aBoxOfItsOwnAndAKinematicRole() {
        Entity entity = declared("boxed", 10, 20, 16, 16);
        ArcadeBody body = bodyOf(entity);
        assertEquals(EArcadeRole.KINEMATIC, body.role());
        assertEquals(12, body.x());
        assertEquals(24, body.y());
        assertEquals(6, body.width());
        assertEquals(8, body.height());
        assertEquals(CollisionCategories.SOLID_BIT, body.categories());

        // A kinematic solid moves at the next step, never blocked; the entity keeps its size
        IScriptCall shift = fixture.call(entity, "shift").arg(5.0);
        assertTrue(shift.invoke(3), errors());
        assertEquals(10, shift.number(0));
        assertFalse(shift.bool(2));
        physics.step(TICK);
        world.update(TICK);
        assertEquals(15, entity.x(), 1e-4);
        assertEquals(20, entity.y(), 1e-4);
        assertEquals(16, entity.width());
        assertEquals(16, entity.height());
    }

    @Test
    void aCrateDeclared() {
        ArcadeBody body = bodyOf(declared("crate", 0, 0, 8, 8));
        assertTrue(body.isPushable());
        assertFalse(body.isOneWay());
        assertTrue(body.passesOneWayCells());
        assertTrue(body.inCategories(CollisionCategories.SOLID_BIT | CollisionCategories.ACTOR_BIT));
        assertEquals(1, body.gravityScale(), "the default of an actor");
    }

    @Test
    void moveReturnsWhereAndWhetherBlockedAndTheMaskChangesInPlay() {
        physics.createKinematic(40, 0, 16, 40);
        Entity entity = declared("enemy", 10, 20, 8, 12);
        IScriptCall walk = fixture.call(entity, "walk").arg(30.0);
        assertTrue(walk.invoke(3), errors());
        assertEquals(32, walk.number(0), "stopped by the wall");
        assertEquals(20, walk.number(1));
        assertTrue(walk.bool(2));
        assertEquals(32, entity.x(), "the entity follows at once");

        IScriptCall test = fixture.call(entity, "test").arg("enemy");
        assertTrue(test.invoke(2), errors());
        assertTrue(test.bool(0));
        assertFalse(test.bool(1));

        assertTrue(fixture.call(entity, "see").arg("solid").arg(false).invoke(), errors());
        walk = fixture.call(entity, "walk").arg(30.0);
        assertTrue(walk.invoke(3), errors());
        assertEquals(62, walk.number(0), "its mask no longer sees the wall");
        assertFalse(walk.bool(2));

        assertTrue(fixture.call(entity, "be").arg("solid").arg(true).invoke(), errors());
        assertEquals(enemy | CollisionCategories.SOLID_BIT, bodyOf(entity).categories());
        assertTrue(fixture.call(entity, "be").arg("enemy").arg(false).invoke(), errors());
        assertEquals(CollisionCategories.SOLID_BIT, bodyOf(entity).categories());
    }

    @Test
    void aWalkerTurnsBackAtAWallADoorAndAnEdge() {
        // The ground of the columns 2 to 9, its top at 160, the columns 6 to 9 one-way; a wall on the left
        physics.setGravity(0, 600);
        physics.setGrid(new ArrayArcadeGrid(20, 12, 16).fill(2, 10, 4, 1, EArcadeCell.SOLID)
                .fill(6, 10, 4, 1, EArcadeCell.ONE_WAY).set(2, 9, EArcadeCell.SOLID));
        Entity crawler = declared("crawler", 80, 148, 12, 12);
        ArcadeBody body = bodyOf(crawler);
        assertEquals(3, body.cornerCorrection());
        assertEquals(90, body.maxFallSpeed());

        int[] range = walked(body);
        assertEquals(48, range[0], "against the wall");
        assertEquals(148, range[1], "to the end of the one-way cells, one pixel per step");
        assertTrue(turns(crawler) >= 4, "turned back at both ends, again and again: " + turns(crawler));

        // Closed: a body, that no query of the grid sees
        body.setPosition(80, 148);
        physics.createKinematic(120, 128, 8, 32);
        range = walked(body);
        assertEquals(48, range[0]);
        assertEquals(108, range[1], "against the door");
    }

    // The least and the greatest pixel of a body on the ground during 600 ticks, the scripts updated before each step
    private int[] walked(ArcadeBody body) {
        physics.step(TICK);
        int least = body.pixelX();
        int greatest = body.pixelX();
        for (int tick = 0; tick < 600; ++tick) {
            world.update(TICK);
            physics.step(TICK);
            assertTrue(body.isOnGround(), errors() + "fallen at the tick " + tick + ", pixel " + body.pixelX());
            least = Math.min(least, body.pixelX());
            greatest = Math.max(greatest, body.pixelX());
        }
        return new int[] {least, greatest};
    }

    private long turns(Entity crawler) {
        IScriptCall turned = fixture.call(crawler, "turned");
        assertTrue(turned.invoke(1), errors());
        return turned.integer(0);
    }

    @Test
    void theVelocityOfThePlatformReadAndKept() {
        ArcadeBody platform = physics.createKinematic(0, 40, 64, 8).setVelocity(60, 0);
        Entity rider = declared("rider", 10, 32, 8, 8);
        ArcadeBody body = bodyOf(rider);
        assertTrue(body.keepsCarrierVelocity());
        physics.step(TICK);
        IScriptCall carried = fixture.call(rider, "carried");
        assertTrue(carried.invoke(2), errors());
        assertEquals(platform.velocityX(), carried.number(0));
        assertEquals(0, carried.number(1));
    }

    @Test
    void theWallsAndTheCeilingTouched() {
        physics.setGrid(new ArrayArcadeGrid(10, 10, 16).set(1, 1, EArcadeCell.SOLID).set(2, 0, EArcadeCell.SOLID));
        Entity crawler = declared("crawler", 32, 16, 12, 12);
        physics.step(TICK);
        IScriptCall contacts = fixture.call(crawler, "contacts");
        assertTrue(contacts.invoke(4), errors());
        assertTrue(contacts.bool(0), "a wall");
        assertTrue(contacts.bool(1), "on the left");
        assertFalse(contacts.bool(2), "not on the right");
        assertTrue(contacts.bool(3), "a ceiling");

        assertFalse(fixture.call(crawler, "ask").arg("up").invoke(1));
        assertTrue(fixture.service.lastError().contains("body:hasGroundAhead: left or right, not 'up'"),
                fixture.service.lastError());
    }

    @Test
    void anUnknownCategoryInPlayAtItsLine() {
        Entity entity = declared("mask", 0, 0, 8, 8);
        assertFalse(fixture.call(entity, "see").arg("enmy").invoke());
        assertTrue(fixture.service.lastError().startsWith("scripts/body/mask.lua:5: body:setMask: unknown collision "
                + "category 'enmy' (categories: solid, actor, enemy)"), fixture.service.lastError());
    }

    @Test
    void declarationsRefusedAtTheLineOfComponents() {
        fixture.assertDisabled(declared("unknowncategory", 0, 0, 8, 8), "scripts/body/unknowncategory.lua:2: "
                + "components.body: categories: unknown collision category 'enmy' (categories: solid, actor, enemy)");
        fixture.assertDisabled(declared("badrole", 0, 0, 8, 8), "scripts/body/badrole.lua:2: components.body: role: "
                + "actor or kinematic, not 'ghost'");
        fixture.assertDisabled(declared("badbox", 0, 0, 8, 8), "scripts/body/badbox.lua:2: components.body: box: 4 "
                + "numbers {x, y, width, height}, got 3");
        fixture.assertDisabled(declared("badfall", 0, 0, 8, 8), "scripts/body/badfall.lua:2: components.body: "
                + "maxFallSpeed: Only an actor has a fastest fall");
        fixture.assertDisabled(declared("badcarried", 0, 0, 8, 8), "scripts/body/badcarried.lua:2: components.body: "
                + "keepsCarrierVelocity: Only an actor is carried");
        assertEquals(0, physics.bodies().size(), "nothing left in the physics");

        world.setPhysics(null);
        Entity alone = declared("enemy", 0, 0, 8, 8);
        fixture.assertDisabled(alone, "scripts/body/enemy.lua:4: components.body: no physics world");
        assertNull(alone.component(ArcadeBodyComponent.class));
    }

    // Bug: the body read before the refusal counted as one of the physics world, whose settings could change no more
    @Test
    void aBodyCountsInThePhysicsOnceItsEntityIsThere() {
        fixture.assertDisabled(declared("unknowncategory", 0, 0, 8, 8), "scripts/body/unknowncategory.lua:2: "
                + "components.body: categories: unknown collision category 'enmy' (categories: solid, actor, enemy)");
        physics.setPixelsPerUnit(16);
        assertEquals(16, physics.pixelsPerUnit());

        Entity entity = declared("enemy", 10, 20, 8, 12);
        ArcadeBody body = bodyOf(entity);
        assertEquals(10, body.x(), errors());
        assertThrows(IllegalStateException.class, () -> physics.setPixelsPerUnit(8));
        // Taken out, it may come back: still counted
        world.remove(entity);
        world.update(TICK);
        assertFalse(body.isInWorld());
        assertThrows(IllegalStateException.class, () -> physics.setPixelsPerUnit(8));
    }

    @Test
    void noAllocationPerMoveNorCollidesWith() {
        physics.createKinematic(40, 0, 16, 40);
        Entity entity = declared("enemy", 10, 20, 8, 12);
        IScriptCall warm = fixture.call(entity, "patrol").arg(10L);
        assertTrue(warm.invoke(1), errors());
        assertTrue(warm.bool(0));
        Allocations.assertNoAllocationPerOperation(count -> {
            if (!fixture.call(entity, "patrol").arg(count).invoke(1))
                throw new AssertionError(errors());
        }, 2_000);
    }
}
