package io.github.mightycode.mightylib.scenes.screen;

import io.github.mightycode.mightylib.options.Option;

import java.util.function.Consumer;

/**
 * Makes the widget of the options of a type of values, registered with it (EngineRegistry.options().widget): an option
 * of this type then shows itself in every screen of options.
 */
@FunctionalInterface
public interface IOptionWidgetFactory<T> {
    /**
     * A new widget, drawn with the screen camera of the current view. Called on the main thread by the screen being
     * launched or changing its page.
     * @param option the option as the engine registered it: its type, its texts
     * @param look   the font and the drawings of the screen, shared: not unloaded by the widget
     * @param change told each value the player chooses, never those of {@link IOptionWidget#show}
     */
    IOptionWidget<T> create(Option<T> option, OptionWidgetLook look, Consumer<T> change);
}
