package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.gui.TextMenu;
import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.inputs.GamepadManager;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.options.Option;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.screen.ConfirmOptionsScreen;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

// An option to confirm is kept, undone or left to the delay on its screen, by the keyboard, the mouse or a gamepad alone
@MightySceneTest(config = ConfirmOptionsScreenGLTest.Config.class, sources = HeardSounds.SCREEN_SOUNDS)
class ConfirmOptionsScreenGLTest {
    private static final Option<Boolean> BRIGHT = Option.toggle("confirm_screen:bright", false).toConfirm();
    private static final float SPACING = 40;
    // The names of the sounds asked to the service
    private static final List<String> HEARD = new ArrayList<>();

    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return new EngineConfig()
                    .setResourcesFolder(Paths.get("target", "no-game-folder").toString())
                    .addPlugin(new IPlugin() {
                        @Override
                        public String namespace() { return "confirm_screen"; }

                        @Override
                        public void register(EngineRegistry registry) {
                            registry.options().register(BRIGHT);
                            HeardSounds.Wrap(registry, sound -> HEARD.add(sound.getDataName()));
                        }
                    });
        }
    }

    private static final class Stage extends Scene {
        @Override
        public void display() {
            setVirtualScene();
            clear();
            setAndDisplayRealScene();
        }
    }

    private final List<String> countdowns = new ArrayList<>();
    private EngineOptions options;
    private Scene scene;
    private ConfirmOptionsScreen screen;

    // The option changed, then the screen open over the scene
    private void open(SceneRunner runner) { open(runner, menu -> {}); }

    private void open(SceneRunner runner, Consumer<TextMenu> setup) {
        options = runner.engine().engine().options();
        if (scene == null) {
            runner.start(Stage::new).untilLoaded();
            scene = runner.scene();
            runner.mouse(10, 10).frames(2);
        }
        options.set(BRIGHT, true);
        screen = scene.screens().open(new ConfirmOptionsScreen().setCountdown(seconds -> {
            countdowns.add(Integer.toString(seconds));
            return seconds + " s";
        }).setMoveSound("move").setValidateSound("validate").setBackSound("back").setupMenu(menu -> {
            menu.setSpacing(SPACING).setRowSize(200, 30);
            setup.accept(menu);
        }));
        runner.frames(2);
        assertTrue(screen.isLaunched());
        assertEquals("Revert", screen.menu().selected().label());
        HEARD.clear();
    }

    private void assertClosed(boolean kept) {
        assertTrue(scene.screens().isEmpty());
        assertEquals(kept, options.get(BRIGHT));
        assertEquals(List.of(), options.unconfirmed());
    }

    @AfterEach
    void tearDown() {
        options.resetAll();
        options.confirm();
    }

    private static void key(SceneRunner runner, int key) { runner.key(key, 1).frames(2); }

    @Test
    void theKeyboardAlone(SceneRunner runner) {
        open(runner);
        key(runner, GLFW_KEY_ENTER);
        assertClosed(false);

        open(runner);
        key(runner, GLFW_KEY_ESCAPE);
        assertClosed(false);

        open(runner);
        key(runner, GLFW_KEY_UP);
        key(runner, GLFW_KEY_ENTER);
        assertClosed(true);
    }

    @Test
    void aGamepadAlone(SceneRunner runner) {
        GamepadManager gamepads = runner.engine().engine().contexts().getGamepadManager();
        Gamepad gamepad = gamepads.connectVirtual();
        try {
            open(runner);
            button(runner, gamepad, Gamepad.BUTTON_SOUTH);
            assertClosed(false);

            open(runner);
            button(runner, gamepad, Gamepad.BUTTON_EAST);
            assertClosed(false);

            open(runner);
            button(runner, gamepad, Gamepad.BUTTON_DPAD_UP);
            button(runner, gamepad, Gamepad.BUTTON_SOUTH);
            assertClosed(true);
        } finally {
            gamepads.disconnectVirtual(gamepad);
            runner.frames(1);
        }
    }

    private static void button(SceneRunner runner, Gamepad gamepad, int button) {
        gamepad.simulateButton(button, 1);
        runner.frames(2);
    }

    // The question and the countdown are a line each, with a line under them, then half a line above the menu
    @Test
    void theMouseAlone(SceneRunner runner) {
        open(runner);
        float height = scene.screenCamera2D().getViewHeight(), middle = scene.screenCamera2D().getViewWidth() * 0.5f;
        int keep = 0;
        // From the top: the first row met is the one that keeps
        for (float y = height * 0.4f; y < height && keep == 0; y += 5) {
            runner.mouse(middle, y).frames(2);
            if (screen.menu().selected().label().equals("Keep"))
                keep = Math.round(y);
        }
        assertTrue(keep > 0, "under the mouse");
        runner.click(GLFW_MOUSE_BUTTON_LEFT, middle, keep + 5).frames(2);
        assertClosed(true);
    }

    @Test
    void theSoundsOfTheScreen(SceneRunner runner) {
        open(runner);
        key(runner, GLFW_KEY_ESCAPE);
        assertEquals(List.of("back"), HEARD);

        open(runner);
        key(runner, GLFW_KEY_UP);
        key(runner, GLFW_KEY_DOWN);
        key(runner, GLFW_KEY_ENTER);
        assertEquals(List.of("move", "move", "validate"), HEARD);

        // The menu set up by the game wins
        open(runner, menu -> menu.setMoveSound(null));
        key(runner, GLFW_KEY_UP);
        key(runner, GLFW_KEY_ENTER);
        assertEquals(List.of("validate"), HEARD);
    }

    @Test
    void itClosesWithTheDelay(SceneRunner runner) {
        open(runner);
        runner.engine().advance(5).step();
        runner.frames(1);
        assertEquals(List.of("15", "10"), countdowns);
        assertTrue(screen.isOpen());
        runner.engine().advance(11).step();
        runner.frames(2);
        assertClosed(false);
    }

    @Test
    void itClosesWhenTheGameConfirms(SceneRunner runner) {
        open(runner);
        options.confirm();
        runner.frames(2);
        assertClosed(true);
    }
}
