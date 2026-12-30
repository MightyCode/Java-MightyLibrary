package io.github.mightycode.mightylib.graphics.particles;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.Scroll2D;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.utils.ManualClock;
import io.github.mightycode.mightylib.resources.DataTypeTestAccess;
import io.github.mightycode.mightylib.resources.animation.AnimationClip;
import io.github.mightycode.mightylib.resources.particles.ParticleEffectData;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.math.FloatCurve;
import io.github.mightycode.mightylib.utils.math.FloatRange;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The simulation of the particles, without window: rates, births, pause, warm-up, order, full emitters, follow-ups,
 * spaces, pools reused, new versions of an effect, behaviors of a game, no allocation once stable.
 */
@ExtendWith(BareEngineExtension.class)
class Particles2DTest {
    private static final float TICK = 1 / 60f;

    private Particles2D particles;
    private final List<LogEntry> logs = new CopyOnWriteArrayList<>();
    private final ILogListener listener = logs::add;

    @BeforeEach
    void setUp() {
        particles = new Particles2D().setRandom(new Random(7));
        Logger.AddListener(listener);
    }

    @AfterEach
    void tearDown() {
        Logger.RemoveListener(listener);
        particles.unload();
    }

    private static ParticleEffectData one(ParticleEmitter.Builder emitter) {
        return new ParticleEffectData("test", ParticleEffect.of(emitter.build()));
    }

    private void run(float seconds, float tick) {
        for (int i = 0, ticks = Math.round(seconds / tick); i < ticks; ++i)
            particles.update(tick);
    }

    // The pool of the emitter of this name
    private ParticlePool pool(String emitter) {
        List<ParticlePool> found = particles.pools().stream().filter(pool -> pool.state.name.equals(emitter))
                .collect(Collectors.toList());
        assertEquals(1, found.size(), "pools of " + emitter);
        return found.get(0);
    }

    private ParticleBuffer buffer(String emitter) {
        return pool(emitter).buffer;
    }

    private List<String> errors() {
        return logs.stream().filter(entry -> entry.level().compareTo(ELogLevel.ERROR) >= 0).map(LogEntry::message)
                .collect(Collectors.toList());
    }

    // ---- Births ----

    @Test
    void theRateIsTheSameWhateverTheTick() {
        for (float tick : new float[]{1 / 30f, 1 / 60f, 1 / 144f}) {
            Particles2D own = new Particles2D().setRandom(new Random(1));
            own.stream(one(ParticleEmitter.builder().rate(50).regular().lifetime(100).capacity(1000)), 0, 0);
            for (int i = 0, ticks = Math.round(2 / tick); i < ticks; ++i)
                own.update(tick);
            assertEquals(100, own.aliveCount(), 1, "at " + Math.round(1 / tick) + " ticks per second");
        }
    }

    // Slowed, a stream has its own group: all its particles follow each change, those born before among the others too,
    // those of the other streams do not. Its follow-ups are born in its time
    @Test
    void aSlowedStreamTakesOnlyItsParticles() {
        ParticleEffectData effect = new ParticleEffectData("test", ParticleEffect.builder()
                .emitter("drop", ParticleEmitter.builder().rate(60).regular().lifetime(0.5f).capacity(200).then("splash"))
                .emitter("splash", ParticleEmitter.builder().burst(1).lifetime(0.5f).capacity(200)).build());
        ParticleStream slow = particles.stream(effect, 0, 0);
        run(0.25f, TICK);
        assertEquals(15, Particles2DTestAccess.alive(particles, "drop"));
        slow.setTimeScale(0.5f);
        run(0.4f, TICK);
        assertEquals(0, Particles2DTestAccess.alive(particles, "splash"), "the first ones still live, at half the speed");
        run(0.6f, TICK);
        assertEquals(30, Particles2DTestAccess.alive(particles, "drop"), 1, "born at half the pace, they live twice as long");
        assertEquals(15, Particles2DTestAccess.alive(particles, "splash"), 1, "their follow-ups");
        run(0.5f, TICK);
        assertEquals(30, Particles2DTestAccess.alive(particles, "splash"), 1, "at half the speed too");

        ParticleStream other = particles.stream(effect, 5, 0);
        slow.setTimeScale(0);
        int stopped = Particles2DTestAccess.alive(particles, "drop");
        run(0.25f, TICK);
        assertEquals(stopped + 15, Particles2DTestAccess.alive(particles, "drop"), 1, "the other stream goes on");
        other.close();
        slow.close();
        run(1.5f, TICK);
        assertEquals(0, particles.aliveCount(), "closed, a stopped stream lets its particles end");
        assertThrows(IllegalArgumentException.class, () -> slow.setTimeScale(-1));
        assertThrows(IllegalArgumentException.class, () -> slow.setTimeScale(Float.NaN));
    }

    // Taken from the group of the others where they are, the others left there; closed, it keeps its speed
    @Test
    void aStreamSlowedLateTakesItsParticlesWhereTheyAre() {
        ParticleEffectData effect = one(ParticleEmitter.builder().rate(60).regular().lifetime(1).capacity(200).speed(8)
                .direction(0, 0));
        ParticleStream slow = particles.stream(effect, 0, 0);
        ParticleStream other = particles.stream(effect, 0, 100);
        run(0.5f, TICK);
        assertEquals(1, particles.pools().size());
        slow.setTimeScale(0);
        run(TICK, TICK);
        assertEquals(2, particles.pools().size());
        ParticleBuffer shared = particles.pools().get(0).buffer, own = particles.pools().get(1).buffer;
        assertEquals(30, own.count());
        assertEquals(31, shared.count());
        for (int i = 0; i < own.count(); ++i)
            assertEquals(0, own.y(i));
        for (int i = 0; i < shared.count(); ++i)
            assertEquals(100, shared.y(i));
        assertEquals(8 * own.age(0), own.x(0), 1e-3f);
        assertTrue(own.age(0) > own.age(29), "from the oldest");

        // Back to the speed of the others, then slowed again: with those born meanwhile
        slow.setTimeScale(1);
        run(5 * TICK, TICK);
        slow.setTimeScale(0.5f);
        other.close();
        slow.close();
        run(1.02f, TICK);
        assertEquals(0, shared.count());
        assertTrue(own.count() > 0, "closed, they end at its speed");
        run(1.1f, TICK);
        assertEquals(0, particles.aliveCount());
    }

    // In a frame that moves, the tick they are taken in is drawn as the others: from where the frame was
    @Test
    void takenApartInAMovingFrameTheyDoNotJump() {
        ParticleFrame2D frame = new ParticleFrame2D();
        ParticleStream stream = particles.stream(one(ParticleEmitter.builder().burst(1).lifetime(100)
                .space(EParticleSpace.FRAME)), 0, 0, new ParticleOptions().frame(frame));
        run(TICK, TICK);
        frame.setPosition(4, 0);
        stream.setTimeScale(0.5f);
        run(TICK, TICK);
        ParticlePool own = particles.pools().get(1);
        assertEquals(1, own.buffer.count());
        assertEquals(0, own.previousOffsetX);
        assertEquals(4, own.offsetX);
    }

    // The moments of the births of a stream, in seconds, during so long
    private static List<Double> moments(ParticleEmitter.Builder emitter, Random random, float tick, int seconds) {
        Particles2D own = new Particles2D().setRandom(random);
        own.stream(one(emitter.lifetime(10000).capacity(20000)), 0, 0);
        for (int i = 0, ticks = Math.round(seconds / tick); i < ticks; ++i)
            own.update(tick);
        assertEquals(0, own.refusedCount());
        ParticleBuffer buffer = own.pools().get(0).buffer;
        List<Double> moments = new ArrayList<>();
        for (int i = 0; i < buffer.count(); ++i)
            moments.add((double) seconds - buffer.age(i));
        return moments;
    }

    @Test
    void aBirthHasTheSameChanceAtEachMoment() {
        List<Double> moments = moments(ParticleEmitter.builder().rate(5), new Random(11), 1 / 10f, 1000);
        int count = moments.size();
        // The rate is their average: 5 000 expected, 70 more or less by chance
        assertEquals(5000, count, 280);
        // The intervals between two births: 0.2 second on average, one in e longer than that, one in e squared
        // longer than twice that, as events that ignore each other
        int[] longer = new int[3];
        for (int i = 1; i < count; ++i) {
            double interval = moments.get(i) - moments.get(i - 1);
            for (int k = 0; k < longer.length; ++k) {
                if (interval > 0.2 * (k + 0.5))
                    ++longer[k];
            }
        }
        for (int k = 0; k < longer.length; ++k)
            assertEquals(Math.exp(-(k + 0.5)), longer[k] / (double) count, 0.03, "longer than " + (k + 0.5));
    }

    @Test
    void theBirthsAreTheSameWhateverTheTick() {
        List<Double> expected = moments(ParticleEmitter.builder().rate(5), new Random(4), 1 / 30f, 20);
        assertTrue(expected.size() > 50);
        List<Double> found = moments(ParticleEmitter.builder().rate(5), new Random(4), 1 / 144f, 20);
        assertEquals(expected.size(), found.size());
        for (int i = 0; i < expected.size(); ++i)
            assertEquals(expected.get(i), found.get(i), 0.01, "birth " + i);
    }

    @Test
    void twoStreamsOfTheSameRateGiveBirthEachAtItsMoments() {
        ParticleEffectData dust = one(ParticleEmitter.builder().rate(1).lifetime(10000).capacity(1000));
        particles.stream(dust, 0, 0);
        particles.stream(dust, 500, 0);
        int together = 0;
        int alone = 0;
        int[] before = new int[2];
        for (int tick = 0; tick < 6000; ++tick) {
            particles.update(TICK);
            if (particles.poolCount() == 0)
                continue;
            ParticleBuffer buffer = buffer("main");
            int[] count = new int[2];
            for (int i = 0; i < buffer.count(); ++i)
                ++count[buffer.x(i) == 0 ? 0 : 1];
            boolean first = count[0] > before[0];
            boolean second = count[1] > before[1];
            if (first && second)
                ++together;
            else if (first || second)
                ++alone;
            before = count;
        }
        assertTrue(alone > 150, alone + " births");
        assertTrue(together < 10, together + " births at the same tick");
    }

    @Test
    void aWarmUpShorterThanAnIntervalSometimesShowsAParticle() {
        // One every ten seconds, for five: a room out of e to the half has none, the others one or more
        ParticleEffectData dust = one(ParticleEmitter.builder().rate(0.1f).warmUp(5).lifetime(5));
        int empty = 0;
        int rooms = 1000;
        for (int i = 0; i < rooms; ++i) {
            particles.clear();
            particles.stream(dust, 0, 0);
            if (particles.aliveCount() == 0)
                ++empty;
        }
        assertEquals(rooms * Math.exp(-0.5), empty, 60);
    }

    @Test
    void regularBirthsAreAtEqualIntervals() {
        List<Double> moments = moments(ParticleEmitter.builder().rate(5).regular(), new Random(11), TICK, 10);
        assertEquals(50, moments.size(), 1);
        for (int i = 0; i < moments.size(); ++i)
            assertEquals(0.2 * (i + 1), moments.get(i), 1e-3, "birth " + i);
    }

    @Test
    void theBirthsOfAStepAreSpreadOverTheWayOfTheStream() {
        ParticleStream stream = particles.stream(one(ParticleEmitter.builder().rate(10).regular().lifetime(100)), 0, 0);
        stream.setPosition(100, 50);
        particles.update(1);
        ParticleBuffer buffer = buffer("main");
        assertEquals(10, buffer.count());
        for (int i = 0; i < 10; ++i) {
            assertEquals(10 * (i + 1), buffer.x(i), 1e-3f);
            assertEquals(5 * (i + 1), buffer.y(i), 1e-3f);
            // Born sooner in the step, it has lived longer
            assertEquals(1 - (i + 1) / 10f, buffer.age(i), 1e-4f);
        }
        // Not moved: born where it stays
        particles.update(1);
        assertEquals(100, buffer.x(19), 1e-3f);

        stream.teleport(500, 0);
        particles.update(1);
        assertEquals(500, buffer.x(20), 1e-3f, "no birth on the way of a jump");
    }

    @Test
    void aParticleBornDuringAStepHasAlreadyMoved() {
        particles.stream(one(ParticleEmitter.builder().rate(1).regular().lifetime(100).speed(10).direction(0, 0)),
                0, 0);
        particles.update(0.5f);
        assertEquals(0, particles.aliveCount());
        particles.update(1);
        // Born in the middle of the step: half a second at 10 units per second
        ParticleBuffer buffer = buffer("main");
        assertEquals(5, buffer.x(0), 1e-3f);
        assertEquals(0.5f, buffer.age(0), 1e-4f);
    }

    @Test
    void aPauseStopsTheBirthsAndTheMoves() {
        ManualClock clock = new ManualClock();
        particles.setClock(clock);
        assertSame(clock, particles.clock());
        particles.stream(one(ParticleEmitter.builder().rate(60).regular().lifetime(100).speed(10)), 0, 0);
        clock.tick(0.5f);
        particles.update();
        // The same tick again: nothing more
        particles.update();
        assertEquals(30, particles.aliveCount());
        float x = buffer("main").x(0);

        clock.setPaused(true);
        for (int i = 0; i < 10; ++i) {
            clock.tick(0.5f);
            particles.update();
        }
        assertEquals(30, particles.aliveCount());
        assertEquals(x, buffer("main").x(0));

        clock.setPaused(false);
        clock.tick(0.5f);
        particles.update();
        assertEquals(60, particles.aliveCount());
        particles.update(0);
        particles.update(-1);
        assertEquals(60, particles.aliveCount());
    }

    @Test
    void aWarmUpGivesAStreamThatAlreadyRuns() {
        particles.stream(one(ParticleEmitter.builder().rate(10).regular().warmUp(2).lifetime(100).gravity(0, 10)),
                0, 0);
        ParticleBuffer buffer = buffer("main");
        assertEquals(20, buffer.count());
        assertEquals(1.9f, buffer.age(0), 1e-3f);
        assertEquals(0, buffer.age(19), 1e-3f);
        // Fallen by steps of a tick: close to half of g t squared
        assertEquals(0.5f * 10 * 1.9f * 1.9f, buffer.y(0), 0.5f);
        assertEquals(0, buffer.y(19), 1e-3f);
        particles.update(0.1f);
        assertEquals(21, buffer.count(), "the rate goes on from the warm-up");
    }

    @Test
    void aWarmUpLeavesOutTheParticlesThatWouldHaveEnded() {
        particles.stream(one(ParticleEmitter.builder().rate(10).regular().warmUp(2).lifetime(0.45f)), 0, 0);
        assertEquals(5, particles.aliveCount());
        // A burst has no warm-up, a start after a stop neither
        ParticleStream stream = particles.stream(
                one(ParticleEmitter.builder().rate(10).regular().warmUp(2).lifetime(50)), 0, 0);
        stream.stop();
        assertFalse(stream.isEmitting());
        stream.start();
        assertTrue(stream.isEmitting());
        assertEquals(5 + 20, particles.aliveCount());
    }

    @Test
    void theOldestParticleStaysFirst() {
        particles.stream(one(ParticleEmitter.builder().rate(200).lifetime(0.2f, 1.5f).capacity(400)), 0, 0);
        for (int tick = 0; tick < 240; ++tick) {
            particles.update(TICK);
            ParticleBuffer buffer = buffer("main");
            for (int i = 1; i < buffer.count(); ++i)
                assertTrue(buffer.age(i - 1) >= buffer.age(i), "tick " + tick + ", particle " + i);
        }
        assertTrue(particles.aliveCount() > 100);
    }

    // ---- Full emitters ----

    @Test
    void aFullEmitterRefusesByDefault() {
        ParticleEffectData effect = one(ParticleEmitter.builder().burst(10).lifetime(1).capacity(4));
        particles.burst(effect, 0, 0);
        assertEquals(4, particles.aliveCount());
        assertEquals(6, particles.refusedCount());
        assertEquals(6, pool("main").refused);
        assertEquals(4, pool("main").peak);
        run(1.1f, TICK);
        particles.burst(effect, 0, 0);
        assertEquals(4, particles.aliveCount());
    }

    @Test
    void aFullEmitterCanReplaceItsOldest() {
        ParticleEffectData effect = one(ParticleEmitter.builder().burst(1).infiniteLifetime().capacity(4)
                .whenFull(EWhenFull.REPLACE_OLDEST));
        for (int i = 0; i < 10; ++i) {
            particles.burst(effect, i, 0);
            if (i % 3 == 0)
                particles.update(TICK);
            ParticleBuffer buffer = buffer("main");
            assertEquals(Math.min(i + 1, 4), buffer.count());
            // The newest last, the oldest gone
            for (int k = 0; k < buffer.count(); ++k)
                assertEquals(i - buffer.count() + 1 + k, buffer.x(k), "burst " + i + ", particle " + k);
        }
        assertEquals(0, particles.refusedCount());
        run(5, TICK);
        assertEquals(4, particles.aliveCount(), "marks never end by themselves");
    }

    // ---- Follow-ups ----

    @Test
    void aFollowUpStartsWhereAParticleEndsAndInheritsFromIt() {
        ParticleEffectData effect = new ParticleEffectData("rain", ParticleEffect.builder()
                .emitter("drop", ParticleEmitter.builder().burst(1).lifetime(0.5f).speed(10).direction(0, 0).size(3)
                        .rotation(0.5f, 0.5f).scale(FloatCurve.linear(1, 2)).then("splash"))
                .emitter("splash", ParticleEmitter.builder().burst(2).lifetime(1).layer(-1))
                .emitter("mist", ParticleEmitter.builder().burst(1).lifetime(1).size(7).then("last"))
                .emitter("last", ParticleEmitter.builder().burst(1).lifetime(1).size(1))
                .build());
        particles.burst(effect, 100, 0, new ParticleOptions().layer(5).depth(2).tint(1, 0, 0, 1));
        assertEquals(2, particles.aliveCount(), "a follow-up never starts by itself");
        assertEquals(5, pool("drop").layer);

        run(0.25f, TICK);
        assertEquals(2, particles.aliveCount());
        run(0.3f, TICK);
        ParticleBuffer splash = buffer("splash");
        assertEquals(2, splash.count());
        assertEquals(4, pool("splash").layer, "the layer of the game plus its own");
        assertEquals(2, pool("splash").depth);
        for (int i = 0; i < 2; ++i) {
            assertEquals(105, splash.x(i), 0.3f);
            assertEquals(0.5f, splash.rotation(i), 1e-5f);
            // The size the drop had when it ended, its scale included
            assertEquals(6, splash.width(i), 0.3f);
            assertEquals(6, splash.height(i), 0.3f);
        }
        assertEquals(0xFF0000FF, splash.meta[ParticleBuffer.TINT], "the tint of the drop");
        assertEquals(0, buffer("drop").count());

        // A follow-up that gives its own size keeps it, and has its own follow-up
        run(0.6f, TICK);
        assertEquals(1, buffer("last").count());
        assertEquals(1, buffer("last").width(0));
    }

    @Test
    void aFollowUpWaitsForTheNextStepWhateverTheOrderOfTheGroups() {
        ParticleEffectData effect = new ParticleEffectData("rain", ParticleEffect.builder()
                .emitter("drop", ParticleEmitter.builder().burst(1).lifetime(0.05f).then("splash"))
                .emitter("splash", ParticleEmitter.builder().burst(1).lifetime(0.05f)).build());
        // The second time, the group of the splash is there already, after the one of the drop
        for (int i = 0; i < 2; ++i) {
            particles.burst(effect, 0, 0);
            particles.update(0.1f);
            assertEquals(1, buffer("splash").count(), "shown once at least, time " + i);
            assertEquals(0, buffer("splash").age(0));
            particles.update(0.1f);
            assertEquals(0, particles.aliveCount());
        }
    }

    // ---- Spaces ----

    @Test
    void theParticlesOfTheWorldStayWhereTheyAreBorn() {
        ParticleStream stream = particles.stream(one(ParticleEmitter.builder().burst(1).rate(0).lifetime(100)), 10, 20);
        stream.setPosition(500, 500);
        particles.update(TICK);
        assertEquals(10, buffer("main").x(0));
        assertEquals(20, buffer("main").y(0));
        assertNull(pool("main").owner);
        assertEquals(0, pool("main").offsetX);
    }

    @Test
    void theParticlesOfALocalStreamFollowIt() {
        ParticleEffectData effect = new ParticleEffectData("aura", ParticleEffect.builder()
                .emitter("glow", ParticleEmitter.builder().burst(1).lifetime(0.5f).space(EParticleSpace.LOCAL)
                        .then("spark"))
                .emitter("spark", ParticleEmitter.builder().burst(1).lifetime(100)).build());
        ParticleStream stream = particles.stream(effect, 10, 20);
        ParticlePool glow = pool("glow");
        assertSame(stream, glow.owner);
        assertEquals(0, glow.buffer.x(0), "counted from its emitter");
        assertEquals(10, glow.offsetX);

        stream.setPosition(50, 20);
        particles.update(TICK);
        assertEquals(50, glow.offsetX);
        assertEquals(10, glow.previousOffsetX, "drawn between the two");
        stream.teleport(90, 20);
        particles.update(TICK);
        assertEquals(90, glow.offsetX);
        stream.setLayer(4).setDepth(6);
        particles.update(TICK);
        assertEquals(4, glow.layer, "drawn where its emitter is, in depth too");
        assertEquals(6, glow.depth);
        assertEquals(1, particles.drawOrder().size());
        assertEquals(90, glow.previousOffsetX, "a jump is not drawn as a slide");

        // Its follow-up lives in the same space, and another stream has its own particles
        run(0.6f, TICK);
        assertSame(stream, pool("spark").owner);
        ParticleStream other = particles.stream(effect, 0, 0);
        assertEquals(2, particles.pools().stream().filter(pool -> pool.owner == other || pool.owner == stream)
                .map(pool -> pool.owner).distinct().count());

        // Closed, it leaves its particles where it is, until they end
        stream.close();
        assertTrue(stream.isClosed());
        stream.start();
        assertFalse(stream.isEmitting());
        other.close();
        int pools = particles.poolCount();
        run(2, TICK);
        assertTrue(particles.poolCount() < pools);
        assertEquals(0, particles.streamCount());

        // In a burst, the same as the world
        particles.clear();
        particles.burst(effect, 30, 40);
        assertNull(pool("glow").owner);
        assertEquals(30, buffer("glow").x(0));
    }

    @Test
    void theParticlesOfAFrameMoveWithIt() {
        ParticleEffectData effect = one(ParticleEmitter.builder().burst(1).infiniteLifetime()
                .space(EParticleSpace.FRAME));
        assertTrue(assertThrows(IllegalArgumentException.class, () -> particles.burst(effect, 0, 0)).getMessage()
                .contains("frame"));
        assertTrue(assertThrows(IllegalArgumentException.class, () -> particles.stream(effect, 0, 0)).getMessage()
                .contains("frame"));

        ParticleFrame2D ground = new ParticleFrame2D().setPosition(30, 0);
        ParticleOptions options = new ParticleOptions().frame(ground);
        particles.burst(effect, 100, 5, options);
        ParticlePool pool = pool("main");
        assertEquals(70, pool.buffer.x(0), "counted from its frame");
        assertEquals(30, pool.offsetX);

        ground.setPosition(40, 0);
        particles.update(TICK);
        assertEquals(40, pool.offsetX);
        assertEquals(30, pool.previousOffsetX);
        assertEquals(70, pool.buffer.x(0));
        ground.teleport(-200, 0);
        particles.update(TICK);
        assertEquals(-200, pool.previousOffsetX);

        // Another frame, other particles; the same frame, the same ones
        particles.burst(effect, 0, 0, options);
        assertEquals(1, particles.poolCount());
        particles.burst(effect, 0, 0, new ParticleOptions().frame(new ParticleFrame2D()));
        assertEquals(2, particles.poolCount());
        assertThrows(IllegalArgumentException.class, () -> ground.setPosition(Float.NaN, 0));
    }

    // A mark left on a ground that scrolls keeps its place on it, a jump of the ground included
    @Test
    void aMarkFollowsTheGroundOfAScroll() {
        ParticleFrame2D frame = new ParticleFrame2D();
        Scroll2D ground = new Scroll2D().setSpeed(-60, 15).setOffset(30, 0).drive(frame);
        ParticleEffectData mark = one(ParticleEmitter.builder().burst(1).infiniteLifetime()
                .space(EParticleSpace.FRAME));
        ground.update();
        particles.burst(mark, 100, 5, new ParticleOptions().frame(frame));
        double onGroundX = 100 - ground.x(), onGroundY = 5 - ground.y();

        ParticlePool pool = pool("main");
        for (int tick = 0; tick < 50; ++tick) {
            double before = ground.x();
            ground.update();
            particles.update(TICK);
            assertEquals(onGroundX, pool.offsetX + pool.buffer.x(0) - ground.x(), 1e-4);
            assertEquals(onGroundY, pool.offsetY + pool.buffer.y(0) - ground.y(), 1e-4);
            assertEquals(before, pool.previousOffsetX, 1e-4, "drawn between the same two places as the ground");
        }

        ground.setOffset(1000, 0);
        particles.update(TICK);
        assertEquals(1000, pool.previousOffsetX, "no slide to the new place");
        assertEquals(onGroundX, pool.offsetX + pool.buffer.x(0) - ground.x(), 1e-3);
    }

    // ---- Options ----

    @Test
    void theOptionsTurnScaleTintAndPushAnEffect() {
        ParticleEffectData effect = one(ParticleEmitter.builder().burst(1).lifetime(100).speed(10).direction(0, 0)
                .size(2).shape(EmissionShapes.line(4, 0, 4, 0)));
        float quarter = (float) (Math.PI / 2);
        particles.burst(effect, 0, 0, new ParticleOptions().rotation(quarter).scale(2, 3).velocity(100, 0)
                .tint(0, 0.5f, 1, 1));
        ParticleBuffer buffer = buffer("main");
        // The shape scaled then turned: (4, 0) becomes (8, 0), then (0, 8)
        assertEquals(0, buffer.x(0), 1e-4f);
        assertEquals(8, buffer.y(0), 1e-4f);
        assertEquals(100, buffer.velocityX(0), 1e-4f);
        assertEquals(10, buffer.velocityY(0), 1e-4f);
        assertEquals(4, buffer.width(0));
        assertEquals(6, buffer.height(0));
        assertEquals(quarter, buffer.rotation(0), 1e-6f);
        assertEquals(0xFFFF8000, buffer.meta[ParticleBuffer.TINT]);

        assertThrows(IllegalArgumentException.class, () -> new ParticleOptions().scale(0));
        assertThrows(IllegalArgumentException.class, () -> new ParticleOptions().depth(Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> new ParticleOptions().rotation(Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> new ParticleOptions().velocity(Float.NaN, 0));
    }

    @Test
    void theOptionsChooseTheRegionOfEveryParticle() {
        ParticleEffectData effect = new ParticleEffectData("mixed", ParticleEffect.builder()
                .emitter("sheet", ParticleEmitter.builder().burst(20).lifetime(100).texture("sheet")
                        .region(0, 0, 4, 4).region(4, 0, 5, 4).region(9, 0, 6, 4))
                .emitter("plain", ParticleEmitter.builder().burst(3).lifetime(100))
                .build());
        particles.burst(effect, 0, 0, new ParticleOptions().region(1));
        assertEquals(20, buffer("sheet").count());
        for (int i = 0; i < 20; ++i)
            assertEquals(5, buffer("sheet").width(i));
        assertEquals(3, buffer("plain").count(), "an emitter without region is played as it is");

        particles.clear();
        particles.burst(effect, 0, 0, new ParticleOptions().region(1).region(-1));
        ParticleBuffer drawn = buffer("sheet");
        assertEquals(3, IntStream.range(0, 20).mapToObj(drawn::width).distinct().count(), "drawn at random again");

        assertThrows(IllegalArgumentException.class, () -> new ParticleOptions().region(-2));
        assertThrows(IllegalArgumentException.class,
                () -> particles.burst(effect, 0, 0, new ParticleOptions().region(3)));
        assertThrows(IllegalArgumentException.class,
                () -> particles.stream(effect, 0, 0, new ParticleOptions().clip("walk")), "no animation");
        assertEquals(23, particles.aliveCount(), "nothing born");
    }

    @Test
    void anEffectIsCheckedBeforeAParticleIsBorn() {
        ParticleEffectData effect = one(ParticleEmitter.builder().burst(1));
        assertThrows(NullPointerException.class, () -> particles.burst(null, 0, 0));
        assertThrows(NullPointerException.class, () -> particles.burst(effect, 0, 0, null));
        assertThrows(IllegalArgumentException.class, () -> particles.burst(effect, Float.NaN, 0));
        assertThrows(IllegalArgumentException.class, () -> particles.stream(effect, 0, Float.POSITIVE_INFINITY));
        ParticleEffectData unread = new ParticleEffectData("unread", "particles/unread.particles");
        assertTrue(assertThrows(IllegalArgumentException.class, () -> particles.burst(unread, 0, 0)).getMessage()
                .contains("not loaded"));
        ParticleEffectData endless = new ParticleEffectData("fire", ParticleEffect.builder()
                .emitter("spark", ParticleEmitter.builder().burst(5))
                .emitter("smoke", ParticleEmitter.builder().rate(3)).build());
        String refusal = assertThrows(IllegalArgumentException.class, () -> particles.burst(endless, 0, 0))
                .getMessage();
        assertTrue(refusal.contains("smoke") && refusal.contains("stream"), refusal);
        assertEquals(0, particles.aliveCount(), "not even its burst");
        assertEquals(0, particles.poolCount());
    }

    // ---- Bursts that last, pools reused ----

    @Test
    void aBurstPlaysTheEmittersThatLastThenForgetsThem() {
        ParticleEffectData effect = new ParticleEffectData("blast", ParticleEffect.builder()
                .emitter("spark", ParticleEmitter.builder().burst(3).lifetime(100))
                .emitter("smoke", ParticleEmitter.builder().burst(2).rate(10).regular().duration(0.5f).lifetime(100)
                        .space(EParticleSpace.LOCAL))
                .build());
        particles.burst(effect, 0, 0);
        assertEquals(5, particles.aliveCount());
        assertEquals(1, particles.streamCount());
        run(0.25f, TICK);
        assertEquals(1, particles.streamCount());
        run(0.5f, TICK);
        assertEquals(0, particles.streamCount());
        assertEquals(5 + 5, particles.aliveCount(), 1);

        // The next one reuses what the first one left
        particles.burst(effect, 50, 0);
        assertEquals(1, particles.streamCount());
        run(1, TICK);
        assertEquals(0, particles.streamCount());
        assertEquals(20, particles.aliveCount(), 2);
        assertEquals(2, particles.poolCount());
    }

    @Test
    void anEmptyPoolGivesItsPlaceBack() {
        ParticleEffectData effect = one(ParticleEmitter.builder().burst(3).lifetime(0.1f));
        ParticleOptions options = new ParticleOptions();
        int most = 0;
        for (int i = 0; i < 1000; ++i) {
            // As a game that draws each effect at the depth of its place
            particles.burst(effect, 0, i, options.depth(i));
            particles.update(TICK);
            most = Math.max(most, particles.poolCount());
        }
        assertTrue(most <= 80, "pools alive together: " + most);
        assertTrue(most >= 6);
        run(2, TICK);
        assertEquals(0, particles.poolCount());
        assertEquals(0, particles.aliveCount());
    }

    @Test
    void thePoolsAreDrawnByLayerThenDepthThenAge() {
        ParticleEffectData effect = one(ParticleEmitter.builder().burst(1).lifetime(100));
        ParticleOptions options = new ParticleOptions();
        int[][] places = {{2, 0}, {0, 5}, {0, 1}, {2, -1}, {0, 5}, {1, 0}};
        for (int[] place : places)
            particles.burst(effect, 0, 0, options.layer(place[0]).depth(place[1]));
        assertEquals(5, particles.poolCount(), "the same layer and depth: the same pool");
        assertEquals(List.of("0/1.0", "0/5.0", "1/0.0", "2/-1.0", "2/0.0"), particles.drawOrder().stream()
                .map(pool -> pool.layer + "/" + pool.depth).collect(Collectors.toList()));
    }

    // ---- New version of an effect ----

    @Test
    void aNewVersionOfAnEffectKeepsTheParticlesAlive() {
        ParticleEffectData data = new ParticleEffectData("fire", ParticleEffect.builder()
                .emitter("flame", ParticleEmitter.builder().rate(10).regular().lifetime(100).size(2).capacity(64))
                .emitter("ash", ParticleEmitter.builder().burst(5).lifetime(100)).build());
        ParticleStream stream = particles.stream(data, 0, 0);
        run(2, 0.1f);
        assertEquals(20, buffer("flame").count());
        assertEquals(5, buffer("ash").count());

        ParticleEffect next = ParticleEffect.builder()
                .emitter("flame", ParticleEmitter.builder().rate(20).regular().lifetime(100).size(9).capacity(8)
                        .whenFull(EWhenFull.REPLACE_OLDEST))
                .emitter("smoke", ParticleEmitter.builder().rate(10).regular().lifetime(100)).build();
        DataTypeTestAccess.takeReloadedContent(data, new ParticleEffectData("fire", next));
        particles.update(0.1f);

        ParticleBuffer flame = buffer("flame");
        // The capacity is the new one: the oldest left; the rate too; what was drawn at birth is kept
        assertEquals(8, flame.count());
        assertEquals(2, flame.width(0), "born before");
        assertEquals(9, flame.width(7), "born after");
        assertTrue(particles.pools().stream().noneMatch(pool -> pool.state.name.equals("ash")),
                "an emitter that left its effect loses its particles");
        assertEquals(1, buffer("smoke").count(), "a new emitter emits at once");
        assertTrue(stream.isEmitting());
        run(1, 0.1f);
        assertEquals(8, flame.count());
        assertEquals(11, buffer("smoke").count());
    }

    @Test
    void aNewVersionMovesAndColorsTheParticlesAlive() {
        ParticleEmitter.Builder mark = ParticleEmitter.builder().burst(1).infiniteLifetime();
        ParticleEffectData data = one(mark);
        particles.burst(data, 0, 0, new ParticleOptions().layer(3));
        particles.burst(one(ParticleEmitter.builder().burst(1).infiniteLifetime()), 0, 0,
                new ParticleOptions().layer(4));
        ParticlePool pool = particles.pools().get(0);
        DataTypeTestAccess.takeReloadedContent(data, one(ParticleEmitter.builder().burst(1).infiniteLifetime()
                .layer(2).alpha(FloatCurve.constant(0))));
        particles.update(TICK);
        assertEquals(5, pool.layer);
        assertSame(pool, particles.drawOrder().get(1), "drawn at its new layer");
        assertEquals(0, alphaOf(pool.buffer, 0), "a constant color is computed again");
    }

    @Test
    void theGravityOfAParticleIsDrawnAtItsBirthAndKept() {
        ParticleEffectData data = one(ParticleEmitter.builder().burst(50).lifetime(100)
                .gravity(FloatRange.of(-3, -1), FloatRange.of(10, 20)));
        particles.burst(data, 0, 0);
        particles.update(1);
        ParticleBuffer buffer = buffer("main");
        float[] speeds = new float[50];
        Set<Float> distinct = new HashSet<>();
        for (int i = 0; i < 50; ++i) {
            speeds[i] = buffer.velocityY(i);
            distinct.add(speeds[i]);
            assertTrue(speeds[i] >= 10 && speeds[i] <= 20, "fall " + speeds[i]);
            assertTrue(buffer.velocityX(i) >= -3 && buffer.velocityX(i) <= -1, "drift " + buffer.velocityX(i));
        }
        assertTrue(distinct.size() > 40, "each its own: " + distinct.size());

        // The same at each step, and after a new version of the effect; the next particles take the new one
        DataTypeTestAccess.takeReloadedContent(data, one(ParticleEmitter.builder().burst(50).lifetime(100)
                .gravity(0, -100)));
        particles.update(1);
        particles.burst(data, 0, 0);
        particles.update(1);
        for (int i = 0; i < 50; ++i)
            assertEquals(3 * speeds[i], buffer.velocityY(i), 1e-3f);
        assertEquals(-100, buffer.velocityY(50), 1e-3f);
    }

    @Test
    void aFixedGravityDrawsNothing() {
        // The particles of an effect of fixed gravity stay the same from a seed
        assertEquals(drawnAfter(ParticleEmitter.builder().burst(3)),
                drawnAfter(ParticleEmitter.builder().burst(3).gravity(5, 100)));
    }

    // What the generator gives after a burst of this emitter, from the same seed
    private long drawnAfter(ParticleEmitter.Builder emitter) {
        Random random = new Random(42);
        particles.setRandom(random);
        particles.burst(one(emitter), 0, 0);
        return random.nextLong();
    }

    private static int alphaOf(ParticleBuffer buffer, int index) {
        int color = buffer.instances[index * ParticleBuffer.INSTANCE_WORDS + ParticleBuffer.INSTANCE_COLOR];
        return ByteOrder.nativeOrder() == ByteOrder.BIG_ENDIAN ? color & 0xFF : color >>> 24;
    }

    @Test
    void aNewEmitterDoesNotMixTheParticlesThatFollowAStream() {
        ParticleEmitter.Builder first = ParticleEmitter.builder().burst(1).lifetime(0.15f)
                .space(EParticleSpace.LOCAL).then("last");
        ParticleEmitter.Builder last = ParticleEmitter.builder().burst(1).lifetime(100);
        ParticleEffectData data = new ParticleEffectData("aura",
                ParticleEffect.builder().emitter("first", first).emitter("last", last).build());
        ParticleStream stream = particles.stream(data, 0, 0);
        particles.update(0.1f);
        // The follow-up is one place further, and starts in the step that reads the new version
        DataTypeTestAccess.takeReloadedContent(data, new ParticleEffectData("aura", ParticleEffect.builder()
                .emitter("first", first).emitter("middle", ParticleEmitter.builder().burst(1).lifetime(100))
                .emitter("last", last).build()));
        stream.stop();
        particles.update(0.1f);
        assertEquals(1, buffer("last").count());
        assertSame(stream, pool("last").owner);
        stream.remove();
        assertEquals(0, particles.aliveCount());
    }

    @Test
    void aBurstEndsEvenWhenItsEmitterLosesItsDuration() {
        ParticleEffectData data = one(ParticleEmitter.builder().rate(10).regular().duration(1).lifetime(0.1f));
        particles.burst(data, 0, 0);
        particles.update(0.1f);
        assertEquals(1, particles.streamCount());
        DataTypeTestAccess.takeReloadedContent(data, one(ParticleEmitter.builder().rate(10).regular().lifetime(0.1f)));
        run(0.3f, 0.1f);
        assertEquals(0, particles.streamCount());
        assertEquals(0, particles.aliveCount());
    }

    // ---- Shapes and behaviors of a game ----

    @Test
    void aShapeThatThrowsStopsItsEmitterAlone() {
        ParticleEffectData data = new ParticleEffectData("mixed", ParticleEffect.builder()
                .emitter("bad", ParticleEmitter.builder().burst(3).lifetime(100).shape((random, point) -> {
                    throw new IllegalStateException("no place");
                }))
                .emitter("good", ParticleEmitter.builder().burst(3).lifetime(100)).build());
        particles.burst(data, 0, 0);
        particles.update(TICK);
        assertEquals(1, errors().size(), errors().toString());
        assertTrue(errors().get(0).contains("bad") && errors().get(0).contains("shape"), errors().get(0));
        assertEquals(0, buffer("bad").count(), "no particle without place");
        assertEquals(3, buffer("good").count());
    }

    @Test
    void aBehaviorCannotClearTheParticlesItReceives() {
        ParticleEffectData data = one(ParticleEmitter.builder().burst(2).lifetime(100)
                .behavior((buffer, seconds) -> particles.clear()));
        particles.burst(data, 0, 0);
        particles.update(TICK);
        assertEquals(1, errors().size(), errors().toString());
        assertEquals(0, particles.aliveCount(), "reported as any behavior that throws");
        // Allowed again out of it
        particles.clear();
        assertEquals(0, particles.poolCount());
    }


    @Test
    void aBehaviorOfAGameChangesTheParticles() {
        IParticleBehavior wind = (buffer, seconds) -> {
            for (int i = 0; i < buffer.count(); ++i) {
                if (!buffer.isAlive(i))
                    continue;
                buffer.setVelocity(i, buffer.velocityX(i) + 10 * seconds, buffer.velocityY(i));
                buffer.setSize(i, 1 + buffer.life(i), 1);
                buffer.setRotation(i, buffer.age(i));
                buffer.setSpin(i, 0);
                if (buffer.x(i) > 4)
                    buffer.kill(i);
            }
        };
        particles.stream(new ParticleEffectData("leaves", ParticleEffect.builder()
                .emitter("leaf", ParticleEmitter.builder().rate(10).regular().lifetime(10).behavior(wind).then("dust"))
                .emitter("dust", ParticleEmitter.builder().burst(1).lifetime(100)).build()), 0, 0);
        run(1, 0.1f);
        ParticleBuffer leaf = buffer("leaf");
        assertEquals(10, leaf.count());
        assertTrue(leaf.velocityX(0) > 5);
        assertEquals(leaf.age(0), leaf.rotation(0));
        assertEquals(1 + leaf.age(0) / 10, leaf.width(0), 1e-4f);
        assertEquals(10, leaf.lifetime(0));

        run(3, 0.1f);
        assertTrue(buffer("dust").count() > 0, "a particle killed starts the follow-up");
        for (int i = 0; i < leaf.count(); ++i)
            assertTrue(leaf.x(i) <= 4 + 1e-3f);
    }

    @Test
    void aBehaviorThatThrowsStopsItsEmitterAlone() {
        IParticleBehavior broken = (buffer, seconds) -> {
            if (buffer.count() > 3)
                throw new IllegalStateException("too many");
        };
        ParticleEffectData data = new ParticleEffectData("mixed", ParticleEffect.builder()
                .emitter("bad", ParticleEmitter.builder().rate(10).regular().lifetime(100).behavior(broken))
                .emitter("good", ParticleEmitter.builder().rate(10).regular().lifetime(100)).build());
        particles.stream(data, 0, 0);
        run(2, 0.1f);
        assertEquals(1, errors().size(), errors().toString());
        assertTrue(errors().get(0).contains("bad") && errors().get(0).contains("mixed"), errors().get(0));
        assertEquals(0, buffer("bad").count());
        assertEquals(20, buffer("good").count());
        assertTrue(particles.refusedCount() > 0, "its births are refused");

        // The next version of the effect gives it another chance
        DataTypeTestAccess.takeReloadedContent(data, new ParticleEffectData("mixed", ParticleEffect.builder()
                .emitter("bad", ParticleEmitter.builder().rate(10).regular().lifetime(100))
                .emitter("good", ParticleEmitter.builder().rate(10).regular().lifetime(100)).build()));
        run(1, 0.1f);
        assertEquals(10, buffer("bad").count());
    }

    @Test
    void theColorOfAParticleIsItsGradientTimesItsTint() {
        particles.burst(one(ParticleEmitter.builder().burst(1).lifetime(1).alpha(FloatCurve.linear(1, 0))), 0, 0,
                new ParticleOptions().tint(1, 0.5f, 0, 1));
        ParticleBuffer buffer = buffer("main");
        int color = buffer.instances[ParticleBuffer.INSTANCE_COLOR];
        if (ByteOrder.nativeOrder() == ByteOrder.BIG_ENDIAN)
            color = Integer.reverseBytes(color);
        assertEquals(0xFF0080FF, color);
        particles.update(0.5f);
        color = buffer.instances[ParticleBuffer.INSTANCE_COLOR];
        if (ByteOrder.nativeOrder() == ByteOrder.BIG_ENDIAN)
            color = Integer.reverseBytes(color);
        assertEquals(0x80, color >>> 24, 1);

        buffer.setTint(0, 0, 0, 1, 1);
        particles.update(0.1f);
        assertEquals(0xFF0000, buffer.instances[ParticleBuffer.INSTANCE_COLOR] & 0xFFFFFF);
    }

    // ---- Areas ----

    private static ParticleOptions fill(float width, float height) {
        return new ParticleOptions().fill(width, height);
    }

    // The particles born in 20 seconds over an area, at 0.5 per second and per square unit
    private long bornOver(float width, float height) {
        Particles2D own = new Particles2D().setRandom(new Random(3));
        own.stream(one(ParticleEmitter.builder().rate(0.5f).regular().lifetime(100)), 0, 0, fill(width, height));
        for (int i = 0; i < 1200; ++i)
            own.update(TICK);
        assertEquals(0, own.refusedCount());
        return own.aliveCount();
    }

    @Test
    void theBirthsFollowTheArea() {
        assertEquals(0.5f * 24 * 20, bornOver(6, 4), 1);
        assertEquals(0.5f * 48 * 20, bornOver(12, 4), 1, "twice the area, twice the births");
        assertEquals(0.5f * 0.25f * 20, bornOver(0.5f, 0.5f), 1);
        assertEquals(0, bornOver(0, 100));
        // Four times the capacity of the emitter, none refused
        assertEquals(0.5f * 100 * 20, bornOver(10, 10), 1);
    }

    @Test
    void theParticlesAreBornAllOverTheArea() {
        // Instead of the shape of the emitter, turned by the options and not scaled
        particles.burst(one(ParticleEmitter.builder().burst(10).lifetime(9).shape(EmissionShapes.circle(500))),
                100, 50, fill(20, 4).rotation((float) Math.PI / 2).scale(3));
        ParticleBuffer buffer = buffer("main");
        assertEquals(800, buffer.count());
        int[] quarters = new int[4];
        for (int i = 0; i < buffer.count(); ++i) {
            float x = buffer.x(i) - 100;
            float y = buffer.y(i) - 50;
            assertTrue(Math.abs(x) <= 2.001f && Math.abs(y) <= 10.001f, x + ", " + y);
            ++quarters[(x < 0 ? 0 : 1) + (y < 0 ? 0 : 2)];
        }
        for (int quarter : quarters)
            assertEquals(200, quarter, 50);
    }

    @Test
    void thePartOfAParticleOfABurstIsAChance() {
        ParticleEffectData effect = one(ParticleEmitter.builder().burst(1).lifetime(9));
        for (int i = 0; i < 1000; ++i)
            particles.burst(effect, 0, 0, fill(0.5f, 0.5f));
        assertEquals(250, particles.aliveCount(), 45);
        particles.clear();
        particles.burst(effect, 0, 0, fill(0, 5));
        assertEquals(0, particles.aliveCount());
    }

    @Test
    void theAreaOfAStreamChangesOnTheWay() {
        ParticleStream stream = particles.stream(one(ParticleEmitter.builder().rate(10).regular().lifetime(100)), 0, 0);
        run(1, TICK);
        assertEquals(10, particles.aliveCount(), 1);
        stream.setFill(2, 5);
        run(1, TICK);
        assertEquals(110, particles.aliveCount(), 1);
        stream.setFill(0, 5);
        run(1, TICK);
        assertEquals(110, particles.aliveCount(), 1);
        stream.noFill();
        run(1, TICK);
        assertEquals(120, particles.aliveCount(), 1);
        for (float bad : new float[]{-1, Float.NaN, Float.POSITIVE_INFINITY}) {
            assertThrows(IllegalArgumentException.class, () -> stream.setFill(bad, 1));
            assertThrows(IllegalArgumentException.class, () -> stream.setFill(1, bad));
        }
    }

    @Test
    void aStreamGivesBirthAgainAfterAnAreaWithoutBounds() {
        ParticleStream stream = particles.stream(one(ParticleEmitter.builder().rate(1).lifetime(100)), 0, 0,
                fill(0, 0));
        stream.setRate(0).setFill(Float.MAX_VALUE, Float.MAX_VALUE);
        run(1, TICK);
        assertEquals(0, particles.aliveCount());
        stream.setRate(1).setFill(10, 10);
        run(1, TICK);
        assertEquals(100, particles.aliveCount(), 40);
    }

    @Test
    void theAreasOfAnEmitterShareAGroupThatGrows() {
        ParticleEffectData effect = one(ParticleEmitter.builder().rate(1).regular().warmUp(4).lifetime(4));
        ParticleStream[] streams = new ParticleStream[5];
        for (int i = 0; i < streams.length; ++i)
            streams[i] = particles.stream(effect, i * 10, 0, fill(10, 10));
        // Dense from the start: 5 areas of 100 square units, 4 seconds of births each
        assertEquals(2000, particles.aliveCount(), 10);
        ParticlePool pool = pool("main");
        assertEquals(2048, pool.capacity);
        run(8, TICK);
        assertEquals(2000, particles.aliveCount(), 10);
        assertEquals(0, particles.refusedCount());
        assertSame(pool, pool("main"));

        // The others keep their density when one closes; the arrays stay
        streams[0].close();
        run(5, TICK);
        assertEquals(1600, particles.aliveCount(), 10);
        assertEquals(2048, pool.capacity);

        // Emptied, its arrays are not kept for the next group
        for (ParticleStream stream : streams)
            stream.close();
        run(6, TICK);
        assertEquals(0, particles.poolCount());
        particles.burst(one(ParticleEmitter.builder().burst(1)), 0, 0);
        particles.stream(effect, 0, 0, fill(0, 0));
        assertEquals(256, pool("main").capacity);
    }

    @Test
    void theRestOfAnEffectKeepsItsCapacity() {
        ParticleEffectData effect = one(ParticleEmitter.builder().burst(50).lifetime(9).capacity(100));
        particles.burst(effect, 0, 0, fill(1, 4));
        assertEquals(200, particles.aliveCount());
        assertEquals(256, pool("main").capacity);
        // Another group: what fills no area is refused as before
        for (int i = 0; i < 3; ++i)
            particles.burst(effect, 0, 0, new ParticleOptions().layer(1));
        assertEquals(300, particles.aliveCount());
        assertEquals(50, particles.refusedCount());
        // Particles that never end would fill any group
        particles.clear();
        particles.burst(one(ParticleEmitter.builder().burst(50).infiniteLifetime().capacity(100)), 0, 0, fill(1, 4));
        assertEquals(100, particles.aliveCount());
    }

    @Test
    void aGroupHasALargestSizeToldOnce() {
        ParticleEffectData effect = one(ParticleEmitter.builder().rate(10).lifetime(2, 4).warmUp(4));
        particles.stream(effect, 0, 0, fill(100, 100));
        particles.stream(effect, 0, 0, fill(100, 100));
        run(1, TICK);
        assertEquals(ParticlePool.LARGEST, particles.aliveCount(), 3500);
        assertEquals(ParticlePool.LARGEST, pool("main").capacity);
        assertTrue(particles.refusedCount() > 0);
        assertEquals(1, warnings().size(), warnings()::toString);
        assertTrue(warnings().get(0).contains("The emitter main of the particle effect 'test' fills areas that need "
                + "about 400000 particles at once, more than the 16384 of a group"), warnings().get(0));
        // Areas no computer could fill: refused at once, not counted one by one
        particles.burst(one(ParticleEmitter.builder().burst(100)), 0, 0, fill(Float.MAX_VALUE, Float.MAX_VALUE));
        particles.stream(effect, 0, 0, fill(Float.MAX_VALUE, Float.MAX_VALUE)).setRate(0);
        run(0.1f, TICK);
        assertEquals(0, errors().size());
    }

    @Test
    void anEffectOfALargerCapacityIsNotCutToTheLargestGrowth() {
        ParticleEffectData mist = one(ParticleEmitter.builder().burst(1).rate(1).regular().warmUp(1).lifetime(9)
                .capacity(50000));
        particles.burst(one(ParticleEmitter.builder().burst(1).lifetime(9).capacity(50000)), 0, 0, fill(200, 100));
        assertEquals(20000, particles.aliveCount());
        particles.clear();
        particles.stream(mist, 0, 0, fill(200, 100));
        assertEquals(40000, particles.aliveCount(), 2, "its burst and its warm-up");
        assertEquals(0, particles.refusedCount());
        assertEquals(0, warnings().size(), warnings()::toString);
    }

    @Test
    void theAreasStoppedAreNotInTheCountOfTheWarning() {
        ParticleEffectData effect = one(ParticleEmitter.builder().rate(10).lifetime(2, 4).warmUp(4));
        for (int i = 0; i < 5; ++i)
            particles.stream(effect, 0, 0, fill(10, 10)).stop();
        particles.stream(effect, 0, 0, fill(100, 100));
        assertEquals(1, warnings().size(), warnings()::toString);
        assertTrue(warnings().get(0).contains("about 400000 particles at once"), warnings().get(0));
    }

    private List<String> warnings() {
        return logs.stream().filter(entry -> entry.level() == ELogLevel.WARNING).map(LogEntry::message)
                .collect(Collectors.toList());
    }

    @Test
    void theFollowUpsOfAnAreaGrowTheirGroupToo() {
        ParticleEffectData rain = new ParticleEffectData("rain", ParticleEffect.builder()
                .emitter("drop", ParticleEmitter.builder().burst(1).lifetime(0.1f).then("splash"))
                .emitter("splash", ParticleEmitter.builder().burst(3).lifetime(5)
                        .shape(EmissionShapes.line(0, 0, 0, 0)))
                .build());
        particles.burst(rain, 0, 0, fill(20, 20));
        run(0.2f, TICK);
        // Its own burst and its own shape: where the drop ended
        assertEquals(1200, buffer("splash").count());
        assertEquals(0, particles.refusedCount());
        assertEquals(buffer("splash").x(0), buffer("splash").x(1));
        assertEquals(2048, pool("splash").capacity);
    }

    @Test
    void aNewVersionOfAnEffectKeepsTheGroupsThatGrew() {
        ParticleEffectData effect = one(ParticleEmitter.builder().rate(1).regular().warmUp(4).lifetime(4));
        particles.stream(effect, 0, 0, fill(20, 20));
        assertEquals(1600, particles.aliveCount(), 2);
        assertEquals(2048, pool("main").capacity);
        DataTypeTestAccess.takeReloadedContent(effect, one(ParticleEmitter.builder().rate(1).regular().lifetime(4)
                .capacity(300)));
        particles.update(TICK);
        assertEquals(2048, pool("main").capacity);
        run(1, TICK);
        assertEquals(1600, particles.aliveCount(), 5);
        assertEquals(0, particles.refusedCount());
    }

    @Test
    void regularBirthsDrawNothingForTheirMoments() {
        // Every kind of birth, as it was before the areas (values of the code of then): the same draws, and the same
        // particles
        Random random = new Random(42);
        particles.setRandom(random);
        ParticleEffectData effect = new ParticleEffectData("all", ParticleEffect.builder()
                .emitter("a", ParticleEmitter.builder().rate(37).regular().burst(2, 9).warmUp(1).lifetime(0.2f, 0.7f)
                        .shape(EmissionShapes.rectangle(4, 4)).speed(1, 2).size(1, 3).then("b"))
                .emitter("b", ParticleEmitter.builder().burst(1, 3).lifetime(0.1f, 0.3f).spin(-1, 1)).build());
        ParticleEffectData puff = one(ParticleEmitter.builder().burst(3, 8).lifetime(0.5f, 1)
                .shape(EmissionShapes.rectangle(2, 6)).speed(1, 5));
        particles.stream(effect, 0, 0);
        run(3, TICK);
        assertEquals(-9207401066549300047L, random.nextLong());

        particles.burst(puff, 5, -3, new ParticleOptions().rotation(1).scale(2, 3).velocity(4, -1));
        run(0.1f, TICK);
        assertParticles("a", 19, 13.7433, -37.9902, -59.8600, 45.8560, 35.3784, 108.6225);
        assertParticles("b", 8, 11.7897, -19.4476, 0, 0, 3.1500, 7.2235);
        assertParticles("main", 5, 60.0357, -22.4638, 63.7318, -3.0299, 1.5000, 11.7859);
        assertEquals(7796122954123989877L, random.nextLong());
    }

    // The sums of the x, y, velocities, ages and lifetimes of the particles, each one times its rank from 1: another
    // place or another order gives another sum
    private void assertParticles(String emitter, int count, double... sums) {
        ParticleBuffer buffer = buffer(emitter);
        assertEquals(count, buffer.count(), emitter);
        double[] found = new double[sums.length];
        for (int i = 0; i < count; ++i) {
            float[] values = {buffer.x(i), buffer.y(i), buffer.velocityX(i), buffer.velocityY(i), buffer.age(i),
                    buffer.lifetime(i)};
            for (int k = 0; k < values.length; ++k)
                found[k] += values[k] * (i + 1);
        }
        assertArrayEquals(sums, found, 0.01, emitter);
    }

    // ---- Memory ----

    @Test
    void nothingIsAllocatedOnceStable() {
        ParticleEffectData rain = new ParticleEffectData("rain", ParticleEffect.builder()
                .emitter("drop", ParticleEmitter.builder().burst(2).lifetime(0.2f, 0.4f).speed(5, 10).then("splash"))
                .emitter("splash", ParticleEmitter.builder().burst(2, 3).lifetime(0.1f, 0.3f)
                        .alpha(FloatCurve.linear(1, 0)).scale(FloatCurve.linear(1, 2)))
                .emitter("mist", ParticleEmitter.builder().rate(30).duration(0.2f).lifetime(0.2f)
                        .shape(EmissionShapes.circle(3)))
                .build());
        ParticleEffectData marks = one(ParticleEmitter.builder().burst(1).infiniteLifetime().capacity(32)
                .whenFull(EWhenFull.REPLACE_OLDEST));
        ParticleStream stream = particles.stream(one(ParticleEmitter.builder().rate(100).lifetime(0.5f, 1)
                .space(EParticleSpace.LOCAL)), 0, 0);
        // An area that grew its group, resized as its entity
        ParticleStream area = particles.stream(one(ParticleEmitter.builder().rate(1).lifetime(0.5f, 1).warmUp(2)),
                0, 0, fill(30, 30));
        ParticleOptions options = new ParticleOptions();
        int[] tick = {0};
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i) {
                int step = tick[0]++;
                stream.setPosition(step % 50, 0);
                area.setFill(30, 20 + step % 10);
                // A new depth at each call, as a game that sorts its effects by their place
                particles.burst(rain, step % 7, 0, options.depth(step % 100));
                particles.burst(marks, step, 0);
                particles.update(TICK);
            }
        }, 2000);
        assertTrue(particles.aliveCount() > 50);
        assertEquals(0, errors().size());
    }

    // ---- Durations of a whole number of ticks ----

    // The tick of the engine: a whole number of nanoseconds, as a float
    private static float delta(int tps) {
        return (float) (Math.round(1e9 / tps) / 1e9);
    }

    @ParameterizedTest
    @ValueSource(ints = {10, 20, 30, 50, 60, 90, 100, 120, 240, 1000})
    void aParticleEndsAtTheLastTickOfItsLife(int tps) {
        particles.burst(one(ParticleEmitter.builder().burst(3).lifetime(1)), 0, 0);
        for (int i = 1; i < tps; ++i)
            particles.update(delta(tps));
        assertEquals(3, particles.aliveCount());
        particles.update(delta(tps));
        assertEquals(0, particles.aliveCount());
    }

    @ParameterizedTest
    @ValueSource(ints = {10, 20, 30, 50, 60, 90, 100, 120, 240, 1000})
    void anEmitterEndsAtTheLastTickOfItsDurationAllItsParticlesBorn(int tps) {
        ParticleEffectData effect = one(ParticleEmitter.builder().rate(30).regular().duration(1).lifetime(100));
        particles.burst(effect, 0, 0);
        ParticleStream stream = particles.stream(effect, 0, 0);
        for (int i = 1; i < tps; ++i)
            particles.update(delta(tps));
        assertTrue(stream.isEmitting());
        assertEquals(2, particles.streamCount());
        particles.update(delta(tps));
        assertFalse(stream.isEmitting());
        assertEquals(1, particles.streamCount(), "the burst is over");
        assertEquals(60, particles.aliveCount());
        particles.update(delta(tps));
        assertEquals(60, particles.aliveCount());
    }

    @ParameterizedTest
    @ValueSource(ints = {10, 20, 30, 50, 60, 90, 100, 120, 240, 1000})
    void theClipOfAParticleChangesItsFrameAtTheTick(int tps) {
        AnimationClip.Builder clip = AnimationClip.builder("tenths").frame(0, 0, 8, 8, 0.1f).frame(8, 0, 8, 8, 0.2f)
                .frame(16, 0, 8, 8, 0.7f);
        EmitterState.ClipSteps loop = new EmitterState.ClipSteps(null);
        loop.read(clip.build(), 0);
        EmitterState.ClipSteps once = new EmitterState.ClipSteps(null);
        once.read(clip.repeat(1).build(), 0);
        float age = 0;
        for (int tick = 1; tick <= 2 * tps; ++tick) {
            age += delta(tps);
            int inTurn = tick % tps * 10;
            int expected = inTurn < tps ? 0 : inTurn < 3 * tps ? 1 : 2;
            assertEquals(expected, loop.image(age), "loop, tick " + tick);
            assertEquals(tick < tps ? expected : 2, once.image(age), "once, tick " + tick);
        }
    }
}
