package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.WindowConfig;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.main.WindowView;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.texture.Icon;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.ELogLevel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.lwjgl.glfw.GLFWNativeWin32;
import org.lwjgl.system.Platform;
import org.lwjgl.system.windows.User32;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The icon of the project is on each window from its opening, before the other resources are loaded and without a batch
// that holds it. On Windows, the icon is the one the system answers for the window
@MightySceneTest(config = SceneRunnerTest.Config.class)
class WindowIconGLTest {
    // WM_GETICON
    private static final int SMALL = 0, BIG = 1;

    // What a window has when it is opened: noted by the hook, before the first load for the main one
    private static final class Opened implements IPlugin {
        final List<Boolean> loadedIcons = new ArrayList<>();
        final List<Boolean> systemIcons = new ArrayList<>();

        @Override
        public String namespace() {
            return "windowicon";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.lifecycle().onWindowOpened(window -> {
                loadedIcons.add(isIconLoaded(window));
                systemIcons.add(Platform.get() == Platform.WINDOWS && systemIcon(window, SMALL) != 0 && systemIcon(window, BIG) != 0);
            });
        }

        private static boolean isIconLoaded(WindowContext window) {
            Resources resources = window.getContext().engine().resources();
            return resources.isExistingResource(Icon.class, "icon")
                    && resources.getResource(Icon.class, "icon").isLoaded();
        }
    }

    private static final class EmptyScene extends Scene {}

    private static final class EmptyView extends WindowView {}

    private static int systemIcon(WindowContext window, int which) {
        long handle = GLFWNativeWin32.glfwGetWin32Window(window.getWindow().getInfo().getWindowId());
        return User32.nSendMessage(0L, handle, User32.WM_GETICON, which, 0L);
    }

    private static void image(Path file, int size) throws IOException {
        Files.createDirectories(file.getParent());
        ImageIO.write(new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB), "png", file.toFile());
    }

    private static TestEngine engine(Path game, Opened opened, String... icons) {
        // The batch method: nothing asks for the icon but the engine
        EngineConfig config = new EngineConfig().setResourcesFolder(game.toString()).setIconName(icons)
                .setResourcesLoadingMethod(new Resources.BatchResourcesMethod("start")).addPlugin(opened);
        return MightyTest.withWindow(config);
    }

    private static void startBatch(Path game) throws IOException {
        Files.createDirectories(game.resolve("batchs"));
        Files.writeString(game.resolve("batchs/start.batch"), "{\"batchs\": []}");
    }

    @Test
    void eachWindowOpensWithTheIconOfTheProject(@TempDir Path game) throws IOException {
        startBatch(game);
        image(game.resolve("icon/icon16.png"), 16);
        image(game.resolve("icon/icon.png"), 32);
        Opened opened = new Opened();

        try (TestEngine engine = engine(game, opened, "icon16", "icon").start()) {
            assertEquals(List.of(true), opened.loadedIcons, "loaded before the main window opens");
            engine.scenes().start(EmptyScene::new).untilLoaded();
            engine.run(() -> engine.engine().contexts().getMainContext()
                    .openWindow(new WindowConfig("child").setSize(100, 100), new EmptyView()));
            assertEquals(2, opened.loadedIcons.size());
            if (Platform.get() == Platform.WINDOWS)
                assertEquals(List.of(true, true), opened.systemIcons, "the main window, then its child");
        }
    }

    @Test
    void aWindowTakesItsOwnIconAndGivesItBack(@TempDir Path game) throws IOException {
        startBatch(game);
        image(game.resolve("icon/icon.png"), 32);
        Opened opened = new Opened();

        try (TestEngine engine = engine(game, opened).start()) {
            assertEquals(List.of(false), opened.systemIcons.subList(0, 1), "no icon asked: the one of the system");
            Icon icon = engine.resources().getResource(Icon.class, "icon");
            engine.resources().reference(Icon.class, "icon", "test");
            engine.loadUntilDone();

            engine.run(() -> {
                WindowContext main = engine.engine().contexts().requireMainWindow();
                main.getWindow().setIcon(icon);
                int given = Platform.get() == Platform.WINDOWS ? systemIcon(main, BIG) : 0;
                main.getWindow().setIcon();
                if (Platform.get() == Platform.WINDOWS) {
                    assertNotEquals(0, given);
                    assertNotEquals(given, systemIcon(main, BIG), "the one of the system again");
                }
            });

            engine.scenes().start(EmptyScene::new).untilLoaded();
            engine.run(() -> engine.engine().contexts().getMainContext()
                    .openWindow(new WindowConfig("child").setSize(100, 100).setIcon(icon), new EmptyView()));
            assertEquals(List.of(false, Platform.get() == Platform.WINDOWS), opened.systemIcons,
                    "the child opens with its own icon, without one for the project");
        }
    }

    @Test
    void anUnknownIconIsReportedAndTheEngineStarts(@TempDir Path game) throws IOException {
        startBatch(game);
        TestEngine engine = engine(game, new Opened(), "nowhere");
        engine.expectProblem(ELogLevel.WARNING, "No icon nowhere .*");
        try (TestEngine started = engine.start()) {
            assertNotNull(started.engine().contexts().requireMainWindow());
        }
    }
}
