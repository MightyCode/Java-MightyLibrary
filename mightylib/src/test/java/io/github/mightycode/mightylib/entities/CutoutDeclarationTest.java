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

// The declarable cutout of the engine: its fields, refused at the line of the components, read by a script
@ExtendWith(BareEngineExtension.class)
class CutoutDeclarationTest {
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
        return fixture.scripted("cutout/" + script, 0, 0, 2, 4, MapProperties.EMPTY);
    }

    @Test
    void theFieldsOfTheCutout() {
        Cutout2DComponent stone = scripted("stone").component(Cutout2DComponent.class);
        assertNotNull(stone, fixture.messages(ELogLevel.ERROR).toString());
        assertEquals(3f, stone.radius());
        assertFalse(stone.isEnabled());
        stone.place();
        assertEquals(1, stone.zone().x(), "offset 0.5 from the entity at 1 pixel per unit");
        assertEquals(-1, stone.zone().y());

        Cutout2DComponent box = scripted("box").component(Cutout2DComponent.class);
        assertNotNull(box, fixture.messages(ELogLevel.ERROR).toString());
        assertTrue(box.isRectangle());
        assertTrue(box.isEnabled());
        box.place();
        assertEquals(1, box.zone().x(), "the middle of the entity");
        assertEquals(2, box.zone().y());
    }

    @Test
    void aScriptReadsAndChangesItsCutout() {
        Entity stone = scripted("stone");
        ScriptComponent script = stone.component(ScriptComponent.class);
        IScriptCall open = EntityScriptsTest.CallOf(script, "open").arg(5.0);
        assertTrue(open.invoke(2), fixture.messages(ELogLevel.ERROR).toString());
        assertEquals(5.0, open.number(0));
        assertTrue(open.bool(1));

        stone.component(Cutout2DComponent.class).place();
        IScriptCall probe = EntityScriptsTest.CallOf(script, "probe").arg(0.6).arg(-1.0);
        assertTrue(probe.invoke(2), fixture.messages(ELogLevel.ERROR).toString());
        assertTrue(probe.bool(0));
        assertTrue(probe.bool(1));
        IScriptCall far = EntityScriptsTest.CallOf(script, "probe").arg(20.0).arg(-1.0);
        assertTrue(far.invoke(2));
        assertFalse(far.bool(0));
        assertFalse(far.bool(1));
    }

    @Test
    void refusedAtTheLineOfComponents() {
        fixture.assertDisabled(scripted("both"), "scripts/cutout/both.lua:2: components.cutout: radius, or width "
                + "and height: not both");
        fixture.assertDisabled(scripted("widthonly"), "scripts/cutout/widthonly.lua:2: components.cutout: width "
                + "and height go together");
        fixture.assertDisabled(scripted("badradius"), "scripts/cutout/badradius.lua:2: components.cutout: The "
                + "radius of a cutout is more than 0, got -1.0");
    }
}
