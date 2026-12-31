package io.github.mightycode.mightylib.scripting;

import io.github.mightycode.mightylib.services.IEngineService;

/**
 * The scripts of an engine (service {@code mightylib:scripting}, {@code Engine.scripting()}): one state of the script
 * language for the whole engine, created at the start and closed at the end. The service of the engine runs Lua 5.4;
 * without its native library, or with {@code -Dmightylib.scripting=off}, it is a {@link NoScriptService}.
 *
 * <p>Every method is called on the main thread of the engine (an {@link IllegalStateException} elsewhere): the state
 * of a script language is not shared between threads. Two engines have two states that share nothing.
 */
public interface IScriptService extends IEngineService {
    /** False for a service that runs no script ({@link NoScriptService}): every {@link #load} then fails. */
    boolean available();

    /** The language and its version, for a person: {@code "Lua 5.4"}; {@code "none"} when no script runs. */
    String language();

    /**
     * Compiles and runs a script file, and keeps what it returns.
     *
     * @param file   the logical path of the file, shown in every message of the script ({@code scripts/lever.lua})
     * @param source the text of the file, in UTF-8; compiled code is refused
     * @return the value the file returns, released by the caller
     * @throws ScriptException when the file does not compile, fails while it runs or runs longer than the budget of
     *                         a call; its message starts with the file and the line
     */
    IScriptRef load(String file, byte[] source);

    /**
     * The value of a file run by {@link #load} is released by its owner for good (a script unloaded, not reloaded):
     * the service forgets what the file declared (its tweaks, its commands). Main thread. Nothing by default.
     */
    default void unloaded(String file) {
        // A service that keeps nothing by file
    }

    /**
     * Runs a piece of code typed by a developer (command {@code lua eval}), an expression first and else statements,
     * in an environment of its own: a global it writes stays for the next call, a read falls back on what the
     * scripts see.
     *
     * @return the values of the expression as a text, separated by commas; empty without value
     * @throws ScriptException when the code does not compile or fails; nothing is logged
     */
    String eval(String code);

    /**
     * The integer of a name (a clip, a sound, a signal), the same for the same name as long as the service lives,
     * never 0: what an argument {@link EScriptType#SYMBOL} gives to a function of Java. Kept in a constant by the
     * code that compares names at each tick.
     */
    int symbol(String name);

    /**
     * The name of an integer given by {@link #symbol}.
     *
     * @throws IllegalArgumentException for an integer that names nothing
     */
    String symbolName(int symbol);

    /**
     * Why the last call of a script that failed did: the message logged with it, the file, the line and the reason
     * on its first line, the stack of the script below. Read it right after a call that returned false, to show it
     * to a person; a later success does not clear it. {@code null} before any failure, and for a service that does
     * not keep it.
     */
    default String lastError() {
        return null;
    }

    /** The bytes the state of the script language holds. 0 when no script runs. */
    long memoryBytes();

    /** Frees what no script reaches any more, entirely. Returns {@link #memoryBytes} afterwards. */
    long collectGarbage();

    /** The handles ({@link IScriptRef}) created and not released yet. */
    int liveReferences();
}
