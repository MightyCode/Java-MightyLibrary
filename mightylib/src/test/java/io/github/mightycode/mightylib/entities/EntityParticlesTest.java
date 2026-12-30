package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.graphics.particles.EParticleSpace;
import io.github.mightycode.mightylib.graphics.particles.ParticleEffect;
import io.github.mightycode.mightylib.graphics.particles.ParticleEmitter;
import io.github.mightycode.mightylib.graphics.particles.ParticleOptions;
import io.github.mightycode.mightylib.graphics.particles.ParticleStream;
import io.github.mightycode.mightylib.graphics.particles.Particles2D;
import io.github.mightycode.mightylib.graphics.particles.Particles2DTestAccess;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.utils.ManualClock;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.ArrayArcadeGrid;
import io.github.mightycode.mightylib.resources.DataTypeTestAccess;
import io.github.mightycode.mightylib.resources.particles.ParticleEffectData;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/*
 * The particles of a world of entities: drawn with its entities by layer then depth (after them when equal), by
 * pieces without a group drawn twice or forgotten, simulated by the updates of the world (by hand too), against the
 * grid of its physics; the component that carries a stream with its entity, at the speed of its time; clear.
 */
@ExtendWith(BareEngineExtension.class)
class EntityParticlesTest {
    private static final float TICK = 1 / 60f;

    private final ManualClock clock = new ManualClock();
    private final List<String> journal = new ArrayList<>();
    private EntityWorld world;
    private Particles2D particles;

    @BeforeEach
    void setUp() {
        world = new EntityWorld().setClock(clock);
        particles = world.particles();
        Particles2DTestAccess.onGroupDrawn(particles, journal::add);
    }

    @AfterEach
    void tearDown() {
        world.clear();
        world.unregister();
    }

    private static ParticleEffectData effect(String name, ParticleEmitter.Builder emitter) {
        return new ParticleEffectData(name, ParticleEffect.builder().emitter(name, emitter).build());
    }

    private void tick() {
        clock.tick(TICK);
        world.update();
    }

    private Entity entity(float x, float y) {
        Entity entity = new Entity();
        entity.setPosition(x, y);
        world.add(entity);
        return entity;
    }

    // ---- The speed of the entity ----

    // Two births per tick, each particle lives a second, a unit per second to the right. World or local space
    @ParameterizedTest
    @EnumSource(value = EParticleSpace.class, names = {"WORLD", "LOCAL"})
    void theParticlesGoAtTheSpeedOfTheirEntity(EParticleSpace space) {
        ParticleEmitter.Builder emitter = ParticleEmitter.builder().rate(120).regular().lifetime(1).capacity(500).speed(1)
                .direction(0, 0).space(space);
        Entity slow = entity(0, 0);
        slow.setTimeScale(0.5f);
        slow.add(new ParticleComponent(effect("slow", emitter)));
        Entity other = entity(0, 0);
        other.add(new ParticleComponent(effect("other", emitter)));
        for (int i = 0; i < 90; ++i)
            tick();
        assertEquals(90, Particles2DTestAccess.alive(particles, "slow"), 2, "90 ticks: 0.75 s of its time");
        assertEquals(120, Particles2DTestAccess.alive(particles, "other"), 2, "a second of births");

        slow.setTimeScale(0);
        int alive = Particles2DTestAccess.alive(particles, "slow");
        for (int i = 0; i < 200; ++i)
            tick();
        assertEquals(alive, Particles2DTestAccess.alive(particles, "slow"), "stopped: neither birth nor end");

        // Its entity gone, a stopped stream no longer holds its particles
        world.remove(slow);
        for (int i = 0; i < 61; ++i)
            tick();
        assertEquals(0, Particles2DTestAccess.alive(particles, "slow"));
    }

    // ---- Drawing order ----

    private void populate() {
        world.add(new EntityDrawOrderTest.Drawn("a", 0, 0, journal));
        world.add(new EntityDrawOrderTest.Drawn("b", 0, 5, journal));
        world.add(new EntityDrawOrderTest.Drawn("b2", 0, 5, journal));
        world.add(new EntityDrawOrderTest.Drawn("c", 1, 0, journal));
        ParticleEffectData dust = effect("dust", ParticleEmitter.builder().burst(1).lifetime(100));
        ParticleOptions options = new ParticleOptions();
        int[][] places = {{2, 0}, {0, 7}, {0, 5}, {-1, 0}, {0, 0}, {1, 0}, {0, -1}};
        for (int[] place : places)
            particles.burst(dust, 0, 0, options.layer(place[0]).depth(place[1]));
    }

    private static final List<String> ORDER = List.of("dust -1/0.0", "dust 0/-1.0", "a", "dust 0/0.0", "b", "b2",
            "dust 0/5.0", "dust 0/7.0", "c", "dust 1/0.0", "dust 2/0.0");

    @Test
    void theParticlesAreDrawnBetweenTheEntitiesAndAfterThemWhenEqual() {
        populate();
        world.draw();
        assertEquals(ORDER, journal);
    }

    @Test
    void drawnByPiecesNoGroupIsDrawnTwiceNorForgotten() {
        populate();
        world.drawLayers(Integer.MIN_VALUE, 0);
        assertEquals(ORDER.subList(0, 1), journal);
        world.drawLayers(0, 1);
        assertEquals(ORDER.subList(0, 8), journal);
        world.drawLayers(1, Integer.MAX_VALUE);
        assertEquals(ORDER, journal);

        // Whatever the cuts, and with a piece that holds nothing
        for (int cut = -2; cut <= 4; ++cut) {
            journal.clear();
            world.drawLayers(Integer.MIN_VALUE, cut);
            world.drawLayers(cut, cut);
            world.drawLayers(cut, Integer.MAX_VALUE);
            assertEquals(ORDER, journal, "cut at " + cut);
        }
        journal.clear();
        world.drawLayers(0, 1);
        assertEquals(ORDER.subList(1, 8), journal);
    }

    @Test
    void aWorldWithoutEntityStillDrawsItsParticles() {
        particles.burst(effect("dust", ParticleEmitter.builder().burst(1)), 0, 0);
        world.draw();
        assertEquals(List.of("dust 0/0.0"), journal);
    }

    // ---- Simulation ----

    @Test
    void theParticlesFollowTheUpdatesOfTheWorld() {
        assertSame(particles, world.particles());
        assertSame(clock, particles.clock());
        particles.burst(effect("dust", ParticleEmitter.builder().burst(4).lifetime(1)), 0, 0);
        for (int i = 0; i < 30; ++i)
            tick();
        assertEquals(4, particles.aliveCount());

        // Paused: nothing moves; updated by hand: always
        clock.setPaused(true);
        for (int i = 0; i < 60; ++i)
            tick();
        assertEquals(4, particles.aliveCount());
        world.update(0.6f);
        assertEquals(0, particles.aliveCount());
    }

    @Test
    void theParticlesReadTheGridOfThePhysicsOfTheWorld() {
        ArcadeWorld2D physics = new ArcadeWorld2D().setClock(clock);
        world.setPhysics(physics);
        assertNull(particles.grid());
        ArrayArcadeGrid grid = new ArrayArcadeGrid(4, 4, 16);
        physics.setGrid(grid);
        tick();
        assertSame(grid, particles.grid());

        physics.setPixelsPerUnit(2 * physics.pixelsPerUnit());
        tick();
        assertEquals(physics.pixelsPerUnit(), particles.pixelsPerUnit());
        world.setPhysics(null);
        assertNull(particles.grid(), "no longer the walls of a physics that left");
    }

    // ---- The component ----

    @Test
    void theStreamOfAComponentFollowsItsEntity() {
        Entity entity = entity(100, 50);
        entity.setSize(20, 10);
        entity.setLayer(3);
        entity.setDepth(2);
        ParticleComponent component = new ParticleComponent(effect("trail",
                ParticleEmitter.builder().rate(60).regular().lifetime(100)));
        entity.add(component);
        assertNull(component.stream(), "started by the first update");
        tick();
        ParticleStream stream = component.stream();
        assertNotNull(stream);
        assertEquals(110, stream.x());
        assertEquals(55, stream.y());

        entity.setPosition(200, 50);
        tick();
        assertEquals(210, stream.x());
        assertEquals(210, Particles2DTestAccess.newestX(particles, "trail"), 1e-3f);
        world.draw();
        assertEquals(List.of("trail 3/2.0"), journal, "at the layer and the depth of its entity");

        // The entity changes depth: its next particles too
        entity.setDepth(9);
        tick();
        journal.clear();
        world.draw();
        assertEquals(List.of("trail 3/2.0", "trail 3/9.0"), journal);

        component.setOffset(1, 2);
        tick();
        assertEquals(201, stream.x());
        assertEquals(52, stream.y());
        component.centerOnEntity();
        tick();
        assertEquals(210, stream.x());
    }

    @Test
    void aComponentStopsStartsAndChangesItsRate() {
        Entity entity = entity(0, 0);
        ParticleEffectData trail = effect("trail", ParticleEmitter.builder().rate(60).regular().lifetime(100));
        ParticleComponent component = new ParticleComponent(trail, new ParticleOptions().layer(7)).stop().setRate(2);
        entity.add(component);
        assertSame(trail, component.effect());
        for (int i = 0; i < 10; ++i)
            tick();
        assertEquals(0, particles.aliveCount(), "stopped before its stream was made");
        assertFalse(component.isEmitting());

        component.start();
        for (int i = 0; i < 10; ++i)
            tick();
        assertEquals(20, particles.aliveCount(), 1);
        assertEquals(2, component.rate());
        component.setRate(0);
        for (int i = 0; i < 10; ++i)
            tick();
        assertEquals(20, particles.aliveCount(), 1);
        world.draw();
        assertEquals(List.of("trail 7/0.0"), journal, "at the layer of its options");
    }

    @Test
    void anInactiveEntityNoLongerEmits() {
        Entity entity = entity(0, 0);
        entity.add(new ParticleComponent(effect("trail", ParticleEmitter.builder().rate(60).regular().lifetime(100))));
        for (int i = 0; i < 10; ++i)
            tick();
        int alive = particles.aliveCount();
        assertTrue(alive >= 9);

        world.setActiveArea(1000, 1000, 10, 10);
        for (int i = 0; i < 10; ++i)
            tick();
        assertEquals(alive, particles.aliveCount(), "asleep with its entity, its particles alive");

        world.clearActiveArea();
        for (int i = 0; i < 10; ++i)
            tick();
        assertEquals(alive + 10, particles.aliveCount(), 1, "without warm-up, nothing is caught up");
    }

    private void sleep(int ticks) {
        world.setActiveArea(1000, 1000, 10, 10);
        for (int i = 0; i < ticks; ++i)
            tick();
        world.clearActiveArea();
    }

    // Seconds each particle of these emitters has lived, the oldest first
    private float[] ages(String emitter) {
        return Particles2DTestAccess.ages(particles, emitter);
    }

    @Test
    void anEntityThatWakesHasTheParticlesItWouldHave() {
        ParticleEffectData dust = effect("dust",
                ParticleEmitter.builder().rate(60).regular().warmUp(2).lifetime(1.5f).capacity(1000));
        ParticleEffectData other = effect("other",
                ParticleEmitter.builder().rate(60).regular().warmUp(2).lifetime(1.5f).capacity(1000));
        Entity awake = entity(0, 0);
        awake.setAlwaysActive(true);
        awake.add(new ParticleComponent(other));
        entity(0, 0).add(new ParticleComponent(dust));
        // Shorter than the warm-up, then much longer
        for (int ticks : new int[]{1, 30, 1000}) {
            tick();
            sleep(ticks);
            tick();
            float[] expected = ages("other");
            float[] found = ages("dust");
            assertEquals(90, expected.length, 1);
            assertEquals(expected.length, found.length, 1, "after " + ticks + " ticks");
            for (int i = 0; i < Math.min(expected.length, found.length); ++i)
                assertEquals(expected[expected.length - 1 - i], found[found.length - 1 - i], 1.5f * TICK, "particle " + i);
        }
    }

    @Test
    void anEffectWithoutWarmUpWakesWithoutParticles() {
        entity(0, 0).add(new ParticleComponent(effect("trail",
                ParticleEmitter.builder().rate(60).regular().burst(5).lifetime(0.5f))));
        tick();
        assertEquals(6, particles.aliveCount(), 1);
        sleep(100);
        assertEquals(0, particles.aliveCount());
        tick();
        assertEquals(1, particles.aliveCount(), 1, "no burst again");
        for (int i = 0; i < 9; ++i)
            tick();
        assertEquals(10, particles.aliveCount(), 1);
    }

    @Test
    void aDurationGoesOnWhileItsEntitySleeps() {
        ParticleEffectData puff = effect("puff",
                ParticleEmitter.builder().rate(60).regular().warmUp(1).duration(3).lifetime(1).capacity(1000));
        entity(0, 0).add(new ParticleComponent(puff));
        tick();
        assertEquals(60, particles.aliveCount(), 1);
        // A second of warm-up, then 2.5 seconds: it ended half a second ago
        sleep(149);
        tick();
        assertEquals(30, particles.aliveCount(), 2);
        for (int i = 0; i < 31; ++i)
            tick();
        assertEquals(0, particles.aliveCount());

        // Ended for so long that nothing of it is left
        entity(0, 0).add(new ParticleComponent(puff));
        tick();
        sleep(400);
        tick();
        assertEquals(0, particles.aliveCount());
    }

    @Test
    void whatTheGameAsksWhileItsEntitySleepsIsKept() {
        ParticleEffectData fire = effect("fire",
                ParticleEmitter.builder().rate(60).regular().burst(7).warmUp(1).lifetime(1).capacity(1000));
        Entity entity = entity(0, 0);
        ParticleComponent component = new ParticleComponent(fire);
        entity.add(component);
        tick();

        // Stopped: nothing at its return
        world.setActiveArea(1000, 1000, 10, 10);
        tick();
        component.stop();
        sleep(100);
        tick();
        assertEquals(0, particles.aliveCount());
        component.start();
        tick();
        assertEquals(8, particles.aliveCount(), 1, "started: its burst, without warm-up");

        // Stopped then started: the same at its return
        world.setActiveArea(1000, 1000, 10, 10);
        tick();
        component.stop();
        component.start();
        sleep(100);
        tick();
        assertEquals(8, particles.aliveCount(), 1);
    }

    @Test
    void aPausedWorldCountsNoAbsence() {
        entity(0, 0).add(new ParticleComponent(effect("dust",
                ParticleEmitter.builder().rate(60).regular().warmUp(5).lifetime(100).capacity(1000))));
        tick();
        int alive = particles.aliveCount();
        world.setActiveArea(1000, 1000, 10, 10);
        for (int i = 0; i < 6; ++i)
            tick();
        clock.setPaused(true);
        for (int i = 0; i < 100; ++i)
            tick();
        clock.setPaused(false);
        world.clearActiveArea();
        tick();
        assertEquals(alive + 7, particles.aliveCount(), 1);
    }

    @Test
    void theParticlesFillTheBoxOfTheirEntity() {
        Entity entity = entity(100, 50);
        entity.setSize(20, 10);
        ParticleComponent component = new ParticleComponent(effect("dust",
                ParticleEmitter.builder().rate(0.5f).regular().warmUp(2).lifetime(100)))
                .setOffset(500, 500).setFill(true);
        assertTrue(component.isFilling());
        entity.add(component);
        tick();
        assertEquals(0.5f * 200 * 2, particles.aliveCount(), 3, "its warm-up over its area");
        for (float x : Particles2DTestAccess.xs(particles, "dust"))
            assertTrue(x >= 100 && x <= 120, "x " + x);

        // It grows: more particles, at the same density
        int before = particles.aliveCount();
        entity.setSize(40, 20);
        for (int i = 0; i < 60; ++i)
            tick();
        assertEquals(before + 0.5f * 800, particles.aliveCount(), 5);
        // In the shape of the effect again, at its offset
        component.setFill(false);
        tick();
        before = particles.aliveCount();
        for (int i = 0; i < 120; ++i)
            tick();
        assertEquals(before + 1, particles.aliveCount(), 1);
        assertEquals(600, component.stream().x());
    }

    @Test
    void aComponentGivesBirthToNothingBeforeItEmits() {
        ParticleEffectData fire = effect("fire",
                ParticleEmitter.builder().burst(5).rate(10).regular().warmUp(2).lifetime(100));
        Entity entity = entity(0, 0);
        ParticleComponent component = new ParticleComponent(fire).stop().setRate(2);
        entity.add(component);
        tick();
        assertEquals(0, particles.aliveCount(), "stopped: neither burst nor warm-up");

        world.setActiveArea(1000, 1000, 10, 10);
        component.start();
        tick();
        assertEquals(0, particles.aliveCount(), "its entity is inactive");
        world.clearActiveArea();
        tick();
        assertEquals(5 + 40, particles.aliveCount(), 1, "its warm-up at its rate");
    }

    @Test
    void aComponentEmitsAgainOnceTheParticlesAreCleared() {
        Entity entity = entity(0, 0);
        entity.add(new ParticleComponent(effect("trail", ParticleEmitter.builder().rate(60).regular().lifetime(100))));
        tick();
        particles.clear();
        for (int i = 0; i < 10; ++i)
            tick();
        assertEquals(10, particles.aliveCount(), 1);
    }

    @Test
    void anEffectRefusedLeavesTheEntityInTheWorld() {
        ParticleEffectData tracks = effect("tracks",
                ParticleEmitter.builder().rate(60).regular().lifetime(100).space(EParticleSpace.FRAME));
        Entity entity = entity(0, 0);
        ParticleComponent component = new ParticleComponent(tracks);
        entity.add(component);
        List<LogEntry> logs = new CopyOnWriteArrayList<>();
        ILogListener listener = logs::add;
        Logger.AddListener(listener);
        try {
            tick();
            tick();
        } finally {
            Logger.RemoveListener(listener);
        }
        assertSame(world, entity.world());
        assertNull(component.stream());
        assertEquals(1, logs.stream().filter(entry -> entry.message().contains("in a frame")).count(), "told once");

        // Corrected in its file
        DataTypeTestAccess.takeReloadedContent(tracks, effect("tracks",
                ParticleEmitter.builder().rate(60).regular().lifetime(100)));
        tick();
        assertNotNull(component.stream());
    }

    @Test
    void aRemovedEntityLeavesItsParticlesButThoseThatFollowIt() {
        Entity entity = entity(0, 0);
        ParticleComponent component = new ParticleComponent(new ParticleEffectData("aura", ParticleEffect.builder()
                .emitter("smoke", ParticleEmitter.builder().rate(60).regular().lifetime(0.5f))
                .emitter("glow", ParticleEmitter.builder().rate(60).regular().lifetime(100).space(EParticleSpace.LOCAL))
                .build()));
        entity.add(component);
        for (int i = 0; i < 10; ++i)
            tick();
        ParticleStream stream = component.stream();
        int smoke = Particles2DTestAccess.alive(particles, "smoke");
        assertTrue(smoke >= 9);
        assertTrue(Particles2DTestAccess.alive(particles, "glow") >= 9);

        world.remove(entity);
        tick();
        assertTrue(stream.isClosed());
        assertNull(component.stream());
        assertEquals(0, Particles2DTestAccess.alive(particles, "glow"), "placed from it: gone with it");
        assertEquals(smoke, Particles2DTestAccess.alive(particles, "smoke"), "in the world: they end their life");
        for (int i = 0; i < 40; ++i)
            tick();
        assertEquals(0, particles.aliveCount());
        assertEquals(0, particles.streamCount());
    }

    @Test
    void aComponentWaitsForItsEffectToBeLoaded() {
        ParticleEffectData later = new ParticleEffectData("later", "particles/later.particles");
        Entity entity = entity(0, 0);
        ParticleComponent component = new ParticleComponent(later);
        entity.add(component);
        for (int i = 0; i < 5; ++i)
            tick();
        assertNull(component.stream());
        assertSame(world, entity.world(), "not removed for an effect that loads");

        DataTypeTestAccess.takeReloadedContent(later, effect("later",
                ParticleEmitter.builder().rate(60).regular().lifetime(100)));
        tick();
        tick();
        assertNotNull(component.stream());
        assertTrue(particles.aliveCount() >= 1);
    }

    @Test
    void clearRemovesTheParticlesAndTheStreams() {
        Entity entity = entity(0, 0);
        entity.add(new ParticleComponent(effect("trail", ParticleEmitter.builder().rate(60).regular().lifetime(100))));
        ParticleStream own = particles.stream(
                effect("rain", ParticleEmitter.builder().rate(60).regular().lifetime(100)), 0, 0);
        for (int i = 0; i < 10; ++i)
            tick();
        assertTrue(particles.aliveCount() >= 18);

        world.clear();
        assertEquals(0, particles.aliveCount());
        assertEquals(0, particles.poolCount());
        assertEquals(0, particles.streamCount());
        assertTrue(own.isClosed());
        // The world still works
        particles.burst(effect("dust", ParticleEmitter.builder().burst(2)), 0, 0);
        tick();
        assertEquals(2, particles.aliveCount());
    }
}
