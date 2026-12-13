package io.github.mightycode.mightylib.scripting;

/**
 * The script service that runs no script: the fallback of the one of the engine when its native library is missing,
 * and the service forced by {@code -Dmightylib.scripting=off}. A script file fails to load like any missing
 * resource, the game goes on without its scripts.
 */
public final class NoScriptService implements IScriptService {
    private final String reason;
    // The names keep their integers: the code that reads them at its start runs the same without script
    private final ScriptSymbols symbols = new ScriptSymbols();

    /** @param reason why no script runs, shown in the message of every refusal */
    public NoScriptService(String reason) {
        this.reason = reason;
    }

    /** Why no script runs: the reason given at the creation. */
    public String reason() {
        return reason;
    }

    @Override
    public boolean available() {
        return false;
    }

    @Override
    public String language() {
        return "none";
    }

    @Override
    public IScriptRef load(String file, byte[] source) {
        throw new ScriptException(file + ": " + refusal());
    }

    @Override
    public String eval(String code) {
        throw new ScriptException(refusal());
    }

    @Override
    public int symbol(String name) {
        return symbols.of(name);
    }

    @Override
    public String symbolName(int symbol) {
        return symbols.name(symbol);
    }

    @Override
    public long memoryBytes() {
        return 0;
    }

    @Override
    public long collectGarbage() {
        return 0;
    }

    @Override
    public int liveReferences() {
        return 0;
    }

    private String refusal() {
        return "no script runs in this engine (" + reason + ")";
    }
}
