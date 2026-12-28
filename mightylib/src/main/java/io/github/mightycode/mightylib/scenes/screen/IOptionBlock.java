package io.github.mightycode.mightylib.scenes.screen;

import java.util.List;

/**
 * What shows and changes together all the options of a type of values in a page of options, as lines of its own, where
 * {@link IOptionWidget} shows one option: the inputs of the actions, a list the player sorts. Made by an
 * {@link IOptionBlockFactory} each time its page is shown. Main thread.
 */
public interface IOptionBlock {
    /**
     * New rows for what there is to show now, from top to bottom. The screen unloads them when it no longer shows them,
     * and asks for others then: after an {@link #update} that says so, or when the size of the texts changed.
     */
    List<? extends IOptionRow> createRows();

    /**
     * Shows the values in the last rows made: after each {@link #createRows}, then each time an option changes. An
     * element is enabled or disabled here.
     */
    void show();

    /**
     * Its work at each tick the screen reads its inputs, after its elements.
     * @param realSeconds the real duration of the tick
     * @return true when other rows are to be made ({@link #createRows}); false by default
     */
    default boolean update(float realSeconds) { return false; }

    /** Gives their defaults to its options: the player asked for those of the page. */
    void setDefaults();

    /**
     * What the player reads while no row is selected, such as what {@link #setDefaults} could not do, asked at each
     * tick; empty by default.
     */
    default String description() { return ""; }

    /** Its page is no longer shown, its rows are already unloaded: releases the rest; nothing by default. */
    default void unload() {
        // Nothing but its rows
    }
}
