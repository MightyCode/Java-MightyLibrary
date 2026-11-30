package io.github.mightycode.mightylib.utils.internal;

/**
 * The access of the engine to the package-private members of an exported type (docs/architecture.md, "API publique"),
 * as the SharedSecrets of the JDK: the owner sets it once, from its static block, with a private nested class that
 * sees its package-private members; the access classes of the internal packages (MainAccess...) hold one slot per
 * owner. Reading it initializes the owner first if needed (a static utility not used yet). No state of its own.
 */
public final class AccessSlot<T> {
    private final Class<?> owner;
    private volatile T access;

    public AccessSlot(Class<?> owner) {
        this.owner = owner;
    }

    /** Called once, by the static block of the owner. */
    public synchronized void set(T access) {
        if (access == null)
            throw new IllegalArgumentException("No access given by " + owner.getName());
        if (this.access != null)
            throw new IllegalStateException("The access of " + owner.getName() + " is already set");
        this.access = access;
    }

    public T get() {
        T current = access;
        if (current != null)
            return current;

        try {
            Class.forName(owner.getName(), true, owner.getClassLoader());
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException("The owner " + owner.getName() + " of an access is not found", e);
        }
        current = access;
        if (current == null)
            throw new IllegalStateException(owner.getName() + " did not set its access in its static block");
        return current;
    }
}
