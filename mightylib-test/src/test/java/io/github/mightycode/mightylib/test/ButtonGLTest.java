package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.gui.Button;
import io.github.mightycode.mightylib.graphics.gui.ButtonStyle;
import io.github.mightycode.mightylib.graphics.gui.ColorDrawable;
import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.inputType.EInputType;
import io.github.mightycode.mightylib.inputs.inputType.InputSimple;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.junit.jupiter.api.Test;

import java.util.function.Supplier;

import static io.github.mightycode.mightylib.test.BatchPictures.inScene;
import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_1;

/**
 * A Button driven by the mouse: hovered in its rectangle, pressed while the click is held over it, activated at the
 * press, disabled never hovered; the text in the color of its state, decorated by it in the same rectangle; a style shared by
 * two buttons.
 */
@MightySceneTest(config = ButtonGLTest.Config.class)
class ButtonGLTest {
    private static final InputAction CLICK = InputAction.of("button:click");
    private static final Color4f RED = new Color4f(1f, 0f, 0f, 1f);
    private static final Color4f GREEN = new Color4f(0f, 1f, 0f, 1f);

    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return new SceneRunnerTest.Config().get().addPlugin(new IPlugin() {
                @Override
                public String namespace() {
                    return "button";
                }

                @Override
                public void register(EngineRegistry registry) {
                    registry.inputs().action(CLICK, new InputSimple(GLFW_MOUSE_BUTTON_1, EInputType.Mouse));
                }
            });
        }
    }

    // Buttons of the camera of the captures (pixels of the window): (100, 100) 120 x 40 and (300, 100)
    private static Button button(Scene scene, ButtonStyle style, float x) {
        Camera2D camera = Views.current().camera2D();
        Button button = new Button(scene.context(), style, camera);
        button.setPosition(x, 100f).setSize(120f, 40f).setText("Play");
        return button;
    }

    // One tick with the inputs given before, the buttons updated in it with the click
    private static void tick(SceneRunner runner, Scene scene, Button... buttons) {
        runner.frames(1);
        try (Views.Scope ignored = Views.enter(scene)) {
            for (Button button : buttons)
                button.update(scene.context().getInputManager(), CLICK);
        }
    }

    @Test
    void theMouseHoversPressesAndActivatesInTheRectangle(SceneRunner runner) {
        inScene(runner, scene -> {
            ButtonStyle style;
            Button button;
            try (Views.Scope ignored = Views.enter(scene)) {
                style = ButtonStyle.textOnly().setTextColor(EGUIState.HOVERED, GREEN)
                        .setTextColor(EGUIState.PRESSED, RED);
                button = button(scene, style, 100f);
            }
            try {
                runner.mouse(50f, 50f);
                tick(runner, scene, button);
                assertEquals(EGUIState.NORMAL, button.state());

                // A corner of the rectangle, beside the text
                runner.mouse(105f, 135f);
                tick(runner, scene, button);
                assertEquals(EGUIState.HOVERED, button.state());

                runner.mouseHold(GLFW_MOUSE_BUTTON_1);
                tick(runner, scene, button);
                assertEquals(EGUIState.PRESSED, button.state());
                assertTrue(button.isActivated(), "activated at the press");
                tick(runner, scene, button);
                assertEquals(EGUIState.PRESSED, button.state(), "held");
                assertFalse(button.isActivated(), "once");
                runner.mouseRelease(GLFW_MOUSE_BUTTON_1);
                tick(runner, scene, button);
                assertEquals(EGUIState.HOVERED, button.state());

                // The color of the text of the state, at the display
                try (Views.Scope ignored = Views.enter(scene)) {
                    runner.captureDrawing(button::display);
                    assertEquals(GREEN, button.text().getColor());
                }

                button.setEnabled(false);
                tick(runner, scene, button);
                assertEquals(EGUIState.DISABLED, button.state());
                runner.click(GLFW_MOUSE_BUTTON_1, 105f, 135f);
                tick(runner, scene, button);
                assertFalse(button.isActivated(), "disabled");
            } finally {
                try (Views.Scope ignored = Views.enter(scene)) {
                    button.unload();
                    style.unload();
                }
            }
        });
    }

    @Test
    void theLabelIsDecoratedByItsStateInTheSameRectangle(SceneRunner runner) {
        inScene(runner, scene -> {
            ButtonStyle style;
            Button button;
            try (Views.Scope ignored = Views.enter(scene)) {
                style = ButtonStyle.textOnly().setTextDecoration(EGUIState.HOVERED, ">>>>>>>> ", " <<<<<<<<")
                        .setTextAlign(ETextAlignment.Left);
                button = button(scene, style, 100f);
                button.text().setFontSize(20f);
            }
            try {
                runner.mouse(50f, 50f);
                tick(runner, scene, button);
                assertEquals("Play", shown(runner, scene, button));

                runner.mouse(105f, 120f);
                tick(runner, scene, button);
                assertEquals(">>>>>>>> Play <<<<<<<<", shown(runner, scene, button));
                assertEquals("Play", button.label());
                assertEquals(100f, button.text().leftUpPosition().x, 1e-3f, "against the left side");
                assertTrue(button.text().size().x > 120f, "a text wider than the button");
                runner.mouseHold(GLFW_MOUSE_BUTTON_1);
                tick(runner, scene, button);
                assertEquals(">>>>>>>> Play <<<<<<<<", shown(runner, scene, button), "held: as hovered");
                runner.mouseRelease(GLFW_MOUSE_BUTTON_1);

                // Another label: decorated at once
                button.setText("Quit");
                assertEquals(">>>>>>>> Quit <<<<<<<<", button.text().text());

                // Over the text but beside the rectangle: not hovered
                runner.mouse(225f, 120f);
                tick(runner, scene, button);
                assertEquals(EGUIState.NORMAL, button.state());
                assertEquals("Quit", shown(runner, scene, button));

                // A decoration added to the shared style: seen at the next display
                style.setTextDecoration(EGUIState.NORMAL, "- ", null);
                assertEquals("- Quit", shown(runner, scene, button));
                button.setText("");
                assertEquals("", shown(runner, scene, button), "no label, no decoration");
            } finally {
                try (Views.Scope ignored = Views.enter(scene)) {
                    button.unload();
                    style.unload();
                }
            }
        });
    }

    // The text of the button once displayed in its state
    private static String shown(SceneRunner runner, Scene scene, Button button) {
        try (Views.Scope ignored = Views.enter(scene)) {
            runner.captureDrawing(button::display);
            return button.text().text();
        }
    }

    @Test
    void aStyleIsSharedByItsButtons(SceneRunner runner) {
        inScene(runner, scene -> {
            ButtonStyle style;
            Button first, second;
            try (Views.Scope ignored = Views.enter(scene)) {
                style = new ButtonStyle().setBackground(new ColorDrawable(RED));
                first = button(scene, style, 100f);
                second = button(scene, style, 300f);
            }
            try {
                runner.mouse(50f, 50f);
                tick(runner, scene, first, second);
                try (Views.Scope ignored = Views.enter(scene)) {
                    CapturedDrawing drawn = runner.captureDrawing(0x000000, () -> {
                        first.display();
                        second.display();
                    });
                    assertEquals(0xFF0000, drawn.image().rgb(110, 105) & 0xFFFFFF, "the first background");
                    assertEquals(0xFF0000, drawn.image().rgb(310, 105) & 0xFFFFFF, "the second background");
                    assertSame(first.style(), second.style());

                    // A change of the style: seen by both at their next display
                    style.setTextColor(EGUIState.NORMAL, GREEN);
                    runner.captureDrawing(() -> {
                        first.display();
                        second.display();
                    });
                    assertEquals(GREEN, first.text().getColor());
                    assertEquals(GREEN, second.text().getColor());
                }
            } finally {
                try (Views.Scope ignored = Views.enter(scene)) {
                    first.unload();
                    second.unload();
                    style.unload();
                }
            }
        });
    }
}
