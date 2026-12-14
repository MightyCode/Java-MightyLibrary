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
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

/*
 * The sub-object animation of a script (a renderer needs GL) and the callbacks of the animation: play, show without
 * events, the clip and its end, the points and boxes, the refusals at the line of the script (scripts/animated.lua).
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
}
