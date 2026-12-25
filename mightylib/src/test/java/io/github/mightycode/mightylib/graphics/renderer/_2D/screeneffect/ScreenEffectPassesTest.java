package io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffectPasses.*;
import static org.junit.jupiter.api.Assertions.*;

// The effects of a chain in the order of the game, those skipped, and where each pass reads and writes; without GL
class ScreenEffectPassesTest {
    // An effect of a number of passes, with a program that is ready or not
    private static final class Probe extends ScreenEffect2D {
        int passes = 1;
        boolean ready = true;
        float ticked;

        Probe(String name) {
            super(name, "probe");
        }

        @Override
        protected int passes() {
            return passes;
        }

        @Override
        protected void update(float seconds) {
            ticked += seconds;
        }
    }

    private static List<String> built(ScreenEffectPasses passes, ScreenEffectList list) {
        passes.build(list, effect -> ((Probe) effect).ready);
        List<String> names = new ArrayList<>();
        for (int i = 0; i < passes.count(); ++i)
            names.add(passes.effect(i).name() + passes.index(i));
        return names;
    }

    @Test
    void theEffectsAreAppliedInTheOrderOfTheList() {
        ScreenEffectList list = new ScreenEffectList(null);
        Probe a = new Probe("a");
        Probe b = new Probe("b");
        Probe c = new Probe("c");
        list.add(0, a);
        list.add(1, c);
        list.add(1, b);
        assertEquals(List.of(a, b, c), list.effects());
        assertSame(b, list.get("b"));
        assertNull(list.get("d"));

        ScreenEffectPasses passes = new ScreenEffectPasses();
        assertEquals(List.of("a0", "b0", "c0"), built(passes, list));

        assertTrue(list.remove(b));
        assertFalse(list.remove(b), "no longer in it");
        assertNull(b.chain());
        assertEquals(List.of("a0", "c0"), built(passes, list));
        // Back at another place
        list.add(0, b);
        assertEquals(List.of("b0", "a0", "c0"), built(passes, list));
    }

    @Test
    void anEffectIsInOneListUnderAUniqueName() {
        ScreenEffectList list = new ScreenEffectList(null);
        Probe a = new Probe("a");
        list.add(0, a);
        assertThrows(IllegalArgumentException.class, () -> list.add(1, a), "twice");
        assertThrows(IllegalArgumentException.class, () -> list.add(1, new Probe("a")), "the name is taken");
        assertThrows(IllegalArgumentException.class, () -> new ScreenEffectList(null).add(0, a), "another chain");
        assertThrows(IllegalArgumentException.class, () -> list.add(1, null));
        assertThrows(IndexOutOfBoundsException.class, () -> list.add(3, new Probe("b")));
        assertThrows(IllegalArgumentException.class, () -> new Probe(""));
        assertEquals(1, list.size());

        list.clear();
        assertNull(a.list());
        new ScreenEffectList(null).add(0, a);
    }

    @Test
    void anEffectTurnedOffWithoutIntensityOrNotReadyIsSkipped() {
        ScreenEffectList list = new ScreenEffectList(null);
        Probe off = new Probe("off");
        Probe faint = new Probe("faint");
        Probe loading = new Probe("loading");
        Probe none = new Probe("none");
        Probe kept = new Probe("kept");
        list.add(0, off);
        list.add(1, faint);
        list.add(2, loading);
        list.add(3, none);
        list.add(4, kept);
        off.setEnabled(false);
        faint.setIntensity(0f);
        loading.ready = false;
        none.passes = 0;

        ScreenEffectPasses passes = new ScreenEffectPasses();
        assertEquals(List.of("kept0"), built(passes, list));

        off.setEnabled(true);
        faint.setIntensity(0.5f);
        loading.ready = true;
        none.passes = -1;
        assertEquals(List.of("off0", "faint0", "loading0", "kept0"), built(passes, list));

        // Clamped, and a value that is not a number draws nothing
        assertEquals(1f, faint.setIntensity(3f).getIntensity());
        assertEquals(0f, faint.setIntensity(-1f).getIntensity());
        assertEquals(0f, faint.setIntensity(Float.NaN).getIntensity());
    }

    @Test
    void theImageGoesFromTheViewThroughTheSurfacesOfTheChainAndBack() {
        ScreenEffectList list = new ScreenEffectList(null);
        Probe blur = new Probe("blur");
        blur.passes = 2;
        ScreenEffectPasses passes = new ScreenEffectPasses();

        // Nothing: no surface
        assertEquals(0, passes.build(list, effect -> true));
        assertEquals(0, passes.surfaces());
        assertEquals(0, passes.copies());

        // One pass can't read and write the surface of the view: copied back
        list.add(0, new Probe("a"));
        assertEquals(1, passes.build(list, effect -> true));
        assertEquals(VIEW, passes.source(0));
        assertEquals(FIRST, passes.target(0));
        assertEquals(1, passes.copies());
        assertEquals(1, passes.surfaces());

        // Two passes: one surface, no copy
        list.add(1, new Probe("b"));
        assertEquals(2, passes.build(list, effect -> true));
        assertEquals(FIRST, passes.target(0));
        assertEquals(FIRST, passes.source(1));
        assertEquals(VIEW, passes.target(1));
        assertEquals(0, passes.copies());
        assertEquals(1, passes.surfaces());

        // More: from one surface to the other, the last pass into the view
        list.add(2, blur);
        assertEquals(List.of("a0", "b0", "blur0", "blur1"), built(passes, list));
        int[] targets = {FIRST, SECOND, FIRST, VIEW};
        for (int i = 0; i < 4; ++i) {
            assertEquals(targets[i], passes.target(i), "target of " + i);
            assertEquals(i == 0 ? VIEW : targets[i - 1], passes.source(i), "source of " + i);
            assertNotEquals(passes.source(i), passes.target(i), "never read and written at once");
        }
        assertEquals(2, passes.surfaces());
        assertEquals(0, passes.copies());

        // More passes than the first size of the plan
        blur.passes = 20;
        assertEquals(22, passes.build(list, effect -> true));
        assertEquals(19, passes.index(21));
        assertEquals(VIEW, passes.target(21));

        passes.clear();
        assertEquals(0, passes.count());
    }

    @Test
    void anEffectMovesAtEachTickEvenTurnedOff() {
        Probe effect = new Probe("a");
        effect.setEnabled(false);
        effect.tick(0.25f);
        effect.tick(0.25f);
        assertEquals(0.5f, effect.ticked);
    }
}
