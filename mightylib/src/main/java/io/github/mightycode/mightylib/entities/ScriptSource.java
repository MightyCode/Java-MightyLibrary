package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.script.ScriptData;

/**
 * Where the scripts of the entities of a world come from: the resources and the scripts of the engine of the thread
 * by default (EntityWorld.setScriptSource for a test). Main thread of the engine.
 */
final class ScriptSource {
    private final Resources resources;
    private final EntityScripts scripts;
    // Why no script runs, null when they run
    private final String unavailable;

    ScriptSource(Resources resources, EntityScripts scripts) {
        this.resources = resources;
        this.scripts = scripts;
        unavailable = scripts == null ? "no script runs" : null;
    }

    private ScriptSource(String unavailable) {
        resources = null;
        scripts = null;
        this.unavailable = unavailable;
    }

    /** The source of the engine of the thread. */
    static ScriptSource OfEngine() {
        Engine engine = Engine.currentOrNull();
        if (engine == null)
            return new ScriptSource("no engine on this thread");
        if (engine.resources() == null)
            return new ScriptSource("the engine has no resources");
        EntityScripts scripts = EntityScripts.of(engine);
        if (scripts == null)
            return new ScriptSource(EntityScripts.unavailable(engine));
        return new ScriptSource(engine.resources(), scripts);
    }

    EntityScripts scripts() {
        return scripts;
    }

    /** The resources the scripts, the sets of animations of their effects included, are read in; null for none. */
    Resources resources() {
        return resources;
    }

    String unavailable() {
        return unavailable;
    }

    /** The script of this name, {@code null} for none. */
    ScriptData data(String name) {
        if (resources == null || !resources.isExistingResource(ScriptData.class, name))
            return null;
        return resources.getResource(ScriptData.class, name);
    }
}
