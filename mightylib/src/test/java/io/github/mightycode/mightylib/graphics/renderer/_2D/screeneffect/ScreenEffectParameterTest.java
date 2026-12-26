package io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect;

import io.github.mightycode.mightylib.graphics.utils.Shaking2D;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningBehaviour;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningOption;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningType;
import io.github.mightycode.mightylib.physics.tweenings.type.Vector2fTweening;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

// The parameters an effect declares, their bounds, the layout of a color lookup table and the flash of the veil;
// without GL
class ScreenEffectParameterTest {
    // An effect declaring one parameter of each kind
    private static final class Probe extends ScreenEffect2D {
        final ScreenEffectParameter number = number("number", "uNumber", 0.5f, -1f, 2f);
        final ScreenEffectParameter vector = vector("vector", "uVector", 1f, 2f, 3f);
        final ScreenEffectParameter color = color("color", "uColor", new Color4f(0.1f, 0.2f, 0.3f, 0.4f));
        final ScreenEffectParameter table = lut("table", "uTable", 1, "someLut");

        Probe() {
            super("probe", "probe");
        }

        void declareAgain() {
            number("number", "uOther", 0f, 0f, 1f);
        }

        void declareUnordered() {
            number("unordered", "uUnordered", 0f, 1f, 0f);
        }

        void declareWide() {
            vector("wide", "uWide", 1f, 2f, 3f, 4f, 5f);
        }
    }

    private static List<String> names(ScreenEffect2D effect) {
        List<String> names = new ArrayList<>();
        for (ScreenEffectParameter parameter : effect.parameters())
            names.add(parameter.name());
        return names;
    }

    @Test
    void anEffectDeclaresItsParametersAfterItsIntensity() {
        Probe probe = new Probe();
        assertEquals(List.of("intensity", "number", "vector", "color", "table"), names(probe));
        assertSame(probe.number, probe.parameter("number"));
        assertNull(probe.parameter("unknown"));
        assertThrows(UnsupportedOperationException.class, () -> probe.parameters().clear());

        ScreenEffectParameter intensity = probe.parameter(ScreenEffect2D.INTENSITY);
        assertEquals(EScreenEffectParameter.NUMBER, intensity.kind());
        assertEquals(1f, intensity.getNumber());
        probe.setIntensity(0.25f);
        assertEquals(0.25f, intensity.getNumber(), "the same value");
        intensity.setNumber(0.75f);
        assertEquals(0.75f, probe.getIntensity());

        assertThrows(IllegalArgumentException.class, probe::declareAgain, "the name is taken");
        assertThrows(IllegalArgumentException.class, probe::declareUnordered);
        assertThrows(IllegalArgumentException.class, probe::declareWide);
        assertEquals(5, probe.parameters().size());
    }

    @Test
    void aNumberStaysBetweenItsBounds() {
        Probe probe = new Probe();
        assertEquals(1, probe.number.components());
        assertEquals(-1f, probe.number.min());
        assertEquals(2f, probe.number.max());
        assertEquals(0.5f, probe.number.getNumber());
        assertEquals(2f, probe.number.setNumber(5f).getNumber());
        assertEquals(-1f, probe.number.setNumber(-5f).getNumber());
        assertEquals(-1f, probe.number.setNumber(Float.NaN).getNumber(), "not a number: its lowest value");
        assertThrows(IllegalStateException.class, () -> probe.number.set(1f, 2f, 3f, 4f));
        assertThrows(IllegalStateException.class, () -> probe.number.setTexture("lut"));
        assertNull(probe.number.getTexture());
    }

    @Test
    void aVectorAndAColorKeepTheirComponents() {
        Probe probe = new Probe();
        assertEquals(EScreenEffectParameter.VECTOR, probe.vector.kind());
        assertEquals(3, probe.vector.components());
        probe.vector.set(4f, 5f, 6f, 7f);
        assertEquals(6f, probe.vector.get(2));
        assertEquals(0f, probe.vector.get(3), "a component it does not have");
        assertThrows(IllegalStateException.class, () -> probe.vector.setNumber(1f));
        assertThrows(IllegalStateException.class, () -> probe.vector.setColor(new Color4f(1f, 1f, 1f, 1f)));

        assertEquals(EScreenEffectParameter.COLOR, probe.color.kind());
        assertEquals(4, probe.color.components());
        Color4f out = new Color4f(0f, 0f, 0f, 0f);
        assertSame(out, probe.color.getColor(out));
        assertEquals(0.3f, out.getB());
        assertEquals(0.4f, out.getA());
        Color4f given = new Color4f(1f, 0.5f, 0.25f, 0.125f);
        probe.color.setColor(given);
        given.set(0f, 0f, 0f, 0f);
        assertEquals(0.5f, probe.color.get(1), "copied");
    }

    @Test
    void aTableShowsATextureAndFadesFromTheOneItLeaves() {
        Probe probe = new Probe();
        ScreenEffectParameter table = probe.table;
        assertEquals(EScreenEffectParameter.LUT, table.kind());
        assertEquals(0, table.components());
        assertEquals("someLut", table.getTexture());
        assertNull(table.getFromTexture());
        assertEquals(1f, table.getMix());

        table.fadeTo("red");
        assertEquals("red", table.getTexture());
        assertEquals("someLut", table.getFromTexture());
        assertEquals(0f, table.getMix());
        table.fadeMix(0.25f, false);
        // A third table before the middle: from the table it was leaving (two tables are mixed, not three)
        table.fadeTo("blue");
        assertEquals("someLut", table.getFromTexture());
        assertEquals("blue", table.getTexture());
        assertEquals(0f, table.getMix());
        table.fadeMix(0.75f, false);
        // After the middle: from the one it was reaching
        table.fadeTo("red");
        assertEquals("blue", table.getFromTexture());
        assertEquals(0f, table.getMix());
        // A curve that goes beyond its end does not end the fade
        table.fadeMix(1.2f, false);
        assertEquals(1f, table.getMix());
        assertEquals("blue", table.getFromTexture());
        table.fadeMix(1f, true);
        assertNull(table.getFromTexture(), "the fade is over");
        assertEquals(1f, table.getMix());

        // To the table already shown: nothing to fade
        table.fadeTo("red");
        assertNull(table.getFromTexture());
        assertEquals(1f, table.getMix());

        // Shown at once: a fade in progress stops
        table.fadeTo("blue");
        table.setTexture("green");
        assertEquals("green", table.getTexture());
        assertNull(table.getFromTexture());
        assertEquals(1f, table.getMix());
        assertThrows(NullPointerException.class, () -> table.setTexture(null));
    }

    @Test
    void aFadeBetweenTwoTablesTurnsBackFromWhereItIs() {
        ScreenEffectParameter table = new Probe().table;
        table.fadeTo("red");
        table.fadeMix(0.25f, false);

        // Back to the table it was leaving: the same image, the two tables swapped
        table.fadeTo("someLut");
        assertEquals("someLut", table.getTexture());
        assertEquals("red", table.getFromTexture());
        assertEquals(0.75f, table.getMix(), 1e-6f);
        table.fadeMix(0f, false);
        assertEquals(0.75f, table.getMix(), 1e-6f, "the fade starts where the mix was");
        table.fadeMix(0.5f, false);
        assertEquals(0.875f, table.getMix(), 1e-6f);

        // Asked again for the table it is reaching: on from where it is
        table.fadeTo("someLut");
        assertEquals("red", table.getFromTexture());
        assertEquals(0.875f, table.getMix(), 1e-6f);
        table.fadeMix(0.5f, false);
        assertEquals(0.9375f, table.getMix(), 1e-6f);
        table.fadeMix(1f, true);
        assertNull(table.getFromTexture());
        assertEquals(1f, table.getMix());

        // The next fade starts from 0 again
        table.fadeTo("red");
        table.fadeMix(0.5f, false);
        assertEquals(0.5f, table.getMix(), 1e-6f);
    }

    @Test
    void aTableIsAStripOfSquareSlices() {
        assertEquals(16, LutStrip.SizeOf(256, 16));
        assertEquals(32, LutStrip.SizeOf(1024, 32));
        assertEquals(2, LutStrip.SizeOf(4, 2));
        ResourceException refused = assertThrows(ResourceException.class, () -> LutStrip.SizeOf(512, 16));
        assertTrue(refused.getMessage().contains("512 x 16"), refused.getMessage());
        assertThrows(ResourceException.class, () -> LutStrip.SizeOf(64, 64));
        assertThrows(ResourceException.class, () -> LutStrip.SizeOf(1, 1));
        assertThrows(ResourceException.class, () -> LutStrip.SizeOf(0, 0));

        BufferedImage neutral = LutStrip.Neutral(LutStrip.NEUTRAL_SIZE);
        assertEquals(256, neutral.getWidth());
        assertEquals(16, neutral.getHeight());
        assertEquals(0xFF000000, neutral.getRGB(0, 0), "black first");
        assertEquals(0xFFFF0000, neutral.getRGB(15, 0), "red to the right");
        assertEquals(0xFF00FF00, neutral.getRGB(0, 15), "green downwards");
        assertEquals(0xFF0000FF, neutral.getRGB(240, 0), "blue from slice to slice");
        assertEquals(0xFFFFFFFF, neutral.getRGB(255, 15), "white last");
        assertEquals(0xFF112233, neutral.getRGB(3 * 16 + 1, 2), "a step of 17 levels per texel");
        assertThrows(IllegalArgumentException.class, () -> LutStrip.Neutral(1));
        assertThrows(IllegalArgumentException.class, () -> LutStrip.Neutral(65));
    }

    @Test
    void theEffectsOfTheEngineDeclareTheirValues() {
        VignetteEffect2D vignette = new VignetteEffect2D();
        assertEquals("vignette", vignette.name());
        assertEquals(EngineResources.SCREEN_VIGNETTE, vignette.shader());
        assertEquals(List.of("intensity", "radius", "softness", "color"), names(vignette));
        assertEquals(2f, vignette.setRadius(9f).getRadius());
        assertEquals(0.001f, vignette.setSoftness(0f).getSoftness());
        assertEquals(1f, vignette.setColor(new Color4f(1f, 0f, 0f, 1f)).getColor(new Color4f(0f, 0f, 0f, 0f)).getR());
        assertEquals(0.25f, vignette.setRadius(0.25f).parameter(VignetteEffect2D.RADIUS).getNumber());

        ColorGradingEffect2D grading = new ColorGradingEffect2D("day");
        assertEquals("day", grading.name());
        assertEquals(List.of("intensity", "lut"), names(grading));
        assertEquals(EngineResources.NEUTRAL_LUT, grading.getLut());
        assertEquals("warm", grading.setLut("warm").parameter(ColorGradingEffect2D.LUT).getTexture());

        assertEquals(List.of("intensity", "color", "amount", "flash"), names(new ColorVeilEffect2D()));
        assertEquals(List.of("intensity"), names(new InvertEffect2D()));
    }

    @Test
    void theBlurTakesTwoPassesUntilItsRadiusIsTooSmall() {
        BlurEffect2D blur = new BlurEffect2D();
        assertEquals(List.of("intensity", "radius"), names(blur));
        assertEquals(2, blur.wantedPasses());
        assertTrue(blur.linear());
        assertEquals(BlurEffect2D.MAX_RADIUS, blur.setRadius(1000f).getRadius());
        blur.setRadius(4f).setIntensity(0.01f);
        assertEquals(0, blur.wantedPasses(), "a radius of 0.04 pixel");
        blur.setRadius(0f).setIntensity(1f);
        assertEquals(0, blur.wantedPasses());
    }

    @Test
    void theShakeFollowsItsClockAndPutsTheImageBack() {
        ShakeEffect2D shake = new ShakeEffect2D();
        ScreenEffectParameter offset = shake.parameter(ShakeEffect2D.OFFSET);
        assertEquals(0, shake.wantedPasses(), "nothing moves");

        Vector2fTweening decay = new Vector2fTweening();
        decay.setTweeningOption(ETweeningOption.Direct)
                .setTweeningValues(ETweeningType.Linear, ETweeningBehaviour.In)
                .initTwoValue(1f, new Vector2f(40f, 40f), new Vector2f());
        shake.play(new Shaking2D(decay, new Random(3)));
        assertTrue(shake.isShaking());
        shake.tick(0.1f);
        float x = offset.get(0);
        assertTrue(x != 0f && Math.abs(x) <= 40f, "moved: " + x);
        assertEquals(1, shake.wantedPasses());
        shake.tick(0f);
        assertEquals(x, offset.get(0), "a paused clock leaves the image where it is");
        // An intensity too small to move the image by a pixel
        shake.setIntensity(0.001f);
        assertEquals(0, shake.wantedPasses());
        shake.setIntensity(1f);
        shake.tick(2f);
        assertFalse(shake.isShaking());
        assertEquals(0f, offset.get(0));
        assertEquals(0, shake.wantedPasses());

        // Put back at once
        decay.initTwoValue(1f, new Vector2f(40f, 40f), new Vector2f());
        shake.play(new Shaking2D(decay, new Random(3)));
        shake.tick(0.1f);
        shake.stop();
        assertEquals(0f, offset.get(1));
        assertFalse(shake.isShaking());
    }

    @Test
    void theVeilIsSkippedUntilItCoversSomethingAndItsFlashFallsBackAtTheTick() {
        ColorVeilEffect2D veil = new ColorVeilEffect2D();
        assertEquals(0, veil.wantedPasses(), "nothing to cover");
        veil.setAmount(0.5f);
        assertEquals(1, veil.wantedPasses());
        veil.setColor(new Color4f(1f, 0f, 0f, 0f));
        assertEquals(0, veil.wantedPasses(), "a transparent color covers nothing");
        veil.setAmount(0f).setColor(new Color4f(0f, 0f, 0f, 1f));
        assertEquals(1f, veil.setAmount(4f).getAmount(), "clamped");
        veil.setAmount(0f);

        ScreenEffectParameter flash = veil.parameter(ColorVeilEffect2D.FLASH);
        veil.flash(new Color4f(1f, 1f, 0.5f, 0.8f), 2f);
        assertTrue(veil.isFlashing());
        assertEquals(1, veil.wantedPasses());
        assertEquals(0.8f, flash.get(3), 1e-6f);
        assertEquals(0.5f, flash.get(2));
        veil.tick(0.5f);
        assertEquals(0.6f, flash.get(3), 1e-6f, "linear");
        // A paused clock: nothing moves
        veil.tick(0f);
        assertEquals(0.6f, flash.get(3), 1e-6f);
        veil.tick(1f);
        assertEquals(0.2f, flash.get(3), 1e-6f);
        veil.tick(5f);
        assertEquals(0f, flash.get(3));
        assertFalse(veil.isFlashing());
        assertEquals(0, veil.wantedPasses());

        // Replaced by another one, and none for a duration of 0
        veil.flash(new Color4f(1f, 1f, 1f, 1f), 1f);
        veil.tick(0.5f);
        veil.flash(new Color4f(0f, 0f, 1f, 1f), 4f);
        assertEquals(1f, flash.get(3));
        assertEquals(0f, flash.get(0));
        veil.flash(new Color4f(1f, 1f, 1f, 1f), 0f);
        assertFalse(veil.isFlashing());
        assertEquals(0, veil.wantedPasses());
    }

    @ParameterizedTest
    @ValueSource(ints = {10, 20, 30, 50, 60, 90, 100, 120, 240, 1000})
    void aFlashOfAWholeNumberOfTicksEndsAtItsLastTick(int tps) {
        float delta = (float) (Math.round(1e9 / tps) / 1e9);
        ColorVeilEffect2D veil = new ColorVeilEffect2D();
        veil.flash(new Color4f(1f, 1f, 1f, 1f), 1f);
        for (int i = 1; i < tps; ++i)
            veil.tick(delta);
        assertTrue(veil.isFlashing());
        veil.tick(delta);
        assertFalse(veil.isFlashing());
        assertEquals(0, veil.wantedPasses());
    }
}
