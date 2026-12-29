package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.graphics.particles.ParticleFrame2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.Scroll2D;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.animation.AnimationClip;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.map.MapLayer;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.resources.map.ObjectLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import io.github.mightycode.mightylib.utils.ELogLevel;
import org.joml.Vector2i;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.List;
import java.util.function.BiConsumer;

import static org.junit.jupiter.api.Assertions.*;

/*
 * The one-shot effect of a world in an engine without window (no renderer, no GL): made from Java, gone at the end of
 * its clip, out of the active area too; its options (layer, depth, mirror, speed, velocity, frame, followed entity,
 * creator and its group); what it refuses before anything is made; the options a script gives in a table.
 */
class EntityWorldEffectTest {
    private static final float EPSILON = 1e-4f;

    private static EngineConfig config() {
        return new EngineConfig().setResourcesFolder(Paths.get("src", "test", "resources", "animation-scripts")
                .toString()).setPixelsPerUnit(2);
    }

    // A loop played at first; "once": two frames of a quarter of a second
    private static AnimationSetData set() {
        AnimationClip loop = AnimationClip.builder("loop").frame(0, 0, 4, 4, 1f).build();
        AnimationClip once = AnimationClip.builder("once").repeat(1)
                .frame(0, 0, 8, 10, 0.25f).frame(0, 0, 8, 10, 0.25f).build();
        AnimationSetData data = new AnimationSetData("animationScriptTest", null)
                .setContent(EngineResources.WHITE_TEXTURE, List.of(loop, once));
        data.setPreloaded();
        return data;
    }

    // An engine without window, the set loaded, the code run under it
    private static void withSet(BiConsumer<TestEngine, AnimationSetData> test) {
        try (TestEngine engine = MightyTest.headless(config()).start()) {
            AnimationSetData data = set();
            engine.run(() -> engine.resources().addPreLoadedResource(data));
            engine.loadUntilDone();
            engine.run(() -> test.accept(engine, data));
        }
    }

    // An entity that plays an effect as its own when it leaves: what it got
    private static final class LastBreath extends Entity {
        private final AnimationSetData data;
        boolean left;
        Entity made;

        LastBreath(AnimationSetData data) {
            super("lastBreath");
            this.data = data;
        }

        @Override
        protected void onRemoved() {
            left = true;
            made = world().effect(data, "once", 0, 0, new EffectOptions().createdBy(this));
        }
    }

    private static TileMap room() {
        TileMap map = new TileMap("room", "room.tmj");
        map.setLayers(new Vector2i(2, 2), List.of(new ObjectLayer(new MapLayer.Attributes(), List.of(
                MapObject.builder(1).className("LastBreath").point(0, 0).build()))));
        return map;
    }

    @Test
    void anEffectPlaysItsClipOnceThenLeaves() {
        withSet((engine, data) -> {
            EntityWorld world = new EntityWorld();
            try {
                Entity effect = world.effect(data, "once", 3, 4);
                assertNotNull(effect);
                assertEquals(1, world.size(), "added at once outside of a pass");
                assertEquals(3, effect.x());
                assertEquals(4, effect.y());
                assertEquals(0, effect.layer());
                assertNull(effect.component(ScriptComponent.class), "no script");
                AnimationComponent animation = effect.component(AnimationComponent.class);
                assertNotNull(animation);
                assertEquals("once", animation.animator().getCurrentName());
                assertFalse(animation.isFlipX());

                world.update(0.3f);
                assertTrue(effect.isInWorld(), "its second frame");
                world.update(0.3f);
                assertFalse(effect.isInWorld(), "removed at the end of its clip");
                assertEquals(0, world.size());
            } finally {
                world.clear();
            }
        });
    }

    @Test
    void anEffectOutOfTheActiveAreaEndsToo() {
        withSet((engine, data) -> {
            EntityWorld world = new EntityWorld().setActiveArea(0, 0, 10, 10);
            try {
                Entity outside = world.effect(data, "once", 100, 100);
                Entity leaving = world.effect(data, "once", 9, 5, new EffectOptions().velocity(20, 0));
                world.update(0.3f);
                assertEquals(15, leaving.x(), EPSILON, "drifted out of the area");
                world.update(0.3f);
                assertFalse(outside.isInWorld());
                assertFalse(leaving.isInWorld());
                assertEquals(0, world.size());
            } finally {
                world.clear();
            }
        });
    }

    @Test
    void theOptionsPlaceMirrorAndSpeedUpTheEffect() {
        withSet((engine, data) -> {
            EntityWorld world = new EntityWorld();
            try {
                EffectOptions options = new EffectOptions().layer(5).depth(0.5f).flip(true, true).speed(2f).scale(3f);
                Entity effect = world.effect(data, "once", 0, 0, options);
                assertEquals(5, effect.layer());
                assertEquals(0.5f, effect.depth());
                assertTrue(effect.component(AnimationComponent.class).isFlipX());
                assertTrue(effect.component(AnimationComponent.class).isFlipY(), "without window too");

                // Twice as fast: its half second lasts a quarter
                world.update(0.2f);
                assertTrue(effect.isInWorld(), "its second frame");
                world.update(0.1f);
                assertFalse(effect.isInWorld(), "removed at the end of its clip");

                // The same options serve another effect
                assertEquals(5, world.effect(data, "once", 0, 0, options).layer());
            } finally {
                world.clear();
            }
        });
    }

    @Test
    void aMovingEffectDriftsAndAFollowingOneStaysOnItsCarrier() {
        withSet((engine, data) -> {
            EntityWorld world = new EntityWorld();
            try {
                Entity moving = world.effect(data, "once", 1, 2, new EffectOptions().velocity(10, -20));
                world.update(0.1f);
                assertEquals(2, moving.x(), EPSILON);
                assertEquals(0, moving.y(), EPSILON);

                Entity carrier = new Entity("carrier").setBox(10, 20, 4, 4);
                world.add(carrier);
                Entity following = world.effect(data, "once", 12, 23, new EffectOptions().attachTo(carrier));
                assertEquals(12, following.x());
                assertEquals(23, following.y());
                // Placed on its carrier at the end of the update of the carrier
                carrier.setPosition(50, 60);
                world.update(0.01f);
                assertEquals(52, following.x());
                assertEquals(63, following.y());

                // The carrier gone, the effect ends where it was
                world.remove(carrier);
                assertTrue(following.isInWorld());
            } finally {
                world.clear();
            }
        });
    }

    // Placed on a ground: at its speed of the moment, still when it stops, its own velocity relative to it
    @Test
    void anEffectInAFrameGoesWithTheGround() {
        withSet((engine, data) -> {
            EntityWorld world = new EntityWorld();
            try {
                ParticleFrame2D ground = new ParticleFrame2D();
                Scroll2D scroll = new Scroll2D().setOffset(0, 100).drive(ground);
                EffectOptions onGround = new EffectOptions().frame(ground);
                Entity mark = world.effect(data, "once", 1, 2, onGround);
                Entity rolling = world.effect(data, "once", 1, 2,
                        new EffectOptions().frame(ground).velocity(10, 0));
                world.update(0.1f);
                assertEquals(2, mark.y(), EPSILON, "where the frame is when it is made does not matter");

                ground.setPosition(0, 105);
                world.update(0.1f);
                assertEquals(1, mark.x(), EPSILON);
                assertEquals(7, mark.y(), EPSILON);
                assertEquals(3, rolling.x(), EPSILON);
                assertEquals(7, rolling.y(), EPSILON);
                Entity late = world.effect(data, "once", 1, 2, onGround);

                // The ground wraps around: what lies on it goes with it
                scroll.setOffset(0, 5);
                world.update(0.1f);
                assertEquals(-93, mark.y(), EPSILON);
                assertEquals(-98, late.y(), EPSILON, "from the frame at its own start");
                world.update(0.1f);
                assertEquals(-93, mark.y(), EPSILON, "the ground stopped");
            } finally {
                world.clear();
            }
        });
    }

    @Test
    void anEffectOfACreatorIsInItsGroupAtItsLayerAndIsNotMadeWhileThisGroupLeaves() {
        withSet((engine, data) -> {
            EntityWorld world = new EntityWorld().setFactories(EntityFactories.builder()
                    .add("LastBreath", (object, context) -> context.place(new LastBreath(data))).build());
            try {
                EntityGroup group = world.spawnMap(world.instance(room()), 0, 0);
                LastBreath creator = (LastBreath) group.entities().get(0);
                creator.setLayer(3).setDepth(2f);

                Entity effect = world.effect(data, "once", 0, 0, new EffectOptions().createdBy(creator));
                assertSame(group, effect.group());
                assertEquals(3, effect.layer());
                assertEquals(2f, effect.depth());
                assertEquals(7, world.effect(data, "once", 0, 0, new EffectOptions().createdBy(creator).layer(7))
                        .layer(), "the layer given wins");

                world.removeGroup(group);
                assertFalse(effect.isInWorld(), "removed with the group of its creator");
                assertTrue(creator.left);
                assertNull(creator.made, "nothing made while the group leaves");
                assertEquals(0, world.size());
            } finally {
                world.clear();
            }
        });
    }

    @Test
    void anEffectThatCannotPlayIsRefusedBeforeAnythingIsMade() {
        withSet((engine, data) -> {
            EntityWorld world = new EntityWorld();
            EntityWorld other = new EntityWorld("other");
            try {
                Entity here = new Entity("here");
                world.add(here);
                Entity elsewhere = new Entity("elsewhere");
                other.add(elsewhere);

                assertEquals("no clip 'nope' in the set animationScriptTest", assertThrows(
                        IllegalArgumentException.class, () -> world.effect(data, "nope", 0, 0)).getMessage());
                assertTrue(assertThrows(IllegalArgumentException.class, () -> world.effect(data, "loop", 0, 0))
                        .getMessage().contains("loops"));
                assertThrows(IllegalArgumentException.class, () -> world.effect(data, "once", Float.NaN, 0));
                assertThrows(IllegalArgumentException.class, () -> world.effect(
                        new AnimationSetData("notLoaded", null), "once", 0, 0));
                assertThrows(IllegalArgumentException.class, () -> world.effect(data, "once", 0, 0,
                        new EffectOptions().createdBy(elsewhere)));
                assertThrows(IllegalArgumentException.class, () -> world.effect(data, "once", 0, 0,
                        new EffectOptions().attachTo(elsewhere)));
                assertThrows(IllegalArgumentException.class, () -> world.effect(data, "once", 0, 0,
                        new EffectOptions().attachTo(here).velocity(1, 0)));
                assertThrows(IllegalArgumentException.class, () -> world.effect(data, "once", 0, 0,
                        new EffectOptions().attachTo(here).frame(new ParticleFrame2D())));
                assertThrows(NullPointerException.class, () -> world.effect(data, "once", 0, 0, null));
                assertEquals(1, world.size(), "nothing made");
            } finally {
                world.clear();
                other.clear();
            }
        });
    }

    @Test
    void theOptionsRefuseWhatAnEffectCannotDo() {
        EffectOptions options = new EffectOptions();
        assertThrows(IllegalArgumentException.class, () -> options.scale(0));
        assertThrows(IllegalArgumentException.class, () -> options.scale(1, Float.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class, () -> options.scale(Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> options.speed(0));
        assertThrows(IllegalArgumentException.class, () -> options.speed(-1));
        assertThrows(IllegalArgumentException.class, () -> options.depth(Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> options.velocity(0, Float.NEGATIVE_INFINITY));
    }

    @Test
    void aScriptGivesTheOptionsInATable() {
        withSet((engine, data) -> {
            EntityWorld world = new EntityWorld();
            Entity effecter = new Entity("effecter").setBox(10, 20, 1, 1);
            ScriptComponent script = effecter.add(new ScriptComponent("effecter"));
            world.add(effecter);
            try {
                assertTrue(script.function("withOptions").call().arg(script.self()).invoke(), script.failure());
                Entity effect = world.entities().get(1);
                assertEquals(11, effect.x());
                assertEquals(22, effect.y());
                assertEquals(5, effect.layer());
                assertEquals(0.5f, effect.depth());
                assertTrue(effect.component(AnimationComponent.class).isFlipX());
                world.update(0.1f);
                assertEquals(12, effect.x(), EPSILON);
                assertEquals(20, effect.y(), EPSILON);
                world.update(0.2f);
                assertFalse(effect.isInWorld(), "twice as fast: gone after a quarter of a second");

                assertTrue(script.function("following").call().arg(script.self()).invoke(), script.failure());
                Entity following = world.entities().get(1);
                effecter.setPosition(50, 60);
                world.update(0.01f);
                assertEquals(52, following.x());
                assertEquals(63, following.y());
                world.update(1f);
                assertEquals(1, world.size());

                // Refused at its line before anything is made
                engine.expectProblem(ELogLevel.ERROR, "effect: options.colour: unknown option")
                        .expectProblem(ELogLevel.ERROR, "effect: options.speed: a speed above 0 expected")
                        .expectProblem(ELogLevel.ERROR, "effect: an effect moves or follows an entity, not both");
                assertFalse(script.function("unknownOption").call().arg(script.self()).invoke());
                assertFalse(script.function("badSpeed").call().arg(script.self()).invoke());
                assertFalse(script.function("movingAndFollowing").call().arg(script.self()).invoke());
                assertEquals(1, world.size(), "nothing made");
            } finally {
                world.clear();
            }
        });
    }
}
