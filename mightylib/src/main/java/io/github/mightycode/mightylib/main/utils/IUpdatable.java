package io.github.mightycode.mightylib.main.utils;

/**
 * Something updated at each tick, with a step at the end of the tick, which frees its resources in unload.
 */
public interface IUpdatable {
    void update();
    // End of tick, after update() (e.g. reset the "pressed" input states); unload() frees the resources
    void postUpdate();
    void unload();
}
