package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.graphics.renderer._2D.SpriteFlash;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.resources.animation.Animator;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.*;

// The declarable flash of the engine and self.flash: played at the time of the world, refused as an error of the script
@ExtendWith(BareEngineExtension.class)
class ScriptFlashTest {
    private ScriptedWorldFixture fixture;
    private Entity entity;

    @BeforeEach
    void setUp() throws InterruptedException {
        fixture = new ScriptedWorldFixture("declared", registry -> {});
        entity = fixture.scripted("flash/hit", 0, 0, 2, 4, MapProperties.EMPTY);
    }

    @AfterEach
    void tearDown() {
        fixture.close();
    }

    private SpriteFlash flash() {
        FlashComponent component = entity.component(FlashComponent.class);
        assertNotNull(component, fixture.errors());
        return component.flash();
    }

    private boolean active() {
        IScriptCall call = fixture.call(entity, "flashing");
        assertTrue(call.invoke(1), fixture.errors());
        return call.bool(0);
    }

    @Test
    void theScriptPlaysAFlash() {
        assertFalse(active());
        assertTrue(fixture.call(entity, "play").arg("#ff8000").arg(0.1).invoke(), fixture.errors());
        assertTrue(active());
        assertEquals(new Color4f(1f, 0x80 / 255f, 0f, 1f), flash().color(), "sRGB as written");
        assertEquals(1f, flash().amount());
        fixture.world.update(0.05f);
        assertTrue(active());
        fixture.world.update(0.05f);
        assertFalse(active());
    }

    @Test
    void theScriptBlinksUntilStopOrDuringATime() {
        assertTrue(fixture.call(entity, "blink").arg("#ff0000").arg(0.2).invoke(), fixture.errors());
        fixture.world.update(0.15f);
        assertTrue(active());
        assertEquals(0f, flash().amount(), "the normal half");
        fixture.world.update(10f);
        assertTrue(active());
        assertTrue(fixture.call(entity, "stop").invoke(), fixture.errors());
        assertFalse(active());

        assertTrue(fixture.call(entity, "blink").arg("#ff0000").arg(0.2).arg(0.5).invoke(), fixture.errors());
        fixture.world.update(0.45f);
        assertTrue(active());
        fixture.world.update(0.05f);
        assertFalse(active());
    }

    // Without a window an animation has no renderer: the flash runs, nothing to draw
    @Test
    void theFlashOfAnAnimationWithoutRenderer() {
        entity = fixture.scripted("flash/hit", 0, 0, 2, 4, MapProperties.EMPTY, new AnimationComponent(new Animator()));
        assertTrue(fixture.call(entity, "play").arg("#ffffff").arg(0.1).invoke(), fixture.errors());
        fixture.world.update(0.05f);
        assertTrue(active());
        fixture.world.update(0.05f);
        assertFalse(active());
        assertEquals("[]", fixture.errors());
    }

    // Refused at the line of the script, nothing flashes
    @Test
    void aRefusedColorOrTimeIsAnErrorOfTheScript() {
        assertFalse(fixture.call(entity, "play").arg("white").arg(0.1).invoke());
        assertTrue(fixture.errors().contains("scripts/flash/hit.lua:5: flash:play: \"#rrggbb\" (hexadecimal digits), "
                + "got \"white\""), fixture.errors());
        assertFalse(fixture.call(entity, "play").arg("#ffffff").arg(0.0).invoke());
        assertTrue(fixture.errors().contains("flash:play: A flash lasts more than 0 seconds, got 0.0"),
                fixture.errors());
        // Finite in Lua, infinite as a float
        assertFalse(fixture.call(entity, "play").arg("#ffffff").arg(1e39).invoke());
        assertTrue(fixture.errors().contains("flash:play: A flash lasts more than 0 seconds, got Infinity"),
                fixture.errors());
        assertFalse(fixture.call(entity, "blink").arg("#ffffff").arg(-1.0).invoke());
        assertTrue(fixture.errors().contains("flash:blink: A blink lasts more than 0 seconds, got -1.0"),
                fixture.errors());
        assertFalse(fixture.call(entity, "blink").arg("#ffffff").arg(0.2).arg(0.0).invoke());
        assertTrue(fixture.errors().contains("flash:blink: The blinks last more than 0 seconds, got 0.0"),
                fixture.errors());
        assertFalse(active());
    }

    @Test
    void theDeclarationHasNoField() {
        fixture.assertDisabled(fixture.scripted("flash/field", 0, 0, 1, 1, MapProperties.EMPTY),
                "scripts/flash/field.lua:2: components.flash.color: unknown field");
    }
}
