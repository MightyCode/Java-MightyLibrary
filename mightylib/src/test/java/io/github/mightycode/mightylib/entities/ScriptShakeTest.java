package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import org.joml.Vector2f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.*;

// The declarable shake of the engine and self.shake: played at the time of the world, refused as an error of the script
@ExtendWith(BareEngineExtension.class)
class ScriptShakeTest {
    private ScriptedWorldFixture fixture;
    private Entity entity;

    @BeforeEach
    void setUp() throws InterruptedException {
        fixture = new ScriptedWorldFixture("declared", registry -> {});
        entity = fixture.scripted("shake/hit", 0, 0, 2, 4, MapProperties.EMPTY);
    }

    @AfterEach
    void tearDown() {
        fixture.close();
    }

    private Vector2f offset() {
        ShakeComponent component = entity.component(ShakeComponent.class);
        assertNotNull(component, fixture.errors());
        return component.offset(new Vector2f());
    }

    private boolean active() {
        IScriptCall call = fixture.call(entity, "shaking");
        assertTrue(call.invoke(1), fixture.errors());
        return call.bool(0);
    }

    @Test
    void theScriptShakesDuringATimeOrUntilStop() {
        assertFalse(active());
        assertTrue(fixture.call(entity, "play").arg(0.2).arg(3.0).invoke(), fixture.errors());
        assertTrue(active());
        fixture.world.update(0.05f);
        assertTrue(offset().x != 0 && offset().y != 0, "one amplitude: both axes");
        fixture.world.update(0.2f);
        assertFalse(active());
        assertEquals(new Vector2f(), offset());

        assertTrue(fixture.call(entity, "play").arg(1.0).arg(3.0).arg(0.0).invoke(), fixture.errors());
        fixture.world.update(0.05f);
        assertTrue(offset().x != 0);
        assertEquals(0f, offset().y, 0f);
        assertTrue(fixture.call(entity, "stop").invoke(), fixture.errors());
        assertFalse(active());
        assertEquals(new Vector2f(), offset());
    }

    // Refused at the line of the script, nothing shakes
    @Test
    void aRefusedTimeOrAmplitudeIsAnErrorOfTheScript() {
        assertFalse(fixture.call(entity, "play").arg(0.0).arg(1.0).invoke());
        assertTrue(fixture.errors().contains("scripts/shake/hit.lua:5: shake:play: a time above 0 expected, got 0.0"),
                fixture.errors());
        // Finite in Lua, infinite as a float
        assertFalse(fixture.call(entity, "play").arg(1.0).arg(1e39).invoke());
        assertTrue(fixture.errors().contains("shake:play: a finite amplitude expected, got Infinity"),
                fixture.errors());
        assertFalse(active());
    }

    @Test
    void theDeclarationHasNoField() {
        fixture.assertDisabled(fixture.scripted("shake/field", 0, 0, 1, 1, MapProperties.EMPTY),
                "scripts/shake/field.lua:2: components.shake.amplitude: unknown field");
    }
}
