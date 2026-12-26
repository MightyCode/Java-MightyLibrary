package io.github.mightycode.mightylib.scenes.screen;

import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.utils.internal.IdentifierNames;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * The screens of an engine by name (Engine.screens), registered by the plugins (EngineRegistry.screens): opened by
 * their identifier ({@link ScreenStack#open(Identifier)}, the command screen), and replaced by a mod. Optional: the
 * code can always open a screen that is not registered. A name is the full identifier ("game:options") or the path
 * alone ("options", case ignored) when no other screen has it. Frozen once built.
 */
public final class ScreenRegistry {
    /** A registered screen: its identifier, its class and its description. */
    public static final class Entry {
        private final Identifier identifier;
        private final Class<? extends Screen> type;
        private final Supplier<? extends Screen> factory;
        private final String description;

        private Entry(Identifier identifier, Class<? extends Screen> type, Supplier<? extends Screen> factory,
                      String description) {
            this.identifier = identifier;
            this.type = type;
            this.factory = factory;
            this.description = description;
        }

        public Identifier identifier() { return identifier; }

        /** The class of the screens the factory creates. */
        public Class<? extends Screen> type() { return type; }

        /** What the screen is for. */
        public String description() { return description; }

        /** A new screen, not open yet; it says its identifier ({@link Screen#identifier}). */
        public Screen create() {
            Screen screen = Objects.requireNonNull(factory.get(),
                    "The factory of the screen " + identifier + " gave null");
            screen.setIdentifier(identifier);
            return screen;
        }

        @Override
        public String toString() { return identifier.toString(); }
    }

    private final Map<Identifier, Entry> entries = new LinkedHashMap<>();
    private boolean frozen;

    /**
     * The plugins register through EngineRegistry.screens, which checks that the factory creates the given class.
     * @throws IllegalArgumentException if the identifier is registered, or the description is empty
     */
    public ScreenRegistry declare(Identifier identifier, Class<? extends Screen> type,
                                  Supplier<? extends Screen> factory, String description) {
        if (frozen)
            throw new IllegalStateException("The screens are frozen: register " + identifier
                    + " in IPlugin.register (registry.screens())");
        CheckEntry(identifier, type, factory, description);
        if (entries.containsKey(identifier))
            throw new IllegalArgumentException("The screen " + identifier + " is already registered");

        entries.put(identifier, new Entry(identifier, type, factory, description));
        return this;
    }

    /**
     * @throws IllegalArgumentException if the description is empty
     */
    public static void CheckEntry(Identifier identifier, Class<? extends Screen> type, Supplier<?> factory,
                                  String description) {
        Objects.requireNonNull(identifier, "identifier");
        Objects.requireNonNull(type, "type of the screen " + identifier);
        Objects.requireNonNull(factory, "factory of the screen " + identifier);
        if (description == null || description.isEmpty())
            throw new IllegalArgumentException("The screen " + identifier + " needs a description");
    }

    /** Nothing can be registered afterward. */
    public ScreenRegistry freeze() {
        frozen = true;
        return this;
    }

    /** In registration order; a copy. */
    public List<Entry> entries() {
        return List.copyOf(entries.values());
    }

    /**
     * The screen of this identifier.
     * @throws IllegalArgumentException if none is registered
     */
    public Entry require(Identifier identifier) {
        Entry entry = entries.get(Objects.requireNonNull(identifier, "identifier"));
        if (entry == null)
            throw new IllegalArgumentException("No screen " + identifier
                    + ": a plugin registers it in IPlugin.register (registry.screens())");
        return entry;
    }

    /** The screens matching the name, sorted by identifier. One = found, several = ambiguous, none = unknown. */
    public List<Entry> match(String name) {
        List<Entry> result = new ArrayList<>();
        for (Identifier identifier : IdentifierNames.Match(entries.keySet(), name))
            result.add(entries.get(identifier));
        return result;
    }

    /** The names to type: the path alone, the full identifier when another namespace has the same path; sorted. */
    public List<String> completions() {
        return IdentifierNames.Completions(entries.keySet());
    }
}
