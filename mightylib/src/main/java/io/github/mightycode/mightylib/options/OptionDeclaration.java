package io.github.mightycode.mightylib.options;

import java.util.Objects;

/** An option as the plugins registered it (EngineRegistry.options), with its effect. Immutable. */
public final class OptionDeclaration<T> {
    private final Option<T> option;
    private final IOptionEffect<? super T> effect;
    private final String plugin;

    /** Created by the registry; a null effect: none. */
    public OptionDeclaration(Option<T> option, IOptionEffect<? super T> effect, String plugin) {
        this.option = Objects.requireNonNull(option, "option");
        this.effect = effect;
        this.plugin = Objects.requireNonNull(plugin, "plugin");
    }

    /** The option, with the default the last plugin gave it. */
    public Option<T> option() { return option; }

    /** Null without effect. */
    public IOptionEffect<? super T> effect() { return effect; }

    /** The namespace of the plugin that registered (or replaced) the option. */
    public String plugin() { return plugin; }

    @Override
    public String toString() { return option + " (plugin " + plugin + ")"; }
}
