package io.github.mightycode.mightylib.scenes.screen;

import io.github.mightycode.mightylib.graphics.gui.Button;
import io.github.mightycode.mightylib.graphics.gui.ButtonStyle;
import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;

// Makes the texts and the buttons of a screen of the engine, with its color and its font. The screen unloads them
final class ScreenParts {
    // Of the opacity of the texts
    static final float DIMMED = 0.4f, FAINT = 0.15f, SOFT = 0.3f;

    private final Screen screen;
    private final Color4f textColor;
    // Null for the font of the interface of the engine
    private final String fontName;

    ScreenParts(Screen screen, Color4f textColor, String fontName) {
        this.screen = screen;
        this.textColor = textColor;
        this.fontName = fontName;
    }

    Color4f faded(float opacity) {
        Color4f color = textColor.copy();
        color.setA(color.getA() * opacity);
        return color;
    }

    ButtonStyle plainStyle() {
        return new ButtonStyle().setPadding(0, 0, 0, 0).setTextColor(EGUIState.NORMAL, textColor)
                .setTextColor(EGUIState.DISABLED, faded(DIMMED));
    }

    // The one selected between ">" and "<"
    ButtonStyle buttonStyle() {
        return plainStyle().setTextDecoration(EGUIState.HOVERED, "> ", " <");
    }

    Text text(EDirection reference, ETextAlignment alignment) {
        Text text = new Text();
        text.setReferenceCamera(screen.screenCamera2D());
        if (fontName != null)
            text.setFont(fontName);
        return text.setColor(textColor).setAlignment(alignment).setReference(reference);
    }

    Button button(String label, ButtonStyle style) {
        Button button = new Button(screen.context(), style).setText(label);
        if (fontName != null)
            button.text().setFont(fontName);
        return button;
    }

    // With what the style writes around the label while it is selected
    static float widthOf(Button button) {
        ButtonStyle style = button.style();
        return button.text().measureWidth(style.textPrefix(EGUIState.HOVERED) + button.label()
                + style.textSuffix(EGUIState.HOVERED)) + style.paddingLeft() + style.paddingRight();
    }
}
