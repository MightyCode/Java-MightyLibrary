package io.github.mightycode.mightylib.entities;

/**
 * Makes the component a script of an entity declares under a name of its {@code components}
 * ({@code body = { categories = {"enemy"} }}), from the fields it wrote, already checked against their declaration.
 * Called when the entity enters its world, before the {@code init} of its script; the engine adds the component.
 */
@FunctionalInterface
public interface IDeclarationReader {
    /**
     * @param entity the entity of the script, in its world
     * @return the new component, not added to the entity
     * @throws io.github.mightycode.mightylib.scripting.ScriptException for a value refused (a category unknown): an
     *                                                                  error of the script at the line of its
     *                                                                  {@code components}, the script disabled
     */
    EntityComponent read(Entity entity, DeclaredFields fields);

    /**
     * What to keep of a component made by this reader when a reload of its script changes {@code components}: every
     * component declared is then made again, and would start from its declaration alone (a light the script had
     * turned off, lit again). Called before the previous components leave the entity: what a component loses when it
     * is removed is read here. Kept across the versions refused, until one is accepted; dropped if that one no longer
     * declares the component. An exception removes the entity (ERROR).
     *
     * @param previous a component made by {@link #read}, still in its entity
     * @param fields   the fields it was made from
     * @return {@code null} to keep nothing (the default)
     */
    default IDeclaredState keep(EntityComponent previous, DeclaredFields fields) {
        return null;
    }
}
