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
        assertFalse(occluder.isEnabled());

        Occluder2DComponent plain = scripted("plain").component(Occluder2DComponent.class);
        assertNotNull(plain, fixture.messages(ELogLevel.ERROR).toString());
        assertFalse(plain.hasOwnSize(), "the size of the entity");
        assertEquals(0f, plain.offsetX());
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
    void refusedAtTheLineOfComponents() {
        fixture.assertDisabled(scripted("badsize"), "scripts/occluder/badsize.lua:2: components.occluder: size: "
                + "The size of an occluder is 0 or more: 1.0 x -2.0");
        fixture.assertDisabled(scripted("badoffset"), "scripts/occluder/badoffset.lua:2: components.occluder: "
                + "offset: 2 numbers {x, y}, got 1");
        fixture.assertDisabled(scripted("unknown"), "scripts/occluder/unknown.lua:2: components.occluder.opaque: "
                + "unknown field (fields: offset, size, enabled)");
    }
}
