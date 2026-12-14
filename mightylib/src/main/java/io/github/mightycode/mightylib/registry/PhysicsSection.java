package io.github.mightycode.mightylib.registry;

import io.github.mightycode.mightylib.physics.CollisionCategories;

/**
 * The physics of a plugin (EngineRegistry.physics): its named categories of collision, frozen in bits after the last
 * plugin ({@code Registrations.collisionCategories()}). A name is a name of the scripts, so no namespace: two plugins
 * cannot declare the same one. {@code solid} and {@code actor} are the engine's.
 */
public final class PhysicsSection {
    private final Registrations registrations;
    private final EngineRegistry registry;

    PhysicsSection(Registrations registrations, EngineRegistry registry) {
        this.registrations = registrations;
        this.registry = registry;
    }

    /**
     * A category of collision ({@code "enemy"}): its bit follows those of the categories declared before it.
     *
     * @param name a lower case letter, then letters, digits and '_'
     * @throws IllegalArgumentException for a name refused or reserved by the engine
     * @throws IllegalStateException    if a plugin already declared it (the message names both), or beyond
     *                                  {@link CollisionCategories#MAX} with the reserved ones
     */
    public PhysicsSection category(String name) {
        registrations.checkOpen();
        CollisionCategories.CheckName(name);
        // The new name counts, with solid and actor, before it is kept
        if (registrations.collisionCategoryNames.values().size() + 3 > CollisionCategories.MAX)
            throw new IllegalStateException("The collision category " + name + " of " + registry.namespace()
                    + " is one too many: " + CollisionCategories.MAX + " at most, solid and actor included");
        registrations.collisionCategoryNames.register(registry.namespace(), name, name);
        return this;
    }
}
