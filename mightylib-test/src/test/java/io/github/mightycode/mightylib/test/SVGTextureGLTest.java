package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.gui.SVGDrawable;
import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.internal.SavedViewport;
import io.github.mightycode.mightylib.graphics.renderer.Material;
import io.github.mightycode.mightylib.graphics.renderer.Renderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.EBatch2DMode;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.BatchAccess;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.ESVGDrawMode;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.SVGRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGAtlasPacker;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGTextureCache;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGTextureImage;
import io.github.mightycode.mightylib.main.KitEngineAccess;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.main.internal.MainAccess;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.test.BatchPictures.Capture;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static io.github.mightycode.mightylib.test.BatchPictures.inScene;
import static org.junit.jupiter.api.Assertions.*;

/*
 * SVGRenderer in texture mode (src/test/sources/svg): the image made at the start of the next rendering and drawn as
 * the vector draw, the opacity of a group exact, hot switch, steps of the size, shared images, the quads of a page in
 * one call, every batch mode alike, a handle changed drawn from its frame, no allocation per draw
 */
@MightySceneTest(config = SVGRendererGLTest.Config.class, sources = "src/test/sources/svg")
class SVGTextureGLTest {
    // A square of currentColor (#00ff00), 40 x 40
    private static final String TINT = "kitTint";
    // A white line of 90 x 4 units
    private static final String LINE = "kitLine";
    // A group of opacity 0.5 of a red square and a blue one that overlap over [10, 30]
    private static final String LAYERS = "kitLayers";
    // A robot with ids (body, arm...)
    private static final String ROBOT = "kitRobot";
    // A line trimmed by a handle (SVGRendererGLTest)
    private static final String TRIM = "kitTrim";
    // Each kind of SMIL animation, begun at 100 s (SVGRendererGLTest)
    private static final String SMIL = "kitSmil";
    // Opacities of the file animated, inactive until the game begins them
    private static final String SMIL_FADE = "kitSmilFade";
    // The groups normal (red), hover (green) and pressed (blue), no disabled; a white rectangle "slice" at 4 of each side
    private static final String BUTTON = "kitButton";
    // Red, 32 x 24, blue squares of 8 x 8 in the top left and bottom right corners, a rectangle "slice" at 8 of each side
    private static final String SLICE = "kitSlice";
    // The images differ from the vector draw by the resampling of their texels (an image at least the size drawn)
    private static final ImageTolerance RESAMPLED = ImageTolerance.STRICT.withChannelDifference(40)
            .withDifferentFraction(1 / 200.0).withReason("an image resampled at the edges of the shapes");

    private static SVGTextureCache textures() {
        return MainAccess.engine().svgTextures(Views.engine());
    }

    // The renderers made in the scene, their geometries built
    private static <T extends Renderer> List<T> make(SceneRunner runner, Scene scene, Supplier<List<T>> make) {
        List<T> made;
        try (Views.Scope ignored = Views.enter(scene)) {
            made = make.get();
            made.forEach(renderer -> {
                if (renderer instanceof SVGRenderer)
                    ((SVGRenderer) renderer).prepare();
            });
        }
        runner.engine().loadUntilDone();
        runner.frames(2);
        return made;
    }

    /*
     * Draws until the images are made: a capture asks them, a frame makes them (its levels built between); fails
     * after a few rounds
     */
    private static void untilMade(SceneRunner runner, Scene scene, List<SVGRenderer> renderers) {
        for (int round = 0; round < 12; ++round) {
            try (Views.Scope ignored = Views.enter(scene)) {
                new Capture(runner).draw(() -> renderers.forEach(SVGRenderer::display));
                if (renderers.stream().allMatch(svg -> svg.getTextureWidth() > 0))
                    return;
            }
            runner.engine().loadUntilDone();
            runner.frames(1);
        }
        fail("Images not made: " + textures().pendingRequests() + " requests");
    }

    /*
     * Unloads the renderers, then empties the cache of the images (kept by the engine otherwise): the shared images no
     * longer drawn dropped, their pages deleted frames later, then the objects of the rasterization
     */
    private static void unload(SceneRunner runner, Scene scene, List<? extends Renderer> renderers) {
        try (Views.Scope ignored = Views.enter(scene)) {
            renderers.forEach(Renderer::unload);
        }
        runner.frames(2);
        SVGTextureCache textures;
        try (Views.Scope ignored = Views.enter(scene)) {
            textures = textures();
        }
        long budget = textures.budget();
        textures.setBudget(0);
        runner.frames(SVGAtlasPacker.FRAMES_BEFORE_REUSE + 1);
        textures.setBudget(budget);
        assertEquals(0, textures.pageCount());
        assertEquals(0, textures.sharedCount());
    }

    private static void mode(List<SVGRenderer> renderers, ESVGDrawMode mode) {
        renderers.forEach(svg -> svg.setDrawMode(mode));
    }

    private static List<SVGRenderer> icons() {
        List<SVGRenderer> renderers = new ArrayList<>();
        String[] files = {TINT, LINE, TINT, LINE};
        for (int i = 0; i < files.length; ++i) {
            SVGRenderer svg = new SVGRenderer(files[i]);
            svg.setX(40 + i * 120);
            svg.setY(60 + (i % 2) * 80);
            if (i == 0)
                svg.setTint(new Color4f(1f, 0.7f, 1f, 1f));
            if (i == 2)
                svg.setCurrentColor(new Color4f(1f, 0.3f, 0.6f, 1f)).setTint(new Color4f(0.5f, 1f, 1f, 0.8f));
            if (i == 3) {
                svg.setOpacity(0.6f);
                svg.setRotationZ(0.3f);
            }
            renderers.add(svg);
        }
        return renderers;
    }

    // An image made gives back the whole viewport, its pixels per virtual pixel with it
    @Test
    void makingAnImageGivesTheViewportBackWithItsScale(SceneRunner runner) {
        inScene(runner, scene -> {
            List<SVGRenderer> renderers = make(runner, scene, SVGTextureGLTest::icons);
            SavedViewport before = new SavedViewport();
            before.save();
            try (Views.Scope ignored = Views.enter(scene)) {
                mode(renderers, ESVGDrawMode.TEXTURE);
                new Capture(runner).draw(() -> renderers.forEach(SVGRenderer::display));
                long made = textures().totalRasterized();
                GLContext.setViewport(1, 2, 30, 40, 3);
                textures().rasterize();
                assertTrue(textures().totalRasterized() > made, "no image made");
                GLContext context = GLContext.current();
                assertArrayEquals(new int[]{1, 2, 30, 40, 3}, new int[]{context.viewportX(), context.viewportY(),
                        context.viewportWidth(), context.viewportHeight(), context.viewportScale()});
            } finally {
                before.giveBack();
            }
            unload(runner, scene, renderers);
        });
    }

    @Test
    void textureDrawsTheFileAsTheVectorDraw(SceneRunner runner) {
        inScene(runner, scene -> {
            List<SVGRenderer> renderers = make(runner, scene, SVGTextureGLTest::icons);
            try (Views.Scope ignored = Views.enter(scene)) {
                Capture capture = new Capture(runner);
                Runnable drawing = () -> renderers.forEach(SVGRenderer::display);
                CapturedDrawing vector = capture.draw(drawing);
                assertTrue(vector.drawnPixels() > 1000);
                mode(renderers, ESVGDrawMode.TEXTURE);
                // Asked: drawn in vector at this draw (the cache is empty at the start of each test)
                CapturedDrawing first = capture.draw(drawing);
                renderers.forEach(svg -> assertEquals(0, svg.getTextureWidth()));
                capture.assertSame(vector, first, BatchPictures.SAME, "the first draw in vector");
            }
            untilMade(runner, scene, renderers);
            try (Views.Scope ignored = Views.enter(scene)) {
                Capture capture = new Capture(runner);
                Runnable drawing = () -> renderers.forEach(SVGRenderer::display);
                CapturedDrawing texture = capture.draw(drawing);
                // The size of an image: at least the size on screen with its margins, by steps
                SVGRenderer tint = renderers.get(0);
                assertTrue(tint.getTextureWidth() >= 40 && tint.getTextureWidth() <= 64, "" + tint.getTextureWidth());
                int shared = textures().sharedCount();
                mode(renderers, ESVGDrawMode.VECTOR);
                assertEquals(0, textures().sharedCount(), "the images let go by their last renderers: " + shared);
                CapturedDrawing vector = capture.draw(drawing);
                renderers.forEach(svg -> assertEquals(0, svg.getTextureWidth(), "back in vector"));
                System.out.println("--Texture against vector: "
                        + capture.assertSame(vector, texture, RESAMPLED, "texture").describe());
                // The square, whose image is 1 to 1 on screen (its size a step, at a whole position): the same pixels
                // but the rounding of the premultiplied colors
                int largest = 0;
                for (int y = 50; y < 110; ++y) {
                    for (int x = 30; x < 90; ++x) {
                        int a = vector.image().rgb(x, y), b = texture.image().rgb(x, y);
                        for (int shift = 0; shift <= 16; shift += 8)
                            largest = Math.max(largest, Math.abs(((a >> shift) & 0xFF) - ((b >> shift) & 0xFF)));
                    }
                }
                assertTrue(largest <= 1, "an image 1 to 1 differs by " + largest + " levels");
            }
            unload(runner, scene, renderers);
        });
    }

    // Where the two squares of the group overlap: blue alone at half opacity in texture, red then blue in vector
    @Test
    void theOpacityOfAGroupIsExactInTexture(SceneRunner runner) {
        inScene(runner, scene -> {
            List<SVGRenderer> renderers = make(runner, scene, () -> {
                List<SVGRenderer> made = new ArrayList<>();
                SVGRenderer svg = new SVGRenderer(LAYERS);
                svg.setX(100);
                svg.setY(100);
                made.add(svg);
                return made;
            });
            SVGRenderer svg = renderers.get(0);
            int background = 0x000000;
            int vectorOverlap, textureOverlap, vectorRed, textureRed;
            try (Views.Scope ignored = Views.enter(scene)) {
                CapturedDrawing vector = runner.captureDrawing(background, svg::display);
                vectorOverlap = vector.image().rgb(120, 120);
                vectorRed = vector.image().rgb(105, 105);
                svg.setDrawMode(ESVGDrawMode.TEXTURE);
            }
            untilMade(runner, scene, renderers);
            try (Views.Scope ignored = Views.enter(scene)) {
                CapturedDrawing texture = runner.captureDrawing(background, svg::display);
                textureOverlap = texture.image().rgb(120, 120);
                textureRed = texture.image().rgb(105, 105);
            }
            // Vector: red at 0.5, then blue at 0.5 over it; texture: blue alone, at 0.5
            assertColor(0x40_00_80, vectorOverlap, "vector overlap");
            assertColor(0x00_00_80, textureOverlap, "texture overlap");
            assertColor(0x80_00_00, vectorRed, "vector red");
            assertColor(0x80_00_00, textureRed, "texture red");
            unload(runner, scene, renderers);
        });
    }

    // The layers of an image are laid by the program of the sprites: the flash of a sprite drawn before with it (alone)
    // is not in the image
    @Test
    void theFlashOfASpriteIsNotInTheImages(SceneRunner runner) {
        inScene(runner, scene -> {
            List<Renderer> renderers = make(runner, scene, () -> {
                SVGRenderer svg = new SVGRenderer(LAYERS);
                svg.setX(100);
                svg.setY(100);
                svg.setDrawMode(ESVGDrawMode.TEXTURE);
                RectangleRenderer sprite = new RectangleRenderer(EngineResources.TEXTURE_2D);
                sprite.setMainTextureChannel(EngineResources.WHITE_TEXTURE);
                sprite.setSizePix(20, 20);
                sprite.setPosition(new Vector2f(300, 300));
                sprite.setFlash(new Color4f(0f, 1f, 0f, 1f), 1f);
                return new ArrayList<>(List.of(svg, sprite));
            });
            SVGRenderer svg = (SVGRenderer) renderers.get(0);
            try (Views.Scope ignored = Views.enter(scene)) {
                Views.engine().setBatch2DMode(EBatch2DMode.OFF);
            }
            untilMadeBy(runner, scene, () -> renderers.forEach(Renderer::display), svg);
            try (Views.Scope ignored = Views.enter(scene)) {
                CapturedDrawing drawing = runner.captureDrawing(0x000000,
                        () -> renderers.forEach(Renderer::display));
                assertColor(0x00_FF_00, drawing.image().rgb(310, 310), "the sprite");
                assertColor(0x00_00_80, drawing.image().rgb(120, 120), "the image");
            }
            unload(runner, scene, renderers);
        });
    }

    private static void assertColor(int expected, int actual, String what) {
        for (int shift = 0; shift <= 16; shift += 8) {
            int e = (expected >> shift) & 0xFF, a = (actual >> shift) & 0xFF;
            assertTrue(Math.abs(e - a) <= 2, String.format("%s: #%06X instead of #%06X", what, actual, expected));
        }
    }

    // Two renderers of a file at a size: one image; a handle changed: an image of its own at once, then the shared
    // image of the values of its handles; the other one given the same values: the same image; back as the file: shared
    @Test
    void sharedImagesAndAnImageOfItsOwn(SceneRunner runner) {
        inScene(runner, scene -> {
            List<SVGRenderer> renderers = make(runner, scene, () -> {
                List<SVGRenderer> made = new ArrayList<>();
                for (int i = 0; i < 2; ++i) {
                    SVGRenderer svg = new SVGRenderer(ROBOT);
                    svg.setX(50 + i * 100);
                    svg.setY(80);
                    svg.setDrawMode(ESVGDrawMode.TEXTURE);
                    made.add(svg);
                }
                return made;
            });
            untilMade(runner, scene, renderers);
            int shared = textures().sharedCount();
            int own = textures().ownCount();
            SVGRenderer moved = renderers.get(1);
            SVGRenderer twin = renderers.get(0);
            try (Views.Scope ignored = Views.enter(scene)) {
                moved.element("arm").setRotation(0.5f);
            }
            // Asked by the handle: made at the start of the next rendering, drawn in texture from that frame
            runner.engine().loadUntilDone();
            runner.frames(1);
            try (Views.Scope ignored = Views.enter(scene)) {
                Capture capture = new Capture(runner);
                CapturedDrawing texture = capture.draw(moved::display);
                assertTrue(moved.getTextureWidth() > 0, "a handle changed is drawn in texture from its frame");
                assertEquals(own + 1, textures().ownCount());
                // The image of the values of its handles asked meanwhile
                assertEquals(shared + 1, textures().sharedCount());
                assertEquals(1, textures().handlesSharedCount());
                moved.setDrawMode(ESVGDrawMode.VECTOR);
                CapturedDrawing vector = capture.draw(moved::display);
                capture.assertSame(vector, texture, RESAMPLED, "the moved arm in texture");
                assertEquals(own, textures().ownCount(), "back in vector: its own image given back");
                assertEquals(0, textures().handlesSharedCount(), "back in vector: the image of its values let go");
                moved.setDrawMode(ESVGDrawMode.TEXTURE);
                twin.element("arm").setRotation(0.5f);
            }
            untilMade(runner, scene, renderers);
            try (Views.Scope ignored = Views.enter(scene)) {
                new Capture(runner).draw(() -> renderers.forEach(SVGRenderer::display));
                assertEquals(own, textures().ownCount(), "the shared image of the values made: none of its own");
                assertEquals(1, textures().handlesSharedCount(), "the same values: one image for both");
                // The image of the file let go with its last renderer: made again
                moved.element("arm").reset();
                twin.element("arm").reset();
            }
            untilMade(runner, scene, renderers);
            try (Views.Scope ignored = Views.enter(scene)) {
                new Capture(runner).draw(() -> renderers.forEach(SVGRenderer::display));
                assertTrue(moved.getTextureWidth() > 0, "as the file again: the shared image");
                assertEquals(own, textures().ownCount());
                assertEquals(0, textures().handlesSharedCount());
                assertEquals(shared, textures().sharedCount());
            }
            unload(runner, scene, renderers);
        });
    }

    // Back to the empty scene, the kit waits for the places given back by the renderers unloaded: free before its leak
    // check (deleted frames later, the frames the GPU may still draw with them)
    @Test
    void theEmptySceneOfTheKitWaitsForThePlacesGivenBack(SceneRunner runner) {
        inScene(runner, scene -> {
            List<SVGRenderer> renderers = make(runner, scene, () -> {
                SVGRenderer svg = new SVGRenderer(ROBOT);
                svg.setX(80);
                svg.setY(80);
                svg.setDrawMode(ESVGDrawMode.TEXTURE);
                List<SVGRenderer> made = new ArrayList<>();
                made.add(svg);
                return made;
            });
            untilMade(runner, scene, renderers);
            try (Views.Scope ignored = Views.enter(scene)) {
                renderers.forEach(Renderer::unload);
                assertTrue(textures().pendingReleases() > 0, "given back, not free yet");
            }
        });
        runner.toEmptyScene();
        try (Views.Scope ignored = Views.enter(runner.scene())) {
            assertEquals(0, textures().pendingReleases());
        }
    }

    // A handle changed by the game at every frame (a tween): one image per frame, its own (the shared image of values
    // already gone is not made), then the shared image of the last values once they hold
    @Test
    void aHandleChangedAtEveryFrameMakesOneImagePerFrame(SceneRunner runner) {
        inScene(runner, scene -> {
            List<SVGRenderer> renderers = make(runner, scene, () -> {
                List<SVGRenderer> made = new ArrayList<>();
                SVGRenderer svg = new SVGRenderer(ROBOT);
                svg.setX(50);
                svg.setY(80);
                svg.setDrawMode(ESVGDrawMode.TEXTURE);
                made.add(svg);
                return made;
            });
            untilMade(runner, scene, renderers);
            SVGRenderer svg = renderers.get(0);
            // The count of the frame that made the first image left behind (each frame reads the one before)
            runner.frames(1);
            final int changes = 6;
            int total = 0;
            for (int i = 0; i < changes; ++i) {
                try (Views.Scope ignored = Views.enter(scene)) {
                    svg.element("arm").setRotation(0.1f * (i + 1));
                    new Capture(runner).draw(svg::display);
                }
                runner.engine().loadUntilDone();
                runner.frames(1);
                total += textures().lastFrameRasterized();
            }
            // The shared image of the last values made, then counted
            try (Views.Scope ignored = Views.enter(scene)) {
                new Capture(runner).draw(svg::display);
            }
            runner.frames(1);
            total += textures().lastFrameRasterized();
            runner.frames(1);
            total += textures().lastFrameRasterized();
            assertTrue(total <= changes + 1, total + " images for " + changes + " changes");
            unload(runner, scene, renderers);
        });
    }

    // One renderer drawn several times in a frame, moved between its draws (a drawing shared by GUI elements): each
    // draw where it was asked, in vector and in texture (at one size: it holds one image)
    @Test
    void aRendererDrawnSeveralTimesInAFrame(SceneRunner runner) {
        inScene(runner, scene -> {
            List<SVGRenderer> renderers = make(runner, scene, () -> {
                List<SVGRenderer> made = new ArrayList<>();
                made.add(new SVGRenderer(TINT));
                return made;
            });
            SVGRenderer svg = renderers.get(0);
            Runnable twice = () -> {
                svg.setX(20);
                svg.setY(20);
                svg.display();
                svg.setX(120);
                svg.setY(60);
                svg.display();
            };
            try (Views.Scope ignored = Views.enter(scene)) {
                CapturedDrawing vector = new Capture(runner).draw(twice);
                assertColor(0x00FF00, vector.image().rgb(40, 40), "the first draw in vector");
                assertColor(0x00FF00, vector.image().rgb(140, 80), "the second draw in vector");
                svg.setDrawMode(ESVGDrawMode.TEXTURE);
            }
            untilMadeBy(runner, scene, twice, svg);
            try (Views.Scope ignored = Views.enter(scene)) {
                CapturedDrawing texture = new Capture(runner).draw(twice);
                assertTrue(svg.getTextureWidth() > 0);
                assertColor(0x00FF00, texture.image().rgb(40, 40), "the first draw in texture");
                assertColor(0x00FF00, texture.image().rgb(140, 80), "the second draw in texture");
            }

            unload(runner, scene, renderers);
        });
    }

    // A drawing of the GUI from the groups of a file: the group of each state shown, the normal one faded when disabled,
    // the rectangle of the slice hidden; one renderer by look (in nine-slice), two elements of the same look share it,
    // the faded look the image of the normal one; states of the same id show their group
    @Test
    void anSVGDrawableShowsTheGroupOfEachState(SceneRunner runner) {
        inScene(runner, scene -> {
            SVGDrawable drawable = new SVGDrawable(BUTTON);
            // PRESSED given the group of HOVERED (a state after it of the same id does not hide it), DISABLED the
            // group pressed
            SVGDrawable same = new SVGDrawable(BUTTON).setStateId(EGUIState.PRESSED, SVGDrawable.HOVERED_ID)
                    .setStateId(EGUIState.DISABLED, SVGDrawable.PRESSED_ID);
            Runnable drawing = () -> {
                // The camera of the captures (pixels of the window)
                Camera2D camera = Views.current().camera2D();
                drawable.draw(camera, 20, 20, 64, 32, EGUIState.NORMAL);
                drawable.draw(camera, 100, 20, 64, 32, EGUIState.HOVERED);
                drawable.draw(camera, 20, 80, 64, 32, EGUIState.PRESSED);
                drawable.draw(camera, 100, 80, 64, 32, EGUIState.DISABLED);
                drawable.draw(camera, 180, 20, 64, 32, EGUIState.NORMAL);
                same.draw(camera, 180, 80, 64, 32, EGUIState.HOVERED);
                // Wider, in nine-slice: the renderer of its look
                drawable.draw(camera, 20, 140, 160, 32, EGUIState.NORMAL);
            };
            // Until a frame counts draws in vector (the images asked), then none (made)
            boolean asked = false;
            for (int round = 0; ; ++round) {
                assertTrue(round < 12, "images not made: " + textures().pendingRequests() + " requests");
                try (Views.Scope ignored = Views.enter(scene)) {
                    new Capture(runner).draw(drawing);
                    int fallbacks = textures().lastFrameFallbacks();
                    asked |= fallbacks > 0;
                    if (asked && fallbacks == 0)
                        break;
                }
                runner.engine().loadUntilDone();
                runner.frames(1);
            }
            try (Views.Scope ignored = Views.enter(scene)) {
                CapturedDrawing drawn = runner.captureDrawing(0x000000, drawing);
                assertColor(0xFF0000, drawn.image().rgb(52, 36), "normal");
                assertColor(0x00FF00, drawn.image().rgb(132, 36), "hovered");
                assertColor(0x0000FF, drawn.image().rgb(52, 96), "pressed");
                assertColor(0x800000, drawn.image().rgb(132, 96), "disabled: normal faded");
                assertColor(0xFF0000, drawn.image().rgb(212, 36), "the second normal element");
                assertColor(0x00FF00, drawn.image().rgb(212, 96), "hovered, its id given to another state too");
                assertColor(0xFF0000, drawn.image().rgb(160, 156), "normal, wider");
                assertEquals(4, drawable.rendererCount(), "normal, hovered, pressed, faded: one for every size");
                // The faded one: the image of the normal one, its opacity on the quad; the hovered look of the
                // second drawing has the values of the first one
                assertEquals(3, textures().handlesSharedCount());
                drawable.unload();
                same.unload();
            }
            unload(runner, scene, new ArrayList<SVGRenderer>());
        });
    }

    // Draws until the last draw of the renderer is in texture (untilMade with a drawing of its own)
    private static void untilMadeBy(SceneRunner runner, Scene scene, Runnable drawing, SVGRenderer svg) {
        for (int round = 0; round < 12; ++round) {
            try (Views.Scope ignored = Views.enter(scene)) {
                new Capture(runner).draw(drawing);
                if (svg.getTextureWidth() > 0)
                    return;
            }
            runner.engine().loadUntilDone();
            runner.frames(1);
        }
        fail("Image not made: " + textures().pendingRequests() + " requests");
    }

    // A nine-slice in texture: the corners at the size of the document, the edges stretched; one draw; drawn alone as
    // in the batch; in vector drawn as without it, a WARNING once
    @Test
    void aNineSliceKeepsTheCornersOfTheDocument(SceneRunner runner) {
        inScene(runner, scene -> {
            List<SVGRenderer> renderers = make(runner, scene, () -> {
                List<SVGRenderer> made = new ArrayList<>();
                SVGRenderer svg = new SVGRenderer(SLICE);
                svg.setX(20);
                svg.setY(20);
                svg.setSize(128, 48);
                svg.setNineSlice(8, 8, 8, 8);
                svg.setDrawMode(ESVGDrawMode.TEXTURE);
                made.add(svg);
                return made;
            });
            SVGRenderer svg = renderers.get(0);
            untilMade(runner, scene, renderers);
            try (Views.Scope ignored = Views.enter(scene)) {
                // The image of the document at its size, not at the size drawn
                assertTrue(svg.getTextureWidth() < 64, "" + svg.getTextureWidth());
                Capture capture = new Capture(runner);
                CapturedDrawing sliced = capture.draw(svg::display);
                assertColor(0x0000FF, sliced.image().rgb(24, 24), "the top left corner");
                // The edges past the blend of the linear filtering at the slice lines (half a texel, stretched)
                assertColor(0xFF0000, sliced.image().rgb(44, 24), "the top edge, past the corner");
                assertColor(0x0000FF, sliced.image().rgb(20 + 128 - 4, 20 + 48 - 4), "the bottom right corner");
                assertColor(0xFF0000, sliced.image().rgb(20 + 128 - 24, 20 + 48 - 4), "the bottom edge");
                assertColor(0xFF0000, sliced.image().rgb(84, 44), "the center");
                // Every batch mode (drawn alone included: the mesh of the nine parts) as the batch, in one draw
                capture.assertEveryModeDrawsTheSame(svg::display);
                Views.engine().setBatch2DMode(EBatch2DMode.ORPHAN);
                capture.draw(svg::display);
                assertEquals(1, scene.batch2D().lastFrameDraws());
                assertEquals(1, scene.batch2D().lastFrameDrawCalls());

                // In vector as without it (xMidYMid meet: 64 x 48 centered, the corner square at 52, 20 and twice as
                // big), a WARNING once
                svg.setDrawMode(ESVGDrawMode.VECTOR);
                CapturedDrawing vector = capture.draw(svg::display);
                capture.draw(svg::display);
                assertColor(0x0000FF, vector.image().rgb(66, 34), "the corner in vector");
                assertColor(0xFF0000, vector.image().rgb(72, 24), "past the corner in vector");
                assertEquals(1, runner.engine().problems().stream()
                        .filter(entry -> entry.message().contains("nine-slice")).count(),
                        runner.engine().problems().toString());
                svg.clearNineSlice();
                assertFalse(svg.isNineSlice());
            }
            unload(runner, scene, renderers);
        });
    }

    // A trim in texture mode (or a dash offset, a moved clip): drawn in vector while it is set, the image would not show
    // it; no image of its own made for it; back in texture once cleared (at once: its shared image kept made by a twin),
    // the range of its own geometry given back
    @Test
    void aTrimInTextureIsDrawnInVector(SceneRunner runner) {
        inScene(runner, scene -> {
            List<SVGRenderer> renderers = make(runner, scene, () -> {
                List<SVGRenderer> made = new ArrayList<>();
                for (int i = 0; i < 2; ++i) {
                    SVGRenderer svg = new SVGRenderer(TRIM);
                    svg.setX(80);
                    svg.setY(80 + i * 60);
                    svg.setDrawMode(ESVGDrawMode.TEXTURE);
                    made.add(svg);
                }
                return made;
            });
            untilMade(runner, scene, renderers);
            SVGRenderer svg = renderers.get(0);
            SVGRenderer twin = renderers.get(1);
            int own = textures().ownCount();
            for (int frame = 0; frame < 3; ++frame) {
                try (Views.Scope ignored = Views.enter(scene)) {
                    svg.element("trimmed").setTrim(0f, 0.3f + 0.1f * frame);
                }
                runner.engine().loadUntilDone();
                runner.frames(1);
                try (Views.Scope ignored = Views.enter(scene)) {
                    Capture capture = new Capture(runner);
                    capture.draw(twin::display);
                    CapturedDrawing texture = capture.draw(svg::display);
                    assertEquals(0, svg.getTextureWidth(), "trimmed: drawn in vector at the frame " + frame);
                    svg.setDrawMode(ESVGDrawMode.VECTOR);
                    CapturedDrawing vector = capture.draw(svg::display);
                    capture.assertSame(vector, texture, ImageTolerance.STRICT, "the trim drawn in vector");
                    svg.setDrawMode(ESVGDrawMode.TEXTURE);
                }
                assertEquals(own, textures().ownCount(), "no image of its own for the trim");
            }
            assertEquals(1, instanceRanges(runner));
            try (Views.Scope ignored = Views.enter(scene)) {
                svg.element("trimmed").clearTrim();
                Capture capture = new Capture(runner);
                capture.draw(twin::display);
                capture.draw(svg::display);
                assertTrue(svg.getTextureWidth() > 0, "back in texture at once");
            }
            assertEquals(0, instanceRanges(runner), "the range of its own geometry given back");
            unload(runner, scene, renderers);
        });
    }

    private static int instanceRanges(SceneRunner runner) {
        runner.frames(1);
        return runner.engine().engine().stats().toJson().getJSONObject("svgInstances").getInt("ranges");
    }

    // An animation of the file changes the image as a handle does: an image of its own made again when a value changes
    // (always its own here: an opacity of the file is animated, out of the geometry of the shared image)
    @Test
    void anAnimationMakesAnImageOfItsOwn(SceneRunner runner) {
        inScene(runner, scene -> {
            List<SVGRenderer> renderers = make(runner, scene, () -> {
                SVGRenderer svg = new SVGRenderer(SMIL);
                svg.setX(80);
                svg.setY(80);
                svg.setDrawMode(ESVGDrawMode.TEXTURE);
                List<SVGRenderer> made = new ArrayList<>();
                made.add(svg);
                return made;
            });
            untilMade(runner, scene, renderers);
            SVGRenderer animated = renderers.get(0);
            int own = textures().ownCount();
            for (float time : new float[]{100.5f, 101f}) {
                try (Views.Scope ignored = Views.enter(scene)) {
                    animated.animation().pause();
                    animated.animation().seek(time);
                    // The value changed at this draw: its image asked for the next rendering
                    new Capture(runner).draw(animated::display);
                }
                runner.engine().loadUntilDone();
                runner.frames(1);
                try (Views.Scope ignored = Views.enter(scene)) {
                    Capture capture = new Capture(runner);
                    CapturedDrawing texture = capture.draw(animated::display);
                    assertTrue(animated.getTextureWidth() > 0, "drawn in texture at " + time + " s");
                    assertEquals(own, textures().ownCount(), "its image of its own made again");
                    animated.setDrawMode(ESVGDrawMode.VECTOR);
                    CapturedDrawing vector = capture.draw(animated::display);
                    capture.assertSame(vector, texture, RESAMPLED, "the animated file in texture at " + time + " s");
                    animated.setDrawMode(ESVGDrawMode.TEXTURE);
                }
            }
            unload(runner, scene, renderers);
        });
    }

    // Opacities of the file that animations change are not in its geometry: inactive, the file is drawn through an
    // image of its own where the composition gives them back (the colors of the vector draw, on black)
    @Test
    void inactiveAnimatedOpacitiesAreInTheImage(SceneRunner runner) {
        inScene(runner, scene -> {
            List<SVGRenderer> renderers = make(runner, scene, () -> {
                SVGRenderer svg = new SVGRenderer(SMIL_FADE);
                svg.setX(80);
                svg.setY(80);
                svg.setSize(160, 80);
                List<SVGRenderer> made = new ArrayList<>();
                made.add(svg);
                return made;
            });
            SVGRenderer faded = renderers.get(0);
            // The group at 0.5 (red, blue), the shape at 0.3 (green), the fill-opacity 0.4 (yellow)
            int[][] points = {{100, 100}, {110, 142}, {178, 120}, {214, 120}};
            int[] expected = {0x80_00_00, 0x00_00_80, 0x00_4D_00, 0x66_66_00};
            CapturedDrawing vector, texture;
            try (Views.Scope ignored = Views.enter(scene)) {
                vector = runner.captureDrawing(0x000000, faded::display);
                faded.setDrawMode(ESVGDrawMode.TEXTURE);
            }
            untilMade(runner, scene, renderers);
            try (Views.Scope ignored = Views.enter(scene)) {
                texture = runner.captureDrawing(0x000000, faded::display);
                assertTrue(faded.getTextureWidth() > 0, "drawn in texture");
            }
            for (int i = 0; i < points.length; ++i) {
                assertColor(expected[i], vector.image().rgb(points[i][0], points[i][1]), "vector " + i);
                assertColor(expected[i], texture.image().rgb(points[i][0], points[i][1]), "texture " + i);
            }
            unload(runner, scene, renderers);
        });
    }

    // A handle changed at every frame from the start (never drawn as the file): drawn in texture from its second frame
    @Test
    void aHandleChangedFromTheStartIsDrawnInTexture(SceneRunner runner) {
        inScene(runner, scene -> {
            List<SVGRenderer> renderers = make(runner, scene, () -> {
                SVGRenderer svg = new SVGRenderer(ROBOT);
                svg.setX(80);
                svg.setY(80);
                svg.setDrawMode(ESVGDrawMode.TEXTURE);
                List<SVGRenderer> made = new ArrayList<>();
                made.add(svg);
                return made;
            });
            SVGRenderer robot = renderers.get(0);
            for (int frame = 0; frame < 6; ++frame) {
                try (Views.Scope ignored = Views.enter(scene)) {
                    robot.element("arm").setRotation(0.1f * (frame + 1));
                }
                // Drawn at each frame, as in a game: a request whose image is no longer drawn is forgotten, and a slow
                // machine takes several frames to build a level
                long end = System.nanoTime() + 30_000_000_000L;
                do {
                    assertTrue(System.nanoTime() < end, "levels still being built at the frame " + frame);
                    runner.frames(1);
                    try (Views.Scope ignored = Views.enter(scene)) {
                        new Capture(runner).draw(robot::display);
                    }
                } while (KitEngineAccess.pendingSVGBuilds(runner.engine().engine()) > 0);
                if (frame > 1)
                    assertTrue(robot.getTextureWidth() > 0, "drawn in texture at the frame " + frame);
            }
            unload(runner, scene, renderers);
        });
    }

    // The page of the atlas is drawn with, not set: the material of the renderer (its own, or the one of the game)
    @Test
    void theMaterialStaysTheOneOfTheRenderer(SceneRunner runner) {
        inScene(runner, scene -> {
            List<SVGRenderer> renderers = make(runner, scene, () -> {
                List<SVGRenderer> made = new ArrayList<>();
                for (int i = 0; i < 2; ++i) {
                    SVGRenderer svg = new SVGRenderer(TINT);
                    svg.setX(50 + i * 100);
                    svg.setY(80);
                    svg.setDrawMode(ESVGDrawMode.TEXTURE);
                    made.add(svg);
                }
                return made;
            });
            SVGRenderer first = renderers.get(0), second = renderers.get(1);
            Material own = first.material(), other = second.material();
            assertNotSame(own, other);
            untilMade(runner, scene, renderers);
            assertSame(own, first.material(), "its own material while drawn in texture");
            try (Views.Scope ignored = Views.enter(scene)) {
                first.setMaterial(other);
                new Capture(runner).draw(first::display);
                assertTrue(first.getTextureWidth() > 0);
                assertSame(other, first.material(), "the material of the game kept");
                // Nothing drawn (a size of zero): no image size of an earlier draw
                first.setSize(0f, 0f);
                new Capture(runner).draw(first::display);
                assertEquals(0, first.getTextureWidth(), "nothing drawn: no image");
                first.setSize(40f, 40f);
                first.setDrawMode(ESVGDrawMode.VECTOR);
                new Capture(runner).draw(first::display);
                assertSame(other, first.material(), "and in vector");
            }
            unload(runner, scene, renderers);
        });
    }

    // A small zoom keeps the image; twice the zoom makes a larger one
    @Test
    void theStepChangesOnALargeZoomOnly(SceneRunner runner) {
        inScene(runner, scene -> {
            List<SVGRenderer> renderers = make(runner, scene, () -> {
                List<SVGRenderer> made = new ArrayList<>();
                SVGRenderer svg = new SVGRenderer(TINT);
                svg.setX(30);
                svg.setY(30);
                svg.setDrawMode(ESVGDrawMode.TEXTURE);
                made.add(svg);
                return made;
            });
            untilMade(runner, scene, renderers);
            SVGRenderer svg = renderers.get(0);
            int width = svg.getTextureWidth();
            Camera2D camera;
            float zoom;
            try (Views.Scope ignored = Views.enter(scene)) {
                camera = Views.current().camera2D();
                zoom = camera.getZoomLevel().x;
                camera.setZoomLevel(zoom * 0.85f);
                new Capture(runner).draw(svg::display);
                assertEquals(width, svg.getTextureWidth(), "a small zoom keeps the image");
                camera.setZoomLevel(zoom * 2f);
            }
            try {
                untilMade(runner, scene, renderers);
                try (Views.Scope ignored = Views.enter(scene)) {
                    new Capture(runner).draw(svg::display);
                }
                assertTrue(svg.getTextureWidth() > width, svg.getTextureWidth() + " after " + width);
                // A fixed size is never made again
                try (Views.Scope ignored = Views.enter(scene)) {
                    svg.setTextureSize(20, 20);
                }
                untilMade(runner, scene, renderers);
                assertEquals(20, svg.getTextureWidth());
            } finally {
                try (Views.Scope ignored = Views.enter(scene)) {
                    camera.setZoomLevel(zoom);
                }
            }
            unload(runner, scene, renderers);
        });
    }

    // Zoomed a thousand times, two files of 40 000 pixels, one around the center of the view and one out of it: no image
    // asked for them; back at the first zoom, drawn by their images again
    @Test
    void aDeepZoomMakesNoGiantImage(SceneRunner runner) {
        inScene(runner, scene -> {
            List<SVGRenderer> renderers = make(runner, scene, () -> {
                List<SVGRenderer> made = new ArrayList<>();
                Vector2f center = Views.current().camera2D().getViewCenter(new Vector2f());
                for (int i = 0; i < 2; ++i) {
                    SVGRenderer svg = new SVGRenderer(TINT);
                    svg.setX(center.x + i * 100);
                    svg.setY(center.y);
                    svg.setReferenceDirection(EDirection.None);
                    svg.setDrawMode(ESVGDrawMode.TEXTURE);
                    made.add(svg);
                }
                return made;
            });
            untilMade(runner, scene, renderers);
            SVGTextureCache textures;
            Camera2D camera;
            float zoom;
            long made;
            try (Views.Scope ignored = Views.enter(scene)) {
                textures = textures();
                made = textures.totalRasterized();
                camera = Views.current().camera2D();
                zoom = camera.getZoomLevel().x;
                camera.setZoomLevel(zoom * 1000f);
                assertEquals(zoom * 1000f, camera.getZoomLevel().x, 1f);
            }
            try {
                for (int round = 0; round < 4; ++round) {
                    try (Views.Scope ignored = Views.enter(scene)) {
                        new Capture(runner).draw(() -> renderers.forEach(SVGRenderer::display));
                        assertEquals(0, textures.pendingRequests(), "asked at round " + round);
                        assertEquals(0, renderers.get(0).getTextureWidth());
                    }
                    runner.engine().loadUntilDone();
                    runner.frames(1);
                }
                assertEquals(made, textures.totalRasterized());
            } finally {
                try (Views.Scope ignored = Views.enter(scene)) {
                    camera.setZoomLevel(zoom);
                }
            }
            untilMade(runner, scene, renderers);
            unload(runner, scene, renderers);
        });
    }

    // One renderer at the center of the view, drawn in texture; the camera is zoomed by the test, set back after it
    private static void zoomed(SceneRunner runner, String file, Consumer<SVGRenderer> setUp, ZoomedTest test) {
        inScene(runner, scene -> {
            Camera2D camera;
            float zoom;
            SVGRenderer svg;
            try (Views.Scope ignored = Views.enter(scene)) {
                camera = Views.current().camera2D();
                zoom = camera.getZoomLevel().x;
                Vector2f center = camera.getViewCenter(new Vector2f());
                svg = new SVGRenderer(file);
                svg.setX(center.x);
                svg.setY(center.y);
                svg.setReferenceDirection(EDirection.None);
                svg.setDrawMode(ESVGDrawMode.TEXTURE);
                setUp.accept(svg);
            }
            List<SVGRenderer> renderers = List.of(svg);
            try {
                make(runner, scene, () -> renderers);
                test.run(scene, svg, times -> {
                    try (Views.Scope ignored = Views.enter(scene)) {
                        camera.setZoomLevel(zoom * times);
                    }
                });
            } finally {
                try (Views.Scope ignored = Views.enter(scene)) {
                    camera.setZoomLevel(zoom);
                }
            }
            unload(runner, scene, renderers);
        });
    }

    private interface ZoomedTest {
        void run(Scene scene, SVGRenderer svg, FloatConsumer zoom);
    }

    private interface FloatConsumer {
        void accept(float times);
    }

    private static void draw(SceneRunner runner, Scene scene, SVGRenderer svg) {
        try (Views.Scope ignored = Views.enter(scene)) {
            new Capture(runner).draw(svg::display);
        }
    }

    // 40 units at 112 pixels a unit, seen whole or nearly: over 4096 pixels, in vector, its image let go and not
    // counted as waiting; at 3500 pixels an image is asked again
    @Test
    void aFileOverTheLargestImageIsDrawnInVector(SceneRunner runner) {
        zoomed(runner, TINT, svg -> {}, (scene, svg, zoom) -> {
            untilMade(runner, scene, List.of(svg));
            SVGTextureCache textures = textures();
            zoom.accept(112f);
            draw(runner, scene, svg);
            assertEquals(0, svg.getTextureWidth());
            assertEquals(0, textures.pendingRequests());
            assertEquals(0, textures.sharedCount(), "the image of the smaller size let go");
            runner.frames(1);
            assertEquals(0, textures.lastFrameFallbacks(), "not waiting for an image");

            zoom.accept(87.5f);
            draw(runner, scene, svg);
            assertEquals(1, textures.pendingRequests(), "asked under the bound");
            // Its image let go before the rendering that would make it
            zoom.accept(1f);
            draw(runner, scene, svg);
            untilMade(runner, scene, List.of(svg));
        });
    }

    @Test
    void aFixedSizeKeepsItsImageZoomedDeep(SceneRunner runner) {
        zoomed(runner, TINT, svg -> svg.setTextureSize(20, 20), (scene, svg, zoom) -> {
            zoom.accept(1000f);
            untilMade(runner, scene, List.of(svg));
            assertEquals(20, svg.getTextureWidth());
        });
    }

    // The image of a key is the same whatever the size on screen of the renderer that asked it first: the box of a
    // geometry depends on its level (the outline of a stroke), the image is aimed with the one it is made from
    @Test
    void anImageDoesNotDependOnTheSizeOfItsFirstDraw(SceneRunner runner) {
        for (boolean handle : new boolean[]{false, true}) {
            String what = handle ? "the values of the handles" : "the file";
            SVGTextureImage small = sharedImageAskedAt(runner, 0.25f, handle);
            SVGTextureImage large = sharedImageAskedAt(runner, 4f, handle);
            assertEquals(small.madeLevel(), large.madeLevel(), what);
            assertArrayEquals(small.madeBox(), large.madeBox(), what);
        }
    }

    // The shared image of kitRobot at a fixed size, made for a renderer drawn at this zoom only (then dropped)
    private static SVGTextureImage sharedImageAskedAt(SceneRunner runner, float times, boolean handle) {
        AtomicReference<SVGTextureImage> made = new AtomicReference<>();
        zoomed(runner, ROBOT, svg -> {
            svg.setTextureSize(48, 48).setDrawMode(ESVGDrawMode.VECTOR);
            if (handle)
                svg.element("leftEye").setVisible(false);
        }, (scene, svg, zoom) -> {
            zoom.accept(times);
            // The level of the zoom built and drawn: the geometry the image is asked from
            draw(runner, scene, svg);
            runner.engine().loadUntilDone();
            draw(runner, scene, svg);
            assertEquals(svg.getDetailLevel(), svg.getDrawnDetailLevel());
            mode(List.of(svg), ESVGDrawMode.TEXTURE);
            untilMade(runner, scene, List.of(svg));
            try (Views.Scope ignored = Views.enter(scene)) {
                List<SVGTextureImage> images = textures().images();
                assertEquals(1, images.size());
                assertFalse(images.get(0).isOwn());
                made.set(images.get(0));
            }
        });
        return made.get();
    }

    // Far wider than the view: still its nine parts, from the image of the document; prepare asks its whole level
    @Test
    void aNineSliceKeepsItsImageLargerThanTheView(SceneRunner runner) {
        zoomed(runner, SLICE, svg -> svg.setSize(20_000, 48).setNineSlice(8, 8, 8, 8), (scene, svg, zoom) -> {
            draw(runner, scene, svg);
            assertEquals(svg.getDetailLevel(), svg.getDrawnDetailLevel(), "prepared before its first draw");
            untilMade(runner, scene, List.of(svg));
            assertTrue(svg.getTextureWidth() < 64, "" + svg.getTextureWidth());
        });
    }

    // A handle changed while the file is too large on screen: no image asked, drawn in texture once back
    @Test
    void aHandleChangedZoomedDeepAsksNoImage(SceneRunner runner) {
        zoomed(runner, ROBOT, svg -> {}, (scene, svg, zoom) -> {
            untilMade(runner, scene, List.of(svg));
            zoom.accept(1000f);
            draw(runner, scene, svg);
            try (Views.Scope ignored = Views.enter(scene)) {
                svg.element("arm").setRotation(0.5f);
                assertEquals(0, textures().pendingRequests());
                assertEquals(0, textures().ownCount());
            }
            zoom.accept(1f);
            untilMade(runner, scene, List.of(svg));
        });
    }

    // The quads of the images of one page: one draw call; every batch mode draws as the quads drawn alone
    @Test
    void theQuadsOfAPageAreOneCall(SceneRunner runner) {
        inScene(runner, scene -> {
            List<SVGRenderer> renderers = make(runner, scene, () -> {
                List<SVGRenderer> made = new ArrayList<>();
                for (int i = 0; i < 30; ++i) {
                    SVGRenderer svg = new SVGRenderer(i % 3 == 0 ? TINT : i % 3 == 1 ? LINE : LAYERS);
                    svg.setSize(30, 30);
                    svg.setX(20 + (i % 10) * 40);
                    svg.setY(20 + (i / 10) * 40);
                    svg.setDrawMode(ESVGDrawMode.TEXTURE);
                    made.add(svg);
                }
                return made;
            });
            untilMade(runner, scene, renderers);
            try (Views.Scope ignored = Views.enter(scene)) {
                Capture capture = new Capture(runner);
                Runnable drawing = () -> renderers.forEach(SVGRenderer::display);
                capture.assertEveryModeDrawsTheSame(drawing);
                Views.engine().setBatch2DMode(EBatch2DMode.ORPHAN);
                capture.draw(drawing);
                DrawBatch2D batch = scene.batch2D();
                assertEquals(30, batch.lastFrameDraws());
                assertEquals(1, batch.lastFrameDrawCalls(), "three files, one page");
                assertEquals(1, textures().pageCount());

                // A batched draw in texture mode allocates nothing
                int size = renderers.size();
                Allocations.assertNoAllocationPerOperation(count -> {
                    for (int i = 0; i < count; ++i)
                        renderers.get(i % size).display();
                }, () -> {
                    BatchAccess.drawBatch().endView(batch);
                    assertTrue(batch.lastFrameDraws() > 0);
                }, BatchPictures.DRAW_OPERATIONS);
            }
            unload(runner, scene, renderers);
        });
    }
}
