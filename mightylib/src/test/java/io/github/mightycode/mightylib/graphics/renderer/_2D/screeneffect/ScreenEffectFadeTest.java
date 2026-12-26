package io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningBehaviour;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningType;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

// The presets of a chain and the fade of its parameters to their values, tick by tick; without GL
class ScreenEffectFadeTest {
    private static final class Probe extends ScreenEffect2D {
        final ScreenEffectParameter number = number("number", "uNumber", 0f, 0f, 10f);
        final ScreenEffectParameter other = number("other", "uOther", 1f, 0f, 10f);
        final ScreenEffectParameter vector = vector("vector", "uVector", 0f, 0f);
        final ScreenEffectParameter color = color("color", "uColor", new Color4f(0f, 0f, 0f, 1f));
        final ScreenEffectParameter table = lut("table", "uTable", 1, "day");

        Probe(String name) {
            super(name, "probe");
        }
    }

    private final ScreenEffectList list = new ScreenEffectList(null);
    private final Probe probe = new Probe("probe");
    private final ScreenEffectFade fade = new ScreenEffectFade();

    ScreenEffectFadeTest() {
        list.add(0, probe);
    }

    @Test
    void aPresetKeepsOneValuePerParameter() {
        ScreenEffectPreset preset = new ScreenEffectPreset("night")
                .set("probe", "number", 4f)
                .set("probe", "vector", 1f, 2f)
                .setColor("probe", "color", new Color4f(0.1f, 0.2f, 0.3f, 0.4f))
                .setTexture("probe", "table", "night");
        assertEquals("night", preset.name());
        assertEquals(4, preset.size());
        assertEquals("probe", preset.effect(0));
        assertEquals("number", preset.parameter(0));
        assertEquals(1, preset.components(0));
        assertEquals(4f, preset.value(0, 0));
        assertEquals(2, preset.components(1));
        assertEquals(4, preset.components(2));
        assertEquals(0.3f, preset.value(2, 2));
        assertEquals(0, preset.components(3));
        assertEquals("night", preset.texture(3));
        assertNull(preset.texture(0));

        // Given again: replaced at its place
        preset.set("probe", "number", 6f);
        assertEquals(4, preset.size());
        assertEquals(6f, preset.value(0, 0));
        assertTrue(preset.has("probe", "vector"));
        assertTrue(preset.remove("probe", "vector"));
        assertFalse(preset.remove("probe", "vector"));
        assertFalse(preset.has("probe", "vector"));
        assertEquals(3, preset.size());
        assertThrows(NullPointerException.class, () -> preset.setTexture("probe", "table", null));
        assertThrows(NullPointerException.class, () -> new ScreenEffectPreset(null));
    }

    @Test
    void theValuesGoFromWhereTheyAreToThoseOfThePreset() {
        ScreenEffectPreset preset = new ScreenEffectPreset("night")
                .set("probe", "number", 10f)
                .set("probe", "vector", 4f, -8f)
                .setColor("probe", "color", new Color4f(1f, 0.5f, 0f, 0f));
        fade.start(list, preset, 2f);
        assertEquals(3, fade.active());
        assertEquals(0f, probe.number.getNumber(), "nothing moves before a tick");

        fade.update(0.5f);
        assertEquals(2.5f, probe.number.getNumber(), 1e-5f);
        assertEquals(1f, probe.vector.get(0), 1e-5f);
        assertEquals(-2f, probe.vector.get(1), 1e-5f);
        assertEquals(0.25f, probe.color.get(0), 1e-5f);
        assertEquals(0.75f, probe.color.get(3), 1e-5f);
        // A paused clock
        fade.update(0f);
        assertEquals(2.5f, probe.number.getNumber(), 1e-5f);
        fade.update(0.5f);
        assertEquals(5f, probe.number.getNumber(), 1e-5f);
        fade.update(1f);
        assertEquals(10f, probe.number.getNumber());
        assertEquals(-8f, probe.vector.get(1));
        assertEquals(0f, probe.color.get(3));
        assertEquals(0, fade.active(), "over");
        // A parameter the preset does not name kept its value
        assertEquals(1f, probe.other.getNumber());

        // Once over, the game changes the value freely
        probe.number.setNumber(3f);
        fade.update(1f);
        assertEquals(3f, probe.number.getNumber());
    }

    @Test
    void aPresetAppliedWithoutDurationIsThereAtOnce() {
        ScreenEffectPreset preset = new ScreenEffectPreset("night").set("probe", "number", 50f)
                .set("probe", "vector", 3f, 4f).setTexture("probe", "table", "night");
        fade.start(list, preset, 0f);
        assertEquals(0, fade.active());
        assertEquals(10f, probe.number.getNumber(), "clamped to the bounds of the parameter");
        assertEquals(4f, probe.vector.get(1));
        assertEquals("night", probe.table.getTexture());
        assertNull(probe.table.getFromTexture());

        // It ends the fade of the parameters it names
        fade.start(list, new ScreenEffectPreset("a").set("probe", "number", 0f), 2f);
        fade.update(1f);
        fade.start(list, new ScreenEffectPreset("b").set("probe", "number", 8f), -1f);
        assertEquals(0, fade.active());
        fade.update(1f);
        assertEquals(8f, probe.number.getNumber());
    }

    @Test
    void aFadeTakenOverStartsFromTheCurrentValueAndLeavesTheOthersToTheirs() {
        ScreenEffectPreset night = new ScreenEffectPreset("night").set("probe", "number", 10f)
                .set("probe", "other", 5f);
        fade.start(list, night, 2f);
        fade.update(1f);
        assertEquals(5f, probe.number.getNumber(), 1e-5f);
        assertEquals(3f, probe.other.getNumber(), 1e-5f);

        // Back, faster: number alone is taken over
        fade.start(list, new ScreenEffectPreset("day").set("probe", "number", 0f), 1f);
        assertEquals(2, fade.active());
        fade.update(0.5f);
        assertEquals(2.5f, probe.number.getNumber(), 1e-5f, "from 5, halfway to 0");
        assertEquals(4f, probe.other.getNumber(), 1e-5f, "still going to the value of the first preset");
        fade.update(0.5f);
        assertEquals(0f, probe.number.getNumber());
        assertEquals(5f, probe.other.getNumber(), 1e-5f);
        assertEquals(0, fade.active());
    }

    @Test
    void theCurveIsTheOneSetWhenTheFadeStarts() {
        fade.setCurve(ETweeningType.Quadratic, ETweeningBehaviour.In);
        fade.start(list, new ScreenEffectPreset("night").set("probe", "number", 10f), 2f);
        fade.setCurve(ETweeningType.Linear, ETweeningBehaviour.InOut);
        fade.update(1f);
        assertEquals(2.5f, probe.number.getNumber(), 1e-4f, "the square of the half");
        fade.update(1f);
        assertEquals(10f, probe.number.getNumber());
    }

    @Test
    void aTableIsMixedWithTheOneItLeaves() {
        fade.start(list, new ScreenEffectPreset("night").setTexture("probe", "table", "night"), 4f);
        assertEquals("night", probe.table.getTexture());
        assertEquals("day", probe.table.getFromTexture());
        assertEquals(0f, probe.table.getMix());
        fade.update(1f);
        assertEquals(0.25f, probe.table.getMix(), 1e-5f);

        // Back to the table it was leaving: the fade turns from where it is, without a jump
        fade.start(list, new ScreenEffectPreset("day").setTexture("probe", "table", "day"), 4f);
        assertEquals("day", probe.table.getTexture());
        assertEquals("night", probe.table.getFromTexture());
        assertEquals(0.75f, probe.table.getMix(), 1e-5f);
        fade.update(2f);
        assertEquals(0.875f, probe.table.getMix(), 1e-5f);
        fade.update(2f);
        assertNull(probe.table.getFromTexture());
        assertEquals(0, fade.active());

        fade.start(list, new ScreenEffectPreset("night").setTexture("probe", "table", "night"), 4f);
        fade.update(4f);
        assertNull(probe.table.getFromTexture(), "over");
        assertEquals(1f, probe.table.getMix());
        assertEquals(0, fade.active());
    }

    @Test
    void aValueWithoutItsParameterIsLeftOut() {
        ScreenEffectPreset preset = new ScreenEffectPreset("odd")
                .set("unknown", "number", 5f)
                .set("probe", "unknown", 5f)
                .set("probe", "vector", 5f)
                .set("probe", "number", 1f, 2f)
                .setTexture("probe", "color", "night")
                .set("probe", "table", 1f)
                .set("probe", "other", 7f);
        fade.start(list, preset, 1f);
        assertEquals(1, fade.active(), "the only value that has its parameter");
        fade.update(1f);
        assertEquals(7f, probe.other.getNumber());
        assertEquals(0f, probe.number.getNumber());
        assertEquals(0f, probe.vector.get(0));
        assertEquals("day", probe.table.getTexture());
    }

    @Test
    void theFadesOfAnEffectThatLeavesEndWhereTheyAre() {
        Probe second = new Probe("second");
        list.add(1, second);
        ScreenEffectPreset preset = new ScreenEffectPreset("night").set("probe", "number", 10f)
                .set("probe", "other", 9f).set("second", "number", 10f);
        fade.start(list, preset, 2f);
        fade.update(1f);
        fade.forget(probe);
        assertEquals(1, fade.active());
        fade.update(1f);
        assertEquals(5f, probe.number.getNumber(), 1e-5f, "left where it was");
        assertEquals(10f, second.number.getNumber());

        fade.start(list, preset, 2f);
        fade.clear();
        assertEquals(0, fade.active());
    }

    @Test
    void aTickAllocatesNothing() {
        ScreenEffectPreset preset = new ScreenEffectPreset("night").set("probe", "number", 10f)
                .set("probe", "vector", 4f, -8f).setColor("probe", "color", new Color4f(1f, 1f, 1f, 1f))
                .setTexture("probe", "table", "night");
        fade.setCurve(ETweeningType.Sinusoidal, ETweeningBehaviour.InOut);
        fade.start(list, preset, 1_000_000f);
        Allocations.assertNoAllocationPerOperation(i -> fade.update(0.001f), 20_000);
        assertEquals(4, fade.active());
        assertTrue(probe.number.getNumber() > 0f);
    }

    @ParameterizedTest
    @ValueSource(ints = {10, 20, 30, 50, 60, 90, 100, 120, 240, 1000})
    void aFadeOfAWholeNumberOfTicksEndsAtItsLastTick(int tps) {
        float delta = (float) (Math.round(1e9 / tps) / 1e9);
        fade.start(list, new ScreenEffectPreset("night").set("probe", "number", 10f), 1f);
        for (int i = 1; i < tps; ++i)
            fade.update(delta);
        assertEquals(1, fade.active());
        fade.update(delta);
        assertEquals(0, fade.active());
        assertEquals(10f, probe.number.getNumber());
    }
}
