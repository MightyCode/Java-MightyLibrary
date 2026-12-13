package io.github.mightycode.mightylib.scripting;

/**
 * One call of a function of a script by Java, begun by {@link IScriptFunction#call()}: the arguments, then {@link
 * #invoke}, then the results. Nothing here allocates, except {@link #string} and {@link #ref}.
 *
 * <pre>{@code
 * IScriptCall call = position.call().arg(index).arg(time);
 * if (call.invoke(2))
 *     sprite.setPosition((float) call.number(0), (float) call.number(1));
 * }</pre>
 *
 * <p>The object is reused: it belongs to the service, one per level of nesting (a call begun inside a function of
 * Java called by a script has its own). Beginning another call at the same level, or any other use of the service,
 * ends this one: read the results first.
 */
public interface IScriptCall {
    IScriptCall arg(double value);

    IScriptCall arg(long value);

    IScriptCall arg(boolean value);

    /** A text; null gives {@code nil}. */
    IScriptCall arg(String value);

    /** The name of this integer ({@link IScriptService#symbol}), as a string of the script. */
    IScriptCall argSymbol(int symbol);

    /**
     * A value of the script (a table, a function).
     *
     * @throws IllegalArgumentException for a handle of another service or a released one
     */
    IScriptCall arg(IScriptRef value);

    IScriptCall argNone();

    /** Calls the function, its results ignored. See {@link #invoke(int)}. */
    boolean invoke();

    /**
     * Calls the function with the arguments given and keeps its first results.
     *
     * @param results the number of results read afterwards: the missing ones are {@code nil}, the others are dropped
     * @return false when the script failed: the error is logged (category {@code scripts}) with its file, line and
     * stack, and there is no result. Never throws for an error of the script.
     */
    boolean invoke(int results);

    /** True when the script returned nothing (or {@code nil}) at this result. */
    boolean isNone(int index);

    /** A result as a number; 0 when it is not one (a text that reads as a number counts, as in the scripts). */
    double number(int index);

    /** A result as an integer; 0 when it is not a number without fractional part. */
    long integer(int index);

    /** A result as a boolean, strictly: false for anything but {@code true}. */
    boolean bool(int index);

    /** A result as a text (a new {@link String}); null when it is neither a string nor a number. */
    String string(int index);

    /**
     * A result as a new handle the caller releases (a table, a function: then an {@link IScriptFunction}); null
     * when the result is {@code nil}.
     */
    IScriptRef ref(int index);
}
