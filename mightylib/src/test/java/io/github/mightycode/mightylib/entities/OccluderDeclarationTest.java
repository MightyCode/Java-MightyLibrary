package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.utils.ELogLevel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.*;

// The declarable occluder of the engine: its fields, refused at the line of the components, opened by a script
@ExtendWith(BareEngineExtension.class)
class OccluderDeclarationTest {
    private ScriptedWorldFixture fixture;

    @BeforeEach
    void setUp() throws InterruptedException {
        fixture = new ScriptedWorldFixture("declared", registry -> {});
    }

    @AfterEach
    void tearDown() {
        fixture.close();
    }

    private Entity scripted(String script) {
        return fixture.scripted("occluder/" + script, 0, 0, 2, 4, MapProperties.EMPTY);
    }

    @Test
    void theFieldsOfTheOccluder() {
        Entity door = scripted("door");
        Occluder2DComponent occluder = door.component(Occluder2DComponent.class);
        assertNotNull(occluder, fixture.messages(ELogLevel.ERROR).toString());
        assertEquals(0.5f, occluder.offsetX());
        assertEquals(-1f, occluder.offsetY());
        assertTrue(occluder.hasOwnSize());
        assertEquals(1f, occluder.occluder().getWidth());
        assertEquals(3f, occluder.occluder().getHeight());
        assertEquals((float) Math.PI / 2, occluder.rotation(), 1e-6f, "degrees in the script");
        assertFalse(occluder.isEnabled());

        Occluder2DComponent plain = scripted("plain").component(Occluder2DComponent.class);
        assertNotNull(plain, fixture.messages(ELogLevel.ERROR).toString());
        assertFalse(plain.hasOwnSize(), "the size of the entity");
        assertEquals(0f, plain.offsetX());
        assertEquals(0f, plain.rotation());
        assertTrue(plain.isEnabled());
    }

    @Test
    void aScriptOpensItsDoor() {
        Entity door = scripted("door");
        ScriptComponent script = door.component(ScriptComponent.class);
        IScriptCall open = EntityScriptsTest.CallOf(script, "open").arg(true);
        assertTrue(open.invoke(1), fixture.messages(ELogLevel.ERROR).toString());
        assertFalse(open.bool(0));
        assertFalse(door.component(Occluder2DComponent.class).isEnabled());

        IScriptCall close = EntityScriptsTest.CallOf(script, "open").arg(false);
        assertTrue(close.invoke(1));
        assertTrue(close.bool(0));
        assertTrue(door.component(Occluder2DComponent.class).isEnabled());
    }

    @Test
    void aScriptTurnsItsOccluder() {
        Entity door = scripted("door");
        ScriptComponent script = door.component(ScriptComponent.class);
        IScriptCall turn = EntityScriptsTest.CallOf(script, "turn").arg(-45.0);
        assertTrue(turn.invoke(1), fixture.messages(ELogLevel.ERROR).toString());
        assertEquals(-45.0, turn.number(0), 1e-4);
        assertEquals((float) -Math.PI / 4, door.component(Occluder2DComponent.class).rotation(), 1e-6f);

        assertFalse(EntityScriptsTest.CallOf(script, "turn").arg(1e41).invoke(1));
        assertTrue(fixture.messages(ELogLevel.ERROR).toString().contains("occluder:setRotation: a finite number of "
                + "degrees, got 1.0E41"), fixture.messages(ELogLevel.ERROR).toString());
        assertEquals((float) -Math.PI / 4, door.component(Occluder2DComponent.class).rotation(), 1e-6f, "kept");
    }

    @Test
    void refusedAtTheLineOfComponents() {
        fixture.assertDisabled(scripted("badsize"), "scripts/occluder/badsize.lua:2: components.occluder: size: "
                + "The size of an occluder is 0 or more: 1.0 x -2.0");
        fixture.assertDisabled(scripted("badoffset"), "scripts/occluder/badoffset.lua:2: components.occluder: "
                + "offset: 2 numbers {x, y}, got 1");
        fixture.assertDisabled(scripted("badrotation"), "scripts/occluder/badrotation.lua:2: components.occluder: "
                + "rotation: a finite number of degrees, got Infinity");
        fixture.assertDisabled(scripted("unknown"), "scripts/occluder/unknown.lua:2: components.occluder.opaque: "
                + "unknown field (fields: offset, size, tile, rotation, enabled)");
    }
}
