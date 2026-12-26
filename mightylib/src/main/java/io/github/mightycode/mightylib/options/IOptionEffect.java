package io.github.mightycode.mightylib.options;

import io.github.mightycode.mightylib.main.Engine;

/**
 * What a value of an option does to the engine or the game: called once at the start, before the resources are loaded,
 * then at each change, on the main thread. It must work without window (engine of a test): the scene manager is then
 * null.
 */
@FunctionalInterface
public interface IOptionEffect<T> {
    void apply(Engine engine, T value);
}
