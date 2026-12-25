package io.github.mightycode.mightylib.resources.script;

import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.ResourceLoader;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.particles.ParticleEffectData;
import io.github.mightycode.mightylib.resources.sound.MusicData;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.resources.source.SourceEntry;
import io.github.mightycode.mightylib.scripting.IScriptService;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * The scripts: every scripts/**.lua of the sources, named after its path in the folder without the extension
 * ("scripts/mechanisms/lever.lua" is "mechanisms/lever"). The script used in place of one that failed returns an
 * empty table, read-only (a write is an error of the script that writes).
 */
public final class ScriptDataLoader extends ResourceLoader {
    // An empty table, read-only: every script that requires a failed one receives it (rawset aside)
    private static final byte[] FALLBACK = ("return setmetatable({}, {__metatable = false, __newindex = function()"
            + " error(\"the value of a script that failed (its fallback) is read-only\", 2) end})")
            .getBytes(StandardCharsets.UTF_8);

    private final Supplier<IScriptService> scripts;

    /**
     * @param scripts the script service of the engine, read when a script runs (the services are created after the
     *                registration of the plugins)
     */
    public ScriptDataLoader(Supplier<IScriptService> scripts) {
        this.scripts = Objects.requireNonNull(scripts, "scripts");
    }

    @Override
    public Class<? extends DataType> getType() {
        return ScriptData.class;
    }

    @Override
    public String getResourceNameType() {
        return "ScriptData";
    }

    @Override
    public void create(Map<String, DataType> data) {
        explore(data, ScriptData.FOLDER);
    }

    private void explore(Map<String, DataType> data, String folder) {
        for (SourceEntry entry : resources().sources().list(folder)) {
            if (entry.isFolder()) {
                explore(data, entry.path());
                continue;
            }

            String path = entry.path();
            if (!path.endsWith(ScriptData.EXTENSION))
                continue;

            String name = path.substring(ScriptData.FOLDER.length() + 1,
                    path.length() - ScriptData.EXTENSION.length());
            data.putIfAbsent(name, new ScriptData(name, scripts));
        }
    }

    @Override
    public void fileDetected(Map<String, DataType> data, String currentPath, String name) {}

    @Override
    public String filterFile(String path) {
        return null;
    }

    @Override
    public DataType createFallback() {
        return new ScriptData(Resources.FALLBACK_NAME, FALLBACK, scripts);
    }

    // On a worker: the text, the scripts it requires as dependencies, loaded before it runs, and what it creates
    @Override
    public void initWithFile(DataType dataType) {
        if (!(dataType instanceof ScriptData))
            return;

        ScriptData script = (ScriptData) dataType;
        Resources resources = resources();
        byte[] source;
        try {
            source = resources.sources().readBytes(script.path());
        } catch (IOException e) {
            throw new ResourceException(script.path() + ": cannot be read", e);
        }

        List<String> names = new ArrayList<>();
        ScriptRequires.Parsed parsed = ScriptRequires.Read(source);
        for (ScriptRequires.Require require : parsed.requires) {
            String where = script.path() + ":" + require.line + ": " + ScriptData.Quoted(require.name) + ": ";
            String refusal = ScriptRequires.Refusal(require.name);
            if (refusal != null)
                throw new ResourceException(where + refusal);
            ScriptData required = resources.getResource(ScriptData.class, require.name);
            if (required == null)
                throw new ResourceException(where + "no script " + ScriptData.PathOf(require.name));
            if (names.contains(require.name))
                continue;

            names.add(require.name);
            script.addDependency(required);
        }
        // What the script names to create entities, the sounds, the musics and the particle effects it plays, loaded
        // along with it (never waited for by it: a script may create itself); a name no resource has is left to the
        // call, which says so at its line
        // (a data removed from the registry between the two reads is a name no resource has)
        for (ScriptRequires.Require spawn : parsed.spawns) {
            if (ScriptRequires.Refusal(spawn.name) != null
                    || !resources.isExistingResource(ScriptData.class, spawn.name))
                continue;
            ScriptData created = resources.getResource(ScriptData.class, spawn.name);
            if (created != null)
                script.addLooseDependency(created);
        }
        for (ScriptRequires.Require set : parsed.sets) {
            if (!resources.isExistingResource(AnimationSetData.class, set.name))
                continue;
            AnimationSetData played = resources.getResource(AnimationSetData.class, set.name);
            if (played != null)
                script.addLooseDependency(played);
        }
        for (ScriptRequires.Require sound : parsed.sounds) {
            if (!resources.isExistingResource(SoundData.class, sound.name))
                continue;
            SoundData heard = resources.getResource(SoundData.class, sound.name);
            if (heard != null)
                script.addLooseDependency(heard);
        }
        for (ScriptRequires.Require music : parsed.musics) {
            if (!resources.isExistingResource(MusicData.class, music.name))
                continue;
            MusicData heard = resources.getResource(MusicData.class, music.name);
            if (heard != null)
                script.addLooseDependency(heard);
        }
        for (ScriptRequires.Require particles : parsed.particles) {
            if (!resources.isExistingResource(ParticleEffectData.class, particles.name))
                continue;
            ParticleEffectData emitted = resources.getResource(ParticleEffectData.class, particles.name);
            if (emitted != null)
                script.addLooseDependency(emitted);
        }
        script.setRead(source, names, parsed.componentsLine);
    }
}
