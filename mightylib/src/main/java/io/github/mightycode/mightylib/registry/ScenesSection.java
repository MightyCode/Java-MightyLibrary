package io.github.mightycode.mightylib.registry;

import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.SceneArguments;
import io.github.mightycode.mightylib.scenes.SceneRegistry;

import java.util.function.Supplier;

/**
 * The scenes of a plugin by name (EngineRegistry.scenes): what the command scene and the menus offer. Optional: a
 * scene that is not registered can still be created by the code. Registered with its class (to name the current
 * scene), a factory (Level::new), a description and, if it wants, the arguments the command scene checks and completes
 * for it (SceneArguments).
 */
public final class ScenesSection {
    static final class SceneEntry {
        final Identifier identifier;
        final Class<? extends Scene> type;
        final Supplier<? extends Scene> factory;
        final String description;
        // Null: any words
        final SceneArguments arguments;

        private SceneEntry(Identifier identifier, Class<? extends Scene> type, Supplier<? extends Scene> factory,
                           String description, SceneArguments arguments) {
            SceneRegistry.CheckEntry(identifier, type, factory, description);
            this.identifier = identifier;
            this.type = type;
            this.factory = factory;
            this.description = description;
            this.arguments = arguments;
        }
    }

    private final Registrations registrations;
    private final EngineRegistry registry;

    ScenesSection(Registrations registrations, EngineRegistry registry) {
        this.registrations = registrations;
        this.registry = registry;
    }

    /**
     * @throws IllegalArgumentException if the identifier is outside the namespace of the plugin, or the description is
     *                                  empty
     * @throws IllegalStateException    if a scene has this identifier
     */
    public <T extends Scene> ScenesSection register(Identifier identifier, Class<T> type, Supplier<? extends T> factory,
                                                   String description) {
        return register(identifier, type, factory, description, null);
    }

    /**
     * Registers a scene with the words the command scene checks and completes for it ("scene room sanctuary 1"); the
     * scene reads them as typed with args().
     * @param arguments null for any words
     * @throws IllegalArgumentException if the identifier is outside the namespace of the plugin, or the description is
     *                                  empty
     * @throws IllegalStateException    if a scene has this identifier
     */
    public <T extends Scene> ScenesSection register(Identifier identifier, Class<T> type, Supplier<? extends T> factory,
                                                   String description, SceneArguments arguments) {
        registrations.checkOpen();
        SceneEntry entry = new SceneEntry(identifier, type, factory, description, arguments);
        registry.checkNamespace(identifier);
        registrations.scenes.register(registry.namespace(), identifier, entry);
        return this;
    }

    /**
     * Replaces the scene of a previous plugin (the engine included) with this identifier.
     * @throws IllegalStateException if no scene has this identifier
     */
    public <T extends Scene> ScenesSection replace(Identifier identifier, Class<T> type, Supplier<? extends T> factory,
                                                  String description) {
        return replace(identifier, type, factory, description, null);
    }

    /**
     * Replaces the scene of a previous plugin (the engine included) with this identifier, its arguments included.
     * @param arguments null for any words
     * @throws IllegalStateException if no scene has this identifier
     */
    public <T extends Scene> ScenesSection replace(Identifier identifier, Class<T> type, Supplier<? extends T> factory,
                                                  String description, SceneArguments arguments) {
        registrations.checkOpen();
        SceneEntry entry = new SceneEntry(identifier, type, factory, description, arguments);
        registrations.scenes.replace(registry.namespace(), identifier, entry);
        return this;
    }
}
