package io.github.mightycode.mightylib.utils.enginecommand;

import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.main.IView;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.registry.Identifier;

import java.util.function.Supplier;

/**
 * Who a command belongs to: the engine (general commands), a plugin (IPlugin: the game, a mod), or a view (a scene, a
 * window view). The commands of an owner are removed together (Commands.removeOwnedBy), those of a view when it is
 * left. A command of a view runs under that view, with the OpenGL context of its window, like the code of the view.
 */
public final class CommandOwner {
    public static final CommandOwner ENGINE = new CommandOwner("engine", null, Identifier.ENGINE_NAMESPACE);

    private final String kind;
    private final IView view;
    // The namespace of the plugin (the engine's included), null for a view
    private final String plugin;
    // The file of the script, null for the others
    private final String script;

    private CommandOwner(String kind, IView view, String plugin) {
        this(kind, view, plugin, null);
    }

    private CommandOwner(String kind, IView view, String plugin, String script) {
        this.kind = kind;
        this.view = view;
        this.plugin = plugin;
        this.script = script;
    }

    /**
     * A script file ({@code scripts/demo/platformer/lever.lua}): its commands are registered at any time and removed
     * at each new version of the file and when it is unloaded.
     */
    public static CommandOwner Script(String file) {
        if (file == null || file.isEmpty())
            throw new IllegalArgumentException("A script owner needs the file of the script");

        return new CommandOwner("script", null, null, file);
    }

    /** The file of the script, {@code null} for an owner that is not a script. */
    public String script() {
        return script;
    }

    // The plugin of this namespace: the engine for "mightylib"
    public static CommandOwner Plugin(String namespace) {
        if (Identifier.ENGINE_NAMESPACE.equals(namespace))
            return ENGINE;
        if (!Identifier.IsNamespace(namespace))
            throw new IllegalArgumentException("Invalid namespace ->" + namespace + "<- of a plugin");

        return new CommandOwner("plugin", null, namespace);
    }

    /**
     * @param kind shown by help: "scene", "window"...
     */
    public static CommandOwner Of(IView view, String kind) {
        if (view == null)
            throw new IllegalArgumentException("A view owner needs a view");

        return new CommandOwner(kind, view, null);
    }

    public String kind() {
        return kind;
    }

    // Null for the engine and the plugins
    public IView view() {
        return view;
    }

    // The namespace of the plugin ("mightylib" for the engine), null for a view
    public String plugin() {
        return plugin;
    }

    // Main thread. The view without window (tests) only becomes the current one.
    <T> T run(Supplier<T> code) {
        if (view == null)
            return code.get();

        try (Views.Scope ignored = Views.enter(view)) {
            WindowContext window = view.context();
            if (window == null)
                return code.get();

            GLContext previous = GLContext.currentOrNull();
            window.getWindow().bindWindow();
            try {
                return code.get();
            } finally {
                if (previous != null && !previous.isDestroyed())
                    previous.makeCurrent();
            }
        }
    }

    @Override
    public boolean equals(Object other) {
        if (this == other)
            return true;
        if (!(other instanceof CommandOwner))
            return false;

        CommandOwner owner = (CommandOwner) other;
        if (plugin != null)
            return plugin.equals(owner.plugin);
        if (script != null)
            return script.equals(owner.script);

        return view != null && view == owner.view && kind.equals(owner.kind);
    }

    @Override
    public int hashCode() {
        if (plugin != null)
            return plugin.hashCode();
        if (script != null)
            return script.hashCode();

        return System.identityHashCode(view) * 31 + kind.hashCode();
    }

    // Shown by help: "engine", "plugin demo", "scene"...
    @Override
    public String toString() {
        if (script != null)
            return kind + " " + script;
        return plugin != null && this != ENGINE ? kind + " " + plugin : kind;
    }
}
