package io.github.mightycode.mightylib.scripting;

/**
 * One call of a function of Java by a script ({@link IHostFunction}): its arguments, already checked against the
 * {@link ScriptSignature} of the function, and its results. Valid during the call only; nothing here allocates,
 * except {@link #string}.
 *
 * <p>The indices start at 0, in the order of the signature. Reading an argument as another type than its declared
 * one is an {@link IllegalStateException} (a bug of the function).
 */
public interface IHostCall {
    /** False when the script left out this optional argument (or gave {@code nil}). */
    boolean has(int index);

    /** An argument {@link EScriptType#NUMBER} or {@link EScriptType#INTEGER}; 0 when left out. */
    double number(int index);

    /** An argument {@link EScriptType#NUMBER} or {@link EScriptType#INTEGER}, or the fallback when left out. */
    double number(int index, double fallback);

    /** An argument {@link EScriptType#INTEGER}; 0 when left out. */
    long integer(int index);

    /**
     * An argument {@link EScriptType#INTEGER} as an {@code int}; 0 when left out.
     *
     * @throws ScriptException when the value is outside of the range of an {@code int}: an error of the script
     */
    int intValue(int index);

    /** {@link #intValue(int)}, or the fallback when left out. */
    int intValue(int index, int fallback);

    /** An argument {@link EScriptType#BOOLEAN}; false when left out. */
    boolean bool(int index);

    /** An argument {@link EScriptType#BOOLEAN}, or the fallback when left out. */
    boolean bool(int index, boolean fallback);

    /** An argument {@link EScriptType#STRING} (a new {@link String} at each read); null when left out. */
    String string(int index);

    /** An argument {@link EScriptType#SYMBOL}, as the integer of its name ({@link IScriptService#symbol}); 0 when left out. */
    int symbol(int index);

    /**
     * An argument {@link EScriptType#ENTITY}, as the handle of its entity (the system of the entities reads the
     * entity of a handle); 0 when left out.
     */
    long handle(int index);

    /**
     * An argument {@link EScriptType#TABLE}, read into a new table (its entities as handles); {@code null} when left
     * out.
     */
    ScriptTable table(int index);

    /**
     * The handle of the entity whose method is called ({@code self}, before the arguments), for a method of the
     * entities ({@link HostFunction#Method}), or of the component of the sub-object
     * ({@link HostFunction#ComponentMethod}); 0 for a function of a module.
     */
    long receiver();

    /** The next result, {@link EScriptType#NUMBER}. The results are given in the order of the signature. */
    void result(double value);

    /** The next result, {@link EScriptType#INTEGER} or {@link EScriptType#NUMBER}. */
    void result(long value);

    /** The next result, {@link EScriptType#BOOLEAN}. */
    void result(boolean value);

    /** The next result, {@link EScriptType#STRING}; null for an optional result left out. */
    void result(String value);

    /** The next result, {@link EScriptType#SYMBOL}: the script receives the name of this integer. */
    void resultSymbol(int symbol);

    /**
     * The next result, {@link EScriptType#ENTITY}: the script receives the table of the entity of this handle; 0
     * gives {@code nil}, for an optional result only.
     */
    void resultHandle(long handle);

    /**
     * Begins the next result, {@link EScriptType#ENTITIES}, empty: each {@link #addHandle} adds one entity to it, in
     * order. The script receives its table {@code out}, or a new one.
     */
    void resultHandles();

    /**
     * Adds the entity of this handle (never 0) to the result {@link EScriptType#ENTITIES} begun by
     * {@link #resultHandles}, before the next result is given. Allocates nothing once the buffer of the call grew.
     */
    void addHandle(long handle);

    /** The next result left out ({@code nil}): an optional result only. */
    void resultNone();

    /**
     * Where the script calls from, for a message: {@code scripts/lever.lua:12: } (with the colon and the space),
     * empty when the line is unknown. A new string at each call.
     */
    String where();

    /** The service the script runs in: to call a function of a script from this one, to read the name of a symbol. */
    IScriptService service();
}
