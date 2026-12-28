package io.github.mightycode.mightylib.scenes.screen;

import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.options.Option;
import io.github.mightycode.mightylib.options.OptionDraft;

import java.util.List;

/**
 * Makes the block of the options of a type of values, registered with it (EngineRegistry.options().block): the options
 * of this type in a page then show themselves together in every screen of options.
 */
@FunctionalInterface
public interface IOptionBlockFactory<T> {
    /**
     * A new block, drawn with the screen camera of the current view. Called on the main thread by the screen being
     * launched or changing its page.
     * @param options the options of this type in the page, as the engine registered them, in the order of the page
     *                ({@link EngineOptions#page}); one at least
     * @param look    the font, the drawings and the inputs of the screen, shared: not unloaded by the block
     * @param draft   the values the player is choosing in this screen: a block reads and changes its options there
     *                ({@link OptionDraft#choose}), unless something else keeps them
     */
    IOptionBlock create(List<Option<T>> options, OptionWidgetLook look, OptionDraft draft);
}
