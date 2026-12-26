package io.github.mightycode.mightylib.utils.internal;

import io.github.mightycode.mightylib.registry.Identifier;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The names a person types for registered things: the full identifier ("game:level1"), or the path alone ("level1",
 * case ignored) when no other one has it.
 */
public final class IdentifierNames {
    private IdentifierNames() {}

    /** The identifiers a name designates, sorted. One = found, several = ambiguous, none = unknown (null included). */
    public static List<Identifier> Match(Collection<Identifier> identifiers, String name) {
        List<Identifier> result = new ArrayList<>();
        if (name == null)
            return result;

        if (name.indexOf(':') >= 0) {
            try {
                Identifier identifier = Identifier.parse(name.toLowerCase(Locale.ROOT));
                if (identifiers.contains(identifier))
                    result.add(identifier);
            } catch (IllegalArgumentException e) {
                // Not a valid identifier: nothing matches
            }
            return result;
        }

        for (Identifier identifier : identifiers) {
            if (identifier.path().equalsIgnoreCase(name))
                result.add(identifier);
        }
        Collections.sort(result);
        return result;
    }

    /** The names to type: the path alone, the full identifier when another namespace has the same path; sorted. */
    public static List<String> Completions(Collection<Identifier> identifiers) {
        Map<String, Integer> pathCount = new HashMap<>();
        for (Identifier identifier : identifiers)
            pathCount.merge(identifier.path(), 1, Integer::sum);

        List<String> names = new ArrayList<>();
        for (Identifier identifier : identifiers)
            names.add(pathCount.get(identifier.path()) > 1 ? identifier.toString() : identifier.path());

        Collections.sort(names);
        return names;
    }
}
