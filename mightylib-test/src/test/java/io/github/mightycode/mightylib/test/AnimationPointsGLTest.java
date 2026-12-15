package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.entities.AnimationComponent;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityComponent;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.graphics.renderer._2D.Animation2DRenderer;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.animation.AnimationClip;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.animation.AnimationStateMachine;
import io.github.mightycode.mightylib.resources.animation.Animator;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import org.joml.Vector2f;
import org.joml.Vector4f;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static io.github.mightycode.mightylib.test.BatchPictures.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * The points and boxes of the frames read in units of the world are where the renderer draws them, flipped or not, and
 * the events of the animation of an AnimationComponent reach its entity (hook and signal), its state machine chooses
 * the clip before the animator advances.
 */
@MightySceneTest(config = SceneRunnerTest.Config.class)
class AnimationPointsGLTest {
    // A white frame of 8 x 10 pixels, origin (2, 2): box "body" = the whole frame, point "corner" its bottom right
    // corner; a second frame sends "step"
    private static AnimationSetData set() {
        AnimationClip clip = AnimationClip.builder("walk")
                .frame(0, 0, 8, 10, 0.25f).origin(2, 2).box("body", -2, -2, 8, 10).point("corner", 6, 8)
                .frame(0, 0, 8, 10, 0.25f).origin(2, 2).event("step")
                .build();
        AnimationClip still = AnimationClip.builder("still").frame(0, 0, 4, 4, 1f).event("stand").build();
        AnimationSetData data = new AnimationSetData("pointsTest", null)
                .setContent(EngineResources.WHITE_TEXTURE, List.of(clip, still));
        data.setPreloaded();
        return data;
    }

    // The box of the pixels drawn: left, top, right (excluded), bottom (excluded)
    private static int[] drawnBounds(CapturedDrawing drawing) {
        CapturedImage image = drawing.image();
        int left = Integer.MAX_VALUE, top = Integer.MAX_VALUE, right = -1, bottom = -1;
        for (int y = 0; y < image.height(); ++y) {
            for (int x = 0; x < image.width(); ++x) {
                if (image.rgb(x, y) != drawing.background()) {
                    left = Math.min(left, x);
                    top = Math.min(top, y);
                    right = Math.max(right, x + 1);
                    bottom = Math.max(bottom, y + 1);
                }
            }
        }
        return new int[]{left, top, right, bottom};
    }

    @Test
    void theBoxAndThePointAreWhereTheFrameIsDrawn(SceneRunner runner) {
        inScene(runner, scene -> {
            AnimationSetData data = set();
            try (Views.Scope ignored = Views.enter(scene)) {
                Views.engine().resources().addPreLoadedResource(data);
            }
            runner.engine().loadUntilDone();

            try (Views.Scope ignored = Views.enter(scene)) {
                Camera2D pixels = scene.camera2D().copy();
                pixels.setPixelsPerUnit(1);
                pixels.setPos(0, 0);
                Animation2DRenderer renderer = new Animation2DRenderer(EngineResources.TEXTURE_2D);
                renderer.setReferenceCamera(pixels);
                renderer.init(new Animator(data));
                renderer.setScale(new Vector2f(2, 2));
                renderer.setPosition(new Vector2f(300, 200));
                try {
                    Capture capture = new Capture(runner);
                    Vector4f box = new Vector4f();
                    Vector2f point = new Vector2f();
                    for (boolean flipped : new boolean[]{false, true}) {
                        renderer.setHorizontalFlip(flipped);
                        renderer.setVerticalFlip(flipped);
                        assertTrue(renderer.box("body", box));
                        assertTrue(renderer.point("corner", point));
                        int[] drawn = drawnBounds(capture.draw(renderer::display));
                        String what = flipped ? "flipped" : "not flipped";
                        assertEquals(drawn[0], box.x, 1e-4, what);
                        assertEquals(drawn[1], box.y, 1e-4, what);
                        assertEquals(drawn[2] - drawn[0], box.z, 1e-4, what);
                        assertEquals(drawn[3] - drawn[1], box.w, 1e-4, what);
                        // The corner opposite to the origin's side
                        assertEquals(flipped ? drawn[0] : drawn[2], point.x, 1e-4, what);
                        assertEquals(flipped ? drawn[1] : drawn[3], point.y, 1e-4, what);
                    }
                } finally {
                    renderer.unload();
                    Views.engine().resources().deleteResource(data);
                }
            }
        });
    }

    // An entity drawn and one without renderer (an engine without window) read the same points and boxes, mirrored
    // or not, at the place of their entity plus their offset
    @Test
    void thePointsAndBoxesAreTheSameWithoutRenderer(SceneRunner runner) {
        inScene(runner, scene -> {
            AnimationSetData data = set();
            try (Views.Scope ignored = Views.enter(scene)) {
                Views.engine().resources().addPreLoadedResource(data);
            }
            runner.engine().loadUntilDone();

            try (Views.Scope ignored = Views.enter(scene)) {
                EntityWorld world = new EntityWorld();
                Entity drawn = new Entity("drawn").setBox(10, 20, 1, 1);
                Animation2DRenderer renderer = new Animation2DRenderer(EngineResources.TEXTURE_2D);
                renderer.init(new Animator(data));
                AnimationComponent withRenderer = drawn.add(new AnimationComponent(renderer).setOffset(3, -1));
                Entity bare = new Entity("bare").setBox(10, 20, 1, 1);
                AnimationComponent without = bare.add(new AnimationComponent(new Animator(data)).setOffset(3, -1));
                world.add(drawn);
                world.add(bare);
                try {
                    Vector2f expectedPoint = new Vector2f();
                    Vector2f point = new Vector2f();
                    Vector4f expectedBox = new Vector4f();
                    Vector4f box = new Vector4f();
                    for (boolean flipped : new boolean[]{false, true}) {
                        withRenderer.setFlipX(flipped);
                        without.setFlipX(flipped);
                        assertTrue(withRenderer.point("corner", expectedPoint));
                        assertTrue(without.point("corner", point));
                        assertEquals(expectedPoint, point, flipped ? "flipped" : "not flipped");
                        assertTrue(withRenderer.box("body", expectedBox));
                        assertTrue(without.box("body", box));
                        assertEquals(expectedBox, box, flipped ? "flipped" : "not flipped");
                    }
                } finally {
                    world.clear();
                    Views.engine().resources().deleteResource(data);
                }
            }
        });
    }

    // Hears the events of its animation by the hook and by the signals
    private static final class Walker extends Entity {
        private final List<String> heard = new ArrayList<>();

        @Override
        protected void onAnimationEvent(String event, int frame, AnimationComponent component) {
            heard.add("hook " + event + " " + frame);
        }

        @Override
        protected void onSignal(String signal, Object value, Entity sender) {
            heard.add("signal " + signal + " " + value + (sender == this ? " self" : ""));
        }
    }

    @Test
    void theEventsReachTheEntity(SceneRunner runner) {
        inScene(runner, scene -> {
            AnimationSetData data = set();
            try (Views.Scope ignored = Views.enter(scene)) {
                Views.engine().resources().addPreLoadedResource(data);
            }
            runner.engine().loadUntilDone();

            try (Views.Scope ignored = Views.enter(scene)) {
                EntityWorld world = new EntityWorld();
                Walker walker = new Walker();
                walker.setBox(10, 20, 1, 1);
                Animation2DRenderer renderer = new Animation2DRenderer(EngineResources.TEXTURE_2D);
                Animator animator = new Animator(data);
                List<String> game = new ArrayList<>();
                animator.setListener((animation, event, frame) -> game.add(event));
                renderer.init(animator);
                AnimationComponent component = new AnimationComponent(renderer).setSignalEvents(true);
                walker.add(component);
                world.add(walker);
                try {
                    world.update(0.3f);
                    assertEquals(List.of("hook step 1", "signal step 1 self"), walker.heard);
                    assertEquals(List.of("step"), game, "the listener of the game is told after the entity");

                    // The point at the place of the entity now (no draw since)
                    walker.setBox(40, 50, 1, 1);
                    Vector2f point = new Vector2f();
                    assertFalse(component.point("corner", point), "not in the second frame");
                    animator.getCurrentAnimation().setFrame(0);
                    assertTrue(component.point("corner", point));
                    assertEquals(new Vector2f(46, 58), point);
                } finally {
                    world.clear();
                    Views.engine().resources().deleteResource(data);
                }
            }
        });
    }

    // Writes what it hears in the list of its entity, under its name
    private static final class Hearing extends EntityComponent {
        private final String name;
        private final List<String> heard;

        Hearing(String name, List<String> heard) {
            this.name = name;
            this.heard = heard;
        }

        @Override
        protected void onAnimationEvent(String event, int frame, AnimationComponent component) {
            heard.add(name + " " + event + " " + frame);
        }

        @Override
        protected void onAnimationEnd(AnimationComponent component) {
            heard.add(name + " end");
        }
    }

    private static final class Ending extends Entity {
        private final List<String> heard = new ArrayList<>();

        @Override
        protected void onAnimationEvent(String event, int frame, AnimationComponent component) {
            heard.add("entity " + event + " " + frame);
        }

        @Override
        protected void onAnimationEnd(AnimationComponent component) {
            heard.add("entity end");
        }
    }

    @Test
    void theComponentsHearTheEventsBeforeTheEntityAndTheEndCanRemoveIt(SceneRunner runner) {
        inScene(runner, scene -> {
            AnimationClip once = AnimationClip.builder("once").repeat(1)
                    .frame(0, 0, 4, 4, 0.25f).frame(0, 0, 4, 4, 0.25f).event("spark").build();
            AnimationSetData data = new AnimationSetData("onceTest", null)
                    .setContent(EngineResources.WHITE_TEXTURE, List.of(once));
            data.setPreloaded();
            try (Views.Scope ignored = Views.enter(scene)) {
                Views.engine().resources().addPreLoadedResource(data);
            }
            runner.engine().loadUntilDone();

            try (Views.Scope ignored = Views.enter(scene)) {
                EntityWorld world = new EntityWorld();
                Ending effect = new Ending();
                Animation2DRenderer renderer = new Animation2DRenderer(EngineResources.TEXTURE_2D);
                renderer.init(new Animator(data));
                effect.add(new Hearing("first", effect.heard));
                effect.add(new AnimationComponent(renderer).setRemoveEntityWhenFinished(true));
                effect.add(new Hearing("second", effect.heard));
                world.add(effect);
                try {
                    world.update(0.3f);
                    assertEquals(List.of("first spark 1", "second spark 1", "entity spark 1"), effect.heard);
                    assertTrue(effect.isInWorld());

                    effect.heard.clear();
                    world.update(0.3f);
                    assertEquals(List.of("first end", "second end", "entity end"), effect.heard);
                    assertFalse(effect.isInWorld(), "removed at the end of its clip");
                } finally {
                    world.clear();
                    Views.engine().resources().deleteResource(data);
                }
            }
        });
    }

    @Test
    void theStateMachineOfTheComponentChoosesTheClipBeforeTheAnimatorAdvances(SceneRunner runner) {
        inScene(runner, scene -> {
            AnimationSetData data = set();
            try (Views.Scope ignored = Views.enter(scene)) {
                Views.engine().resources().addPreLoadedResource(data);
            }
            runner.engine().loadUntilDone();

            try (Views.Scope ignored = Views.enter(scene)) {
                EntityWorld world = new EntityWorld();
                Walker walker = new Walker();
                Animation2DRenderer renderer = new Animation2DRenderer(EngineResources.TEXTURE_2D);
                Animator animator = new Animator(data);
                renderer.init(animator);
                boolean[] stop = new boolean[1];
                AnimationStateMachine machine = new AnimationStateMachine(animator);
                machine.state("walk").to("still", () -> stop[0]);
                machine.state("still");
                machine.start("walk");
                walker.add(new AnimationComponent(renderer).setStateMachine(machine));
                world.add(walker);
                try {
                    stop[0] = true;
                    world.update(0.1f);
                    assertEquals("still", machine.current());
                    // The first frame of the new clip, entered in the same update
                    assertEquals(List.of("hook stand 0"), walker.heard);
                } finally {
                    world.clear();
                    Views.engine().resources().deleteResource(data);
                }
            }
        });
    }

    @Test
    void theCommandAnimDescribesAndDrawsTheFramesOfAnEntity(SceneRunner runner) {
        inScene(runner, scene -> {
            AnimationSetData data = set();
            try (Views.Scope ignored = Views.enter(scene)) {
                Views.engine().resources().addPreLoadedResource(data);
            }
            runner.engine().loadUntilDone();

            EntityWorld world;
            try (Views.Scope ignored = Views.enter(scene)) {
                world = new EntityWorld("animated");
                Walker walker = new Walker();
                walker.setName("walker").setBox(10, 20, 1, 1);
                Animation2DRenderer renderer = new Animation2DRenderer(EngineResources.TEXTURE_2D);
                renderer.init(new Animator(data));
                walker.add(new AnimationComponent(renderer));
                world.add(walker);
                world.add(new Entity("still"));
            }
            try {
                CommandResult described = runner.execute("anim entity walker");
                assertTrue(described.isSuccess(), described.getMessage());
                JSONObject animation = described.getData().getJSONArray("animations").getJSONObject(0);
                assertEquals("walk", animation.getString("clip"));
                assertEquals("pointsTest", animation.getString("set"));
                assertEquals(0, animation.getInt("frame"));
                assertEquals(List.of(16f, 28f), List.of(animation.getJSONObject("points").getJSONArray("corner")
                        .getFloat(0), animation.getJSONObject("points").getJSONArray("corner").getFloat(1)));
                assertTrue(animation.getJSONObject("boxes").has("body"));
                assertFalse(runner.execute("anim entity still").isSuccess(), "no animation");
                CommandResult sets = runner.execute("anim sets");
                assertTrue(sets.getMessage().contains("pointsTest: walk (2), still (1)"), sets.getMessage());

                try (Views.Scope ignored = Views.enter(scene)) {
                    int before = scene.debugDraw().size();
                    world.debugDraw(scene.debugDraw());
                    assertEquals(before, scene.debugDraw().size(), "off by default");
                    assertTrue(runner.execute("anim draw on animated").isSuccess());
                    world.debugDraw(scene.debugDraw());
                    assertEquals(before + 2, scene.debugDraw().size(), "a cross and a rectangle");
                    assertTrue(runner.execute("anim draw off").isSuccess());
                    assertFalse(world.isAnimationDebugDrawEnabled());
                }
            } finally {
                try (Views.Scope ignored = Views.enter(scene)) {
                    world.clear();
                    Views.engine().resources().deleteResource(data);
                }
            }
        });
    }
}
