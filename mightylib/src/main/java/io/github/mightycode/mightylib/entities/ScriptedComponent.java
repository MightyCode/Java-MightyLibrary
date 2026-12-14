package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.scripting.IHostCall;
import io.github.mightycode.mightylib.scripting.ScriptSignature;

import java.util.List;
import java.util.Objects;

/**
 * A class of component the scripts see as a sub-object of {@code self} ({@code self.sprite}), with its functions
 * ({@code self.sprite:setVisible(false)}), declared in the registry ({@code registry.scripting().component(...)}).
 * A component of this class or of a subclass is seen under this name, unless it has its own
 * ({@link EntityComponent#setScriptName}); a component of a class no plugin declared is not seen.
 */
public final class ScriptedComponent {
    /** A function of the sub-object: its name, its signature (the arguments after the sub-object), its body. */
    public static final class Function {
        private final String name;
        private final ScriptSignature signature;
        private final IComponentFunction<?> body;
        private final String plugin;

        /** @param plugin the namespace of the plugin that registered the function */
        public <C extends EntityComponent> Function(String name, ScriptSignature signature,
                                                    IComponentFunction<? super C> body, String plugin) {
            this.name = Objects.requireNonNull(name, "name");
            this.signature = Objects.requireNonNull(signature, "signature");
            this.body = Objects.requireNonNull(body, "body");
            this.plugin = Objects.requireNonNull(plugin, "plugin");
        }

        public String name() {
            return name;
        }

        public ScriptSignature signature() {
            return signature;
        }

        public String plugin() {
            return plugin;
        }

        // A component of the class (checked by the caller) and its call
        @SuppressWarnings("unchecked")
        void invoke(EntityComponent component, IHostCall call) {
            ((IComponentFunction<EntityComponent>) body).call(component, call);
        }

        @Override
        public String toString() {
            return name + signature;
        }
    }

    private final Class<? extends EntityComponent> type;
    private final String name;
    private final List<Function> functions;
    private final String plugin;

    /**
     * @param name   the name of the sub-object in the scripts
     * @param plugin the namespace of the plugin that declared it
     */
    public ScriptedComponent(Class<? extends EntityComponent> type, String name, List<Function> functions,
                             String plugin) {
        this.type = Objects.requireNonNull(type, "type");
        this.name = Objects.requireNonNull(name, "name");
        this.functions = List.copyOf(functions);
        this.plugin = Objects.requireNonNull(plugin, "plugin");
    }

    /** The class of the components seen, its subclasses included. */
    public Class<? extends EntityComponent> type() {
        return type;
    }

    /** The name of the sub-object: {@code self.<name>}. */
    public String name() {
        return name;
    }

    /** In their order of registration; unmodifiable. */
    public List<Function> functions() {
        return functions;
    }

    public String plugin() {
        return plugin;
    }

    /** {@code SpriteComponent as sprite (4 function(s), mightylib)} */
    @Override
    public String toString() {
        return Entity.TypeName(type) + " as " + name + " (" + functions.size() + " function(s), " + plugin + ")";
    }
}
