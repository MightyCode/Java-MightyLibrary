package io.github.mightycode.mightylibdemo.scenes.luascripts;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.resources.script.ScriptData;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.IScriptFunction;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.EngineLog;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;

/**
 * What LuaScripts2D asks to its scripts, without anything drawn: at each tick, the position of each sprite from the
 * function position(index, time) of the script demo/orbits (two values returned), and on demand the two mistakes of
 * demo/faulty. The scripts are those of the batch {@link #BATCH}, loaded by who makes this object.
 *
 * <p>The function is asked again when the script is reloaded (its version changes), and a script whose call failed is
 * left alone until then: its error is reported once, not at each tick.
 */
public final class LuaOrbits {
    public static final String BATCH = "luascripts";
    public static final String ORBITS = "demo/orbits";
    public static final String FAULTY = "demo/faulty";
    public static final int COUNT = 6;

    private final ScriptData orbits;
    private final ScriptData faulty;
    private final EngineLog log;
    private final ILogListener listener = this::logged;

    // Pixels from the center of the orbits
    private final float[] x = new float[COUNT];
    private final float[] y = new float[COUNT];
    private double time;

    // The function of the version of the script it was read from; null when the script does not define it
    private IScriptFunction position;
    private int version = -1;
    private boolean failed;

    private int errors;
    private String lastError = "";

    /** @param engine the engine whose resources hold the scripts, on its main thread */
    public LuaOrbits(Engine engine) {
        orbits = script(engine, ORBITS);
        faulty = script(engine, FAULTY);
        log = engine.log();
        // The errors of the scripts go to the log: the last one is kept to be shown
        log.addListener(listener);
    }

    private static ScriptData script(Engine engine, String name) {
        ScriptData script = engine.resources().getResource(ScriptData.class, name);
        if (script == null)
            throw new IllegalStateException("No script " + ScriptData.PathOf(name) + " in the resources");
        return script;
    }

    private void logged(LogEntry entry) {
        if (entry.level() != ELogLevel.ERROR || !Logger.CATEGORY_SCRIPTS.equals(entry.category()))
            return;

        ++errors;
        // The first line: the file, the line and the reason; the stack of the script follows in the log
        String message = entry.message();
        int end = message.indexOf('\n');
        lastError = end < 0 ? message : message.substring(0, end);
    }

    /** Asks the position of each sprite to the script, `seconds` later. */
    public void tick(float seconds) {
        time += seconds;
        if (orbits.getVersion() != version) {
            version = orbits.getVersion();
            position = orbits.function("position");
            failed = false;
        }
        if (position == null || failed)
            return;

        for (int index = 0; index < COUNT; ++index) {
            // The scripts count from 1
            IScriptCall call = position.call().arg((long) index + 1).arg(time);
            if (!call.invoke(2)) {
                failed = true;
                return;
            }
            x[index] = (float) call.number(0);
            y[index] = (float) call.number(1);
        }
    }

    /** The position of the sprite `index` (from 0), in pixels from the center of the orbits. */
    public float x(int index) {
        return x[index];
    }

    public float y(int index) {
        return y[index];
    }

    /** True while the script gives the positions: loaded, with its function, and its last call succeeded. */
    public boolean isRunning() {
        return position != null && !failed;
    }

    /** Calls the function of demo/faulty that reads a field of nothing. False: the call failed, as expected. */
    public boolean runFaulty() {
        return invoke("fail");
    }

    /** Calls the function of demo/faulty that never ends: stopped by the budget of a call. False as well. */
    public boolean runForever() {
        return invoke("forever");
    }

    private boolean invoke(String name) {
        IScriptFunction function = faulty.function(name);
        return function != null && function.invoke();
    }

    /** The errors of scripts logged since this object was made. */
    public int errors() {
        return errors;
    }

    /** The first line of the last one, empty before the first. */
    public String lastError() {
        return lastError;
    }

    /** Stops listening to the log. The scripts belong to their batch. */
    public void close() {
        log.removeListener(listener);
    }
}
