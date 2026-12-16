package io.github.mightycode.mightylib.scripting;

/**
 * The body of a function of Java a script calls ({@code registry.scripting().module("sound").function("play", ...)}).
 * It runs on the main thread of the engine, inside the call of the script.
 */
@FunctionalInterface
public interface IHostFunction {
    /**
     * Reads its arguments from the call and gives its results to it, as its {@link ScriptSignature} declares them.
     *
     * @throws ScriptException to refuse a value the types cannot check (an unknown sound name): the script gets an
     *                         error with this message at the line of its call. Any other exception is a bug of the
     *                         function: logged with its stack, and the script stopped.
     */
    void call(IHostCall call);
}
