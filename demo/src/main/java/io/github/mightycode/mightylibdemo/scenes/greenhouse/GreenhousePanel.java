package io.github.mightycode.mightylibdemo.scenes.greenhouse;

import io.github.mightycode.mightylib.graphics.gui.Button;
import io.github.mightycode.mightylib.graphics.gui.ColorDrawable;
import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.scenes.screen.Screen;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;

import java.util.ArrayList;
import java.util.List;

/**
 * A panel over the greenhouse, which goes on behind it: what it shows changes under the selection. Closed by the action
 * that opens it too.
 */
abstract class GreenhousePanel extends Screen {
    static final int MARGIN = 20, BUTTON_HEIGHT = 36;
    private static final float SLIDE_SECONDS = 0.15f;

    final GreenhouseLevel level;
    final float left, top, width, height;
    private final GreenhouseLook look;
    private final InputAction toggle;
    private final ColorDrawable back = new ColorDrawable(GreenhouseLook.PANEL);
    private final List<Text> texts = new ArrayList<>();
    // What refresh was last called for
    private int shownVersion = -1, shownSecond = -1;

    GreenhousePanel(GreenhouseLevel level, GreenhouseLook look, InputAction toggle, EDirection from, float left,
                    float top, float width, float height) {
        this.level = level;
        this.look = look;
        this.toggle = toggle;
        this.left = left;
        this.top = top;
        this.width = width;
        this.height = height;
        setPausesGame(false).setSlide(from, SLIDE_SECONDS);
    }

    /** What the panel shows now: called by launch, then when the level changed or a second went by. */
    abstract void refresh();

    /** From the corner of the panel; drawn and unloaded with it. */
    final Text text(float x, float y, int size, Color4f color) {
        Text text = GreenhouseLook.text(screenCamera2D(), left + x, top + y, size, color);
        texts.add(text);
        return text;
    }

    /** From the corner of the panel, as wide as it; not in the group yet. */
    final Button button(String label, float y) {
        return look.button(context(), label, left + MARGIN, top + y, width - 2 * MARGIN, BUTTON_HEIGHT);
    }

    @Override
    protected void update() {
        if (context().getInputManager().inputPressed(toggle))
            close();
        // The clock of the level, not a second of its own: it stands still in a pause
        int second = (int) Math.ceil(level.secondsLeft());
        if (shownVersion == level.version() && shownSecond == second)
            return;
        shownVersion = level.version();
        shownSecond = second;
        refresh();
    }

    @Override
    protected void display() {
        back.draw(screenCamera2D(), left, top, width, height, EGUIState.NORMAL);
        for (Text text : texts)
            text.display();
    }

    @Override
    protected void unload() {
        back.unload();
        for (Text text : texts)
            text.unload();
    }
}
