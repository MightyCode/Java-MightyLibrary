package io.github.mightycode.mightylibdemo.scenes.greenhouse;

import io.github.mightycode.mightylib.graphics.gui.GUI;
import io.github.mightycode.mightylib.options.IOptionValues;
import io.github.mightycode.mightylib.scenes.screen.IOptionWidget;
import io.github.mightycode.mightylib.scenes.screen.OptionWidgetLook;
import io.github.mightycode.mightylibdemo.scenes.gui.ColorSwatches;

import java.util.function.Consumer;

/** The swatches of the colors of a {@link MarkerType}, in any screen of options. */
public final class MarkerWidget implements IOptionWidget<EMarker> {
    private final ColorSwatches swatches;

    public MarkerWidget(OptionWidgetLook look, Consumer<EMarker> change) {
        swatches = new ColorSwatches(look.context(), EMarker.Colors(), 0, 0, 0, 0,
                index -> change.accept(EMarker.values()[index]));
    }

    @Override
    public GUI element() { return swatches; }

    @Override
    public void place(float x, float y, float width, float height) { swatches.place(x, y, width, height); }

    @Override
    public void show(EMarker value, IOptionValues values) { swatches.show(value.ordinal()); }

    // The screen writes the name of the color beside them
    @Override
    public boolean showsText() { return false; }
}
