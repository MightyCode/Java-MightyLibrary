package io.github.mightycode.mightylib.resources.script;

import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.SingleSourceDataType;
import io.github.mightycode.mightylib.scripting.IScriptFunction;
import io.github.mightycode.mightylib.scripting.IScriptRef;
import io.github.mightycode.mightylib.scripting.IScriptService;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.Logger;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;
import java.util.zip.CRC32;

/**
 * A script file of the resources ({@code scripts/mechanisms/lever.lua} is the script {@code mechanisms/lever}): read
 * on a worker, then run once by the script service on the main thread of the engine. It keeps the value the file
 * returns ({@code return Lever}) until it is unloaded.
 *
 * <p>The scripts a file asks with {@code require("common/effect")} are its dependencies: loaded before it without
 * being listed, and a script is run again when one it requires is reloaded. A reload runs the file again and
 * replaces its value ({@link #getVersion} changes): the handles read before are released.
 *
 * <p>A script that cannot be read, compiled or run fails as any resource (a warning with its file and line); the
 * script used in its place returns an empty table.
 */
public final class ScriptData extends SingleSourceDataType {
    /** The folder of the scripts in the sources. */
    public static final String FOLDER = "scripts";
    /** The extension of a script file. */
    public static final String EXTENSION = ".lua";

    // A service, created after the loaders: read when the script runs
    private final Supplier<IScriptService> scripts;
    // The text of a script made by the code (the one used in place of a failed script), null for a file
    private final byte[] builtIn;
    // The text of the file and the names it requires, set by the worker that read it
    private volatile byte[] source;
    private volatile List<String> requires = List.of();
    private volatile int componentsLine;
    // The sum of the text read last (sourceChanged), NO_DIGEST before the first read
    private static final long NO_DIGEST = -1;
    private volatile long sourceDigest = NO_DIGEST;

    // Main thread: what the file returned, and its functions asked so far (null for one it does not define)
    private IScriptRef value;
    private Map<String, IScriptFunction> functions = new HashMap<>();

    ScriptData(String name, Supplier<IScriptService> scripts) {
        super(TYPE_SET_UP.THREAD_THEN_MAIN_CONTEXT, name, PathOf(name));
        this.scripts = Objects.requireNonNull(scripts, "scripts");
        builtIn = null;
    }

    // A script without file, run from this text
    ScriptData(String name, byte[] text, Supplier<IScriptService> scripts) {
        super(TYPE_SET_UP.THREAD_THEN_MAIN_CONTEXT, name, "");
        this.scripts = Objects.requireNonNull(scripts, "scripts");
        builtIn = text.clone();
        componentsLine = ScriptRequires.Read(builtIn).componentsLine;
    }

    /** The path in the sources of the script of this name: {@code scripts/<name>.lua}. */
    public static String PathOf(String name) {
        return FOLDER + "/" + name + EXTENSION;
    }

    void setRead(byte[] source, List<String> requires, int componentsLine) {
        this.source = source;
        this.requires = List.copyOf(requires);
        this.componentsLine = componentsLine;
        sourceDigest = Digest(source);
    }

    private static long Digest(byte[] text) {
        CRC32 crc = new CRC32();
        crc.update(text);
        // The length too: a text of another length is another text whatever its sum
        return crc.getValue() ^ ((long) text.length << 32);
    }

    /**
     * True when the file of the script no longer holds the text read last: a reload would run another version. Reads
     * the file (a worker or a command, not each frame); false for a script made by the code or never read, and for a
     * file that cannot be read.
     */
    public boolean sourceChanged() {
        long read = sourceDigest;
        // Read: registered in its resources
        if (builtIn != null || read == NO_DIGEST)
            return false;
        try {
            return Digest(resources().sources().readBytes(path())) != read;
        } catch (IOException e) {
            Logger.Debug(Logger.CATEGORY_SCRIPTS, path() + ": cannot be read to compare with its version ("
                    + e.getMessage() + ")");
            return false;
        }
    }

    /**
     * The line where the text of the script declares the components of its entities (the first
     * {@code components =}), for the messages; 0 when it writes none.
     */
    public int componentsLine() {
        return componentsLine;
    }

    /** The names of the scripts the file requires with a name written in it, in their order; unmodifiable. */
    public List<String> requires() {
        return requires;
    }

    /**
     * What the file returned, owned by this data: never released by the caller, and released when the script is
     * unloaded or reloaded. Null while the script is not loaded, and when no script runs in the engine. Main thread.
     */
    public IScriptRef value() {
        return value;
    }

    /**
     * The function at this field of the table the file returned, owned by this data as {@link #value}: the same
     * handle at each call. Main thread.
     *
     * @return null when the file does not define it, or returned no table: a caller only calls what a script
     * defines
     */
    public IScriptFunction function(String name) {
        Objects.requireNonNull(name, "name");
        if (value == null)
            return null;
        if (functions.containsKey(name))
            return functions.get(name);

        IScriptFunction function = value.function(name);
        functions.put(name, function);
        return function;
    }

    @Override
    protected boolean internLoad() {
        byte[] text = builtIn != null ? builtIn : source;
        IScriptService service = scripts.get();
        // The script used in place of the others has no value when no script runs
        if (builtIn != null && (service == null || !service.available()))
            return true;
        if (service == null)
            throw new ResourceException(path() + ": the script service is not created yet");
        // The script of a cycle found first failed with it; the others would run with the script used in its place
        String cycle = builtIn != null ? null : findCycle();
        if (cycle != null)
            throw new ResourceException(path() + ": cycle of require (" + cycle + ")");

        try {
            value = service.load(builtIn != null ? FOLDER + "/" + getDataName() + " (built in)" : path(), text);
        } catch (ScriptException e) {
            // A resource fails on one line (file:line: reason); the stack of the script is a detail
            String message = String.valueOf(e.getMessage());
            int end = message.indexOf('\n');
            if (end >= 0 && Logger.isEnabled(ELogLevel.DEBUG, Logger.CATEGORY_SCRIPTS))
                Logger.Debug(Logger.CATEGORY_SCRIPTS, message);
            throw new ResourceException(end < 0 ? message : message.substring(0, end).trim());
        }
        // Compiled: the text is read again by a reload
        source = null;
        return true;
    }

    // The path of the require that comes back to this script ("a -> b -> a"), null when none does
    private String findCycle() {
        List<String> path = new ArrayList<>();
        path.add(getDataName());
        return reaches(this, path, new HashSet<>()) ? String.join(" -> ", path) : null;
    }

    private boolean reaches(ScriptData current, List<String> path, Set<String> visited) {
        for (String name : current.requires) {
            if (name.equals(getDataName())) {
                path.add(name);
                return true;
            }
            if (!visited.add(name))
                continue;

            ScriptData next = resources().getResource(ScriptData.class, name);
            if (next == null)
                continue;
            path.add(name);
            if (reaches(next, path, visited))
                return true;
            path.remove(path.size() - 1);
        }
        return false;
    }

    @Override
    protected void internUnload() {
        // Unloaded for good (not the previous version of a reload, given back by its copy): the service forgets what
        // the file declared
        IScriptService service = scripts.get();
        if (value != null && service != null && builtIn == null
                && resources().isExistingResource(ScriptData.class, getDataName())
                && resources().getResource(ScriptData.class, getDataName()) == this)
            service.unloaded(path());
        for (IScriptFunction function : functions.values()) {
            if (function != null)
                function.release();
        }
        functions.clear();
        if (value != null)
            value.release();
        value = null;
    }

    @Override
    protected void internCancelPreload() {
        source = null;
    }

    @Override
    protected DataType createReloadCopy() {
        return builtIn != null ? null : new ScriptData(getDataName(), scripts);
    }

    @Override
    protected void swapContent(DataType copy) {
        ScriptData other = (ScriptData) copy;
        byte[] otherSource = other.source;
        other.source = source;
        source = otherSource;
        List<String> otherRequires = other.requires;
        other.requires = requires;
        requires = otherRequires;
        int otherComponentsLine = other.componentsLine;
        other.componentsLine = componentsLine;
        componentsLine = otherComponentsLine;
        long otherDigest = other.sourceDigest;
        other.sourceDigest = sourceDigest;
        sourceDigest = otherDigest;
        IScriptRef otherValue = other.value;
        other.value = value;
        value = otherValue;
        Map<String, IScriptFunction> otherFunctions = other.functions;
        other.functions = functions;
        functions = otherFunctions;
    }

    @Override
    protected void describeDetails(JSONObject details) {
        details.put("requires", requires);
        details.put("hasValue", value != null && !value.isReleased());
        // The functions the engine asked so far, and whether the script defines them
        JSONObject asked = new JSONObject();
        List<String> names = new ArrayList<>(functions.keySet());
        names.sort(null);
        for (String name : names)
            asked.put(name, functions.get(name) != null);
        details.put("functions", asked);
    }

    /**
     * The value of the script of this name for a script that requires it, as the script service asks it.
     *
     * @throws ScriptException with the reason, written for who wrote the script: a name that is refused, no script
     *                         of this name, a script that is not loaded
     */
    public static IScriptRef Require(Resources resources, String name) {
        String refusal = ScriptRequires.Refusal(name);
        if (refusal != null)
            throw new ScriptException(Quoted(name) + ": " + refusal);

        ScriptData script = resources.getResource(ScriptData.class, name);
        if (script == null)
            throw new ScriptException(Quoted(name) + ": no script " + PathOf(name));
        if (script.isLoaded())
            return script.value;
        // Its failure was reported when it failed: the script used in its place, as for any resource
        if (script.hasFailed()) {
            ScriptData fallback = resources.getFallback(ScriptData.class);
            return fallback == null ? null : fallback.value;
        }
        throw new ScriptException(Quoted(name) + ": the script " + PathOf(name) + " is not loaded. A script "
                + "is loaded before the ones that require it when its name is written as a plain string in "
                + "require; a name that is computed needs the script listed in a batch");
    }

    static String Quoted(String name) {
        return "require(\"" + name + "\")";
    }
}
