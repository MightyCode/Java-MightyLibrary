package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.graphics.renderer._2D.Animation2DRenderer;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.animation.AnimationClip;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.animation.Animator;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.IScriptFunction;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import io.github.mightycode.mightylib.utils.ELogLevel;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

/*
 * The sub-object animation of a script (a renderer needs GL) and the callbacks of the animation: play, show without
 * events, the clip and its end, the points and boxes, the refusals at the line of the script (scripts/animated.lua);
 * the one-shot effect of a script and its scales, and the one of Java drawn at its scale and with its mirrors.
 */
@MightySceneTest(config = AnimationScriptGLTest.Config.class)
class AnimationScriptGLTest {
    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return new EngineConfig().setResourcesFolder(Paths.get("src", "test", "resources", "animation-scripts")
                    .toString());
        }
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

    // A function of the script called with self, its results kept
    private static IScriptCall invoke(ScriptComponent script, String name, int results) {
        IScriptFunction function = script.function(name);
        assertNotNull(function, name);
        IScriptCall call = function.call().arg(script.self());
        assertTrue(call.invoke(results), name);
        return call;
    }

    private static String heard(ScriptComponent script) {
        IScriptCall call = invoke(script, "heardSoFar", 1);
        return call.isNone(0) ? null : call.string(0);
    }

    @Test
    void theAnimationOfAScript(SceneRunner runner) {
        // The engine started and still (its first loading done): the scripts run on this thread only
        runner.frames(1);
        AnimationSetData data = set();
        try (Views.Scope ignored = Views.enter(runner.scene())) {
            Views.engine().resources().addPreLoadedResource(data);
        }
        runner.engine().loadUntilDone();

        try (Views.Scope ignored = Views.enter(runner.scene())) {
            EntityWorld world = new EntityWorld();
            Entity entity = new Entity("animated").setBox(10, 20, 1, 1);
            Animation2DRenderer renderer = new Animation2DRenderer(EngineResources.TEXTURE_2D);
            renderer.init(new Animator(data));
            AnimationComponent animation = entity.add(new AnimationComponent(renderer));
            ScriptComponent script = entity.add(new ScriptComponent("animated"));
            world.add(entity);
            try {
                assertFalse(script.isDisabled(), script.failure());

                IScriptCall run = invoke(script, "run", 2);
                assertEquals("once", run.string(0));
                assertFalse(run.bool(1));
                world.update(0.3f);
                assertEquals("spark 1;", heard(script), "the event of the frame entered, from 0");
                world.update(0.3f);
                assertEquals("spark 1;end once;", heard(script));

                IScriptCall pose = invoke(script, "pose", 2);
                assertEquals("once", pose.string(0));
                assertTrue(pose.bool(1), "shown at its end");
                world.update(1f);
                assertNull(heard(script), "neither event nor end");

                // The point and the box of the first frame only
                assertTrue(invoke(script, "corner", 2).isNone(0), "not in the last frame");
                assertTrue(invoke(script, "bodyBox", 4).isNone(0));
                invoke(script, "showFirst", 0);
                IScriptCall corner = invoke(script, "corner", 2);
                assertFalse(corner.isNone(0));
                assertFalse(corner.isNone(1));
                IScriptCall body = invoke(script, "bodyBox", 4);
                assertFalse(body.isNone(3));
                assertTrue(body.number(2) > 0, "a width");

                // Hidden from the script: the renderer is, the clip goes on
                IScriptCall hidden = script.function("setShown").call().arg(script.self()).arg(false);
                assertTrue(hidden.invoke(1), script.failure());
                assertFalse(hidden.bool(0));
                assertFalse(renderer.isVisible());
                assertFalse(invoke(script, "corner", 2).isNone(0), "its points still read");
                animation.setVisible(true);
                assertTrue(renderer.isVisible());
                assertTrue(animation.isVisible());

                // An error of the script, its entity kept
                runner.engine().expectProblem(ELogLevel.ERROR, "animation:play: no clip 'jump'")
                        .expectProblem(ELogLevel.ERROR, "animation:show: Frame 5");
                assertFalse(script.function("playUnknown").call().arg(script.self()).invoke(), "unknown clip");
                assertFalse(script.function("showTooFar").call().arg(script.self()).invoke(), "frame past the end");
                assertEquals(0, animation.animator().getCurrentAnimation().getCurrentFrame(), "nothing changed");
                assertTrue(entity.isInWorld());
            } finally {
                world.clear();
                Views.engine().resources().deleteResource(data);
            }
        }
    }

    // A world filled out of the code of a view (the body of a test, the engine as view): the script refused with an
    // error of its own, nothing of a renderer kept
    @Test
    void anAnimationDeclaredOutOfAViewIsAClearErrorWithoutLeak(SceneRunner runner) {
        runner.frames(1);
        AnimationSetData data = set();
        try (Views.Scope ignored = Views.enter(runner.scene())) {
            Views.engine().resources().addPreLoadedResource(data);
        }
        runner.engine().loadUntilDone();

        Map<String, Integer> before = runner.leakSnapshot();
        try (Views.Scope ignored = Views.enter(runner.engine().engine())) {
            IllegalStateException refused = assertThrows(IllegalStateException.class,
                    () -> AnimationComponent.of(new Animator(data)), "the same for the code of a game");
            assertTrue(refused.getMessage().contains("needs the 2D camera of a view"), refused.getMessage());

            EntityWorld world = new EntityWorld();
            Entity entity = new Entity("declared").setBox(10, 20, 1, 1);
            ScriptComponent script = entity.add(new ScriptComponent("declared"));
            runner.engine().expectProblem(ELogLevel.ERROR, "an animated entity needs the 2D camera of a view");
            world.add(entity);
            try {
                assertTrue(script.isDisabled());
                assertTrue(script.failure().contains("needs the 2D camera of a view"), script.failure());
                assertFalse(script.failure().contains("internal error"), script.failure());
                assertNull(entity.component(AnimationComponent.class));
            } finally {
                world.clear();
            }
        }
        runner.assertNoLeak(before);
        try (Views.Scope ignored = Views.enter(runner.scene())) {
            Views.engine().resources().deleteResource(data);
        }
    }

    @Test
    void anAnimationDeclaredByAScript(SceneRunner runner) {
        // The engine started and still (its first loading done): the scripts run on this thread only
        runner.frames(1);
        AnimationSetData data = set();
        try (Views.Scope ignored = Views.enter(runner.scene())) {
            Views.engine().resources().addPreLoadedResource(data);
        }
        runner.engine().loadUntilDone();

        try (Views.Scope ignored = Views.enter(runner.scene())) {
            EntityWorld world = new EntityWorld();
            Entity entity = new Entity("declared").setBox(10, 20, 1, 1);
            ScriptComponent script = entity.add(new ScriptComponent("declared"));
            world.add(entity);
            runner.engine().expectProblem(ELogLevel.ERROR, "components.animation: set: no set of animations 'nope'");
            Entity unknown = new Entity("unknown");
            ScriptComponent refused = unknown.add(new ScriptComponent("unknownset"));
            world.add(unknown);
            try {
                assertFalse(script.isDisabled(), script.failure());
                AnimationComponent animation = entity.component(AnimationComponent.class);
                assertNotNull(animation);
                assertEquals("once", invoke(script, "seenClip", 1).string(0), "a sub-object in init");
                assertTrue(animation.isFlipX());
                assertEquals(2f, animation.animator().getCurrentAnimationSpeed());
                world.update(0.15f);
                assertEquals(1, animation.animator().getCurrentAnimation().getCurrentFrame(), "at twice the speed");

                assertTrue(refused.isDisabled());
                assertTrue(refused.failure().contains("no set of animations 'nope'"), refused.failure());
                assertNull(unknown.component(AnimationComponent.class));

                // Out of its world and back: made again, the renderer released at the exit is not drawn any more
                world.remove(entity);
                assertNull(entity.component(AnimationComponent.class));
                world.add(entity);
                AnimationComponent again = entity.component(AnimationComponent.class);
                assertNotNull(again);
                assertNotSame(animation.renderer(), again.renderer());
                assertFalse(script.isDisabled(), script.failure());
            } finally {
                world.clear();
                Views.engine().resources().deleteResource(data);
            }
        }
    }

    @Test
    void anEffectPlaysItsClipOnceThenLeaves(SceneRunner runner) {
        runner.frames(1);
        AnimationSetData data = set();
        try (Views.Scope ignored = Views.enter(runner.scene())) {
            Views.engine().resources().addPreLoadedResource(data);
        }
        runner.engine().loadUntilDone();

        try (Views.Scope ignored = Views.enter(runner.scene())) {
            EntityWorld world = new EntityWorld();
            Entity effecter = new Entity("effecter").setBox(10, 20, 1, 1);
            effecter.setLayer(3);
            ScriptComponent script = effecter.add(new ScriptComponent("effecter"));
            world.add(effecter);
            try {
                assertTrue(script.function("playOnce").call().arg(script.self()).invoke(), script.failure());
                assertEquals(2, world.size(), "the effect at once outside of a pass");
                Entity effect = world.entities().get(1);
                assertNull(effect.component(ScriptComponent.class), "no script");
                AnimationComponent animation = effect.component(AnimationComponent.class);
                assertNotNull(animation);
                assertEquals("once", animation.animator().getCurrentName());
                assertEquals(11, effect.x());
                assertEquals(22, effect.y());
                assertEquals(3, effect.layer());

                world.update(0.3f);
                assertTrue(effect.isInWorld(), "its second frame");
                world.update(0.3f);
                assertFalse(effect.isInWorld(), "removed at the end of its clip");
                assertEquals(1, world.size());

                // Refused before anything is made
                runner.engine().expectProblem(ELogLevel.ERROR, "effecter.lua:9: effect: no clip 'nope' in the set "
                                + "animationScriptTest")
                        .expectProblem(ELogLevel.ERROR, "effecter.lua:13: effect: the clip 'loop' of "
                                + "animationScriptTest loops");
                assertFalse(script.function("unknownClip").call().arg(script.self()).invoke());
                assertFalse(script.function("looping").call().arg(script.self()).invoke());
                assertEquals(1, world.size(), "nothing made");
            } finally {
                world.clear();
                Views.engine().resources().deleteResource(data);
            }
        }
    }

    @Test
    void theScaleOfAnAxisWinsOverTheScaleOfAnEffectOfAScript(SceneRunner runner) {
        runner.frames(1);
        AnimationSetData data = set();
        try (Views.Scope ignored = Views.enter(runner.scene())) {
            Views.engine().resources().addPreLoadedResource(data);
        }
        runner.engine().loadUntilDone();

        try (Views.Scope ignored = Views.enter(runner.scene())) {
            EntityWorld world = new EntityWorld();
            Entity effecter = new Entity("effecter");
            ScriptComponent script = effecter.add(new ScriptComponent("effecter"));
            world.add(effecter);
            try {
                assertTrue(script.function("scales").call().arg(script.self()).invoke(), script.failure());
                assertEquals(5, world.size());
                float[][] expected = {{2f, 2f}, {3f, 2f}, {2f, 4f}, {3f, 4f}};
                for (int i = 0; i < expected.length; ++i) {
                    Animation2DRenderer renderer = world.entities().get(i + 1).component(AnimationComponent.class)
                            .renderer();
                    assertEquals(expected[i][0], renderer.getScale().x, "effect " + i);
                    assertEquals(expected[i][1], renderer.getScale().y, "effect " + i);
                }
            } finally {
                world.clear();
                Views.engine().resources().deleteResource(data);
            }
        }
    }

    @Test
    void anEffectOfJavaIsDrawnAtItsScaleAndMirrors(SceneRunner runner) {
        runner.frames(1);
        AnimationSetData data = set();
        try (Views.Scope ignored = Views.enter(runner.scene())) {
            Views.engine().resources().addPreLoadedResource(data);
        }
        runner.engine().loadUntilDone();

        Map<String, Integer> before = runner.leakSnapshot();
        try (Views.Scope ignored = Views.enter(runner.scene())) {
            EntityWorld world = new EntityWorld();
            try {
                Entity effect = world.effect(data, "once", 1, 2, new EffectOptions().scale(2f, 3f).flip(true, true));
                Animation2DRenderer renderer = effect.component(AnimationComponent.class).renderer();
                assertNotNull(renderer, "drawn in an engine with windows");
                assertEquals(2f, renderer.getScale().x);
                assertEquals(3f, renderer.getScale().y);
                assertTrue(renderer.isHorizontalFlip());
                assertTrue(renderer.isVerticalFlip());

                world.update(0.3f);
                world.update(0.3f);
                assertFalse(effect.isInWorld(), "removed at the end of its clip");
            } finally {
                world.clear();
            }
        }
        runner.assertNoLeak(before);
        try (Views.Scope ignored = Views.enter(runner.scene())) {
            Views.engine().resources().deleteResource(data);
        }
    }
}
