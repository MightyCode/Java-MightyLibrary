package io.github.mightycode.mightylib.main.utils;

/**
 * Something drawn at each frame, which frees its resources in unload.
 */
public interface IDisplayable {
    void display();
    void unload();
}
