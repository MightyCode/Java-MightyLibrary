package io.github.mightycode.mightylib.scripting;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The names of a script service and their integers ({@link IScriptService#symbol}): each new name gets the next
 * integer, from 1. For the script services: a game reads the names through its service. Not thread-safe.
 */
public final class ScriptSymbols {
    private final Map<String, Integer> byName = new HashMap<>();
    // The name of the integer i is at i - 1
    private final List<String> names = new ArrayList<>();

    /** The integer of the name, a new one at its first meet; never 0. */
    public int of(String name) {
        Objects.requireNonNull(name, "name");
        Integer known = byName.get(name);
        if (known != null)
            return known;

        names.add(name);
        byName.put(name, names.size());
        return names.size();
    }

    /** @throws IllegalArgumentException for an integer that names nothing */
    public String name(int symbol) {
        if (symbol < 1 || symbol > names.size())
            throw new IllegalArgumentException("No name has the symbol " + symbol);
        return names.get(symbol - 1);
    }

    /** The number of names met. */
    public int size() {
        return names.size();
    }
}
