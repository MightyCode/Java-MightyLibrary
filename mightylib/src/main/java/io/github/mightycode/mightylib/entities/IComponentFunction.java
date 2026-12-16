package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.scripting.IHostCall;
import io.github.mightycode.mightylib.scripting.ScriptException;

/**
 * The body of a function of a component a script calls on its sub-object ({@code self.sprite:setVisible(false)}),
 * registered for a class of component ({@code registry.scripting().component(SpriteComponent.class, "sprite")}).
 * It runs on the main thread of the engine, inside the call of the script.
 *
 * @param <C> the class of the components that have the function
 */
@FunctionalInterface
public interface IComponentFunction<C extends EntityComponent> {
    /**
     * Reads the arguments of the call (from 0, the sub-object not counted) and gives its results, as its signature
     * declares them.
     *
     * @param component the component of the sub-object, on its entity in its world
     * @throws ScriptException to refuse what the script gave: an error of the script at the line of its call. Any
     *                         other exception is a bug of the function: logged with its stack, and the script
     *                         stopped.
     */
    void call(C component, IHostCall call);
}
