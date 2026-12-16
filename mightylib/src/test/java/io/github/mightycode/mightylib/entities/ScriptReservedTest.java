package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.scripting.ScriptSignature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.*;

/*
 * The table of an entity a script makes during a pass (scripts of declared/scripts/made), given before the entity
 * enters its world: a field written before its init read in its init, its methods refused until it enters, its table
 * dead when it is removed before it enters.
 */
@ExtendWith(BareEngineExtension.class)
class ScriptReservedTest {
    private ScriptedWorldFixture fixture;
    private EntityWorld world;
    // The last entity made by maker.make
    private Entity made;

    @BeforeEach
    void setUp() throws InterruptedException {
        fixture = new ScriptedWorldFixture("declared", registry -> registry.scripting().module("maker")
                .function("make", ScriptSignature.of("Makes an entity of a script in the world of the caller")
                                .argument("script", EScriptType.SYMBOL).returns("entity", EScriptType.ENTITY),
                        call -> {
                            Entity caller = ScriptComponent.callingEntity(call);
                            made = new Entity("made");
                            ScriptComponent script = made.add(new ScriptComponent(
                                    call.service().symbolName(call.symbol(0)), MapProperties.EMPTY));
                            caller.world().add(made);
                            String refused = script.reserve();
                            if (refused != null)
                                throw new ScriptException(refused);
                            ScriptComponent.result(call, made);
                        })
                .function("drop", ScriptSignature.of("Removes an entity").argument("entity", EScriptType.ENTITY),
                        call -> ScriptComponent.entity(call, 0).removeFromWorld()));
        world = fixture.world;
    }

    @AfterEach
    void tearDown() {
        fixture.close();
    }

    private Entity scripted(String script) {
        return fixture.scripted("made/" + script, 0, 0, 8, 8, MapProperties.EMPTY);
    }

    private String text(Entity entity, String function) {
        IScriptCall call = fixture.call(entity, function);
        assertTrue(call.invoke(1), fixture.errors());
        return call.string(0);
    }

    @Test
    void aFieldWrittenBeforeInitIsReadInInitAndTheMethodsWaitForTheWorld() {
        Entity maker = scripted("maker");
        world.update(1 / 60f);
        assertNotNull(made);
        assertTrue(made.isInWorld(), "entered at the end of the update");

        assertTrue(text(maker, "refusal").contains("self:x: not in its world yet"), text(maker, "refusal"));
        assertTrue(text(maker, "sendRefusal").contains("not in its world yet"), text(maker, "sendRefusal"));
        assertEquals("made/maker", text(made, "ownerSeen"), "the field written before init");
        IScriptCall x = fixture.call(maker, "madeX");
        assertTrue(x.invoke(1), fixture.errors());
        assertEquals(0.0, x.number(0), "a method once in its world");
        assertFalse(made.component(ScriptComponent.class).isDisabled());
    }

    @Test
    void removedBeforeItEntersItsTableDies() {
        EntityScripts scripts = fixture.scripts;
        Entity dropper = scripted("dropper");
        int handles = scripts.liveHandles();
        int tables = scripts.liveTables();
        world.update(1 / 60f);
        assertNotNull(made);
        assertFalse(made.isInWorld());
        assertNull(made.world());
        IScriptCall alive = fixture.call(dropper, "wasAliveAfter");
        assertTrue(alive.invoke(1), fixture.errors());
        assertFalse(alive.bool(0), "its table dead");
        assertEquals(handles, scripts.liveHandles(), "its handle given back");
        assertEquals(tables, scripts.liveTables(), "its table no longer held");
        assertNull(made.component(ScriptComponent.class).self());
    }
}
