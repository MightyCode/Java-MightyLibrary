package io.github.mightycode.mightylib.scripting;

/**
 * A failure a script is told about, or a script that failed: a file that does not compile or fails while it runs
 * ({@link IScriptService#load}), a code typed in the console that fails ({@link IScriptService#eval}). Its message
 * is the one of the script language, with the file and the line when there is one; it has no stack trace of its own.
 */
public final class ScriptException extends RuntimeException {
    public ScriptException(String message) {
        super(message, null, false, false);
    }
}
