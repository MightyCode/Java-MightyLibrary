package io.github.mightycode.mightylib.graphics.gui;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.color.ColorList;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;

/**
 * Left / right selector over an array of values, shown by name. Subclasses give the name of a value.
 */
public abstract class ValueSelector<T> {
    private final T[] values;

    private boolean updated;
    private int selected;
    private boolean canLoop;

    private final Text typeSelectedName;
    private final RectangleRenderer background;
    private final Button chooseLeft, chooseRight;
    // The style of the arrows, unloaded with the selector
    private final ButtonStyle leftStyle, rightStyle;

    private final IInputManager inputManager;

    private InputAction clickActionId;

    /** Selector at the top right of the window (default position). */
    protected ValueSelector(T[] values, WindowContext context){
        this(values, context, DefaultPosition(context), DefaultWidth(context));
    }

    /**
     * @param position top left corner of the selector, in virtual window pixels
     * @param width width of the selector in pixels (the height is 8% of the window height)
     */
    protected ValueSelector(T[] values, WindowContext context, Vector2f position, float width){
        this.values = values;
        this.inputManager = context.getInputManager();
        float height = context.getWindow().getInfo().getVirtualSizeCopy().y * 0.08f;
        float textY = position.y + height * 0.125f;

        // Drawn with the screen camera of the view, like its buttons (GUI)
        Camera2D screen = Views.current().screenCamera2D();
        typeSelectedName = new Text();
        typeSelectedName.setReferenceCamera(screen);
        typeSelectedName.setColor(ColorList.Blue())
                .setAlignment(ETextAlignment.Center)
                .setReference(EDirection.Up)
                .setPosition(new Vector2f(position.x + width * 0.515f, textY))
                .setFontSize(20);

        // The arrows: buttons of the height of the selector, 30 % of its width, centered at 21 % and 82 % of it; gray
        // when selected, the right one lighter
        leftStyle = ButtonStyle.textOnly().setTextColor(EGUIState.HOVERED, new Color4f(0.5f))
                .setTextColor(EGUIState.PRESSED, new Color4f(0.5f));
        rightStyle = ButtonStyle.textOnly().setTextColor(EGUIState.HOVERED, new Color4f(0.8f))
                .setTextColor(EGUIState.PRESSED, new Color4f(0.8f));
        float arrowWidth = width * 0.3f;
        chooseLeft = new Button(context, leftStyle, screen);
        chooseLeft.setPosition(position.x + width * 0.21f - arrowWidth * 0.5f, position.y)
                .setSize(arrowWidth, height).setText("<-").text().setFontSize(30);
        chooseRight = new Button(context, rightStyle, screen);
        chooseRight.setPosition(position.x + width * 0.82f - arrowWidth * 0.5f, position.y)
                .setSize(arrowWidth, height).setText("->").text().setFontSize(30);

        background = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
        background.setReferenceCamera(screen);
        background.setColorMode(ColorList.White());
        background.setPosition(new Vector2f(position));
        background.setSizePix(width, height);

        canLoop = true;

        updated = false;

        setSelected(0);
    }

    private static Vector2f DefaultPosition(WindowContext context) {
        return new Vector2f(context.getWindow().getInfo().getVirtualSizeCopy().x * 0.835f, 0f);
    }

    private static float DefaultWidth(WindowContext context) {
        return context.getWindow().getInfo().getVirtualSizeCopy().x * 0.165f;
    }

    public final void init(InputAction clickActionId){
        this.clickActionId = clickActionId;
    }

    /** Reads the mouse and the click action (init): an arrow clicked chooses the neighbour value. */
    public final void update()
    {
        if (clickActionId == null)
            return;

        chooseLeft.update(inputManager, clickActionId);
        chooseRight.update(inputManager, clickActionId);
        if (chooseLeft.isActivated()){
            setSelected(selected - 1);
            updated = true;
        } else if (chooseRight.isActivated()){
            setSelected(selected + 1);
            updated = true;
        }
    }

    public final boolean isUpdated(){
        return updated;
    }

    public final void display(){
        updated = false;
        background.display();
        chooseLeft.display();
        chooseRight.display();
        typeSelectedName.display();
    }

    // Looping (the default): past the last value comes the first, before the first the last; otherwise kept at the ends
    public final ValueSelector<T> setCanLoop(boolean canLoop){
        this.canLoop = canLoop;

        return setIndex(selected);
    }

    public final ValueSelector<T> setIndex(int i){
        setSelected(i);

        return this;
    }

    private void setSelected(int i){
        this.selected = i;

        if (selected < 0){
            if (canLoop)
                selected = size() - 1;
            else
                selected = 0;
        } else if (selected >= size()){
            if (canLoop)
                selected = 0;
            else
                selected = size() - 1;
        }

        typeSelectedName.setText(getSelectedName());
    }

    public final int size() {
        return values.length;
    }

    public final T getSelected(){
        return values[selected];
    }

    public final String getSelectedName(){
        return nameOf(values[selected]);
    }

    // Hook: the text shown for a value
    protected abstract String nameOf(T value);

    public final T[] getValues(){
        return values;
    }

    public final void unload(){
        background.unload();
        chooseLeft.unload();
        chooseRight.unload();
        leftStyle.unload();
        rightStyle.unload();
        typeSelectedName.unload();
    }
}