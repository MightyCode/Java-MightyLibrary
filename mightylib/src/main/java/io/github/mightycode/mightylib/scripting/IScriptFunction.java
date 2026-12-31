package io.github.mightycode.mightylib.scripting;

/**
 * A function of a script, callable from Java. A call never throws for an error of the script: the error is logged
 * once (category {@code scripts}, with the file, the line and the stack of the script) and the call returns false;
 * {@link IScriptService#lastError()} gives its message.
 * Main thread of the engine of its service only.
 */
public interface IScriptFunction extends IScriptRef {
    /**
     * Begins a call: the arguments are given to the object returned, then {@link IScriptCall#invoke}.
     * {@code function.call().arg(dt).invoke()}
     */
    IScriptCall call();

    /**
     * Calls the function without argument, its results ignored.
     *
     * @return false when the script failed (logged), the handle is released or the service is closed
     */
    boolean invoke();
}
