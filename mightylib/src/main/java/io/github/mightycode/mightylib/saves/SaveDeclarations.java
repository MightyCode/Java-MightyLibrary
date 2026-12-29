package io.github.mightycode.mightylib.saves;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// What the plugins of an engine declare of the saves, in their order; or nothing known (a save made by a test, a tool)
final class SaveDeclarations {
    // Any object is accepted, every new section is in the first version
    static final SaveDeclarations UNKNOWN = new SaveDeclarations();

    // Null: unknown
    private final Map<String, SaveDeclaration> byNamespace;

    private SaveDeclarations() {
        byNamespace = null;
    }

    SaveDeclarations(List<SaveDeclaration> declarations) {
        byNamespace = new LinkedHashMap<>();
        for (SaveDeclaration declaration : declarations)
            byNamespace.put(declaration.namespace(), declaration);
    }

    Collection<SaveDeclaration> all() {
        return byNamespace == null ? List.of() : byNamespace.values();
    }

    // Never with UNKNOWN
    boolean has(String namespace) {
        return byNamespace != null && byNamespace.containsKey(namespace);
    }

    // Of a new section
    int version(String namespace) {
        SaveDeclaration declaration = byNamespace == null ? null : byNamespace.get(namespace);
        return declaration == null ? SaveSection.FIRST_VERSION : declaration.version();
    }

    // Not declared, it would be read in the middle of the game, too late to refuse the save
    void checkDeclared(SavedObject<?> object) {
        if (byNamespace == null)
            return;
        SaveDeclaration declaration = byNamespace.get(object.identifier().namespace());
        // The same constant: a SavedObject is only equal to itself
        if (declaration == null || !declaration.objects().contains(object))
            throw new IllegalStateException("The object " + object + " is not declared: its plugin calls "
                    + "registry.saves().object(...) with this same constant");
    }
}
