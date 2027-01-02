package io.github.mightycode.mightylib.graphics.gui;

import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.graphics.text.TextWrap;
import io.github.mightycode.mightylib.inputs.MouseManager;
import io.github.mightycode.mightylib.main.IView;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;
import org.joml.Vector4f;

import java.util.Objects;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * A rectangular button: the background of its style, an optional icon and a text, drawn in the state computed by
 * update (EGUIState). Hovered while the mouse is in its rectangle (top left corner and size, in units of its camera:
 * virtual pixels of the screen by default), whatever the width of its text. Its style is shared, never copied
 * (ButtonStyle); its label (setText) and its font (text()) are its own.
 */
public final class Button extends GUI {
    private static final EGUIState[] STATES = EGUIState.values();
    private static final Pattern SPACES_BEFORE_BREAK = Pattern.compile(" +\n");

    // A drawing against the text, at its own size; its owner unloads it
    private static final class SideIcon {
        final IGUIDrawable drawing;
        final float width, height;

        SideIcon(IGUIDrawable drawing, float width, float height) {
            if (width < 0 || height < 0)
                throw new IllegalArgumentException("An icon of " + width + " x " + height);

            this.drawing = drawing;
            this.width = width;
            this.height = height;
        }
    }

    private final WindowContext context;
    private ButtonStyle style;
    // Made when it is first drawn or asked for: a long list has many buttons out of view
    private Text text;
    // Its text is made in it, whoever asks for it
    private final IView view = Views.current();
    private final Color4f textColor = new Color4f(0f, 0f, 0f, 1f);

    // Drawn instead of the icon of the style, at its place and its size (the box of a CheckBox); null for none
    private IGUIDrawable ownIcon;
    // Those of a TextMenuEntry, null for none: they follow the text, whatever the icon of the style
    private SideIcon iconBefore, iconAfter;
    // Told Left and Right, of a TextMenuEntry too; null: they do nothing
    private Consumer<EDirection> sideListener;

    private float x, y, width, height;
    private String label = "";
    // What the text was made of, to make it again only when it changes
    private String shownLabel = "", shownPrefix = "", shownSuffix = "";
    // The label cut or broken by the style (fitLabel), its width unless VISIBLE, and what it was made of
    private String fittedLabel = "";
    private float fittedWidth;
    private String fittedFrom = "";
    private float fittedFromWidth, fittedRoom;
    private ETextOverflow fittedOverflow = ETextOverflow.VISIBLE;
    // The point the text was placed at last, to move it only when it changes
    private final Vector2f textAnchor = new Vector2f(Float.NaN, Float.NaN);
    private final Vector2f layout = new Vector2f();
    // Reused to place the mouse
    private final Vector2f cursor = new Vector2f();

    /** A button drawn with the screen camera of the current view. */
    public Button(WindowContext context, ButtonStyle style) {
        super();
        this.context = Objects.requireNonNull(context, "context");
        this.style = Objects.requireNonNull(style, "style");
    }

    /** A button drawn with this camera: its rectangle in its units. */
    public Button(WindowContext context, ButtonStyle style, Camera2D camera) {
        super(camera);
        this.context = Objects.requireNonNull(context, "context");
        this.style = Objects.requireNonNull(style, "style");
    }

    /**
     * The text of the button, for its font and its size: its position, alignment, color and content are set by the
     * button. Its content is the label with the decoration of the state displayed last (ButtonStyle.setTextDecoration),
     * cut or broken if it is too wide (ButtonStyle.setTextOverflow).
     */
    public Text text() {
        if (text == null) {
            try (Views.Scope ignored = Views.enter(view)) {
                text = new Text();
            }
            text.setReferenceCamera(referenceCamera());
            alignText();
            text.setColor(textColor);
            decorateText();
        }
        return text;
    }

    /** The label of the button, written with the decoration of its state; null changes nothing. */
    public Button setText(String label) {
        if (label != null) {
            this.label = label;
            if (text != null)
                decorateText();
        }
        return this;
    }

    /** The text given to setText, whole and without decoration; empty by default. */
    public String label() {
        return label;
    }

    // The label between the prefix and the suffix of the state: a new string only when one of them changed. An empty
    // label (an icon alone) is not decorated
    private void decorateText() {
        fitLabel();
        String prefix = label.isEmpty() ? "" : style.textPrefix(state());
        String suffix = label.isEmpty() ? "" : style.textSuffix(state());
        if (fittedLabel.equals(shownLabel) && prefix.equals(shownPrefix) && suffix.equals(shownSuffix))
            return;

        shownLabel = fittedLabel;
        shownPrefix = prefix;
        shownSuffix = suffix;
        text.setText(prefix + fittedLabel + suffix);
    }

    // Measured at each display, so that a font loaded, a size or a style changed is seen; made again only then
    private void fitLabel() {
        ETextOverflow overflow = style.textOverflow();
        if (overflow == ETextOverflow.VISIBLE) {
            fittedLabel = label;
            fittedOverflow = overflow;
            return;
        }

        float labelWidth = text.measureWidth(label);
        // What the sizes were added with may have rounded a label that fits exactly (the rows of a TextMenu)
        float room = labelRoom() * 1.0001f;
        if (label.equals(fittedFrom) && labelWidth == fittedFromWidth && room == fittedRoom
                && overflow == fittedOverflow)
            return;

        fittedFrom = label;
        fittedFromWidth = labelWidth;
        fittedRoom = room;
        fittedOverflow = overflow;
        fittedLabel = label;
        fittedWidth = labelWidth;
        if (labelWidth <= room)
            return;

        if (overflow == ETextOverflow.ELLIPSIS)
            fittedLabel = TextWrap.Ellipsize(label, room, text::measureWidth);
        else
            // The space left at the end of a broken line would move its center
            fittedLabel = SPACES_BEFORE_BREAK.matcher(TextWrap.Wrap(label, room, text::measureWidth))
                    .replaceAll("\n");
        fittedWidth = 0;
        for (String line : fittedLabel.split("\n"))
            fittedWidth = Math.max(fittedWidth, text.measureWidth(line));
    }

    // The width the label has in the content, whatever the state
    private float labelRoom() {
        float room = width - style.paddingLeft() - style.paddingRight() - BesideIcon(style, icon() != null)
                - room(iconBefore) - room(iconAfter) - decorationWidth();
        return Math.max(0, room);
    }

    // What the icon of the style takes in the width of the text, its gap included
    static float BesideIcon(ButtonStyle style, boolean hasIcon) {
        boolean beside = style.iconPlace() == EIconPlace.LEFT || style.iconPlace() == EIconPlace.RIGHT;
        return hasIcon && beside ? style.iconWidth() + style.iconGap() : 0;
    }

    // The point of the box of the text placed by textAnchor, and its lines, on the side of the style
    private void alignText() {
        ETextAlignment align = style.textAlign();
        text.setAlignment(align).setReference(textReference(align));
    }

    static EDirection textReference(ETextAlignment align) {
        switch (align) {
            case Left:
                return EDirection.Left;
            case Right:
                return EDirection.Right;
            default:
                return EDirection.None;
        }
    }

    public ButtonStyle style() {
        return style;
    }

    public Button setStyle(ButtonStyle style) {
        this.style = Objects.requireNonNull(style, "style");
        return this;
    }

    void setOwnIcon(IGUIDrawable icon) {
        ownIcon = icon;
    }

    // Null for none
    void setIconBefore(IGUIDrawable icon, float width, float height) {
        iconBefore = icon == null ? null : new SideIcon(icon, width, height);
    }

    // Null for none
    void setIconAfter(IGUIDrawable icon, float width, float height) {
        iconAfter = icon == null ? null : new SideIcon(icon, width, height);
    }

    // Null for none
    void onSide(Consumer<EDirection> listener) {
        sideListener = listener;
    }

    /** False: a button takes no direction; only the entry of a TextMenu can (TextMenuEntry.onSide), Left and Right. */
    @Override
    public boolean navigate(EDirection direction) {
        if (sideListener == null || (direction != EDirection.Left && direction != EDirection.Right))
            return false;

        sideListener.accept(direction);
        return true;
    }

    // The width of the text, whole, and of the icons against it, whatever the state
    float contentWidth() {
        // An empty label makes no text
        float labelWidth = label.isEmpty() ? 0 : text().measureWidth(label) + decorationWidth();
        return room(iconBefore) + labelWidth + room(iconAfter);
    }

    // The widest decoration: nothing moves with the selection
    private float decorationWidth() {
        // An empty label is not decorated
        if (label.isEmpty())
            return 0;

        float decoration = 0;
        for (EGUIState state : STATES)
            decoration = Math.max(decoration, text.measureWidth(style.textPrefix(state))
                    + text.measureWidth(style.textSuffix(state)));
        return decoration;
    }

    // What an icon takes beside the text, its gap included
    private float room(SideIcon icon) {
        if (icon == null)
            return 0;
        return label.isEmpty() ? icon.width : icon.width + style.iconGap();
    }

    private IGUIDrawable icon() {
        return ownIcon == null ? style.icon() : ownIcon;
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
        MouseManager mouse = context.getMouseManager();
        referenceCamera().screenToWorld(mouse.posX(), mouse.posY(), cursor);
        return Contains(x, y, width, height, cursor.x, cursor.y);
    }

    @Override
    public void bounds(Vector4f destination) {
        destination.set(x, y, x + width, y + height);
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
        IGUIDrawable icon = icon();
        boolean alone = icon != null && style.iconPlace() == EIconPlace.ALONE;
        if (icon != null) {
            float iconWidth = Math.min(style.iconWidth(), contentWidth);
            float iconHeight = Math.min(style.iconHeight(), contentHeight);
            float iconY = style.iconPlace() == EIconPlace.ABOVE ? top : top + (contentHeight - iconHeight) * 0.5f;
            icon.draw(camera, left + (contentWidth - iconWidth) * iconSide(style), iconY, iconWidth, iconHeight,
                    state);
        }
        text();
        decorateText();
        if (alone)
            return;

        textAnchor(layout, style, icon != null, x, y, width, height);
        if (iconBefore != null || iconAfter != null)
            displaySideIcons(camera, state);
        if (text.text().isEmpty())
            return;

        alignText();
        if (!layout.equals(textAnchor)) {
            textAnchor.set(layout);
            text.setPosition(textAnchor);
        }
        Color4f color = style.textColor(state);
        if (!textColor.equals(color))
            textColor.set(color);
        text.display();
    }

    // Where the icon is in the width left beside it: 0 at the left, 1 at the right
    static float iconSide(ButtonStyle style) {
        switch (style.iconPlace()) {
            case LEFT:
                return 0f;
            case RIGHT:
                return 1f;
            case ABOVE:
                if (style.textAlign() == ETextAlignment.Left)
                    return 0f;
                return style.textAlign() == ETextAlignment.Right ? 1f : 0.5f;
            default:
                return 0.5f;
        }
    }

    // The icons and the text are one block, placed as the text alone would be: layout, the point of the text alone,
    // becomes the one of the text in the block
    private void displaySideIcons(Camera2D camera, EGUIState state) {
        ETextAlignment align = style.textAlign();
        float before = room(iconBefore), after = room(iconAfter);
        float shown = fittedOverflow == ETextOverflow.VISIBLE ? text.measureWidth(label) : fittedWidth;
        float blockWidth = before + shown + decorationWidth() + after;
        float left = layout.x;
        if (align == ETextAlignment.Right)
            left -= blockWidth;
        else if (align != ETextAlignment.Left)
            left -= blockWidth * 0.5f;

        if (iconBefore != null)
            draw(iconBefore, camera, left, state);
        if (iconAfter != null)
            draw(iconAfter, camera, left + blockWidth - iconAfter.width, state);

        if (align == ETextAlignment.Left)
            layout.x += before;
        else if (align == ETextAlignment.Right)
            layout.x -= after;
        else
            layout.x += (before - after) * 0.5f;
    }

    private void draw(SideIcon icon, Camera2D camera, float left, EGUIState state) {
        icon.drawing.draw(camera, left, layout.y - icon.height * 0.5f, icon.width, icon.height, state);
    }

    // The point of the text (textReference) in the content beside or under the icon (if any): the middle of its left or
    // right side, or its center
    static void textAnchor(Vector2f into, ButtonStyle style, boolean hasIcon, float x, float y, float width,
                           float height) {
        float left = x + style.paddingLeft();
        float right = x + width - style.paddingRight();
        float top = y + style.paddingTop(), bottom = y + height - style.paddingBottom();
        if (style.iconPlace() == EIconPlace.RIGHT)
            right -= BesideIcon(style, hasIcon);
        else
            left += BesideIcon(style, hasIcon);
        if (hasIcon && style.iconPlace() == EIconPlace.ABOVE)
            top += style.iconHeight() + style.iconGap();
        right = Math.max(left, right);
        float anchorX;
        switch (style.textAlign()) {
            case Left:
                anchorX = left;
                break;
            case Right:
                anchorX = right;
                break;
            default:
                anchorX = (left + right) * 0.5f;
                break;
        }
        into.set(anchorX, (top + Math.max(top, bottom)) * 0.5f);
    }

    /** Unloads the text; the style stays (its owner unloads it). */
    @Override
    public void unload() {
        if (text != null)
            text.unload();
    }
}
