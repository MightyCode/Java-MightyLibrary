package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.scripting.IHostCall;
import io.github.mightycode.mightylib.scripting.ScriptSignature;

import java.util.Objects;

/**
 * A method (or a field) of the tables of the entities the scripts see, registered for a class of entity
 * ({@code registry.scripting().entityMethod(...)}): present on the entities of this class and of its subclasses
 * only. One name is one method, whatever the class: a field of a script cannot have it.
 */
public final class EntityMethod {
    private final Class<? extends Entity> type;
    private final String name;
    private final ScriptSignature signature;
    private final IEntityMethod<?> body;
    private final boolean field;
    private final String plugin;

    /**
     * @param body   what the method does; {@code null} for a method or a field the glue of the engine makes itself,
     *               declared for the documentation and the names it keeps
     * @param field  a field ({@code self.props}) rather than a method: its signature only describes it
     * @param plugin the namespace of the plugin that registered it
     */
    public <E extends Entity> EntityMethod(Class<E> type, String name, ScriptSignature signature,
                                           IEntityMethod<? super E> body, boolean field, String plugin) {
        this.type = Objects.requireNonNull(type, "type");
        this.name = Objects.requireNonNull(name, "name");
        this.signature = Objects.requireNonNull(signature, "signature");
        this.body = body;
        this.field = field;
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        if (field && body != null)
            throw new IllegalArgumentException("The field " + name + " of the entities is made by the glue: no body");
    }

    /** The class of the entities that have it, its subclasses included. */
    public Class<? extends Entity> type() {
        return type;
    }

    public String name() {
        return name;
    }

    public ScriptSignature signature() {
        return signature;
    }

    /** A field of the tables ({@code self.props}), not a method. */
    public boolean isField() {
        return field;
    }

    /** Made by the glue of the engine itself (no body of Java): declared for the documentation. */
    public boolean isDocOnly() {
        return body == null;
    }

    public String plugin() {
        return plugin;
    }

    // An entity of the class (checked by the caller) and its call
    @SuppressWarnings("unchecked")
    void invoke(Entity entity, IHostCall call) {
        ((IEntityMethod<Entity>) body).call(entity, call);
    }

    /** {@code Player:takeStone() -> taken: boolean} */
    @Override
    public String toString() {
        return Entity.TypeName(type) + (field ? "." + name + ": " + signature.description()
                : ":" + name + signature);
    }
}
