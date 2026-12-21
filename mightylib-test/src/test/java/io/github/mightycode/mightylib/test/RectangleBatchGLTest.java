package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.renderer.EBlendMode;
import io.github.mightycode.mightylib.graphics.renderer.Material;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.EBatch2DMode;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.BatchAccess;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.Batches2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.renderer.internal.RendererAccess;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylib.utils.math.geometry.EFlip;
import io.github.mightycode.mightylib.utils.math.geometry.ERotation;
import org.joml.Vector2f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static io.github.mightycode.mightylib.test.BatchPictures.*;
import static org.junit.jupiter.api.Assertions.*;

// RectangleRenderer in the 2D batch: the same picture as drawn alone, one draw call for a state, alone when it can't
@MightySceneTest(config = SceneRunnerTest.Config.class)
class RectangleBatchGLTest {
    // Textured rectangles (turned, flipped, a texture turned, several references), colored ones half
    // transparent over them, one additive, two on one material, one with a value of its own (drawn alone)
    private static List<RectangleRenderer> picture(Pattern pattern) {
        List<RectangleRenderer> renderers = new ArrayList<>();
        EFlip[] flips = EFlip.values();
        ERotation[] rotations = {ERotation.None, ERotation.HalfPi, ERotation.Pi, ERotation.ThreeHalfPi};
        EDirection[] references = {EDirection.LeftUp, EDirection.None, EDirection.RightDown, EDirection.Up};
        for (int i = 0; i < 8; ++i) {
            RectangleRenderer sprite = new RectangleRenderer(EngineResources.TEXTURE_2D);
            sprite.setMainTextureChannel(pattern);
            sprite.setTexturePosition(new Vector4f(0.05f * i, 0.05f * i + 0.3f, 0.1f, 0.45f));
            sprite.setTextureFlip(flips[i % flips.length]);
            sprite.setTextureRotation(rotations[i % rotations.length]);
            sprite.setReferenceDirection(references[i % references.length]);
            sprite.setSizePix(90 + i * 13, 70 + i * 7);
            sprite.setPosition(new Vector2f(80 + i * 120, 120 + (i % 3) * 140));
            sprite.setRotationZ(i * 0.4f - 1f);
            renderers.add(sprite);
        }

        for (int i = 0; i < 6; ++i) {
            RectangleRenderer colored = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
            colored.setColorMode(new Color4f(0.2f * i, 1f - 0.15f * i, 0.5f, 0.5f));
            colored.setSizePix(140, 60);
            colored.setPosition(new Vector2f(60 + i * 150, 160 + (i % 2) * 120));
            colored.setRotationZ(-0.3f * i);
            if (i == 4)
                colored.setBlendMode(EBlendMode.ADDITIVE);
            renderers.add(colored);
        }

        Material shared = new Material(EngineResources.TEXTURE_2D).setMainTexture(pattern);
        for (int i = 0; i < 2; ++i) {
            RectangleRenderer sprite = new RectangleRenderer(shared);
            sprite.setSizePix(200, 100);
            sprite.setPosition(new Vector2f(300 + i * 250, 450));
            renderers.add(sprite);
        }

        // A value the batch does not give: drawn alone, between batched ones
        RectangleRenderer alone = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
        alone.setColorMode(new Color4f(1f, 0.8f, 0.1f, 0.7f));
        alone.addShaderValue("mlViewportSize2", Float.class, 1f);
        alone.setSizePix(100, 100);
        alone.setPosition(new Vector2f(500, 200));
        renderers.add(8, alone);
        return renderers;
    }

    // The part of the material in the batch, the batch started
    private static int partOf(Material material, DrawBatch2D batch) {
        return RendererAccess.material().batchPart(material, BatchAccess.drawBatch().stateTable(batch));
    }

    @Test
    void theBatchedPictureIsThePictureDrawnAlone(SceneRunner runner) {
        // The value the batch does not give is in no shader: reported, as for any absent uniform
        runner.engine().expectProblem(ELogLevel.ERROR, "Uniform mlViewportSize2 not found");
        inScene(runner, scene -> {
            List<RectangleRenderer> renderers;
            Pattern pattern;
            try (Views.Scope ignored = Views.enter(scene)) {
                pattern = new Pattern();
                renderers = picture(pattern);
            }
            // The textures and the batch shader are sent with the time of the frames
            runner.frames(5);

            try (Views.Scope ignored = Views.enter(scene)) {
                Capture capture = new Capture(runner);
                Engine engine = Views.engine();
                Runnable drawing = () -> renderers.forEach(RectangleRenderer::display);

                engine.setBatch2DMode(EBatch2DMode.OFF);
                CapturedDrawing alone = capture.draw(drawing);
                assertEquals(0, scene.batch2D().lastFrameDraws());

                engine.setBatch2DMode(EBatch2DMode.ORPHAN);
                CapturedDrawing orphan = capture.draw(drawing);
                assertEquals(renderers.size() - 1, scene.batch2D().lastFrameDraws());
                // The one with a value of its own cut the batch
                assertTrue(scene.batch2D().lastFrameBarrierCauses().containsKey(RectangleRenderer.class.getName()));

                engine.setBatch2DMode(EBatch2DMode.RING);
                CapturedDrawing ring = capture.draw(drawing);

                engine.setBatch2DMode(EBatch2DMode.INSTANCED);
                CapturedDrawing instanced = capture.draw(drawing);
                // The rectangles are drawn by instances (the one with a value of its own, alone)
                assertTrue(scene.batch2D().lastFrameInstancedDrawCalls() > 0);
                assertEquals(scene.batch2D().lastFrameDrawCalls(), scene.batch2D().lastFrameInstancedDrawCalls());

                System.out.println("--Batch against alone, orphan: "
                        + capture.assertSame(alone, orphan, BATCHED, "orphan").describe() + "; ring: "
                        + capture.assertSame(alone, ring, BATCHED, "ring").describe() + "; instanced: "
                        + capture.assertSame(alone, instanced, BATCHED, "instanced").describe());
            }

            try (Views.Scope ignored = Views.enter(scene)) {
                renderers.forEach(RectangleRenderer::unload);
                pattern.delete();
            }
        });
    }

    // Each renderer has its own material: equal contents are one state, a single draw call
    @Test
    void equalMaterialsAreOneDrawCall(SceneRunner runner) {
        inScene(runner, scene -> {
            List<RectangleRenderer> renderers = new ArrayList<>();
            try (Views.Scope ignored = Views.enter(scene)) {
                for (int i = 0; i < 50; ++i) {
                    RectangleRenderer colored = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
                    colored.setColorMode(new Color4f(i / 50f, 0.5f, 0.2f, 1f));
                    colored.setSizePix(10, 10);
                    colored.setPosition(new Vector2f(i * 12, 10));
                    renderers.add(colored);
                }
            }
            runner.frames(3);

            try (Views.Scope ignored = Views.enter(scene)) {
                renderers.forEach(RectangleRenderer::display);
                BatchAccess.drawBatch().endView(scene.batch2D());
                assertEquals(50, scene.batch2D().lastFrameDraws());
                assertEquals(1, scene.batch2D().lastFrameDrawCalls());

                // A change of one material: its own state, the run is cut around it
                renderers.get(25).setBlendMode(EBlendMode.ADDITIVE);
                renderers.forEach(RectangleRenderer::display);
                BatchAccess.drawBatch().endView(scene.batch2D());
                assertEquals(3, scene.batch2D().lastFrameDrawCalls());

                renderers.forEach(RectangleRenderer::unload);
            }
        });
    }

    // A material changed gets another part; back to its first content, the first part again
    @Test
    void aChangedMaterialIsInternedAgain(SceneRunner runner) {
        inScene(runner, scene -> {
            Material material;
            try (Views.Scope ignored = Views.enter(scene)) {
                material = new Material(EngineResources.COLOR_SHAPE_2D);
                material.retain();
            }
            runner.frames(3);

            try (Views.Scope ignored = Views.enter(scene)) {
                DrawBatch2D batch = scene.batch2D();
                int first = partOf(material, batch);
                assertTrue(first >= 0);
                assertEquals(first, partOf(material, batch));

                material.setBlendMode(EBlendMode.MULTIPLY);
                int multiply = partOf(material, batch);
                assertNotEquals(first, multiply);

                material.setBlendMode(EBlendMode.ALPHA);
                assertEquals(first, partOf(material, batch));
                BatchAccess.drawBatch().endView(batch);
                material.release();
            }
        });
    }

    // The explicit draws give the picture of the renderer with the same rectangle
    @Test
    void drawRegionIsARectangleRenderer(SceneRunner runner) {
        inScene(runner, scene -> {
            RectangleRenderer sprite;
            Material material;
            Pattern pattern;
            try (Views.Scope ignored = Views.enter(scene)) {
                pattern = new Pattern();
                sprite = new RectangleRenderer(EngineResources.TEXTURE_2D);
                sprite.setMainTextureChannel(pattern);
                // drawRegion reads only inside its region, like setTextureRegion
                sprite.setTextureRegion(new Vector4f(0.1f, 0.6f, 0.2f, 0.5f));
                sprite.setTextureFlip(EFlip.Horizontal);
                sprite.setReferenceDirection(EDirection.None);
                sprite.setSizePix(300, 180);
                sprite.setPosition(new Vector2f(400, 300));
                sprite.setRotationZ(0.7f);
                material = sprite.material();
            }
            runner.frames(5);

            try (Views.Scope ignored = Views.enter(scene)) {
                Capture capture = new Capture(runner);
                Views.engine().setBatch2DMode(EBatch2DMode.OFF);
                CapturedDrawing renderer = capture.draw(sprite::display);

                Views.engine().setBatch2DMode(EBatch2DMode.ORPHAN);
                // RectangularFace (x, y, z, w) = (u0, u1, v0, v1); drawRegion takes (u0, v0, u1, v1)
                CapturedDrawing explicit = capture.draw(() -> assertTrue(scene.batch2D().drawRegion(material,
                        new Vector2f(400, 300), new Vector2f(300, 180), new Vector2f(0.5f, 0.5f), 0.7f,
                        new Vector4f(0.1f, 0.2f, 0.6f, 0.5f), EFlip.Horizontal, null)));

                capture.assertSame(renderer, explicit, BATCHED, "drawRegion");
                sprite.unload();
                pattern.delete();
            }
        });
    }

    // Moving or resizing a sprite at each frame allocates nothing (setX, setY, setZ, setPosition, setSizePix)
    @Test
    void movingASpriteAllocatesNothing(SceneRunner runner) {
        inScene(runner, scene -> {
            try (Views.Scope ignored = Views.enter(scene)) {
                RectangleRenderer sprite = new RectangleRenderer(EngineResources.TEXTURE_2D);
                Vector2f position = new Vector2f();
                Allocations.assertNoAllocationPerOperation(count -> {
                    for (int i = 0; i < count; ++i) {
                        sprite.setX(i);
                        sprite.setY(i * 0.5f);
                        sprite.setZ(-i);
                        sprite.setPosition(position.set(i, -i));
                        sprite.setSizePix(16 + (i & 7), 16);
                    }
                }, BatchPictures.DRAW_OPERATIONS);
                sprite.setX(3);
                sprite.setY(4);
                Vector2f moved = sprite.get2DPosition();
                sprite.unload();
                assertEquals(new Vector2f(3, 4), moved);
            }
        });
    }

    // Not created by the batch: the batches of the engine exist from its start
    @Test
    void theBatchesExistFromTheStart(SceneRunner runner) {
        runner.frames(1);
        try (Views.Scope ignored = Views.enter(runner.scene())) {
            Batches2D batches = Batches2D.of(Views.engine());
            assertNotNull(batches.whiteTexture());
            assertEquals(EBatch2DMode.ORPHAN, Views.engine().batch2DMode());
        }
    }
}
