package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.graphics.renderer._2D.light.AmbientLightZone2D;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.utils.ELogLevel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.*;

// The declarable ambientLight of the engine: its fields, refused at the line of the components, changed by a script
@ExtendWith(BareEngineExtension.class)
class AmbientLightDeclarationTest {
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
        return fixture.scripted("ambientlight/" + script, 0, 0, 2, 4, MapProperties.EMPTY);
    }

    private AmbientLightZone2DComponent zoneOf(Entity entity) {
        AmbientLightZone2DComponent component = entity.component(AmbientLightZone2DComponent.class);
        assertNotNull(component, fixture.messages(ELogLevel.ERROR).toString());
        return component;
    }

    private static void assertFades(AmbientLightZone2D zone, float left, float top, float right, float bottom) {
        assertArrayEquals(new float[]{left, top, right, bottom}, new float[]{zone.getEdgeFadeLeft(),
                zone.getEdgeFadeTop(), zone.getEdgeFadeRight(), zone.getEdgeFadeBottom()});
    }

    @Test
    void theFieldsOfTheZone() {
        AmbientLightZone2DComponent component = zoneOf(scripted("room"));
        AmbientLightZone2D zone = component.zone();
        assertEquals(0x20 / 255f, zone.getColor().y, 1e-6f);
        assertEquals(0.5f, component.offsetX());
        assertEquals(-1f, component.offsetY());
        assertTrue(component.hasOwnSize());
        assertEquals(6f, zone.getWidth());
        assertEquals(3f, zone.getHeight());
        assertEquals((float) Math.PI / 2, component.rotation(), 1e-6f, "degrees in the script");
        assertEquals(-2, zone.getOrder());
        assertFades(zone, 0f, 1f, 2.5f, 3f);
        assertFalse(component.isEnabled());

        AmbientLightZone2DComponent plain = zoneOf(scripted("plain"));
        assertFalse(plain.hasOwnSize(), "the size of the entity");
        assertEquals(0f, plain.offsetX());
        assertEquals(0f, plain.rotation());
        assertEquals(0f, plain.zone().getColor().x, "black");
        assertEquals(0, plain.zone().getOrder());
        assertFades(plain.zone(), 0f, 0f, 0f, 0f);
        assertTrue(plain.isEnabled());

        assertFades(zoneOf(scripted("onefade")).zone(), 1.5f, 1.5f, 1.5f, 1.5f);
    }

    @Test
    void aScriptChangesItsZone() {
        Entity room = scripted("room");
        AmbientLightZone2DComponent component = zoneOf(room);
        ScriptComponent script = room.component(ScriptComponent.class);

        IScriptCall call = EntityScriptsTest.CallOf(script, "lamp").arg(false);
        assertTrue(call.invoke(1), fixture.messages(ELogLevel.ERROR).toString());
        assertTrue(call.bool(0));
        assertTrue(component.isEnabled());

        call = EntityScriptsTest.CallOf(script, "color").arg("#ff8000");
        assertTrue(call.invoke(1), fixture.messages(ELogLevel.ERROR).toString());
        assertEquals("#ff8000", call.string(0));
        assertEquals(1f, component.zone().getColor().x);

        call = EntityScriptsTest.CallOf(script, "turn").arg(-45.0);
        assertTrue(call.invoke(1), fixture.messages(ELogLevel.ERROR).toString());
        assertEquals(-45.0, call.number(0), 1e-4);

        call = EntityScriptsTest.CallOf(script, "order").arg(7L);
        assertTrue(call.invoke(1), fixture.messages(ELogLevel.ERROR).toString());
        assertEquals(7, call.integer(0));
        assertEquals(7, component.zone().getOrder());

        call = EntityScriptsTest.CallOf(script, "fade").arg(1.0).arg(2.0).arg(3.0).arg(4.0);
        assertTrue(call.invoke(4), fixture.messages(ELogLevel.ERROR).toString());
        assertEquals(4.0, call.number(3));
        assertFades(component.zone(), 1f, 2f, 3f, 4f);
        call = EntityScriptsTest.CallOf(script, "fade").arg(0.5);
        assertTrue(call.invoke(4), fixture.messages(ELogLevel.ERROR).toString());
        assertFades(component.zone(), 0.5f, 0.5f, 0.5f, 0.5f);
    }

    @Test
    void theMethodsRefuseWhatTheDeclarationRefuses() {
        Entity room = scripted("room");
        AmbientLightZone2DComponent component = zoneOf(room);
        ScriptComponent script = room.component(ScriptComponent.class);
        assertFalse(EntityScriptsTest.CallOf(script, "color").arg("red").invoke(1));
        assertFalse(EntityScriptsTest.CallOf(script, "turn").arg(1e41).invoke(1));
        assertFalse(EntityScriptsTest.CallOf(script, "order").arg(1L << 40).invoke(1));
        assertFalse(EntityScriptsTest.CallOf(script, "fade").arg(-1.0).invoke(4));
        assertFalse(EntityScriptsTest.CallOf(script, "halfFade").invoke(0));

        String errors = fixture.messages(ELogLevel.ERROR).toString();
        for (String said : new String[]{"ambientLight:setColor: \"#rrggbb\"",
                "ambientLight:setRotation: a finite number of degrees, got 1.0E41",
                "ambientLight:setOrder: an integer of 32 bits, got 1099511627776",
                "ambientLight:setEdgeFade: The fade of an edge is 0 or more: -1.0",
                "ambientLight:setEdgeFade: left, top, right and bottom, or one width"})
            assertTrue(errors.contains(said), said + " in " + errors);
        assertEquals(-2, component.zone().getOrder(), "kept");
        assertFades(component.zone(), 0f, 1f, 2.5f, 3f);
    }

    @Test
    void refusedAtTheLineOfComponents() {
        assertRefused("badcolor", ": color: \"#rrggbb\" (hexadecimal digits), got \"blue\"");
        assertRefused("badoffset", ": offset: 2 numbers {x, y}, got 1");
        assertRefused("badsize", ": size: The size of a zone of ambient light is 0 or more: 1.0 x -2.0");
        assertRefused("badrotation", ": rotation: a finite number of degrees, got Infinity");
        assertRefused("badfade", ": edgeFade: 4 numbers {left, top, right, bottom} or 1 for the four edges, got 2");
        assertRefused("negativefade", ": edgeFade: The fade of an edge is 0 or more: -1.0");
        assertRefused("unknown", ".level: unknown field (fields: color, offset, size, rotation, order, edgeFade, "
                + "enabled)");
    }

    private void assertRefused(String script, String said) {
        fixture.assertDisabled(scripted(script), "scripts/ambientlight/" + script + ".lua:2: components.ambientLight"
                + said);
    }
}
