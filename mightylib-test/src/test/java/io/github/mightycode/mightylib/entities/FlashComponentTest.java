package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.graphics.renderer._2D.Animation2DRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.CircleRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.animation.AnimationClip;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.animation.Animator;
import io.github.mightycode.mightylib.test.CapturedDrawing;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

// The flash of an entity: given to the renderers of its sprites and animations over the updates of its world
@MightySceneTest(config = SpriteScriptGLTest.Config.class)
class FlashComponentTest {
    private static final float TICK = 1f / 60f;
    private static final Color4f WHITE = new Color4f(1f, 1f, 1f, 1f);

    // A textured rectangle that notes the amount of its flash
    private static final class Noted extends RectangleRenderer {
        float amount;
        int given;

        Noted() {
            super(EngineResources.TEXTURE_2D);
        }

        @Override
        public void setFlash(Color4f color, float amount) {
            super.setFlash(color, amount);
            this.amount = amount;
            ++given;
        }

        @Override
        public void clearFlash() {
            super.clearFlash();
            amount = 0f;
            ++given;
        }
    }

    // The test in the view of the scene, with a world emptied after it
    private static void inWorld(SceneRunner runner, Consumer<EntityWorld> test) {
        runner.frames(1);
        try (Views.Scope ignored = Views.enter(runner.scene())) {
            EntityWorld world = new EntityWorld();
            try {
                test.accept(world);
            } finally {
                world.clear();
            }
        }
    }

    // Added before one sprite and after the other; a renderer that does not flash is drawn as before
    @Test
    void everySpriteOfTheEntityFlashes(SceneRunner runner) {
        inWorld(runner, world -> {
            Noted first = new Noted(), second = new Noted();
            Entity entity = new Entity().setBox(0, 0, 1, 1);
            entity.add(new SpriteComponent(first));
            FlashComponent flash = entity.add(new FlashComponent());
            entity.add(new SpriteComponent(second));
            entity.add(new SpriteComponent(new CircleRenderer()));
            world.add(entity);
            world.update(TICK);
            assertEquals(0, first.given, "nothing given while nothing flashes");

            flash.play(WHITE, 0.1f);
            assertEquals(1f, first.amount, "at once");
            assertEquals(1f, second.amount);
            for (int tick = 0; tick < 5; ++tick)
                world.update(TICK);
            assertTrue(flash.isActive());
            assertEquals(1f, second.amount);
            world.update(TICK);
            assertFalse(flash.isActive());
            assertEquals(0f, first.amount);
            assertEquals(0f, second.amount);

            // Its flash is over: the one the game gives itself stays
            first.setFlash(WHITE, 0.5f);
            world.update(TICK);
            assertEquals(0.5f, first.amount);
        });
    }

    @Test
    void itBlinksAndStopsAtOnce(SceneRunner runner) {
        inWorld(runner, world -> {
            Noted sprite = new Noted();
            Entity entity = new Entity().setBox(0, 0, 1, 1);
            entity.add(new SpriteComponent(sprite));
            FlashComponent flash = entity.add(new FlashComponent());
            world.add(entity);

            flash.blink(WHITE, 0.2f);
            world.update(0.05f);
            assertEquals(1f, sprite.amount);
            world.update(0.1f);
            assertEquals(0f, sprite.amount, "the normal half");
            assertTrue(flash.isActive());
            world.update(0.1f);
            assertEquals(1f, sprite.amount);
            flash.stop();
            assertEquals(0f, sprite.amount);

            flash.blink(WHITE, 0.2f, 0.3f);
            world.update(0.35f);
            assertFalse(flash.isActive());
            assertEquals(0f, sprite.amount);
        });
    }

    @Test
    void removedItLeavesTheSpritesUnchanged(SceneRunner runner) {
        inWorld(runner, world -> {
            Noted sprite = new Noted();
            Entity entity = new Entity().setBox(0, 0, 1, 1);
            entity.add(new SpriteComponent(sprite));
            FlashComponent flash = entity.add(new FlashComponent());
            world.add(entity);
            flash.blink(WHITE, 0.2f);
            assertEquals(1f, sprite.amount);
            assertTrue(entity.remove(flash));
            assertEquals(0f, sprite.amount);

            // No update would end it any more
            flash.play(WHITE, 0.1f);
            assertEquals(0f, sprite.amount);
            assertFalse(flash.isActive());
        });
    }

    // Out of the active area the entity is not updated: its flash waits with it
    @Test
    void outOfTheActiveAreaTheFlashIsStill(SceneRunner runner) {
        inWorld(runner, world -> {
            Noted sprite = new Noted();
            Entity entity = new Entity().setBox(100, 0, 1, 1);
            entity.add(new SpriteComponent(sprite));
            FlashComponent flash = entity.add(new FlashComponent());
            world.add(entity);
            world.setActiveArea(0, 0, 10, 10);
            flash.play(WHITE, 0.1f);
            world.update(1f);
            assertTrue(flash.isActive());
            assertEquals(1f, sprite.amount);

            world.clearActiveArea();
            world.update(1f);
            assertFalse(flash.isActive());
            assertEquals(0f, sprite.amount);
        });
    }

    // Seen in the picture: the renderer of an animation cannot be read
    @Test
    void theAnimationOfTheEntityFlashes(SceneRunner runner) {
        AnimationSetData white = new AnimationSetData("flashComponentTest", null).setContent(
                EngineResources.WHITE_TEXTURE, List.of(AnimationClip.builder("still").frame(0, 0, 1, 1, 1f).build()));
        white.setPreloaded();
        runner.frames(1);
        try (Views.Scope ignored = Views.enter(runner.scene())) {
            Views.engine().resources().addPreLoadedResource(white);
        }
        runner.engine().loadUntilDone();

        inWorld(runner, world -> {
            Animation2DRenderer renderer = new Animation2DRenderer(EngineResources.TEXTURE_2D);
            renderer.init(new Animator(white));
            renderer.setScale(new Vector3f(40, 40, 1));
            Entity entity = new Entity().setBox(100, 100, 1, 1);
            entity.add(new AnimationComponent(renderer));
            FlashComponent flash = entity.add(new FlashComponent());
            world.add(entity);

            assertEquals(0xFFFFFF, drawn(runner, world));
            flash.play(new Color4f(1f, 0f, 0f, 1f), 0.1f);
            assertEquals(0xFF0000, drawn(runner, world));
            world.update(0.1f);
            assertEquals(0xFFFFFF, drawn(runner, world));
        });
        try (Views.Scope ignored = Views.enter(runner.scene())) {
            Views.engine().resources().deleteResource(AnimationSetData.class, white.getDataName());
        }
    }

    // The only color drawn by the world
    private static int drawn(SceneRunner runner, EntityWorld world) {
        CapturedDrawing drawing = runner.captureDrawing(0x000000, world::draw);
        int color = 0;
        for (int y = 0; y < drawing.height(); ++y) {
            for (int x = 0; x < drawing.width(); ++x) {
                int rgb = drawing.image().rgb(x, y);
                if (rgb != 0) {
                    assertTrue(color == 0 || color == rgb, "one color");
                    color = rgb;
                }
            }
        }
        return color;
    }
}
