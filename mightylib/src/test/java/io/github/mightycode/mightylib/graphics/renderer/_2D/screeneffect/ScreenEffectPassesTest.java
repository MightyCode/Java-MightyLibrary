package io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.graphics.renderer.EBlendMode;
import io.github.mightycode.mightylib.graphics.renderer.Material;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.IntPredicate;
import java.util.function.Predicate;

import static io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffectPasses.*;
import static org.junit.jupiter.api.Assertions.*;

// The effects of a chain in the order of the game, those skipped, and where each pass reads and writes; without GL
class ScreenEffectPassesTest {
    private static final int WIDTH = 480;
    private static final int HEIGHT = 270;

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

    // A small glow: the image into the half, the half into the quarter, back onto the half, then the image and the half
    private static final class Routed extends ScreenEffect2D {
        final ScreenEffectSurface half = surface(0.5f);
        final ScreenEffectSurface quarter = surface(0.25f);
        int widthInPasses;
        int scaleInPasses;

        Routed(String name) {
            super(name, "routed");
        }

        @Override
        protected int passes() {
            widthInPasses = half.width();
            scaleInPasses = pixelScale();
            return 4;
        }

        @Override
        protected void route(int pass, ScreenEffectRoute route) {
            if (pass == 0)
                route.write(half);
            else if (pass == 1)
                route.write(quarter);
            else if (pass == 2)
                route.write(half).setBlendMode(EBlendMode.ADDITIVE);
            else
                route.readInput().addImage("glow", 1, half);
        }
    }

    // An effect of two passes with the route of a test
    private static final class Free extends ScreenEffect2D {
        final ScreenEffectSurface work = surface(0.5f);
        final ScreenEffectSurface other = surface(1f);
        final BiConsumer<Integer, ScreenEffectRoute> routing;

        Free(BiConsumer<Integer, ScreenEffectRoute> routing) {
            super("free", "free");
            this.routing = routing;
            // On the units 4 and 5
            lut("table", "table", 4, "table");
        }

        @Override
        protected int passes() {
            return 2;
        }

        @Override
        protected void route(int pass, ScreenEffectRoute route) {
            routing.accept(pass, route);
        }
    }

    private static List<String> built(ScreenEffectPasses passes, ScreenEffectList list) {
        passes.build(list, effect -> ((Probe) effect).ready, WIDTH, HEIGHT, 1);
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
        assertEquals(0, passes.build(list, effect -> true, WIDTH, HEIGHT, 1));
        assertEquals(0, passes.surfaces());
        assertEquals(0, passes.copies());

        // One pass can't read and write the surface of the view: copied back
        list.add(0, new Probe("a"));
        assertEquals(1, passes.build(list, effect -> true, WIDTH, HEIGHT, 1));
        assertEquals(VIEW, passes.input(0));
        assertEquals(FIRST, passes.target(0));
        assertEquals(1, passes.copies());
        assertEquals(1, passes.surfaces());

        // Two passes: one surface, no copy
        list.add(1, new Probe("b"));
        assertEquals(2, passes.build(list, effect -> true, WIDTH, HEIGHT, 1));
        assertEquals(FIRST, passes.target(0));
        assertEquals(FIRST, passes.input(1));
        assertEquals(VIEW, passes.target(1));
        assertEquals(0, passes.copies());
        assertEquals(1, passes.surfaces());

        // More: from one surface to the other, the last pass into the view
        list.add(2, blur);
        assertEquals(List.of("a0", "b0", "blur0", "blur1"), built(passes, list));
        int[] targets = {FIRST, SECOND, FIRST, VIEW};
        for (int i = 0; i < 4; ++i) {
            assertEquals(targets[i], passes.target(i), "target of " + i);
            assertEquals(i == 0 ? VIEW : targets[i - 1], passes.input(i), "source of " + i);
            assertNotEquals(passes.input(i), passes.target(i), "never read and written at once");
        }
        assertEquals(2, passes.surfaces());
        assertEquals(0, passes.copies());

        // More passes than the first size of the plan
        blur.passes = 20;
        assertEquals(22, passes.build(list, effect -> true, WIDTH, HEIGHT, 1));
        assertEquals(19, passes.index(21));
        assertEquals(VIEW, passes.target(21));

        passes.clear();
        assertEquals(0, passes.count());
    }

    // The passes of a routed effect from first on, whose input is there and whose last pass writes there
    private static void assertRouted(ScreenEffectPasses passes, int first, Routed glow, int input, int target) {
        ScreenEffectSurface[] sources = {null, glow.half, glow.quarter, null};
        ScreenEffectSurface[] targets = {glow.half, glow.quarter, glow.half, null};
        for (int i = 0; i < 4; ++i) {
            ScreenEffectRoute route = passes.route(first + i);
            assertSame(glow, passes.effect(first + i));
            assertSame(sources[i], route.source(), "source of " + i);
            assertSame(targets[i], route.target(), "target of " + i);
            assertEquals(input, passes.input(first + i), "the image given to the effect, kept to its last pass");
            assertEquals(i == 2 ? EBlendMode.ADDITIVE : EBlendMode.NONE, route.blendMode());
        }
        assertEquals(target, passes.target(first + 3));
        assertNotEquals(input, target, "read and written by the last pass");
        ScreenEffectRoute last = passes.route(first + 3);
        assertEquals(1, last.images());
        assertEquals("glow", last.uniform(0));
        assertEquals(1, last.unit(0));
        assertSame(glow.half, last.image(0));
        assertTrue(last.usesUnit(1));
        assertFalse(passes.route(first).usesUnit(1));
    }

    @Test
    void aRoutedEffectWritesTheImageOfTheChainInItsLastPassAlone() {
        ScreenEffectList list = new ScreenEffectList(null);
        Routed glow = new Routed("glow");
        ScreenEffectPasses passes = new ScreenEffectPasses();

        // Alone: the image written once, copied back
        list.add(0, glow);
        assertEquals(4, passes.build(list, effect -> true, WIDTH, HEIGHT, 1));
        assertRouted(passes, 0, glow, VIEW, FIRST);
        assertEquals(1, passes.copies());
        assertEquals(1, passes.surfaces());

        // At the start of the chain
        Probe after = new Probe("after");
        list.add(1, after);
        assertEquals(5, passes.build(list, effect -> true, WIDTH, HEIGHT, 1));
        assertRouted(passes, 0, glow, VIEW, FIRST);
        assertEquals(FIRST, passes.input(4));
        assertEquals(VIEW, passes.target(4));
        assertEquals(0, passes.copies());
        assertEquals(1, passes.surfaces());
        // The route of an effect that routes nothing is as given, whatever this place held before
        assertFalse(passes.route(4).isRouted());
        assertNull(passes.route(4).source());
        assertNull(passes.route(4).target());

        // In the middle: from one surface of the chain to the other
        Probe before = new Probe("before");
        list.add(0, before);
        assertEquals(6, passes.build(list, effect -> true, WIDTH, HEIGHT, 1));
        assertRouted(passes, 1, glow, FIRST, SECOND);
        assertEquals(SECOND, passes.input(5));
        assertEquals(VIEW, passes.target(5));
        assertEquals(2, passes.surfaces());

        // At the end
        list.remove(after);
        assertEquals(5, passes.build(list, effect -> true, WIDTH, HEIGHT, 1));
        assertRouted(passes, 1, glow, FIRST, VIEW);
        assertEquals(0, passes.copies());
        assertEquals(1, passes.surfaces());

        // Nothing kept by the routes reused
        passes.clear();
        assertEquals(0, passes.count());
        assertNull(passes.route(2).source());
        assertEquals(0, passes.route(4).images());
    }

    @Test
    void theWorkSurfacesFollowTheSizeOfTheView() {
        ScreenEffectList list = new ScreenEffectList(null);
        Routed glow = new Routed("glow");
        assertEquals(List.of(glow.half, glow.quarter), glow.surfaces());
        assertEquals(0, glow.half.width(), "no view yet");
        list.add(0, glow);
        ScreenEffectPasses passes = new ScreenEffectPasses();
        passes.build(list, effect -> true, WIDTH, HEIGHT, 1);
        assertEquals(240, glow.widthInPasses, "known by passes()");
        assertEquals(135, glow.half.height());
        assertEquals(120, glow.quarter.width());
        assertEquals(68, glow.quarter.height(), "rounded up");
        passes.build(list, effect -> true, 3, 1, 1);
        assertEquals(2, glow.half.width());
        assertEquals(1, glow.quarter.height(), "a pixel at least");
        assertFalse(glow.half.isCreated());
        assertEquals(0, glow.surfaceCount());

        // The rounding of the scale does not add a pixel
        ScreenEffectSurface third = new ScreenEffectSurface(glow, 1 / 3f, null);
        third.size(270, 480);
        assertEquals(90, third.width());
        assertEquals(160, third.height());

        assertThrows(IllegalArgumentException.class, () -> new ScreenEffectSurface(glow, 0f, null));
        assertThrows(IllegalArgumentException.class, () -> new ScreenEffectSurface(glow, 1.5f, null));
        assertThrows(IllegalArgumentException.class, () -> new ScreenEffectSurface(glow, Float.NaN, null));
    }

    // As fine as its window or not: the same surfaces
    @Test
    void theWorkSurfacesAreInVirtualPixels() {
        ScreenEffectList list = new ScreenEffectList(null);
        Routed glow = new Routed("glow");
        assertEquals(1, glow.pixelScale(), "no view yet");
        list.add(0, glow);
        ScreenEffectPasses passes = new ScreenEffectPasses();
        for (int scale : new int[]{1, 2, 5, 1}) {
            passes.build(list, effect -> true, WIDTH, HEIGHT, scale);
            assertEquals(scale, glow.scaleInPasses, "known by passes()");
            assertEquals(240, glow.half.width());
            assertEquals(135, glow.half.height());
            assertEquals(120, glow.quarter.width());
            assertEquals(68, glow.quarter.height());
        }
    }

    // Reads the image given to it in its first three passes, the glow in the second and the fourth
    private static final class Reader extends ScreenEffect2D {
        final ScreenEffectSurface a = surface(0.5f);
        final ScreenEffectSurface b = surface(0.5f);
        boolean fine;

        Reader(String name) {
            super(name, "reader");
        }

        @Override
        protected boolean readsGlow() {
            return true;
        }

        @Override
        protected int passes() {
            return 6;
        }

        @Override
        protected void route(int pass, ScreenEffectRoute route) {
            if (pass == 0)
                route.write(a);
            else if (pass == 1)
                route.read(a).addInput("input", 1).addGlow("glow", 2).write(b);
            else if (pass == 2)
                route.readInput().addImage("a", 1, a).write(b);
            else if (pass == 3)
                route.read(b).addGlow("glow", 1).write(a);
            else if (pass == 4)
                route.write(b);
            else
                route.readInput().addGlow("glow", 1);
            if (fine)
                route.readFine();
        }
    }

    // The passes of the plan for which the question is true
    private static List<Integer> where(ScreenEffectPasses passes, IntPredicate question) {
        List<Integer> result = new ArrayList<>();
        for (int i = 0; i < passes.count(); ++i) {
            if (question.test(i))
                result.add(i);
        }
        return result;
    }

    @Test
    void aFineImageIsReducedForThePassesThatWriteAWorkSurface() {
        ScreenEffectList list = new ScreenEffectList(null);
        Reader first = new Reader("first");
        Reader second = new Reader("second");
        list.add(0, new Probe("before"));
        list.add(1, first);
        list.add(2, second);
        ScreenEffectPasses passes = new ScreenEffectPasses();

        assertEquals(13, passes.build(list, effect -> true, WIDTH, HEIGHT, 3));
        // Neither the effect that routes nothing, nor the last passes
        assertEquals(List.of(1, 2, 3, 7, 8, 9), where(passes, passes::readsReducedInput));
        assertEquals(List.of(2, 4, 8, 10), where(passes, passes::readsReducedGlow));
        // The image is another one for each effect, the glow the same for the frame
        assertEquals(List.of(1, 7), where(passes, passes::reducesInput));
        assertEquals(List.of(2), where(passes, passes::reducesGlow));

        // As asked by the effect
        first.fine = true;
        passes.build(list, effect -> true, WIDTH, HEIGHT, 3);
        assertEquals(List.of(7, 8, 9), where(passes, passes::readsReducedInput));
        assertEquals(List.of(7), where(passes, passes::reducesInput));
        assertEquals(List.of(8), where(passes, passes::reducesGlow));
        first.fine = false;
        passes.build(list, effect -> true, WIDTH, HEIGHT, 2);
        assertEquals(List.of(1, 7), where(passes, passes::reducesInput), "nothing kept by the route");

        // One pixel per virtual pixel: nothing to reduce
        passes.build(list, effect -> true, WIDTH, HEIGHT, 1);
        assertEquals(List.of(), where(passes, passes::readsReducedInput));
        assertEquals(List.of(), where(passes, passes::readsReducedGlow));
        assertEquals(List.of(), where(passes, passes::reducesInput));
        assertEquals(List.of(), where(passes, passes::reducesGlow));
    }

    // Asking for the fine image alone changes no route
    @Test
    void readingTheFineImageIsNotARoute() {
        ScreenEffectRoute route = new ScreenEffectRoute();
        assertSame(route, route.readFine());
        assertTrue(route.isFine());
        assertFalse(route.isRouted());
        route.reset();
        assertFalse(route.isFine());
    }

    private static void assertRefused(BiConsumer<Integer, ScreenEffectRoute> routing, String what) {
        ScreenEffectList list = new ScreenEffectList(null);
        Free free = new Free(routing);
        list.add(0, new Probe("before"));
        list.add(1, free);
        list.add(2, new Probe("after"));
        ScreenEffectPasses passes = new ScreenEffectPasses();
        assertEquals(2, passes.build(list, effect -> true, WIDTH, HEIGHT, 1), what);
        assertEquals("before", passes.effect(0).name());
        assertEquals("after", passes.effect(1).name());
        assertEquals(FIRST, passes.input(1), "the image goes on without it");
        assertEquals(VIEW, passes.target(1));
        assertFalse(passes.route(1).isRouted());
    }

    // The first pass reads an image on each of these units
    private static void onUnits(int pass, ScreenEffectRoute route, Free free, int... units) {
        if (pass != 0)
            return;
        route.write(free.work);
        for (int i = 0; i < units.length; ++i)
            route.addImage("image" + i, units[i], free.other);
    }

    @Test
    void anEffectWhoseRouteIsRefusedIsSkipped() {
        assertRefused((pass, route) -> {
            if (pass == 1)
                route.readInput();
        }, "the image of the chain written before the last pass");
        Routed glow = new Routed("glow");
        assertRefused((pass, route) -> route.write(glow.half), "the surface of another effect");

        // Those that use its own surfaces
        Free[] free = new Free[1];
        List<BiConsumer<Integer, ScreenEffectRoute>> refused = List.of(
                (pass, route) -> route.write(free[0].work),
                (pass, route) -> {
                    if (pass == 0)
                        route.read(free[0].work).write(free[0].work);
                },
                (pass, route) -> {
                    if (pass == 0)
                        route.addImage("image", 1, free[0].work).write(free[0].work);
                },
                (pass, route) -> {
                    if (pass == 0)
                        route.write(free[0].work);
                    else
                        route.setBlendMode(EBlendMode.ADDITIVE);
                },
                // The glow of the view, that the effect does not say it reads
                (pass, route) -> {
                    if (pass == 0)
                        route.addGlow("glow", 1).write(free[0].work);
                },
                // Units: the main one, one of the engine, none, those of the table, one for two images
                (pass, route) -> onUnits(pass, route, free[0], 0),
                (pass, route) -> onUnits(pass, route, free[0], DrawBatch2D.TABLE_UNIT),
                (pass, route) -> onUnits(pass, route, free[0], Material.MAX_TEXTURE_CHANNELS + 1),
                (pass, route) -> onUnits(pass, route, free[0], 4),
                (pass, route) -> onUnits(pass, route, free[0], 5),
                (pass, route) -> onUnits(pass, route, free[0], 1, 1));
        ScreenEffectPasses passes = new ScreenEffectPasses();
        for (int i = 0; i < refused.size(); ++i) {
            ScreenEffectList list = new ScreenEffectList(null);
            free[0] = new Free(refused.get(i));
            list.add(0, free[0]);
            assertEquals(0, passes.build(list, effect -> true, WIDTH, HEIGHT, 1), "route " + i);
            assertEquals(0, passes.surfaces());
        }

        ScreenEffectList units = new ScreenEffectList(null);
        free[0] = new Free((pass, route) -> onUnits(pass, route, free[0], 1, 2, 3, 6));
        units.add(0, free[0]);
        assertEquals(2, passes.build(units, effect -> true, WIDTH, HEIGHT, 1), "a unit each");

        // From one surface to another, then the image: drawn
        ScreenEffectList list = new ScreenEffectList(null);
        free[0] = new Free((pass, route) -> {
            if (pass == 0)
                route.read(free[0].other).addInput("input", 1).write(free[0].work);
        });
        list.add(0, free[0]);
        assertEquals(2, passes.build(list, effect -> true, WIDTH, HEIGHT, 1));
        assertSame(free[0].work, passes.route(1).source(), "the result of the previous pass");
        assertNull(passes.route(0).image(0), "the image given to the effect");
    }

    @Test
    void aPlanBuiltAgainAllocatesNothing() {
        ScreenEffectList list = new ScreenEffectList(null);
        list.add(0, new Probe("before"));
        list.add(1, new Routed("glow"));
        ScreenEffectPasses passes = new ScreenEffectPasses();
        Predicate<ScreenEffect2D> ready = effect -> true;
        int[] reductions = new int[1];
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i) {
                passes.build(list, ready, WIDTH, HEIGHT, 1 + i % 2);
                for (int pass = 0; pass < passes.count(); ++pass)
                    reductions[0] += passes.reducesInput(pass) || passes.reducesGlow(pass) ? 1 : 0;
            }
        }, 5000);
        assertEquals(5, passes.count());
        assertTrue(reductions[0] > 0);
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
