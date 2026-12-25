package io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.tweaks.BoolTweak;
import io.github.mightycode.mightylib.tweaks.FloatTweak;
import io.github.mightycode.mightylib.tweaks.StringTweak;
import io.github.mightycode.mightylib.tweaks.Vector2Tweak;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// The tweaks of an effect: they hold the value drawn, whatever the game gives, until their reset; without engine
class ScreenEffectTweaksTest {
    private static final class Probe extends ScreenEffect2D {
        final ScreenEffectParameter number = number("My number", "uNumber", 1f, 0f, 10f);
        final ScreenEffectParameter same = number("my-number", "uSame", 1f, 0f, 10f);
        final ScreenEffectParameter free = number("free", "uFree", 1f, Float.NEGATIVE_INFINITY,
                Float.POSITIVE_INFINITY);
        final ScreenEffectParameter pair = vector("pair", "uPair", 1f, 2f);
        final ScreenEffectParameter triple = vector("triple", "uTriple", 1f, 2f, 3f);
        final ScreenEffectParameter color = color("color", "uColor", new Color4f(0f, 0f, 0f, 1f));
        final ScreenEffectParameter table = lut("table", "uTable", 1, "day");

        Probe() {
            super("Night Haze", "probe");
        }
    }

    private final Probe probe = new Probe();
    private final ScreenEffectTweaks tweaks = new ScreenEffectTweaks(probe);

    private FloatTweak number() {
        return (FloatTweak) tweaks.group().find("my-number");
    }

    @Test
    void theNamesAreThoseOfTheTweaks() {
        assertTrue(tweaks.group().name().startsWith("screen_effects.night-haze"), tweaks.group().name());
        for (String name : new String[]{"enabled", "intensity", "my-number", "free", "pair", "triple.x", "triple.z",
                "color", "table"})
            assertNotNull(tweaks.group().find(name), name);
        assertEquals(10f, number().max());
        assertNull(tweaks.group().find("triple.w"));
    }

    @Test
    void aTweakHoldsTheValueUntilItsReset() {
        number().set(5f);
        tweaks.sync();
        assertEquals(5f, probe.number.getNumber());
        probe.number.setNumber(2f);
        assertEquals(5f, probe.number.getNumber(), "held, whatever the game gives");
        assertEquals(1f, probe.same.getNumber(), "the parameter of the same tweak name is left alone");
        number().reset();
        tweaks.sync();
        assertEquals(2f, probe.number.getNumber(), "the value of the game");

        ((Vector2Tweak) tweaks.group().find("pair")).set(7f, 8f);
        ((FloatTweak) tweaks.group().find("triple.y")).set(9f);
        ((StringTweak) tweaks.group().find("table")).set("night");
        ((BoolTweak) tweaks.group().find("enabled")).set(false);
        tweaks.sync();
        assertEquals(8f, probe.pair.get(1));
        assertEquals(9f, probe.triple.get(1));
        assertEquals(1f, probe.triple.get(0), "the other components are those given");
        assertFalse(probe.isEnabled());
        // A table held does not fade
        probe.table.fadeTo("dusk");
        assertEquals("night", probe.table.getTexture());
        assertNull(probe.table.getFromTexture());
        assertEquals(1f, probe.table.getMix());

        tweaks.close();
        assertTrue(probe.isEnabled());
        assertEquals(2f, probe.pair.get(1));
        assertEquals("dusk", probe.table.getTexture());
        assertEquals("day", probe.table.getFromTexture());
    }

    @Test
    void theDefaultFollowsTheValueOnceItRests() {
        for (int i = 2; i < 6; ++i) {
            probe.number.setNumber(i);
            tweaks.sync();
        }
        assertEquals(1f, number().defaultValue(), "it moves");
        assertEquals(5f, probe.number.getNumber());
        tweaks.sync();
        assertEquals(5f, number().defaultValue());
        assertFalse(number().isChanged());
        probe.setEnabled(false);
        tweaks.sync();
        assertFalse(((BoolTweak) tweaks.group().find("enabled")).get());
        // What a tweak can't hold as a default is not given to it
        probe.free.setNumber(Float.POSITIVE_INFINITY);
        tweaks.sync();
        tweaks.sync();
        assertEquals(1f, ((FloatTweak) tweaks.group().find("free")).defaultValue());
    }

    @Test
    void aTickAllocatesNothing() {
        number().set(3f);
        Allocations.assertNoAllocationPerOperation(i -> {
            probe.color.set(i % 7 / 7f, 0f, 0f, 1f);
            tweaks.sync();
        }, 20_000);
    }
}
