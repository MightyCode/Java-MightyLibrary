package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.renderer._2D.Animation2DRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.EBatch2DMode;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.BatchAccess;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.resources.animation.Animation;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.animation.Animator;
import io.github.mightycode.mightylib.resources.animation.AnimationClip;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;
import org.joml.Vector2i;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static io.github.mightycode.mightylib.test.BatchPictures.*;
import static org.junit.jupiter.api.Assertions.*;

// Animation2DRenderer in the 2D batch: the same picture as drawn alone, one draw call for its frames
@MightySceneTest(config = SceneRunnerTest.Config.class)
class Animation2DBatchGLTest {
    // Animations without animator: the quad of their whole texture, flipped, shifted and turned
    @Test
    void theBatchedAnimationsAreTheAnimationsDrawnAlone(SceneRunner runner) {
        inScene(runner, scene -> {
            List<Animation2DRenderer> renderers = new ArrayList<>();
            Pattern pattern;
            EDirection[] shifts = {EDirection.None, EDirection.LeftUp, EDirection.RightDown, EDirection.Up};
            try (Views.Scope ignored = Views.enter(scene)) {
                pattern = new Pattern();
                for (int i = 0; i < 8; ++i) {
                    Animation2DRenderer animation = new Animation2DRenderer(EngineResources.TEXTURE_2D);
                    animation.setMainTextureChannel(pattern);
                    animation.setShiftRotation(shifts[i % shifts.length]);
                    animation.setHorizontalFlip(i % 2 == 1);
                    animation.setVerticalFlip(i % 4 >= 2);
                    animation.setScale(new Vector3f(80 + i * 11, 60 + i * 9, 1));
                    animation.setPosition(new Vector2f(100 + i * 110, 150 + (i % 3) * 150));
                    animation.setRotationZ(i * 0.5f - 1.5f);
                    renderers.add(animation);
                }
            }
            runner.frames(5);

            try (Views.Scope ignored = Views.enter(scene)) {
                Capture capture = new Capture(runner);
                capture.assertEveryModeDrawsTheSame(() -> renderers.forEach(Animation2DRenderer::display));
                assertEquals(renderers.size(), scene.batch2D().lastFrameDraws());
                assertEquals(1, scene.batch2D().lastFrameDrawCalls());

                renderers.forEach(Animation2DRenderer::unload);
                pattern.delete();
            }
        });
    }

    // Tinted animations among white ones: the batch draws them as alone (the tint is the vertex color), in one call;
    // white draws the texture unchanged
    @Test
    void theTintIsTheSameAloneAndInTheBatch(SceneRunner runner) {
        inScene(runner, scene -> {
            List<Animation2DRenderer> renderers = new ArrayList<>();
            Pattern pattern;
            // Exact in 8 bits: the vertex color of the batch is the tint in an int
            Color4f[] tints = {new Color4f(1f, 1f, 1f, 1f), new Color4f(1f, 128 / 255f, 0f, 1f),
                    new Color4f(0f, 1f, 1f, 204 / 255f), new Color4f(51 / 255f, 102 / 255f, 1f, 1f)};
            try (Views.Scope ignored = Views.enter(scene)) {
                pattern = new Pattern();
                for (int i = 0; i < 8; ++i) {
                    Animation2DRenderer animation = new Animation2DRenderer(EngineResources.TEXTURE_2D);
                    animation.setMainTextureChannel(pattern);
                    animation.setScale(new Vector3f(90, 70, 1));
                    animation.setPosition(new Vector2f(100 + i * 120, 200 + (i % 2) * 140));
                    animation.setTint(tints[i % tints.length]);
                    renderers.add(animation);
                }
            }
            runner.frames(5);

            try (Views.Scope ignored = Views.enter(scene)) {
                Capture capture = new Capture(runner);
                capture.assertEveryModeDrawsTheSame(() -> renderers.forEach(Animation2DRenderer::display));
                assertEquals(1, scene.batch2D().lastFrameDrawCalls(), "the tint does not break the batch");

                Animation2DRenderer one = renderers.get(0);
                CapturedDrawing white = capture.draw(one::display);
                one.setTint(tints[1]);
                CapturedDrawing tinted = capture.draw(one::display);
                one.setTint(new Color4f(1f, 1f, 1f, 1f));
                capture.assertSame(white, capture.draw(one::display), SAME, "white again");
                assertTrue(differs(white.image(), tinted.image()), "tinted");

                renderers.forEach(Animation2DRenderer::unload);
                pattern.delete();
            }
        });
    }

    private static boolean differs(CapturedImage a, CapturedImage b) {
        for (int y = 0; y < a.height(); ++y) {
            for (int x = 0; x < a.width(); ++x) {
                if (a.rgb(x, y) != b.rgb(x, y))
                    return true;
            }
        }
        return false;
    }

    private static final int FRAMES = 4;

    // A set of a clip of 4 frames of 8 x 10 pixels side by side (origin i, 2), created by the code
    private static AnimationSetData fourFrames() {
        AnimationClip.Builder clip = AnimationClip.builder("walk");
        for (int i = 0; i < FRAMES; ++i)
            clip.frame(i * 8, 0, 8, 10, 0.05f).origin(i, 2);
        AnimationSetData data = new AnimationSetData("frameChangeTest", null)
                .setContent(EngineResources.WHITE_TEXTURE, List.of(clip.build()));
        data.setPreloaded();
        return data;
    }

    // Animation.setFrame and the frame read without allocation (size, hot point mirrored by the flips)
    @Test
    void theFrameIsChosenAndReadInPlace(SceneRunner runner) {
        inScene(runner, scene -> {
            AnimationSetData data = fourFrames();
            try (Views.Scope ignored = Views.enter(scene)) {
                Views.engine().resources().addPreLoadedResource(data);
            }
            // Loaded by steps of the scheduler: a fixed count of frames is not enough on a slow machine
            runner.engine().loadUntilDone();

            try (Views.Scope ignored = Views.enter(scene)) {
                try {
                    checkFrameOf(data);
                } finally {
                    Views.engine().resources().deleteResource(data);
                }
            }
        });
    }

    private static void checkFrameOf(AnimationSetData data) {
        assertTrue(data.isLoaded());
        Animation animation = new Animation();
        animation.init(data, "walk");
        animation.lateUpdate();
        animation.setFrame(2);
        assertEquals(2, animation.getCurrentFrame());
        assertTrue(animation.isCurrentFrameChanged(), "seen as a frame change");
        assertThrows(IndexOutOfBoundsException.class, () -> animation.setFrame(FRAMES));
        assertThrows(IndexOutOfBoundsException.class, () -> animation.setFrame(-1));

        Vector2i out = new Vector2i();
        assertSame(out, animation.getFrameSize(out));
        assertEquals(new Vector2i(8, 10), out);
        assertEquals(new Vector2i(2, 2), animation.currentOrigin(false, false, out));
        assertEquals(new Vector2i(6, 8), animation.currentOrigin(true, true, out));
        assertEquals(animation.currentOrigin(true, false), animation.currentOrigin(true, false, out));
        assertEquals(animation.currentTexturePosition(), animation.currentTexturePosition(new Vector4f()));
    }

    // A frame change of a renderer drawn by the batch allocates nothing and sends nothing to the GPU (the batch reads
    // the copy of the mesh on the CPU)
    @Test
    void aFrameChangeAllocatesAndSendsNothing(SceneRunner runner) {
        inScene(runner, scene -> {
            AnimationSetData data = fourFrames();
            try (Views.Scope ignored = Views.enter(scene)) {
                Views.engine().resources().addPreLoadedResource(data);
            }
            runner.engine().loadUntilDone();

            try (Views.Scope ignored = Views.enter(scene)) {
                Views.engine().setBatch2DMode(EBatch2DMode.ORPHAN);
                Animator animator = new Animator(data);
                Animation2DRenderer renderer = new Animation2DRenderer(EngineResources.TEXTURE_2D);
                renderer.init(animator);
                renderer.setPosition(new Vector2f(300, 200));
                renderer.setHorizontalFlip(true);
                Animation animation = animator.getCurrentAnimation();

                try {
                    // The counters of the frame changes only: what the batch sends at its end (the after of each
                    // run) is outside them. Reading them costs the same in each run, whatever the number of changes
                    long[] uploaded = new long[1];
                    Allocations.assertNoAllocationPerOperation(count -> uploaded[0] = runner
                            .countersOf(() -> changeFrames(animation, renderer, count))
                            .getLong("bufferUploadBytesPerSecond"), () -> {
                        BatchAccess.drawBatch().endView(scene.batch2D());
                        assertEquals(0, uploaded[0], "the mesh sends nothing while batched");
                    }, 1000);
                } finally {
                    renderer.unload();
                    Views.engine().resources().deleteResource(data);
                }
            }
        });
    }

    // A frame is in image pixels: under a camera of 16 pixels per unit, at a position in units, the same picture as
    // under a camera of 1 pixel per unit at the position in pixels (size and hot point divided)
    @Test
    void aFrameUnderACameraOf16PixelsPerUnitIsTheSamePicture(SceneRunner runner) {
        inScene(runner, scene -> {
            AnimationSetData data = fourFrames();
            try (Views.Scope ignored = Views.enter(scene)) {
                Views.engine().resources().addPreLoadedResource(data);
            }
            runner.engine().loadUntilDone();

            try (Views.Scope ignored = Views.enter(scene)) {
                Camera2D pixels = scene.camera2D().copy();
                pixels.setPixelsPerUnit(1);
                Camera2D units = scene.camera2D().copy();
                units.setPixelsPerUnit(16);
                Animation2DRenderer inPixels = animationOf(data, pixels, new Vector2f(304, 208));
                Animation2DRenderer inUnits = animationOf(data, units, new Vector2f(19, 13));
                try {
                    assertEquals(inPixels.scale().x / 16, inUnits.scale().x, 1e-5);
                    assertEquals(inPixels.scale().y / 16, inUnits.scale().y, 1e-5);

                    Capture capture = new Capture(runner);
                    CapturedDrawing expected = capture.draw(inPixels::display);
                    assertTrue(expected.drawnPixels() >= 8 * 10 * 4, "drawn: " + expected.drawnPixels());
                    capture.assertSame(expected, capture.draw(inUnits::display), SAME, "16 pixels per unit");
                } finally {
                    inPixels.unload();
                    inUnits.unload();
                    Views.engine().resources().deleteResource(data);
                }
            }
        });
    }

    // An animation of the frames, zoomed twice, drawn by this camera
    private static Animation2DRenderer animationOf(AnimationSetData data, Camera2D camera, Vector2f position) {
        Animator animator = new Animator(data);
        Animation2DRenderer renderer = new Animation2DRenderer(EngineResources.TEXTURE_2D);
        renderer.setReferenceCamera(camera);
        renderer.init(animator);
        renderer.setScale(new Vector2f(2, 2));
        renderer.setPosition(position);
        return renderer;
    }

    // Count frame changes of a renderer displayed after each
    private static void changeFrames(Animation animation, Animation2DRenderer renderer, int count) {
        for (int i = 0; i < count; ++i) {
            animation.setFrame((i + 1) % FRAMES);
            renderer.update();
            renderer.display();
        }
    }
}
