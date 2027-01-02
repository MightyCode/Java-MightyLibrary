package io.github.mightycode.mightylibdemo.scenes.greenhouse;

import io.github.mightycode.mightylib.graphics.gui.Button;
import io.github.mightycode.mightylib.graphics.gui.ButtonStyle;
import io.github.mightycode.mightylib.graphics.gui.ColorDrawable;
import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.screen.AchievementsScreen;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.color.ColorList;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.scenes.MenuSounds;
import org.joml.Vector2f;

/** The look the scene and its panels share: the scene makes it and unloads it after them. */
public final class GreenhouseLook {
    /** The sizes where the pixel art font of the engine is sharp. */
    public static final int SMALL = 16, LARGE = 32;

    static final Color4f PANEL = new Color4f(0.11f, 0.16f, 0.13f, 0.96f);
    public static final Color4f DIMMED = new Color4f(0.68f, 0.76f, 0.7f, 1f);

    private final ButtonStyle buttons = new ButtonStyle()
            .setBackground(new ColorDrawable(new Color4f(0.2f, 0.3f, 0.23f, 1f))
                    .setColor(EGUIState.HOVERED, new Color4f(0.32f, 0.52f, 0.36f, 1f))
                    .setColor(EGUIState.PRESSED, new Color4f(0.26f, 0.42f, 0.3f, 1f)))
            .setTextColor(EGUIState.NORMAL, ColorList.White());

    /** The style of the buttons, for the rows of a list; unloaded with the look. */
    public ButtonStyle rows() { return buttons; }

    public Button button(WindowContext context, String label, float x, float y, float width, float height) {
        Button button = new Button(context, buttons).setText(label).setPosition(x, y).setSize(width, height);
        button.text().setFont(EngineResources.PIXEL_FONT).setFontSize(SMALL);
        return button;
    }

    /** The list of the achievements, in the colors of the game. */
    public AchievementsScreen achievements() {
        AchievementsScreen screen = new AchievementsScreen().setFont(EngineResources.PIXEL_FONT).setFontSize(SMALL)
                .setStyle(buttons);
        screen.setVeil(PANEL);
        return MenuSounds.On(screen);
    }

    /** By its top left corner. */
    public static Text text(Camera2D camera, float x, float y, int size, Color4f color) {
        Text text = new Text();
        text.setReferenceCamera(camera);
        return text.setFont(EngineResources.PIXEL_FONT).setFontSize(size).setColor(color)
                .setReference(EDirection.LeftUp).setAlignment(ETextAlignment.Left).setPosition(new Vector2f(x, y));
    }

    /** "2:05" for 125 seconds. */
    public static String time(int seconds) { return seconds / 60 + (seconds % 60 < 10 ? ":0" : ":") + seconds % 60; }

    public void unload() { buttons.unload(); }
}
