package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.utils.Shaking2D;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.physics.tweenings.type.Vector2fTweening;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.animation.AnimationClip;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.animation.Animator;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

// The shake of an entity: only its sprites and animations move, over the updates of its world
@MightySceneTest(config = SpriteScriptGLTest.Config.class)
class ShakeComponentTest {
    private static final float TICK = 1f / 60f;
    private static final float EPSILON = 1e-4f;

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

    private static RectangleRenderer sprite() {
        return new RectangleRenderer(EngineResources.TEXTURE_2D);
    }

    private static void assertPlace(float x, float y, RectangleRenderer renderer) {
        assertEquals(x, renderer.position().x, EPSILON);
        assertEquals(y, renderer.position().y, EPSILON);
    }

    // Added before one sprite and after the other: both drawn with the offset of the same tick, the entity still
    @Test
    void everySpriteOfTheEntityShakesAndTheEntityDoesNot(SceneRunner runner) {
        inWorld(runner, world -> {
            RectangleRenderer first = sprite(), second = sprite();
            Entity entity = new Entity().setBox(10, 20, 1, 1);
            entity.add(new SpriteComponent(first));
            ShakeComponent shake = entity.add(new ShakeComponent(new Random(3)));
            entity.add(new SpriteComponent(second).setOffset(5, 0));
            world.add(entity);
            shake.shake(0.1f, 4, 2);

            Vector2f offset = new Vector2f();
            float left = 1;
            for (int tick = 1; tick <= 5; ++tick) {
                world.update(TICK);
                world.draw();
                shake.offset(offset);
                left = 1 - tick / 6f;
                assertTrue(offset.x != 0 && Math.abs(offset.x) <= 4 * left + EPSILON, "x at tick " + tick);
                assertTrue(offset.y != 0 && Math.abs(offset.y) <= 2 * left + EPSILON, "y at tick " + tick);
                assertPlace(10 + offset.x, 20 + offset.y, first);
                assertPlace(15 + offset.x, 20 + offset.y, second);
                assertEquals(10, entity.x());
                assertEquals(20, entity.y());
            }
            assertTrue(shake.isShaking());
            world.update(TICK * 1.5f);
            assertFalse(shake.isShaking());
            world.draw();
            assertPlace(10, 20, first);
            assertPlace(15, 20, second);
        });
    }

    // A constant shake of the game, its own random; ended by hand, then removed with its component
    @Test
    void aShakingOfTheGameIsPlayedAndStopped(SceneRunner runner) {
        inWorld(runner, world -> {
            RectangleRenderer renderer = sprite();
            Entity entity = new Entity().setBox(0, 0, 1, 1);
            entity.add(new SpriteComponent(renderer));
            ShakeComponent shake = entity.add(new ShakeComponent());
            world.add(entity);
            shake.shake(constant(7));
            world.update(TICK);

            Shaking2D same = constant(7);
            same.update(TICK);
            assertEquals(same.value(new Vector2f()), shake.offset(new Vector2f()));
            // A world that does not move: the drawing neither
            Vector2f kept = shake.offset(new Vector2f());
            world.update(0f);
            assertEquals(kept, shake.offset(new Vector2f()));

            shake.stop();
            assertFalse(shake.isShaking());
            world.draw();
            assertPlace(0, 0, renderer);

            shake.shake(constant(7));
            world.update(TICK);
            assertTrue(entity.remove(shake));
            assertFalse(shake.isShaking());
            world.draw();
            assertPlace(0, 0, renderer);
        });
    }

    private static Shaking2D constant(long seed) {
        Vector2fTweening amplitude = new Vector2fTweening();
        amplitude.initTwoValue(10f, new Vector2f(3, 3), new Vector2f(3, 3));
        return new Shaking2D(amplitude, new Random(seed));
    }

    // What the rules of the game read stays at the place of the entity
    @Test
    void thePointsOfTheAnimationDoNotShake(SceneRunner runner) {
        AnimationSetData set = new AnimationSetData("shakeComponentTest", null).setContent(
                EngineResources.WHITE_TEXTURE, List.of(AnimationClip.builder("still").frame(0, 0, 4, 4, 1f)
                        .point("hand", 1, 2).build()));
        set.setPreloaded();
        runner.frames(1);
        try (Views.Scope ignored = Views.enter(runner.scene())) {
            Views.engine().resources().addPreLoadedResource(set);
        }
        runner.engine().loadUntilDone();

        inWorld(runner, world -> {
            Entity entity = new Entity().setBox(10, 20, 1, 1);
            AnimationComponent animation = entity.add(AnimationComponent.of(new Animator(set)));
            ShakeComponent shake = entity.add(new ShakeComponent());
            world.add(entity);
            world.update(TICK);
            world.draw();
            Vector2f still = new Vector2f(), shaken = new Vector2f();
            assertTrue(animation.point("hand", still));

            shake.shake(1f, 8, 8);
            world.update(TICK);
            world.draw();
            assertNotEquals(new Vector2f(), shake.offset(new Vector2f()));
            assertEquals(10 + shake.offset(new Vector2f()).x, animation.renderer().position().x, EPSILON);
            assertTrue(animation.point("hand", shaken));
            assertEquals(still.x, shaken.x, EPSILON);
            assertEquals(still.y, shaken.y, EPSILON);
        });
        try (Views.Scope ignored = Views.enter(runner.scene())) {
            Views.engine().resources().deleteResource(AnimationSetData.class, set.getDataName());
        }
    }

    @Test
    void aShakeWithoutTimeOrAmplitudeIsRefused() {
        ShakeComponent shake = new ShakeComponent(new Random(1));
        assertThrows(IllegalArgumentException.class, () -> shake.shake(0, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> shake.shake(Float.POSITIVE_INFINITY, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> shake.shake(1, Float.NaN, 1));
        assertFalse(shake.isShaking());
    }
}
