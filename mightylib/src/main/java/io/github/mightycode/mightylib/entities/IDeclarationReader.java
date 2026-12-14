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
}
