package io.github.mightycode.mightylib.scripting;

/**
 * A value of a script kept alive for Java: the table a script file returns, a function. The script language may free
 * the value only once {@link #release} is called. Main thread of the engine of its service only.
 */
public interface IScriptRef {
    /**
     * Gives the value back to the script language; calling it twice is harmless. The handle is unusable afterwards,
     * and so is every handle once the service is closed.
     */
    void release();

    /** True once {@link #release} is called, or the service of the handle closed. */
    boolean isReleased();

    /**
     * The function at this field of the value, as a new handle the caller releases.
     *
     * @return null when the value is not a table or has no function at this field: a caller only calls the
     * functions a script defines
     */
    IScriptFunction function(String name);
}
