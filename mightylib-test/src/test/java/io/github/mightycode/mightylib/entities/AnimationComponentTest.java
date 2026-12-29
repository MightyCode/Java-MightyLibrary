package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.animation.AnimationClip;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.animation.AnimationStateMachine;
import io.github.mightycode.mightylib.resources.animation.Animator;
import io.github.mightycode.mightylib.resources.map.MapLayer;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.map.ObjectLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileSet;
import io.github.mightycode.mightylib.resources.map.TileSetAnimations;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.IScriptFunction;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import io.github.mightycode.mightylib.utils.ELogLevel;
import org.joml.Vector2f;
import org.joml.Vector2i;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

/*
 * The animation of an entity in an engine without window (no renderer, no GL): frames, events then end, show without
 * events, the removal at the end of a clip, the state machine, the points and boxes with the offset and the mirror;
 * the declarable animation of a script, its callbacks and its refusals; an effect gone at the end of its clip.
 */
class AnimationComponentTest {
    private static final float EPSILON = 1e-5f;

    private static EngineConfig config() {
        // 2 pixels per unit: the white texture declares none, the project's apply
        return new EngineConfig().setResourcesFolder(Paths.get("src", "test", "resources", "animation-scripts")
                .toString()).setPixelsPerUnit(2);
    }

    // A loop played at first; "once": a point and a box on its first frame, the event "spark" on its second one
    private static AnimationSetData set() {
        AnimationClip loop = AnimationClip.builder("loop").frame(0, 0, 4, 4, 1f).build();
        AnimationClip once = AnimationClip.builder("once").repeat(1)
                .frame(0, 0, 8, 10, 0.25f).origin(2, 2).box("body", -2, -2, 8, 10).point("corner", 6, 8)
                .frame(0, 0, 8, 10, 0.25f).origin(2, 2).event("spark")
                .build();
        AnimationSetData data = new AnimationSetData("animationScriptTest", null)
                .setContent(EngineResources.WHITE_TEXTURE, List.of(loop, once));
        data.setPreloaded();
        return data;
    }

    // An engine without window, the set loaded, the code run under it, the world cleared after
    private static void withSet(Consumer<AnimationSetData> test) {
        try (TestEngine engine = MightyTest.headless(config()).start()) {
            AnimationSetData data = set();
            engine.run(() -> engine.resources().addPreLoadedResource(data));
            engine.loadUntilDone();
            engine.run(() -> test.accept(data));
        }
    }

    // An entity that writes down what its animation tells it
    private static final class Listener extends Entity {
        final StringBuilder heard = new StringBuilder();

        Listener() {
            super("listener");
            setBox(10, 20, 1, 1);
        }

        @Override
        protected void onAnimationEvent(String event, int frame, AnimationComponent component) {
            heard.append(event).append(' ').append(frame).append(';');
        }

        @Override
        protected void onAnimationEnd(AnimationComponent component) {
            heard.append("end ").append(component.animator().getCurrentName()).append(';');
        }
    }

    @Test
    void anAnimationOfAGameHasNoRendererWithoutWindow() {
        withSet(data -> {
            Animator animator = new Animator(data);
            AnimationComponent animation = AnimationComponent.of(animator);
            assertNull(animation.renderer());
            assertSame(animator, animation.animator());
        });
    }

    @Test
    void theFramesEventsAndEndWithoutRenderer() {
        withSet(data -> {
            EntityWorld world = new EntityWorld();
            Listener entity = new Listener();
            AnimationComponent animation = entity.add(new AnimationComponent(new Animator(data)));
            world.add(entity);
            try {
                assertNull(animation.renderer());
                animation.animator().play("once");
                world.update(0.3f);
                assertEquals(1, animation.animator().getCurrentAnimation().getCurrentFrame());
                assertEquals("spark 1;", entity.heard.toString());
                world.update(0.3f);
                assertEquals("spark 1;end once;", entity.heard.toString());

                // Both in one tick: the event, then the end
                entity.heard.setLength(0);
                animation.animator().play("once", true);
                world.update(1f);
                assertEquals("spark 1;end once;", entity.heard.toString());

                // Shown at its end: neither event nor end
                entity.heard.setLength(0);
                animation.show("once", -1);
                world.update(1f);
                assertEquals("", entity.heard.toString());
                assertTrue(animation.animator().isCurrentAnimationFinished());

                // Nothing drawn, nothing thrown
                animation.draw();
            } finally {
                world.clear();
            }
        });
    }

    @Test
    void theEndRemovesTheEntityAndTheMachineChoosesTheClip() {
        withSet(data -> {
            EntityWorld world = new EntityWorld();
            Entity effect = new Entity("effect");
            AnimationComponent animation = effect.add(new AnimationComponent(new Animator(data))
                    .setRemoveEntityWhenFinished(true));
            animation.animator().play("once");
            world.add(effect);

            Entity machine = new Entity("machine");
            Animator animator = new Animator(data);
            AnimationStateMachine states = new AnimationStateMachine(animator);
            states.state("idle", "loop");
            states.state("burst", "once").toWhenFinished("idle");
            AnimationComponent driven = machine.add(new AnimationComponent(animator).setStateMachine(states));
            world.add(machine);
            try {
                states.start("burst");
                world.update(0.3f);
                assertTrue(effect.isInWorld());
                assertEquals("once", driven.animator().getCurrentName());
                world.update(0.3f);
                assertFalse(effect.isInWorld(), "removed at the end of its clip");
                world.update(0.1f);
                assertEquals("idle", states.current());
                assertEquals("loop", driven.animator().getCurrentName());
            } finally {
                world.clear();
            }
        });
    }

    // At the corner of the entity plus the offset, by the pixels per unit of the project (2), mirrored by flipX
    @Test
    void thePointsAndBoxesWithoutRenderer() {
        withSet(data -> {
            EntityWorld world = new EntityWorld();
            Entity entity = new Entity("points").setBox(10, 20, 1, 1);
            AnimationComponent animation = entity.add(new AnimationComponent(new Animator(data)).setOffset(1, 2));
            world.add(entity);
            try {
                animation.show("once", 0);
                Vector2f point = new Vector2f();
                assertTrue(animation.point("corner", point));
                assertEquals(14f, point.x, EPSILON);
                assertEquals(26f, point.y, EPSILON);
                Vector4f box = new Vector4f();
                assertTrue(animation.box("body", box));
                assertEquals(new Vector4f(10f, 21f, 4f, 5f), box);

                animation.setFlipX(true);
                assertTrue(animation.isFlipX());
                assertTrue(animation.point("corner", point));
                assertEquals(8f, point.x, EPSILON);
                assertEquals(26f, point.y, EPSILON);
                assertTrue(animation.box("body", box));
                assertEquals(new Vector4f(8f, 21f, 4f, 5f), box);

                // Both mirrors, then none: back to the first place
                float height = 2 * 21f + 5f;
                animation.setFlipY(true);
                assertTrue(animation.isFlipY());
                assertTrue(animation.box("body", box));
                float flippedTop = box.y;
                assertTrue(animation.point("corner", point));
                assertEquals(height - 26f, point.y + (21f - flippedTop), EPSILON, "mirrored like its box");
                animation.setFlipY(false);
                assertTrue(animation.point("corner", point));
                assertEquals(26f, point.y, EPSILON);

                // Moved with its entity; absent from the next frame
                entity.setPosition(0, 0);
                assertTrue(animation.point("corner", point));
                assertEquals(-2f, point.x, EPSILON);
                animation.show("once", 1);
                assertFalse(animation.point("corner", point));
                assertFalse(animation.box("body", box));
            } finally {
                world.clear();
            }
        });
    }

    // A function of the script called with self, its results kept
    private static IScriptCall invoke(ScriptComponent script, String name, int results) {
        IScriptFunction function = script.function(name);
        assertNotNull(function, name);
        IScriptCall call = function.call().arg(script.self());
        assertTrue(call.invoke(results), name);
        return call;
    }

    // The declarable of a script without window: the animator alone, the clip seen in init, the callbacks of the
    // script, a set unknown refused at the line
    @Test
    void anAnimationDeclaredWithoutWindow() {
        try (TestEngine engine = MightyTest.headless(config()).start()) {
            AnimationSetData data = set();
            engine.run(() -> engine.resources().addPreLoadedResource(data));
            engine.loadUntilDone();
            engine.expectProblem(ELogLevel.ERROR, "components.animation: set: no set of animations 'nope'");
            engine.run(() -> {
                EntityWorld world = new EntityWorld();
                Entity entity = new Entity("declared").setBox(10, 20, 1, 1);
                ScriptComponent script = entity.add(new ScriptComponent("declared"));
                world.add(entity);
                Entity animated = new Entity("animated").setBox(10, 20, 1, 1);
                animated.add(new AnimationComponent(new Animator(data)));
                ScriptComponent heard = animated.add(new ScriptComponent("animated"));
                world.add(animated);
                Entity unknown = new Entity("unknown");
                ScriptComponent refused = unknown.add(new ScriptComponent("unknownset"));
                world.add(unknown);
                try {
                    assertFalse(script.isDisabled(), script.failure());
                    AnimationComponent animation = entity.component(AnimationComponent.class);
                    assertNotNull(animation);
                    assertNull(animation.renderer(), "no renderer without window");
                    assertEquals("once", invoke(script, "seenClip", 1).string(0), "a sub-object in init");
                    assertTrue(animation.isFlipX());
                    assertEquals(2f, animation.animator().getCurrentAnimationSpeed());
                    world.update(0.15f);
                    assertEquals(1, animation.animator().getCurrentAnimation().getCurrentFrame(), "at twice the speed");

                    // onAnimationEvent then onAnimationEnd of the script
                    assertFalse(heard.isDisabled(), heard.failure());
                    invoke(heard, "run", 2);
                    world.update(0.3f);
                    world.update(0.3f);
                    assertEquals("spark 1;end once;", invoke(heard, "heardSoFar", 1).string(0));
                    invoke(heard, "showFirst", 0);
                    IScriptCall body = invoke(heard, "bodyBox", 4);
                    assertFalse(body.isNone(3));
                    assertEquals(4f, body.number(2), EPSILON, "8 pixels at 2 pixels per unit");

                    assertTrue(refused.isDisabled());
                    assertTrue(refused.failure().contains("no set of animations 'nope'"), refused.failure());
                    assertNull(unknown.component(AnimationComponent.class));
                } finally {
                    world.clear();
                }
            });
        }
    }

    /*
     * A tile set "tiles" of 2 x 1 tiles: tile 0 animated, its clip "switchOn" played once; tile 1 still. Its set of
     * animations made by TileSetAnimations, as the reader of Tiled makes it
     */
    private static TileSet tiles(String name, TextureData texture) {
        TileSet tileSet = new TileSet(name, null);
        tileSet.setTileParameters(true, true);
        tileSet.setTileSize(texture, new Vector2i(1, 1));
        tileSet.setTilesNumberAxis(2, 1);
        tileSet.setTile(0, MapProperties.builder().string("clip", "switchOn").integer("repeat", 1).build(),
                List.of());
        TileSet.TileAnimation animation = new TileSet.TileAnimation(0, 2);
        animation.setFrame(0, 0, 0.25f);
        animation.setFrame(1, 16, 0.25f);
        tileSet.addAnimation(0, animation);
        return tileSet;
    }

    private static MapObject tileObject(int id, TileSet tileSet, int tile, int orientation) {
        return MapObject.builder(id).tile(16f * id, 0, 16, 16, tileSet, tile, orientation)
                .properties(MapProperties.builder().string("LuaScript", "tiled").build()).build();
    }

    // The declarable without set: the set of the tile set of the object, the clip of its tile, its mirror
    @Test
    void anAnimationDrawnByTheTileOfItsObject() {
        try (TestEngine engine = MightyTest.headless(config()).start()) {
            engine.loadUntilDone();
            engine.expectProblem(ELogLevel.ERROR, "components.animation: set: the name of a set of animations is "
                    + "required");
            engine.expectProblem(ELogLevel.ERROR, "export the tile set");
            engine.run(() -> {
                TextureData white = engine.resources().getResource(TextureData.class, EngineResources.WHITE_TEXTURE);
                TileSet tileSet = tiles("tiles", white);
                AnimationSetData data = new AnimationSetData("tiles", null)
                        .setContent(EngineResources.WHITE_TEXTURE, TileSetAnimations.clips(tileSet));
                data.setPreloaded();
                engine.resources().addPreLoadedResource(data);
            });
            engine.loadUntilDone();
            engine.run(() -> {
                TextureData white = engine.resources().getResource(TextureData.class, EngineResources.WHITE_TEXTURE);
                TileSet tileSet = tiles("tiles", white);
                TileSet inline = tiles("room#inline", white);
                TileMap map = new TileMap("room", "room.tmj");
                map.setLayers(new Vector2i(8, 1), List.of(new ObjectLayer(new MapLayer.Attributes().id(1), List.of(
                        tileObject(1, tileSet, 0, 0),
                        // Flipped horizontally (flip 1 * 4)
                        tileObject(2, tileSet, 1, 4),
                        MapObject.builder(3).rectangle(48, 0, 16, 16)
                                .properties(MapProperties.builder().string("LuaScript", "tiled").build()).build(),
                        tileObject(4, inline, 0, 0),
                        // Flipped vertically (flip 2 * 4)
                        tileObject(5, tileSet, 1, 8)))));
                EntityWorld world = new EntityWorld();
                world.spawnMap(world.instance(map), 0, 0);
                try {
                    Entity animated = world.find(new EntityId("room", 1));
                    ScriptComponent script = animated.component(ScriptComponent.class);
                    assertFalse(script.isDisabled(), script.failure());
                    AnimationComponent animation = animated.component(AnimationComponent.class);
                    assertNotNull(animation);
                    assertEquals("switchOn", invoke(script, "playedClip", 1).string(0), "the clip of its tile");
                    assertFalse(animation.isFlipX());
                    world.update(0.3f);
                    assertEquals(1, animation.animator().getCurrentAnimation().getCurrentFrame());
                    world.update(0.3f);
                    assertTrue(animation.animator().getCurrentAnimation().isAnimationFinished(),
                            "repeat 1: played once");

                    Entity still = world.find(new EntityId("room", 2));
                    assertEquals("tile1", invoke(still.component(ScriptComponent.class), "playedClip", 1).string(0));
                    assertTrue(still.component(AnimationComponent.class).isFlipX(), "as its object");

                    ScriptComponent rectangle = world.find(new EntityId("room", 3)).component(ScriptComponent.class);
                    assertTrue(rectangle.isDisabled());
                    assertTrue(rectangle.failure().contains("set: the name of a set of animations is required"),
                            rectangle.failure());
                    ScriptComponent written = world.find(new EntityId("room", 4)).component(ScriptComponent.class);
                    assertTrue(written.isDisabled());
                    assertTrue(written.failure().contains("room#inline") && written.failure().contains(".tsj"),
                            written.failure());

                    Entity upsideDown = world.find(new EntityId("room", 5));
                    assertTrue(upsideDown.component(AnimationComponent.class).isFlipY(), "as its object");
                    assertFalse(upsideDown.component(AnimationComponent.class).isFlipX());
                    assertFalse(still.component(AnimationComponent.class).isFlipY());
                    assertTrue(engine.problems().stream().noneMatch(entry -> entry.level() == ELogLevel.WARNING
                            && entry.message().contains("rotated")), engine.problems().toString());
                } finally {
                    world.clear();
                }
            });
        }
    }

    @Test
    void anEffectLeavesAtTheEndOfItsClipWithoutWindow() {
        withSet(data -> {
            EntityWorld world = new EntityWorld();
            Entity effecter = new Entity("effecter").setBox(10, 20, 1, 1);
            ScriptComponent script = effecter.add(new ScriptComponent("effecter"));
            world.add(effecter);
            try {
                assertTrue(script.function("playOnce").call().arg(script.self()).invoke(), script.failure());
                assertEquals(2, world.size(), "the effect at once outside of a pass");
                Entity effect = world.entities().get(1);
                AnimationComponent animation = effect.component(AnimationComponent.class);
                assertNotNull(animation);
                assertNull(animation.renderer());
                assertEquals("once", animation.animator().getCurrentName());

                world.update(0.3f);
                assertTrue(effect.isInWorld(), "its second frame");
                world.update(0.3f);
                assertFalse(effect.isInWorld(), "removed at the end of its clip");
                assertEquals(1, world.size());
            } finally {
                world.clear();
            }
        });
    }
}
