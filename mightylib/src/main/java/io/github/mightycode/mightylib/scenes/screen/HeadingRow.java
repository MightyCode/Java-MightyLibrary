package io.github.mightycode.mightylib.scenes.screen;

import io.github.mightycode.mightylib.graphics.gui.ColorDrawable;
import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.gui.GUI;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;
import org.joml.Vector4f;

import java.util.List;

/** The text of a heading at the bottom of its row, over a thin line. */
final class HeadingRow implements IOptionRow {
    // Of the height of a line of text: what is above the text and what is below it, the line; and its opacity
    private static final float ABOVE = 0.5f, BELOW = 0.15f, THICKNESS = 0.05f, FAINT = 0.3f;

    // Never enabled: the group skips it, and scrolls it with the rows
    private final class Heading extends GUI {
        private float x, y, width, height;

        Heading() { setEnabled(false); }

        @Override
        public boolean GUIMouseSelected() { return false; }

        @Override
        public void bounds(Vector4f destination) { destination.set(x, y, x + width, y + height); }

        @Override
        public void display() {
            text.display();
            float thickness = Math.max(1, text.lineHeight() * THICKNESS);
            line.draw(referenceCamera(), x, y + height - thickness, width, thickness, EGUIState.NORMAL);
        }

        @Override
        public void unload() {
            text.unload();
            line.unload();
        }
    }

    private final Text text = new Text();
    private final ColorDrawable line;
    private final Heading element = new Heading();

    HeadingRow(String words, OptionWidgetLook look) {
        text.setReferenceCamera(Views.current().screenCamera2D());
        text.setColor(look.textColor()).setReference(EDirection.LeftUp);
        if (look.fontName() != null)
            text.setFont(look.fontName());
        if (look.fontSize() > 0)
            text.setFontSize(look.fontSize());
        text.setText(words);
        Color4f color = look.textColor().copy();
        color.setA(color.getA() * FAINT);
        line = new ColorDrawable(color);
    }

    @Override
    public List<GUI> elements() { return List.of(element); }

    @Override
    public float height(float width) {
        return text.setMaxWidth(width).size().y + text.lineHeight() * (ABOVE + BELOW);
    }

    @Override
    public void place(float x, float y, float width, float height) {
        element.x = x;
        element.y = y;
        element.width = width;
        element.height = height;
        text.setPosition(new Vector2f(x, y + text.lineHeight() * ABOVE));
    }
}
