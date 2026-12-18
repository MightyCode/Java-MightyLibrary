package io.github.mightycode.mightylib.graphics.gui;

import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;

import java.util.Objects;

/**
 * A rectangular button: the background of its style, an optional icon and a text, drawn in the state computed by
 * update (EGUIState). Hovered while the mouse is in its rectangle (top left corner and size, in units of its camera:
 * virtual pixels of the screen by default). Its style is shared, never copied (ButtonStyle); its text is its own
 * (font, size: text()).
 */
public final class Button extends GUI {
    private final WindowContext context;
    private ButtonStyle style;
    private final Text text;
    private final Color4f textColor = new Color4f(0f, 0f, 0f, 1f);

    private float x, y, width, height;
    // The center of the text set last, to move the text only when it changes
    private final Vector2f textCenter = new Vector2f(Float.NaN, Float.NaN);
    private final Vector2f layout = new Vector2f();

    /** A button drawn with the screen camera of the current view. */
    public Button(WindowContext context, ButtonStyle style) {
        super();
        this.context = Objects.requireNonNull(context, "context");
        this.text = new Text();
        init(style);
    }

    /** A button drawn with this camera: its rectangle in its units. */
    public Button(WindowContext context, ButtonStyle style, Camera2D camera) {
        super(camera);
        this.context = Objects.requireNonNull(context, "context");
        this.text = new Text();
        init(style);
    }

    private void init(ButtonStyle style) {
        this.style = Objects.requireNonNull(style, "style");
        text.setReferenceCamera(referenceCamera());
        text.setAlignment(ETextAlignment.Center).setReference(EDirection.None);
        text.setColor(textColor);
    }

    /** The text of the button (font, size, content); its position and color are set by the button. */
    public Text text() {
        return text;
    }

    public Button setText(String content) {
        text.setText(content);
        return this;
    }

    public ButtonStyle style() {
        return style;
    }

    public Button setStyle(ButtonStyle style) {
        this.style = Objects.requireNonNull(style, "style");
        return this;
    }

    /** The top left corner, in units of the camera of the button. */
    public Button setPosition(float x, float y) {
        this.x = x;
        this.y = y;
        return this;
    }

    /** The size of the rectangle, in units of the camera of the button (negative values are taken as 0). */
    public Button setSize(float width, float height) {
        this.width = Math.max(0, width);
        this.height = Math.max(0, height);
        return this;
    }

    /** The left side of the rectangle, in units of the camera of the button. */
    public float getX() {
        return x;
    }

    /** The top side of the rectangle, in units of the camera of the button (y down on the screen camera). */
    public float getY() {
        return y;
    }

    /** The width of the rectangle, in units of the camera of the button. */
    public float getWidth() {
        return width;
    }

    /** The height of the rectangle, in units of the camera of the button. */
    public float getHeight() {
        return height;
    }

    /** True when the mouse is in the rectangle of the button. */
    @Override
    public boolean GUIMouseSelected() {
        Vector2f mouse = referenceCamera().transformPosition(context.getMouseManager().pos());
        return Contains(x, y, width, height, mouse.x, mouse.y);
    }

    static boolean Contains(float x, float y, float width, float height, float px, float py) {
        return px >= x && px <= x + width && py >= y && py <= y + height;
    }

    /** Draws the background, the icon and the text of the style in the state of the last update. */
    @Override
    public void display() {
        EGUIState state = state();
        Camera2D camera = referenceCamera();
        IGUIDrawable background = style.background();
        if (background != null)
            background.draw(camera, x, y, width, height, state);

        float left = x + style.paddingLeft(), top = y + style.paddingTop();
        float contentWidth = Math.max(0, width - style.paddingLeft() - style.paddingRight());
        float contentHeight = Math.max(0, height - style.paddingTop() - style.paddingBottom());
        IGUIDrawable icon = style.icon();
        boolean alone = icon != null && style.iconPlace() == EIconPlace.ALONE;
        if (icon != null) {
            float iconWidth = Math.min(style.iconWidth(), contentWidth);
            float iconHeight = Math.min(style.iconHeight(), contentHeight);
            float iconX = alone ? left + (contentWidth - iconWidth) * 0.5f : left;
            icon.draw(camera, iconX, top + (contentHeight - iconHeight) * 0.5f, iconWidth, iconHeight, state);
        }
        if (alone || text.text().isEmpty())
            return;

        textCenter(layout, style, x, y, width, height);
        if (!layout.equals(textCenter)) {
            textCenter.set(layout);
            text.setPosition(textCenter);
        }
        Color4f color = style.textColor(state);
        if (!textColor.equals(color))
            textColor.set(color);
        text.display();
    }

    // The center of the text: the content after the icon at its left (if any)
    static void textCenter(Vector2f into, ButtonStyle style, float x, float y, float width, float height) {
        float left = x + style.paddingLeft();
        float right = x + width - style.paddingRight();
        if (style.icon() != null && style.iconPlace() == EIconPlace.LEFT)
            left += style.iconWidth() + style.iconGap();
        float top = y + style.paddingTop(), bottom = y + height - style.paddingBottom();
        into.set((left + Math.max(left, right)) * 0.5f, (top + Math.max(top, bottom)) * 0.5f);
    }

    /** The mouse moving over another place takes the selection away from the keyboard and the gamepad. */
    @Override
    public boolean mouseDisableIt() {
        return true;
    }

    /** Unloads the text; the style stays (its owner unloads it). */
    @Override
    public void unload() {
        text.unload();
    }
}
