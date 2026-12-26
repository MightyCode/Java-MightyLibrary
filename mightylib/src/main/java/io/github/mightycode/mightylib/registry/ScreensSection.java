package io.github.mightycode.mightylib.registry;

import io.github.mightycode.mightylib.scenes.screen.Screen;
import io.github.mightycode.mightylib.scenes.screen.ScreenRegistry;

import java.util.function.Supplier;

/**
 * The screens of a plugin by name (EngineRegistry.screens): opened over any scene by their identifier
 * (screens().open), and replaced by a later plugin. Optional: a screen that is not registered can still be opened by
 * the code.
 */
public final class ScreensSection {
    static final class ScreenEntry {
        final Identifier identifier;
        final Class<? extends Screen> type;
        final Supplier<? extends Screen> factory;
        final String description;

        private ScreenEntry(Identifier identifier, Class<? extends Screen> type, Supplier<? extends Screen> factory,
                            String description) {
            ScreenRegistry.CheckEntry(identifier, type, factory, description);
            this.identifier = identifier;
            this.type = type;
            this.factory = factory;
            this.description = description;
        }
    }

    private final Registrations registrations;
    private final EngineRegistry registry;

    ScreensSection(Registrations registrations, EngineRegistry registry) {
        this.registrations = registrations;
        this.registry = registry;
    }

    /**
     * Registers a screen; the factory makes a new one at each opening.
     * @throws IllegalArgumentException if the identifier is outside the namespace of the plugin, or the description is
     *                                  empty
     * @throws IllegalStateException    if a screen has this identifier
     */
    public <T extends Screen> ScreensSection register(Identifier identifier, Class<T> type,
                                                      Supplier<? extends T> factory, String description) {
        registrations.checkOpen();
        ScreenEntry entry = new ScreenEntry(identifier, type, factory, description);
        registry.checkNamespace(identifier);
        registrations.screens.register(registry.namespace(), identifier, entry);
        return this;
    }

    /**
     * Replaces the screen of a previous plugin (the engine included) with this identifier.
     * @throws IllegalStateException if no screen has this identifier
     */
    public <T extends Screen> ScreensSection replace(Identifier identifier, Class<T> type,
                                                     Supplier<? extends T> factory, String description) {
        registrations.checkOpen();
        ScreenEntry entry = new ScreenEntry(identifier, type, factory, description);
        registrations.screens.replace(registry.namespace(), identifier, entry);
        return this;
    }
}
