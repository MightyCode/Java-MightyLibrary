package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.graphics.renderer._2D.batch.EBatch2DMode;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.main.utils.IClock;
import io.github.mightycode.mightylib.main.utils.internal.MainUtilsAccess;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.EArcadeRole;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.animation.AnimationClip;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.scenes.camera.EPixelSnap;
import io.github.mightycode.mightylib.test.CapturedDrawing;
import io.github.mightycode.mightylib.test.CapturedImage;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import io.github.mightycode.mightylib.utils.ELogLevel;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static io.github.mightycode.mightylib.entities.TilesDeclarationTest.call;
import static io.github.mightycode.mightylib.entities.TilesDeclarationTest.scripted;
import static org.junit.jupiter.api.Assertions.*;

/*
 * The tiles of an entity drawn (the resources of TilesDeclarationTest: tiles of 16 x 16, 16 pixels per unit, red = the
 * tile, green = the row in the tile, blue = its column): a shaft that goes down by less than a pixel at each tick,
 * drawn at every pixel of its way and cut at a limit that does not move, between two ticks and while it shakes; the
 * texture its batch does not send; its flash; its set reloaded or refused; nothing left of it.
 */
@MightySceneTest(config = TilesComponentGLTest.Config.class)
class TilesComponentGLTest {
    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return TilesDeclarationTest.config(new Resources.BatchResourcesMethod("start"));
        }
    }

    // Moved by the test, and placed between two of its ticks
    private static final class HandClock implements IClock {
        private float delta, since;
        private double now;

        void tick(float seconds) {
            delta = seconds;
            now += seconds;
            since = 0;
        }

        @Override public float delta() { return delta; }
        @Override public double now() { return now; }
        @Override public float scale() { return 1; }
        @Override public boolean isPaused() { return false; }
        @Override public boolean isFrozen() { return false; }
        @Override public float sinceAdvance() { return since; }
    }

    private static final int PPU = 16;
    // The shaft: 2 units wide, 3 high
    private static final int WIDTH = 32, HEIGHT = 48;

    // With these batches loaded, in the view of the scene, its camera rounding its view, a world emptied after the test
    private static void inWorld(SceneRunner runner, List<String> batches, Consumer<EntityWorld> test) {
        runner.frames(1);
        Resources resources = runner.engine().resources();
        try (Views.Scope ignored = Views.enter(runner.scene())) {
            for (String batch : batches)
                resources.loadBatch(batch);
        }
        runner.engine().loadUntilDone();
        runner.frames(3);
        try (Views.Scope ignored = Views.enter(runner.scene())) {
            EntityWorld world = new EntityWorld();
            EPixelSnap before = runner.scene().camera2D().getPixelSnap();
            runner.scene().camera2D().setPixelSnap(EPixelSnap.ON);
            try {
                test.accept(world);
            } finally {
                runner.scene().camera2D().setPixelSnap(before);
                world.clear();
                Views.engine().setBatch2DMode(EBatch2DMode.ORPHAN);
                for (String batch : batches)
                    resources.unloadBatch(batch);
            }
        }
        runner.engine().loadUntilDone();
    }

    private static Entity shaft(EntityWorld world, float x, float y) {
        Entity shaft = scripted(world, "tiles/shaft", x, y, WIDTH / (float) PPU, HEIGHT / (float) PPU);
        assertFalse(shaft.component(ScriptComponent.class).isDisabled(),
                shaft.component(ScriptComponent.class).failure());
        return shaft;
    }

    // The shaft drawn with its top left corner at this pixel, nothing from the row cut on
    private static void assertShaft(CapturedImage picture, int left, int top, int cut, String what) {
        for (int y = top - 3; y < top + HEIGHT + 3; ++y) {
            for (int x = left - 3; x < left + WIDTH + 3; ++x) {
                int inX = x - left, inY = y - top;
                boolean inside = inX >= 0 && inX < WIDTH && inY >= 0 && inY < HEIGHT && y < cut;
                int expected = !inside ? CapturedDrawing.DEFAULT_BACKGROUND
                        : 40 + (inX < 16 ? 1 : 3) * 25 << 16 | inY % 16 * 15 << 8 | inX % 16 * 15;
                int actual = picture.rgb(x, y);
                for (int shift = 0; shift <= 16; shift += 8) {
                    if (Math.abs((expected >> shift & 0xFF) - (actual >> shift & 0xFF)) > 2)
                        fail(what + ", pixel " + inX + ", " + inY + ": " + Integer.toHexString(actual)
                                + " instead of " + Integer.toHexString(expected));
                }
            }
        }
    }

    @Test
    void goingDownByLessThanAPixelItIsDrawnAtEveryPixelAndCutAtTheSamePlace(SceneRunner runner) {
        inWorld(runner, List.of("script"), world -> {
            GameTime time = Views.engine().time();
            float fixed = time.fixedDeltaTime();
            HandClock clock = new HandClock();
            world.setClock(clock);
            ArcadeWorld2D physics = new ArcadeWorld2D().setPixelsPerUnit(PPU).setClock(clock);
            Entity shaft = new Entity("shaft").setBox(3, 2, WIDTH / (float) PPU, HEIGHT / (float) PPU);
            ArcadeBodyComponent body = shaft.add(new ArcadeBodyComponent(physics, EArcadeRole.KINEMATIC));
            shaft.add(new ScriptComponent("tiles/shaft"));
            ShakeComponent shake = shaft.add(new ShakeComponent(new Random(4)));
            world.add(shaft);
            TilesComponent tiles = shaft.component(TilesComponent.class);
            // Cut at the pixel 70: in the middle of its last tile at first
            int cut = 70;
            call(shaft, "cutBelow", 0, cut / (float) PPU);
            // Two fifths of a pixel at each tick
            body.body().setVelocity(0, 0.4f / PPU / fixed);

            List<Integer> places = new ArrayList<>();
            Vector2f drawn = new Vector2f();
            try {
                for (int tick = 0; tick < 60; ++tick) {
                    if (tick == 30)
                        shake.shake(1f, 3f / PPU, 5f / PPU);
                    clock.tick(fixed);
                    physics.step();
                    world.update();
                    for (int part = 0; part < 3; ++part) {
                        clock.since = fixed * part / 3;
                        MainUtilsAccess.time().beginFrame(time, true);
                        shaft.drawPosition(drawn);
                        Vector2f place = new Vector2f(drawn).add(shaft.shakeX(), shaft.shakeY());
                        int left = (int) Math.floor(place.x * PPU + 0.5f), top = (int) Math.floor(place.y * PPU + 0.5f);
                        Views.engine().setBatch2DMode(tick % 2 == 0 ? EBatch2DMode.OFF : EBatch2DMode.ORPHAN);
                        CapturedImage picture = runner.captureDrawing(world::draw).image();
                        assertShaft(picture, left, top, cut, "tick " + tick + "." + part);
                        if (tick < 30 && !places.contains(top))
                            places.add(top);
                    }
                }
            } finally {
                MainUtilsAccess.time().endFrame(time);
            }
            assertEquals(List.of(32, 33, 34, 35, 36, 37, 38, 39, 40, 41, 42, 43, 44), places, "every pixel, in order");
            assertSame(tiles, shaft.component(TilesComponent.class));
        });
    }

    @Test
    void theCutIsRoundedAsTheTilesAre(SceneRunner runner) {
        inWorld(runner, List.of("script"), world -> {
            Entity shaft = shaft(world, 2, 2);
            call(shaft, "cutBelow", 0, 60.4f / PPU);
            assertShaft(runner.captureDrawing(world::draw).image(), 32, 32, 60, "rounded");
            call(shaft, "cutAll", 0, 40f / PPU, 40f / PPU, 50f / PPU, 50f / PPU);
            assertEquals(100, runner.captureDrawing(world::draw).drawnPixels(), "on every side");
            call(shaft, "whole", 0);
            assertShaft(runner.captureDrawing(world::draw).image(), 32, 32, 1000, "no longer cut");
            call(shaft, "show", 0, false);
            assertEquals(0, runner.captureDrawing(world::draw).drawnPixels(), "hidden");
            call(shaft, "show", 0, true);
            call(shaft, "resize", 0, 1, 1, 0.5f, 0);
            CapturedDrawing small = runner.captureDrawing(world::draw);
            assertEquals(16 * 16, small.drawnPixels());
            assertNotEquals(CapturedDrawing.DEFAULT_BACKGROUND, small.image().rgb(32 + 8, 32));
        });
    }

    // The texture is listed with "gpu": false: sent and drawn once a batch, or a map, holds the script
    @Test
    void itsTextureIsOnTheCardWithItsScript(SceneRunner runner) {
        inWorld(runner, List.of("sheet", "script"), world -> {
            shaft(world, 2, 2);
            assertShaft(runner.captureDrawing(world::draw).image(), 32, 32, 1000, "held by a batch");
        });
        inWorld(runner, List.of("sheet", "room"), world -> {
            world.spawnMap(world.instance(Views.engine().resources().getResource(TileMap.class, "kitRoom")), 0, 0);
            assertEquals(1, world.entities().size());
            assertShaft(runner.captureDrawing(world::draw).image(), 32, 32, 1000, "held by a map");
        });
    }

    @Test
    void theFlashOfItsEntity(SceneRunner runner) {
        inWorld(runner, List.of("script"), world -> {
            Entity shaft = shaft(world, 2, 2);
            call(shaft, "whiten", 0);
            CapturedImage picture = runner.captureDrawing(world::draw).image();
            assertEquals(0xFFFFFF, picture.rgb(33, 33) & 0xFFFFFF);
            world.update(2);
            assertShaft(runner.captureDrawing(world::draw).image(), 32, 32, 1000, "the flash is over");
        });
    }

    // A set made by the code: its content changed is the reload of its file
    @Test
    void aSetReloadedGivesItsNewTilesAndARefusedOneIsSaidOnce(SceneRunner runner) {
        inWorld(runner, List.of("script"), world -> {
            AnimationSetData set = new AnimationSetData("tilesMadeByTheTest", null)
                    .setContent("kitTilesSheet", List.of(tile(1), tile(3)));
            set.setPreloaded();
            Resources resources = Views.engine().resources();
            resources.addPreLoadedResource(set);
            try {
                Entity shaft = new Entity("shaft").setBox(2, 2, 2, 3);
                shaft.add(TilesComponent.of(set, 2, 0, 1));
                world.add(shaft);
                if (!set.isLoaded()) {
                    assertEquals(0, runner.captureDrawing(world::draw).drawnPixels(), "nothing while it loads");
                    runner.engine().loadUntilDone();
                }
                assertShaft(runner.captureDrawing(world::draw).image(), 32, 32, 1000, "loaded");

                set.setContent("kitTilesSheet", List.of(tile(0), tile(3)));
                assertEquals(40, runner.captureDrawing(world::draw).image().rgb(33, 33) >> 16 & 0xFF, 2, "tile 0 now");

                runner.engine().expectProblem(ELogLevel.ERROR, "its tiles are not drawn: no tile 1 in the set");
                set.setContent("kitTilesSheet", List.of(tile(0)));
                assertEquals(0, runner.captureDrawing(world::draw).drawnPixels());
                assertEquals(0, runner.captureDrawing(world::draw).drawnPixels(), "said once");
                assertTrue(shaft.isInWorld());

                set.setContent("kitTilesSheet", List.of(tile(1), tile(3)));
                assertShaft(runner.captureDrawing(world::draw).image(), 32, 32, 1000, "right again");
            } finally {
                world.clear();
                resources.deleteResource(set);
            }
        });
    }

    private static AnimationClip tile(int id) {
        return AnimationClip.builder("tile" + id).frame(id % 4 * 16, id / 4 * 16, 16, 16, 1).build();
    }

    @Test
    void nothingIsLeftOfItsRenderer(SceneRunner runner) {
        inWorld(runner, List.of("script"), world -> {
            Map<String, Integer> before = runner.leakSnapshot();
            for (int i = 0; i < 3; ++i)
                shaft(world, i, 2);
            runner.captureDrawing(world::draw);
            world.clear();
            runner.assertNoLeak(before);
        });
    }

    // Its component is made, but never added to the entity: another one of the script is refused
    @Test
    void nothingIsLeftOfItsRendererWhenAnotherComponentIsRefused(SceneRunner runner) {
        inWorld(runner, List.of("script"), world -> {
            Map<String, Integer> before = runner.leakSnapshot();
            runner.engine().expectProblem(ELogLevel.ERROR, "noSuchClip");
            Entity entity = scripted(world, "tiles/refused", 2, 2, 2, 3);
            assertTrue(entity.component(ScriptComponent.class).isDisabled());
            assertNull(entity.component(TilesComponent.class));
            world.clear();
            runner.assertNoLeak(before);
        });
    }
}
