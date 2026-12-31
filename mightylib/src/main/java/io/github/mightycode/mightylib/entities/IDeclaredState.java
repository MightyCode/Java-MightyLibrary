package io.github.mightycode.mightylib.entities;

/**
 * What the script and the game had done with a component declared by a script, kept while a reload makes the component
 * again ({@link IDeclarationReader#keep}).
 */
@FunctionalInterface
public interface IDeclaredState {
    /**
     * Gives the state to the component that replaces the previous one, added to the entity with the others, before
     * the {@code onReload} of the script.
     *
     * @param component of the same class as the previous one
     * @param fields    the fields of the new declaration: a value whose field changed ({@link DeclaredFields#isSame})
     *                  is better left as the new version declares it
     */
    void restore(EntityComponent component, DeclaredFields fields);
}
