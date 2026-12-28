package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.graphics.renderer._2D.light.EOccluderLight2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.EShadowEdge2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.PointLight2D;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.resources.animation.AnimationSetLoader;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.texture.TextureDataLoader;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;
import org.joml.Vector4f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

// The declarable light of the engine: its fields, refused at the line of the components, its methods on self.light,
// its pattern a clip of a set (a sheet "torch" of 32 x 16 pixels), its state restored by init before any light image
@ExtendWith(BareEngineExtension.class)
class LightDeclarationTest {
    private static final float SHEET_WIDTH = 32f;
    private static final float SHEET_HEIGHT = 16f;

    private ScriptedWorldFixture fixture;

    @BeforeEach
    void setUp() throws InterruptedException {
        fixture = new ScriptedWorldFixture("lights", registry -> {},
                List.of(new TextureDataLoader(), new AnimationSetLoader()));
    }

    @AfterEach
    void tearDown() {
        fixture.close();
    }

    private Entity scripted(String script) {
        return fixture.scripted("light/" + script, 0, 0, 2, 4, MapProperties.EMPTY);
    }

    private Light2DComponent lightOf(Entity entity) {
        Light2DComponent light = entity.component(Light2DComponent.class);
        assertNotNull(light, fixture.errors());
        return light;
    }

    private static PointLight2D point(Light2DComponent component) {
        return (PointLight2D) component.light();
    }

    private IScriptCall invoke(Entity entity, String function, int results) {
        IScriptCall call = fixture.call(entity, function);
        assertTrue(call.invoke(results), fixture.errors());
        return call;
    }

    private static void assertRegion(PointLight2D light, float u0, float v0, float u1, float v1, String message) {
        Vector4f region = light.getTextureRegion(new Vector4f());
        assertEquals(u0, region.x, 1e-6f, message);
        assertEquals(v0, region.y, 1e-6f, message);
        assertEquals(u1, region.z, 1e-6f, message);
        assertEquals(v1, region.w, 1e-6f, message);
    }

    @Test
    void theFieldsOfTheLight() {
        Light2DComponent component = lightOf(scripted("lamp"));
        PointLight2D light = point(component);
        assertEquals(3f, light.getWidth());
        assertEquals(2f, light.getHeight());
        assertFalse(component.isCenteredOnEntity());
        assertEquals(1f, component.offsetX());
        assertEquals(0.5f, component.offsetY());
        Color4f color = light.getColor();
        assertEquals(0xff / 255f, color.x, 1e-6f, "sRGB as written");
        assertEquals(0xcc / 255f, color.y, 1e-6f);
        assertEquals(0x88 / 255f, color.z, 1e-6f);
        assertEquals(1.5f, light.getIntensity());
        assertEquals(0.25f, light.getAirIntensity());
        assertFalse(light.isEnabled());
        assertTrue(light.castsShadows());
        assertEquals(4f, light.getShadowDepth());
        assertEquals(EOccluderLight2D.LIT, light.getOccluderLight());
        assertEquals(EShadowEdge2D.SMOOTH, light.getShadowEdge());
        assertEquals(1f, light.getFalloff());
        assertEquals((float) Math.PI / 2, light.getRotation(), 1e-6f, "degrees in the script");
        assertEquals("halo", light.getTexture());
        assertEquals(1f, light.getSourceWidth());
        assertEquals(0.5f, light.getSourceHeight());
        assertNull(component.pattern());

        Light2DComponent plain = lightOf(scripted("plain"));
        PointLight2D defaults = point(plain);
        assertEquals(4f, defaults.getWidth(), "a circle of radius 2");
        assertEquals(4f, defaults.getHeight());
        assertTrue(plain.isCenteredOnEntity());
        assertEquals(1f, defaults.getColor().x);
        assertEquals(1f, defaults.getIntensity());
        assertEquals(0f, defaults.getAirIntensity());
        assertTrue(defaults.isEnabled());
        assertFalse(defaults.castsShadows());
        assertTrue(defaults.getShadowDepth() < 0f, "that of the lighting");
        assertNull(defaults.getOccluderLight(), "that of the lighting");
        assertNull(defaults.getShadowEdge(), "that of the lighting");
        assertEquals(2f, defaults.getFalloff());
        assertEquals(0f, defaults.getRotation());
        assertNull(defaults.getTexture());
        assertEquals(0f, defaults.getSourceWidth(), "given by a point");
        assertEquals(0f, defaults.getSourceHeight());
    }

    @Test
    void theScriptReadsAndChangesItsLight() {
        Entity lamp = scripted("lamp");
        IScriptCall read = invoke(lamp, "read", 13);
        assertFalse(read.bool(0));
        assertEquals("#ffcc88", read.string(1));
        assertEquals(1.5, read.number(2));
        assertEquals(0.25, read.number(3));
        assertEquals(3.0, read.number(4));
        assertEquals(2.0, read.number(5));
        assertEquals(1.0, read.number(6));
        assertEquals(0.5, read.number(7));
        assertEquals(90.0, read.number(8), "degrees read back as written");
        assertEquals(1.0, read.number(9));
        assertTrue(read.bool(10));
        assertEquals(4.0, read.number(11));
        assertEquals("halo", read.string(12));

        invoke(lamp, "change", 0);
        IScriptCall changed = invoke(lamp, "read", 13);
        assertTrue(changed.bool(0));
        assertEquals("#0a80ff", changed.string(1), "read back in small letters");
        assertEquals(2.0, changed.number(2));
        assertEquals(0.0, changed.number(3));
        assertEquals(3.0, changed.number(4), "a circle of radius 1.5");
        assertEquals(3.0, changed.number(5));
        assertEquals(1.0, changed.number(6), "the middle of the entity of 2 x 4");
        assertEquals(2.0, changed.number(7));
        assertEquals(-45.0, changed.number(8));
        assertEquals(0.0, changed.number(9));
        assertFalse(changed.bool(10));
        assertTrue(changed.isNone(11), "that of the lighting again");
        assertTrue(changed.isNone(12), "no texture");
        assertTrue(lightOf(lamp).isCenteredOnEntity());

        assertTrue(fixture.call(lamp, "shape").arg(2.0).arg(3.0).invoke(), fixture.errors());
        IScriptCall source = invoke(lamp, "source", 2);
        assertEquals(2.0, source.number(0));
        assertEquals(3.0, source.number(1));
    }

    @Test
    void theScriptChoosesTheLookInTheOccluders() {
        Entity lamp = scripted("lamp");
        assertEquals("lit", invoke(lamp, "look", 1).string(0));
        for (EOccluderLight2D look : EOccluderLight2D.values()) {
            String name = look.name().toLowerCase(Locale.ROOT);
            assertTrue(fixture.call(lamp, "relook").arg(name).invoke(), fixture.errors());
            assertEquals(look, lightOf(lamp).light().getOccluderLight());
            assertEquals(name, invoke(lamp, "look", 1).string(0));
        }
        assertFalse(fixture.call(lamp, "relook").arg("bright").invoke());
        assertTrue(fixture.errors().contains("light:setOccluderLight: \"fade\", \"dark\" or \"lit\", got "
                + "\"bright\""), fixture.errors());
        assertTrue(fixture.call(lamp, "relook").invoke(), fixture.errors());
        assertNull(lightOf(lamp).light().getOccluderLight());
        assertTrue(invoke(lamp, "look", 1).isNone(0), "that of the lighting again");

        fixture.assertDisabled(scripted("unknownlook"), "scripts/light/unknownlook.lua:2: components.light: "
                + "occluderLight: \"fade\", \"dark\" or \"lit\", got \"LIT\"");
    }

    @Test
    void theScriptChoosesTheEdgeOfTheShadows() {
        Entity lamp = scripted("lamp");
        assertEquals("smooth", invoke(lamp, "edge", 1).string(0));
        for (EShadowEdge2D edge : EShadowEdge2D.values()) {
            String name = edge.name().toLowerCase(Locale.ROOT);
            assertTrue(fixture.call(lamp, "reedge").arg(name).invoke(), fixture.errors());
            assertEquals(edge, lightOf(lamp).light().getShadowEdge());
            assertEquals(name, invoke(lamp, "edge", 1).string(0));
        }
        assertFalse(fixture.call(lamp, "reedge").arg("soft").invoke());
        assertTrue(fixture.errors().contains("light:setShadowEdge: \"hard\" or \"smooth\", got \"soft\""),
                fixture.errors());
        assertTrue(fixture.call(lamp, "reedge").invoke(), fixture.errors());
        assertNull(lightOf(lamp).light().getShadowEdge());
        assertTrue(invoke(lamp, "edge", 1).isNone(0), "that of the lighting again");

        fixture.assertDisabled(scripted("unknownedge"), "scripts/light/unknownedge.lua:2: components.light: "
                + "shadowEdge: \"hard\" or \"smooth\", got \"SMOOTH\"");
    }

    @Test
    void theMethodsRefuseWhatTheDeclarationRefuses() {
        Entity lamp = scripted("lamp");
        assertFalse(fixture.call(lamp, "recolor").arg("ffcc88").invoke());
        assertTrue(fixture.errors().contains("light:setColor: \"#rrggbb\" (hexadecimal digits), got \"ffcc88\""),
                fixture.errors());
        assertFalse(fixture.call(lamp, "dim").arg(-1.0).invoke());
        assertTrue(fixture.errors().contains("light:setIntensity: The intensity of a light is 0 or more: -1.0"),
                fixture.errors());
        assertFalse(fixture.call(lamp, "shape").arg(-1.0).arg(1.0).invoke());
        assertTrue(fixture.errors().contains("light:setSource: The size of the source of a light is 0 or more: "
                + "-1.0 x 1.0"), fixture.errors());
        assertFalse(fixture.call(lamp, "play").invoke());
        assertTrue(fixture.errors().contains("light:play: no set (the light declares none)"), fixture.errors());
        assertEquals(0xcc / 255f, lightOf(lamp).light().getColor().y, 1e-6f, "its color kept");
    }

    @Test
    void aNumberFiniteInLuaButInfiniteAsAFloatIsRefused() {
        Entity lamp = scripted("lamp");
        assertFalse(fixture.call(lamp, "move").arg(1e39).arg(0.0).invoke());
        assertTrue(fixture.errors().contains("light:setOffset: finite numbers, got 1.0E39, 0.0"), fixture.errors());
        // 1e39 degrees are still a finite float once in radians, 1e41 are not
        assertFalse(fixture.call(lamp, "turn").arg(1e41).invoke());
        assertTrue(fixture.errors().contains("light:setRotation: a finite number of degrees, got 1.0E41"),
                fixture.errors());
        assertFalse(fixture.call(lamp, "deepen").arg(1e39).invoke());
        assertTrue(fixture.errors().contains("light:setShadowDepth: 0 or more, got 1.0E39"), fixture.errors());
        Light2DComponent component = lightOf(lamp);
        assertEquals(1f, component.offsetX(), "its offset kept");
        assertEquals((float) Math.PI / 2, point(component).getRotation(), 1e-6f, "its rotation kept");
        assertEquals(4f, component.light().getShadowDepth(), "its shadow depth kept");

        fixture.assertDisabled(scripted("huge"), "scripts/light/huge.lua:3: components.light: shadowDepth: 0 or "
                + "more, got Infinity");
    }

    @Test
    void thePatternIsAClipOfTheSetPlayedAtTheTimeOfTheWorld() {
        Entity torch = scripted("torch");
        Light2DComponent component = lightOf(torch);
        PointLight2D light = point(component);
        assertNotNull(component.pattern());
        assertEquals(0f, light.getFalloff(), "the pattern alone by default");
        assertEquals("torch", light.getTexture());
        assertRegion(light, 0f, 0f, 16f / SHEET_WIDTH, 1f, "the first frame of flicker");

        // speed 2: the frame of 0.25 s is over after 0.125 s
        fixture.world.update(0.125f);
        assertRegion(light, 16f / SHEET_WIDTH, 0f, 1f, 1f, "its second frame");

        IScriptCall play = fixture.call(torch, "play").arg("out").arg(false);
        assertTrue(play.invoke(1), fixture.errors());
        assertEquals("out", play.string(0));
        fixture.world.update(0f);
        assertRegion(light, 16f / SHEET_WIDTH, 0f, 1f, 8f / SHEET_HEIGHT, "the first frame of out");

        IScriptCall speed = fixture.call(torch, "speed").arg(0.5);
        assertTrue(speed.invoke(1), fixture.errors());
        assertEquals(0.5, speed.number(0));

        assertFalse(fixture.call(torch, "play").arg("blaze").arg(false).invoke());
        assertTrue(fixture.errors().contains("light:play: no clip 'blaze' in its set"), fixture.errors());
        assertFalse(fixture.call(torch, "setTexture").invoke());
        assertTrue(fixture.errors().contains("light:setTexture: the light has a set of animations"),
                fixture.errors());
    }

    @Test
    void theLightLeavesWithItsEntity() {
        Entity lamp = scripted("plain");
        Light2DComponent component = lightOf(lamp);
        assertSame(lamp, component.entity());
        assertEquals(1, fixture.world.lightComponentCount());
        assertTrue(fixture.world.remove(lamp));
        assertEquals(0, fixture.world.lightComponentCount(), "out of the lights of the world");
    }

    @Test
    void refusedAtTheLineOfComponents() {
        fixture.assertDisabled(scripted("both"), "scripts/light/both.lua:2: components.light: radius or size: not "
                + "both");
        fixture.assertDisabled(scripted("none"), "scripts/light/none.lua:2: components.light: radius or size: one "
                + "of them is required");
        fixture.assertDisabled(scripted("nohash"), "scripts/light/nohash.lua:2: components.light: color: "
                + "\"#rrggbb\" (hexadecimal digits), got \"ffcc88\"");
        fixture.assertDisabled(scripted("short"), "scripts/light/short.lua:2: components.light: color: "
                + "\"#rrggbb\" (hexadecimal digits), got \"#ffcc8\"");
        fixture.assertDisabled(scripted("nothex"), "scripts/light/nothex.lua:2: components.light: color: "
                + "\"#rrggbb\" (hexadecimal digits), got \"#gg0000\"");
        fixture.assertDisabled(scripted("negative"), "scripts/light/negative.lua:2: components.light: intensity: "
                + "The intensity of a light is 0 or more: -1.0");
        fixture.assertDisabled(scripted("textureset"), "scripts/light/textureset.lua:2: components.light: texture "
                + "or set: not both");
        fixture.assertDisabled(scripted("unknownset"), "scripts/light/unknownset.lua:2: components.light: set: no "
                + "set of animations 'candle'");
        fixture.assertDisabled(scripted("unknownclip"), "scripts/light/unknownclip.lua:2: components.light: clip: "
                + "no clip 'blaze' in the set torch");
        fixture.assertDisabled(scripted("clipnoset"), "scripts/light/clipnoset.lua:2: components.light: clip: for "
                + "a light with a set");
        fixture.assertDisabled(scripted("zeroradius"), "scripts/light/zeroradius.lua:2: components.light: radius: "
                + "a radius above 0, got 0.0");
        fixture.assertDisabled(scripted("badsize"), "scripts/light/badsize.lua:2: components.light: size: 2 "
                + "numbers {width, height}, got 1");
        fixture.assertDisabled(scripted("badsource"), "scripts/light/badsource.lua:2: components.light: source: 2 "
                + "numbers {width, height}, got 1");
        fixture.assertDisabled(scripted("unknown"), "scripts/light/unknown.lua:2: components.light.colour: "
                + "unknown field");
    }

    @Test
    void theStateRestoredByInitIsTheOneOfTheFirstLightImage() {
        Entity torch = new Entity("light/saved").setBox(0, 0, 1, 1);
        EntityId id = new EntityId("room", 3);
        torch.setId(id, null);
        fixture.world.states().of(id).setBool("lit", true).setInt("frame", 1);
        torch.add(new ScriptComponent("light/saved", MapProperties.EMPTY));
        fixture.world.add(torch);

        Light2DComponent component = lightOf(torch);
        PointLight2D light = point(component);
        assertTrue(light.isEnabled(), "lit by init, declared off");
        // Entered then awoken in one call: no light image between its onAdded (in the lighting) and its init. The
        // anchor is what the lighting reads first for each light image: no update since the entity entered
        component.light().getAnchor().position(light, new Vector2f());
        assertRegion(light, 16f / SHEET_WIDTH, 8f / SHEET_HEIGHT, 1f, 1f, "the frame shown by init");
        assertEquals("out", component.pattern().getCurrentName());
    }
}
