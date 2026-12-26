package io.github.mightycode.mightylib.graphics.gui;

import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import org.joml.Vector4f;

import java.util.Objects;
import java.util.function.Consumer;

/**
 * A choice on or off: a box, drawn checked or not, and its label; a click or a validation switches it. Its rectangle is
 * given by its top left corner and its size, in units of its camera (virtual pixels of the screen by default). The
 * style and the two drawings are shared, never copied: the box takes the place and the size of the icon of the style
 * (ButtonStyle.setIconSize).
 */
public final class CheckBox extends GUI {
    private final Button button;
    private final IGUIDrawable checkedBox, uncheckedBox;
    private boolean checked;
    private Consumer<Boolean> changeListener;

    /** A box drawn with the screen camera of the current view, not checked. */
    public CheckBox(WindowContext context, ButtonStyle style, IGUIDrawable checked, IGUIDrawable unchecked) {
        this(context, style, checked, unchecked, Views.current().screenCamera2D());
    }

    /**
     * A box drawn with this camera, not checked: its rectangle in its units.
     * @param style     the background, the label, and the size of the box
     * @param checked   the box checked
     * @param unchecked the box not checked
     */
    public CheckBox(WindowContext context, ButtonStyle style, IGUIDrawable checked, IGUIDrawable unchecked,
                    Camera2D camera) {
        super(camera);
        checkedBox = Objects.requireNonNull(checked, "checked");
        uncheckedBox = Objects.requireNonNull(unchecked, "unchecked");
        button = new Button(context, style, camera);
        button.setOwnIcon(unchecked);
    }

    /** The top left corner, in units of the camera of the box. */
    public CheckBox setPosition(float x, float y) {
        button.setPosition(x, y);
        return this;
    }

    /** The size of the whole rectangle, label included, in units of the camera (negative values are taken as 0). */
    public CheckBox setSize(float width, float height) {
        button.setSize(width, height);
        return this;
    }

    public CheckBox setLabel(String label) {
        button.setText(Objects.requireNonNull(label, "label"));
        return this;
    }

    public String label() {
        return button.label();
    }

    /** The text of the label, for its font and its size only. */
    public Text text() {
        return button.text();
    }

    public boolean isChecked() {
        return checked;
    }

    /** Checks the box or not, without telling onChange. */
    public CheckBox setChecked(boolean checked) {
        this.checked = checked;
        button.setOwnIcon(checked ? checkedBox : uncheckedBox);
        return this;
    }

    /** Told whether the box is checked each time the player switches it; one listener, null for none. */
    public CheckBox onChange(Consumer<Boolean> listener) {
        changeListener = listener;
        return this;
    }

    /** Switches the box. */
    @Override
    public void validated() {
        setChecked(!checked);
        if (changeListener != null)
            changeListener.accept(checked);
    }

    /** True when the mouse is in the rectangle of the box and its label. */
    @Override
    public boolean GUIMouseSelected() {
        return button.GUIMouseSelected();
    }

    @Override
    public void bounds(Vector4f destination) {
        button.bounds(destination);
    }

    @Override
    public boolean mouseDisableIt() {
        return true;
    }

    @Override
    public void display() {
        button.showState(state());
        button.display();
    }

    /** Unloads the label; the style and the drawings stay (their owner unloads them). */
    @Override
    public void unload() {
        button.unload();
    }
}
