package io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect;

import io.github.mightycode.mightylib.graphics.renderer.EBlendMode;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// The parameters of the bloom, its passes and the levels they go through; without GL (image: BloomEffect2DGLTest)
class BloomEffect2DTest {
    private final BloomEffect2D bloom = new BloomEffect2D();
    private final ScreenEffectList list = new ScreenEffectList(null);
    private final ScreenEffectPasses passes = new ScreenEffectPasses();

    BloomEffect2DTest() {
        list.add(0, bloom);
    }

    private int built(int width, int height) {
        return built(width, height, 1);
    }

    private int built(int width, int height, int scale) {
        return passes.build(list, effect -> true, width, height, scale);
    }

    @Test
    void theParametersAreClamped() {
        assertEquals("bloom", bloom.name());
        assertEquals(0.8f, bloom.getThreshold());
        assertEquals(0.5f, bloom.getKnee());
        assertEquals(1f, bloom.getStrength());
        assertEquals(4f, bloom.getSpread());
        assertEquals(1f, bloom.setThreshold(2f).getThreshold());
        assertEquals(0f, bloom.setKnee(-1f).getKnee());
        assertEquals(BloomEffect2D.MAX_STRENGTH, bloom.setStrength(100f).getStrength());
        assertEquals(1f, bloom.setSpread(0f).getSpread());
        assertEquals(BloomEffect2D.MAX_SPREAD, bloom.setSpread(100f).getSpread());
        Color4f tint = new Color4f(1f, 0.5f, 0.25f, 1f);
        assertEquals(tint, bloom.setTint(tint).getTint(new Color4f(0f, 0f, 0f, 0f)));
        for (String name : new String[]{BloomEffect2D.THRESHOLD, BloomEffect2D.KNEE, BloomEffect2D.STRENGTH,
                BloomEffect2D.SPREAD, BloomEffect2D.TINT})
            assertNotNull(bloom.parameter(name), name);
    }

    @Test
    void theSpreadGivesTheNumberOfPasses() {
        float[] spreads = {1f, 1.01f, 2f, 3.5f, 4f, 6f};
        int[] expected = {2, 4, 4, 8, 8, 12};
        for (int i = 0; i < spreads.length; ++i) {
            bloom.setSpread(spreads[i]);
            assertEquals(expected[i], built(480, 270), "spread " + spreads[i]);
        }
    }

    @Test
    void thePassesGoDownTheLevelsThenUp() {
        bloom.setSpread(3f);
        assertEquals(6, built(480, 270));
        int[] targets = {240, 120, 60, 120, 240};
        for (int i = 0; i < 5; ++i) {
            ScreenEffectRoute route = passes.route(i);
            assertEquals(targets[i], route.target().width(), "target of " + i);
            if (i > 0)
                assertEquals(targets[i - 1], route.source().width(), "source of " + i);
            assertEquals(i < 3 ? EBlendMode.NONE : EBlendMode.ADDITIVE, route.blendMode(), "mix of " + i);
        }
        assertNull(passes.route(0).source(), "the image");
        ScreenEffectRoute last = passes.route(5);
        assertNull(last.target());
        assertEquals(240, last.source().width());
        assertEquals(1, last.images());
        assertNull(last.image(0), "the image again");
    }

    // On a fine image: cut by a first pass into a surface of the virtual size, then the same levels
    @Test
    void aFineImageIsCutByAPassOfItsOwn() {
        bloom.setSpread(3f);
        assertEquals(7, built(480, 270, 3));
        int[] targets = {480, 240, 120, 60, 120, 240};
        for (int i = 0; i < 6; ++i) {
            ScreenEffectRoute route = passes.route(i);
            assertEquals(targets[i], route.target().width(), "target of " + i);
            if (i > 0)
                assertEquals(targets[i - 1], route.source().width(), "source of " + i);
            assertEquals(i < 4 ? EBlendMode.NONE : EBlendMode.ADDITIVE, route.blendMode(), "mix of " + i);
            assertEquals(i == 0, route.readsGlow(), "glow read by " + i);
            assertFalse(passes.readsReducedInput(i) || passes.readsReducedGlow(i), "nothing reduced for " + i);
        }
        assertTrue(passes.route(0).isFine());
        ScreenEffectRoute last = passes.route(6);
        assertNull(last.target());
        assertEquals(240, last.source().width());
        assertNull(last.image(0), "the image again");

        bloom.setStrength(0f);
        assertEquals(0, built(480, 270, 3));
    }

    @Test
    void aSmallViewHasFewerLevels() {
        bloom.setSpread(6f);
        assertEquals(8, built(320, 24), "24, 12, 6, 3, 2, and not 1");
        assertEquals(2, passes.route(3).target().height());
        assertEquals(2, built(3, 2), "one level at least");
        assertEquals(2, built(1, 1));
    }

    @Test
    void withoutStrengthItIsSkipped() {
        assertEquals(8, built(480, 270));
        bloom.setStrength(0f);
        assertEquals(0, built(480, 270));
        bloom.setStrength(1f).setIntensity(0f);
        assertEquals(0, built(480, 270));
    }
}
