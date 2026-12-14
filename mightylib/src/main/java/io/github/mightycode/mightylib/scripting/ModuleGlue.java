package io.github.mightycode.mightylib.scripting;

import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * The part of a module written in Lua ({@code registry.scripting().module("tweaks").glue(...)}): a Lua file run once
 * by the script service, after its modules are installed and before any script, in an environment of its own. It
 * writes the functions the module declares by {@code scriptFunction} (a function that takes tables or functions of
 * the script) with {@code implement(name, function)}, and talks to Java through the functions it receives as its
 * argument ({@code host}, never seen by a script). What it returns, the functions Java calls, is given to its
 * listener with the service.
 */
public final class ModuleGlue {
    /** Receives what the glue returned, once it ran in a service. Main thread of the service. */
    public interface ILoaded {
        /**
         * @param glue what the file returned, owned by the listener (released by it, or with the service)
         */
        void loaded(IScriptService service, IScriptRef glue);
    }

    private final String file;
    private final Supplier<byte[]> source;
    private final List<HostFunction> host;
    private final ILoaded loaded;

    /**
     * @param file   the name of the file in the messages and the stacks ({@code mightylib/scripting/tweaks.lua})
     * @param source its text, read when a service runs it
     * @param host   the functions of Java the glue receives (module {@code host})
     */
    public ModuleGlue(String file, Supplier<byte[]> source, List<HostFunction> host, ILoaded loaded) {
        this.file = Objects.requireNonNull(file, "file");
        this.source = Objects.requireNonNull(source, "source");
        this.host = List.copyOf(host);
        this.loaded = Objects.requireNonNull(loaded, "loaded");
    }

    public String file() {
        return file;
    }

    /** The text of the file, read at each call. */
    public byte[] source() {
        return source.get();
    }

    /** The functions of Java the glue receives; unmodifiable. */
    public List<HostFunction> host() {
        return host;
    }

    public ILoaded listener() {
        return loaded;
    }

    @Override
    public String toString() {
        return "ModuleGlue " + file;
    }
}
