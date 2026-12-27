package io.github.mightycode.mightylibdemo.scenes.greenhouse;

import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.graphics.gui.GUIGroup;
import io.github.mightycode.mightylib.graphics.gui.ScrollArea;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.test.Allocations;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import io.github.mightycode.mightylibdemo.main.DemoTestConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.util.Locale;
import java.util.Random;
import java.util.function.IntConsumer;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL11.glDisable;
import static org.lwjgl.opengl.GL11.glEnable;
import static org.lwjgl.opengl.GL30.GL_RASTERIZER_DISCARD;

// What six hundred elements in a group cost: nothing allocated nor drawn for those out of view, and times to read
@MightySceneTest(config = DemoTestConfig.class)
class BedGridCostGLTest {
    // Longer than the repeat of a direction held
    private static final float STEP = 0.5f;
    private static final int SHOWN = BedGrid.HEIGHT / EBedSize.SMALL.side() * EBedSize.SMALL.columns();

    private interface Body {
        void run(Scene scene);
    }

    // The scene holds the batch of the image: other groups are made in it
    private static void inScene(SceneRunner runner, Body body) {
        runner.start("Greenhouse2D").untilLoaded();
        runner.mouse(1279, 719).frames(2);
        Scene scene = runner.scene();
        try (Views.Scope ignored = Views.enter(scene)) {
            body.run(scene);
        }
    }

    private static GreenhouseLevel level() {
        GreenhouseLevel level = new GreenhouseLevel(new Random(3));
        level.start(300);
        for (int bed = 0; bed < 10; ++bed)
            level.act(bed * 7);
        return level;
    }

    private static void hold(SceneRunner runner, int key, Runnable measured) {
        runner.keyHold(key).ticks(1);
        try {
            measured.run();
        } finally {
            runner.keyRelease(key).ticks(2);
        }
    }

    @Test
    void theGridAllocatesNothing(SceneRunner runner) {
        inScene(runner, scene -> {
            GUIGroup group = new GUIGroup(scene.context());
            BedGrid grid = new BedGrid(group, level(), scene.screenCamera2D(), scene.context().getMouseManager(), bed -> {
            });
            try {
                grid.setSize(EBedSize.SMALL);
                grid.select(0);
                Allocations.assertNoAllocationPerOperation(count -> update(group, count, 0.014f), 1000);

                hold(runner, GLFW_KEY_DOWN, () -> {
                    int before = grid.selectedBed();
                    update(group, 1, STEP);
                    assertNotEquals(before, grid.selectedBed());
                    // Round the ends: the area scrolls
                    Allocations.assertNoAllocationPerOperation(count -> update(group, count, STEP), 500);
                });

                grid.takeDrawnBeds();
                group.display();
                assertEquals(SHOWN, grid.takeDrawnBeds(), "the lines shown only");
                // The pixels cost nothing to a machine without a card. Without the hint: the engine notes each text
                // drawn until the next frame, and none begins here
                glEnable(GL_RASTERIZER_DISCARD);
                try {
                    IntConsumer draw = count -> {
                        for (int i = 0; i < count; ++i) {
                            group.display();
                            grid.displaySelection(false);
                        }
                    };
                    // Sent as at the end of a frame, out of the measure. Few at a time: the buffers of the window keep
                    // the size of the largest sending, and all of it is allocated again at each one. Hundreds of
                    // frames in one made the tests that come after ten times slower without a card
                    Runnable send = scene.batch2D()::flush;
                    for (int i = 0; i < 200; ++i) {
                        draw.accept(1);
                        send.run();
                    }
                    Allocations.assertNoAllocationPerOperation(draw, send, 1);
                } finally {
                    glDisable(GL_RASTERIZER_DISCARD);
                }
            } finally {
                group.unload();
                grid.unload();
            }
        });
    }

    private static void update(GUIGroup group, int count, float seconds) {
        for (int i = 0; i < count; ++i)
            group.update(seconds);
    }

    // Never a threshold: a machine is not another one. mvn test -Dmightylib.bench=true to read them
    @Test
    @EnabledIfSystemProperty(named = "mightylib.bench", matches = "true")
    void theTimesAreWritten(SceneRunner runner) {
        inScene(runner, scene -> {
            for (int beds : new int[]{150, 600, 2400})
                System.out.println(times(runner, scene, beds));
        });
    }

    private static String times(SceneRunner runner, Scene scene, int beds) {
        Camera2D camera = scene.screenCamera2D();
        GreenhouseLevel level = level();
        BedDrawings drawings = new BedDrawings(camera);
        GUIGroup group = new GUIGroup(scene.context());
        try {
            ScrollArea area = group.scrollArea().setBounds(BedGrid.X, BedGrid.Y, EBedSize.LINE, BedGrid.HEIGHT);
            int side = EBedSize.SMALL.side(), columns = EBedSize.SMALL.columns();
            double added = milliseconds(1, () -> {
                for (int bed = 0; bed < beds; ++bed) {
                    BedElement element = new BedElement(bed % GreenhouseLevel.BEDS, level, drawings,
                            scene.context().getMouseManager(), BedGrid.X + bed % columns * side, side, number -> {
                    });
                    area.add(element, bed / columns * side, side, element::placeAt);
                }
            });
            group.select(group.elements().get(0));
            Runnable tick = () -> group.update(0.014f);
            milliseconds(2000, tick);
            double idle = milliseconds(1000, tick);
            double[] step = {0};
            hold(runner, GLFW_KEY_DOWN, () -> {
                Runnable move = () -> group.update(STEP);
                milliseconds(1000, move);
                step[0] = milliseconds(1000, move);
            });
            milliseconds(100, group::display);
            double drawn = milliseconds(100, group::display);
            return String.format(Locale.ROOT, "%d elements in an area: %.2f ms to add them, %.3f ms by tick, %.3f ms by "
                    + "step of a direction held, %.3f ms to draw %d of them", beds, added, idle, step[0], drawn,
                    drawings.takeDrawn() / 200);
        } finally {
            group.unload();
            drawings.unload();
        }
    }

    private static double milliseconds(int count, Runnable operation) {
        long start = System.nanoTime();
        for (int i = 0; i < count; ++i)
            operation.run();
        return (System.nanoTime() - start) / 1e6 / count;
    }
}
