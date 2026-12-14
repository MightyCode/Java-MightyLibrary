package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.scripting.IHostCall;
import io.github.mightycode.mightylib.scripting.ScriptException;

/**
 * The body of a method of the entities a script calls ({@code self:takeStone()}), registered for a class of entity
 * ({@code registry.scripting().entityMethod(Player.class, "takeStone", ...)}). It runs on the main thread of the
 * engine, inside the call of the script.
 *
 * @param <E> the class of the entities that have the method
 */
@FunctionalInterface
public interface IEntityMethod<E extends Entity> {
    /**
     * Reads the arguments of the call (from 0, {@code self} not counted) and gives its results, as its signature
     * declares them.
     *
     * @param entity the entity of {@code self}, in its world
     * @throws ScriptException to refuse what the script gave: an error of the script at the line of its call. Any
     *                         other exception is a bug of the method: logged with its stack, and the script stopped.
     */
    void call(E entity, IHostCall call);
}
