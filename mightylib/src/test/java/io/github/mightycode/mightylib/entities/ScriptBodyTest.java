package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.EArcadeRole;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.IScriptRef;
import io.github.mightycode.mightylib.scripting.internal.LuaScriptService;
import io.github.mightycode.mightylib.scripting.internal.ScriptTestAccess;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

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
            "  solid = function(e, solid) e.body:setSolid(solid) end,",
            "}");

    private final List<LogEntry> logs = new CopyOnWriteArrayList<>();
    private final ILogListener listener = logs::add;
    private LuaScriptService service;
    private EntityScripts scripts;
    private IScriptRef helpers;
    private final EntityWorld world = new EntityWorld();
    private final ArcadeWorld2D physics = new ArcadeWorld2D();

    @BeforeEach
    void setUp() {
        Engine.current().log().addListener(listener);
        service = ScriptTestAccess.open();
        scripts = new EntityScripts(service, EntityScriptsTest.Glue(), EntityScriptsTest.EngineApi());
        helpers = service.load("scripts/helpers.lua", HELPERS.getBytes(StandardCharsets.UTF_8));
    }

    @AfterEach
    void tearDown() {
        world.clear();
        service.terminate();
        Engine.current().log().removeListener(listener);
    }

    private String errors() {
        return logs.stream().filter(entry -> entry.level() == ELogLevel.ERROR).map(LogEntry::message)
                .collect(Collectors.toList()).toString();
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
}
