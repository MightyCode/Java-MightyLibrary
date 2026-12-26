package io.github.mightycode.mightylib.resources.script;

import io.github.mightycode.mightylib.algorithms.OutputCapture;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.main.WorkersTestAccess;
import io.github.mightycode.mightylib.resources.DataTypeTestAccess;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.internal.BatchLoader;
import io.github.mightycode.mightylib.resources.particles.ParticleEffectData;
import io.github.mightycode.mightylib.resources.particles.ParticleEffectLoader;
import io.github.mightycode.mightylib.resources.sound.MusicData;
import io.github.mightycode.mightylib.resources.sound.MusicLoader;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.resources.sound.SoundLoader;
import io.github.mightycode.mightylib.resources.source.ClasspathSource;
import io.github.mightycode.mightylib.resources.source.FolderSource;
import io.github.mightycode.mightylib.resources.source.ResourceSources;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.IScriptFunction;
import io.github.mightycode.mightylib.scripting.IScriptRef;
import io.github.mightycode.mightylib.scripting.internal.LuaScriptService;
import io.github.mightycode.mightylib.scripting.internal.ScriptTestAccess;
import io.github.mightycode.mightylib.sounds.SilentSoundDevice;
import io.github.mightycode.mightylib.sounds.SoundBenchEngine;
import io.github.mightycode.mightylib.sounds.SoundService;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.Logger;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.OutputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * The scripts as resources, on a real Lua service without engine: names, value and functions of a file, require
 * (order of loading, shared value, refusals, cycle), failures and their fallback, sources, unload and reload.
 */
@ExtendWith(BareEngineExtension.class)
class ScriptDataTest {
    private static final long TIMEOUT_MILLISECONDS = 10_000;

    private interface IAction {
        void run() throws Exception;
    }

    @TempDir
    Path folder;

    private LuaScriptService service;
    private Resources resources;

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
        WorkersTestAccess.ensureThreads(2);
        service = ScriptTestAccess.open();
    }

    @AfterEach
    void tearDown() {
        if (resources != null)
            resources.unload();
        service.terminate();
    }

    // ---- Helpers ----

    private static void write(Path file, String content) throws IOException {
        Files.createDirectories(file.getParent());
        Files.write(file, content.getBytes(StandardCharsets.UTF_8));
    }

    private void script(String name, String source) throws IOException {
        write(folder.resolve("scripts/" + name + ".lua"), source);
    }

    private void batch(String name, String... scripts) throws IOException {
        StringBuilder list = new StringBuilder();
        for (String script : scripts)
            list.append(list.length() > 0 ? "," : "").append('"').append(script).append('"');
        write(folder.resolve("batchs/" + name + ".batch"),
                "{\"batchs\":[{\"type\":\"ScriptData\",\"files\":[" + list + "],\"regex\":[]}]}");
    }

    // The scripts written so far become the data of a Resources on the folder of the test
    private void start() throws IOException {
        start(ResourceSources.builder().add(ResourceSources.GAME_OWNER, new FolderSource(folder)).build());
    }

    private void start(ResourceSources sources) throws IOException {
        // The first batch and that of the engine are empty: only the fallback at first
        write(folder.resolve("batchs/start.batch"), "{\"batchs\":[]}");
        write(folder.resolve("batchs/" + EngineResources.ENGINE_BATCH + ".batch"), "{\"batchs\":[]}");
        resources = new Resources(new Resources.BatchResourcesMethod("start"), 2, sources,
                List.of(new ScriptDataLoader(() -> service), new BatchLoader(), new SoundLoader(),
                        new MusicLoader(), new ParticleEffectLoader()));
        resources.setSoundBuffers(new SoundService(null, null, new SilentSoundDevice(), 1));
        resources.init();
        resources.load();
        service.setRequire(name -> ScriptData.Require(resources, name));
    }

    private void pumpUntil(BooleanSupplier done) throws InterruptedException {
        long end = System.currentTimeMillis() + TIMEOUT_MILLISECONDS;
        while (!resources.finishedCurrentLoading() || !done.getAsBoolean()) {
            if (System.currentTimeMillis() > end)
                fail("Scripts still loading after " + TIMEOUT_MILLISECONDS + " ms");
            resources.process(2);
            MainThreadTestAccess.processAll();
            Thread.sleep(1);
        }
        MainThreadTestAccess.processAll();
    }

    private void load(String batchName) throws InterruptedException {
        resources.loadBatch(batchName);
        pumpUntil(() -> true);
    }

    // Start, then load a batch of these scripts
    private void startAndLoad(String... scripts) throws Exception {
        batch("game", scripts);
        start();
        load("game");
    }

    private ScriptData data(String name) {
        ScriptData data = resources.getResource(ScriptData.class, name);
        assertNotNull(data, "script " + name);
        return data;
    }

    // What the function of this script returns, a text
    private String call(String script, String function) {
        IScriptFunction handle = data(script).function(function);
        assertNotNull(handle, script + "." + function);
        IScriptCall call = handle.call();
        assertTrue(call.invoke(1));
        return call.string(0);
    }

    // The warnings of the resources the action logs, nothing of it printed
    private static List<String> warningsOf(IAction action) {
        List<String> warnings = new CopyOnWriteArrayList<>();
        ILogListener listener = entry -> {
            if (entry.level() == ELogLevel.WARNING && Logger.CATEGORY_RESOURCES.equals(entry.category()))
                warnings.add(entry.message());
        };
        Logger.AddListener(listener);
        try {
            OutputCapture.of(() -> OutputCapture.errorsOf(() -> {
                try {
                    action.run();
                } catch (RuntimeException e) {
                    throw e;
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            }));
        } finally {
            Logger.RemoveListener(listener);
        }
        return warnings;
    }

    private static void assertOneWarning(List<String> warnings, String... parts) {
        assertEquals(1, warnings.size(), warnings.toString());
        for (String part : parts)
            assertTrue(warnings.get(0).contains(part), "\"" + part + "\" in: " + warnings.get(0));
    }

    // ---- Names, value, functions ----

    @Test
    void aScriptIsNamedByItsPathUnderScripts() throws Exception {
        script("mechanisms/lever", "return {kind = function() return \"mechanism\" end}");
        script("doors/lever", "return {kind = function() return \"door\" end}");
        script("root", "return {}");
        write(folder.resolve("scripts/notes.txt"), "not a script");
        write(folder.resolve("other/outside.lua"), "return {}");
        startAndLoad("mechanisms/lever", "doors/lever");

        List<String> names = resources.getResourceNames(ScriptData.class);
        assertTrue(names.containsAll(List.of("mechanisms/lever", "doors/lever", "root")), names.toString());
        assertFalse(names.contains("notes"));
        assertFalse(names.contains("outside"));
        assertEquals("scripts/mechanisms/lever.lua", data("mechanisms/lever").path());
        assertEquals("mechanism", call("mechanisms/lever", "kind"));
        assertEquals("door", call("doors/lever", "kind"));
        assertSame(data("doors/lever"), resources.getResourceByPath(ScriptData.class, "scripts/doors/lever.lua"));
    }

    @Test
    void theValueOfTheFileAndItsFunctions() throws Exception {
        script("lever", "local Lever = {speed = 2}\nfunction Lever.name() return \"lever\" end\nreturn Lever");
        script("silent", "local unused = 1");
        script("number", "return 42");
        startAndLoad("lever", "silent", "number");

        ScriptData lever = data("lever");
        assertNotNull(lever.value());
        assertFalse(lever.value().isReleased());
        assertEquals("lever", call("lever", "name"));
        // Owned by the data: the same handle at each call
        assertSame(lever.function("name"), lever.function("name"));
        // Not a function, not defined: a caller only calls what a script defines
        assertNull(lever.function("speed"));
        assertNull(lever.function("missing"));
        assertNull(lever.function("missing"));

        // A file that returns nothing, or no table, is loaded and has no function
        assertTrue(data("silent").isLoaded());
        assertNull(data("silent").function("name"));
        assertTrue(data("number").isLoaded());
        assertNull(data("number").function("name"));

        JSONObject details = new JSONObject();
        DataTypeTestAccess.describeDetails(lever, details);
        assertTrue(details.getBoolean("hasValue"));
        assertTrue(details.getJSONObject("functions").getBoolean("name"));
        assertFalse(details.getJSONObject("functions").getBoolean("missing"));
    }

    @Test
    void aScriptNotLoadedHasNoValue() throws Exception {
        script("lever", "return {name = function() return \"lever\" end}");
        batch("game", "lever");
        start();

        assertFalse(data("lever").isLoaded());
        assertNull(data("lever").value());
        assertNull(data("lever").function("name"));
    }

    // ---- require ----

    @Test
    void aRequiredScriptIsLoadedFirstWithoutBeingListed() throws Exception {
        script("common/effect", "return {name = \"effect\"}");
        script("common/base", "local effect = require(\"common/effect\")\nreturn {name = \"base of \" .. effect.name}");
        script("lever", "local base = require(\"common/base\")\nlocal effect = require 'common/effect'\n"
                + "return {name = function() return base.name .. \", \" .. effect.name end}");
        startAndLoad("lever");

        assertEquals("base of effect, effect", call("lever", "name"));
        assertEquals(List.of("common/base", "common/effect"), data("lever").requires());
        assertTrue(data("common/base").isLoaded());
        assertTrue(data("common/effect").isLoaded());

        // No longer wanted once the script that requires them is unloaded
        resources.unloadBatch("game");
        pumpUntil(() -> true);
        assertFalse(data("common/base").isLoaded());
        assertFalse(data("common/effect").isLoaded());
    }

    @Test
    void theMusicsAScriptNamesAreLoadedWithIt() throws Exception {
        for (String name : List.of("base", "other"))
            SoundBenchEngine.write(folder, name, 0.1f);
        write(folder.resolve("musics/cave.music"), "{\"layers\": [{\"name\": \"base\", \"sound\": \"base\"}]}");
        script("room", "local Room = {}\nfunction Room:enter() music.play(\"cave\"); music.play(\"other\") end\n"
                + "return Room");
        startAndLoad("room");
        pumpUntil(() -> resources.getResource(MusicData.class, "cave").isLoaded());
        assertTrue(data("room").isLoaded(), "a name no music has is left to the call");

        resources.unloadBatch("game");
        pumpUntil(() -> true);
        assertFalse(resources.getResource(MusicData.class, "cave").isLoaded());
    }

    @Test
    void theParticleEffectsAScriptNamesAreLoadedWithIt() throws Exception {
        for (String name : List.of("spark", "smoke", "other"))
            write(folder.resolve("particles/" + name + ".particles"), "{\"emitters\": {\"a\": {\"burst\": 1}}}");
        script("torch", "local Torch = {}\nTorch.components = {particles = {effect = \"smoke\"}}\n"
                + "function Torch:hit() self:burst(\"spark\", 0, 0); self:burst(\"absent\", 0, 0) end\nreturn Torch");
        startAndLoad("torch");
        pumpUntil(() -> resources.getResource(ParticleEffectData.class, "spark").isLoaded()
                && resources.getResource(ParticleEffectData.class, "smoke").isLoaded());
        assertTrue(data("torch").isLoaded(), "a name no effect has is left to the call");
        assertFalse(resources.getResource(ParticleEffectData.class, "other").isLoaded());
    }

    @Test
    void theSoundsAScriptNamesAreLoadedWithIt() throws Exception {
        for (String name : List.of("hum", "pull", "drip1", "drip2", "other"))
            SoundBenchEngine.write(folder, name, 0.1f);
        write(folder.resolve("sounds/drip.sound"), "{\"variants\": [\"drip1\", \"drip2\"]}");
        script("lever", "local Lever = {}\nLever.components = {sound = {name = \"hum\"}}\n"
                + "function Lever:pull() self:playSound(\"pull\"); sound.playAt(\"drip\", 0, 0) end\n"
                + "function Lever:wrong() sound.play(\"absent\") end\nreturn Lever");
        startAndLoad("lever");
        pumpUntil(() -> resources.getResource(SoundData.class, "drip").isLoaded());

        assertTrue(data("lever").isLoaded(), "a name no sound has is left to the call");
        assertTrue(resources.getResource(SoundData.class, "hum").isLoaded());
        assertTrue(resources.getResource(SoundData.class, "pull").isLoaded());
        assertTrue(resources.getResource(SoundData.class, "drip2").isLoaded(), "a variant of the sound named");
        assertFalse(resources.getResource(SoundData.class, "other").isLoaded());

        resources.unloadBatch("game");
        pumpUntil(() -> true);
        assertFalse(resources.getResource(SoundData.class, "hum").isLoaded());
        assertFalse(resources.getResource(SoundData.class, "drip2").isLoaded());
    }

    @Test
    void twoRequiresGiveTheSameValueOfAFileRunOnce() throws Exception {
        script("shared", "return {count = 0}");
        script("first", "local shared = require(\"shared\")\nshared.count = shared.count + 1\n"
                + "return {count = function() return tostring(shared.count) end}");
        script("second", "local shared = require(\"shared\")\nshared.count = shared.count + 1\n"
                + "return {count = function() return tostring(shared.count) end}");
        startAndLoad("first", "second");

        assertEquals("2", call("first", "count"));
        assertEquals("2", call("second", "count"));
    }

    @Test
    void aComputedNameGivesAScriptThatIsLoaded() throws Exception {
        script("common/effect", "return {name = \"effect\"}");
        script("lever", "local folder = \"common/\"\nlocal effect = require(folder .. \"effect\")\n"
                + "return {name = function() return effect.name end}");
        batch("common", "common/effect");
        batch("game", "lever");
        start();
        load("common");
        load("game");

        assertEquals(List.of(), data("lever").requires());
        assertEquals("effect", call("lever", "name"));
    }

    @Test
    void aComputedNameOfAScriptNotLoadedSaysWhatToWrite() throws Exception {
        script("common/effect", "return {name = \"effect\"}");
        script("lever", "local folder = \"common/\"\n\nlocal effect = require(folder .. \"effect\")\nreturn {}");
        batch("game", "lever");
        start();

        List<String> warnings = warningsOf(() -> load("game"));

        assertOneWarning(warnings, "ScriptData lever failed", "scripts/lever.lua:3:", "require(\"common/effect\")",
                "scripts/common/effect.lua is not loaded", "plain string", "batch");
        assertTrue(data("lever").hasFailed());
    }

    @Test
    void aRefusedNameSaysHowToWriteIt() throws Exception {
        script("common/effect", "return {}");
        script("dotted", "\nlocal effect = require(\"common.effect\")\nreturn {}");
        script("extension", "local effect = require(\"common/effect.lua\")\nreturn {}");
        script("computed", "local name = \"common\" .. \".effect\"\nlocal effect = require(name)\nreturn {}");
        script("parent", "local effect = require(\"../secret\")\nreturn {}");
        script("absent", "local effect = require(\"common/missing\")\nreturn {}");
        script("absentComputed", "local effect = require(\"common/\" .. \"missing\")\nreturn {}");
        batch("dotted", "dotted");
        batch("extension", "extension");
        batch("computed", "computed");
        batch("parent", "parent");
        batch("absent", "absent");
        batch("absentComputed", "absentComputed");
        start();

        assertOneWarning(warningsOf(() -> load("dotted")), "scripts/dotted.lua:2:", "require(\"common.effect\")",
                "write require(\"common/effect\")");
        assertOneWarning(warningsOf(() -> load("extension")), "scripts/extension.lua:1:",
                "write require(\"common/effect\")");
        assertOneWarning(warningsOf(() -> load("computed")), "scripts/computed.lua:2:",
                "write require(\"common/effect\")");
        assertOneWarning(warningsOf(() -> load("parent")), "scripts/parent.lua:1:", "'..' is refused");
        assertOneWarning(warningsOf(() -> load("absent")), "scripts/absent.lua:1:",
                "no script scripts/common/missing.lua");
        assertOneWarning(warningsOf(() -> load("absentComputed")), "scripts/absentComputed.lua:1:",
                "no script scripts/common/missing.lua");
    }

    @Test
    void theScriptsOfACycleFailAndTheCycleIsListed() throws Exception {
        script("a", "local b = require(\"b\")\nreturn {}");
        script("b", "local c = require(\"c\")\nreturn {}");
        script("c", "local a = require(\"a\")\nreturn {}");
        script("self", "local self = require(\"self\")\nreturn {}");
        script("user", "local a = require(\"a\")\nreturn {name = function() return \"user\" end}");
        batch("game", "a", "b", "c");
        batch("self", "self");
        batch("user", "user");
        start();

        List<String> warnings = warningsOf(() -> load("game"));
        assertEquals(3, warnings.size(), warnings.toString());
        for (String logged : warnings) {
            // The script that finds the cycle is failed by the resources, which name the type of each data
            String warning = logged.replace("ScriptData ", "");
            assertTrue(warning.contains("cycle"), warning);
            assertTrue(warning.contains("a -> b -> c -> a") || warning.contains("b -> c -> a -> b")
                    || warning.contains("c -> a -> b -> c"), warning);
        }
        assertTrue(data("a").hasFailed());
        assertTrue(data("b").hasFailed());
        assertTrue(data("c").hasFailed());

        assertOneWarning(warningsOf(() -> load("self")), "ScriptData self failed", "cycle", "self -> ScriptData self");

        // A script outside of the cycle goes on with the script used in place of the failed one
        assertEquals(List.of(), warningsOf(() -> load("user")));
        assertEquals("user", call("user", "name"));
    }

    // ---- Failures ----

    @Test
    void aFileThatFailsIsReplacedAndReportedWithItsLine() throws Exception {
        script("syntax", "local a = 1\nlocal b = = 2\nreturn {}");
        script("runtime", "local a = 1\n\nerror(\"boom\")");
        script("undeclared", "return {value = missingGlobal}");
        Files.createDirectories(folder.resolve("scripts"));
        Files.write(folder.resolve("scripts/compiled.lua"), new byte[] {0x1B, 'L', 'u', 'a', 0x54});
        script("endless", "local i = 0\nwhile true do i = i + 1 end");
        script("user", "local broken = require(\"syntax\")\nreturn {kind = function() return type(broken) end,"
                + "empty = function() return tostring(next(broken) == nil) end,"
                + "write = function() local ok, e = pcall(function() broken.x = 1 end) return tostring(e) end}");
        for (String name : List.of("syntax", "runtime", "undeclared", "compiled", "endless", "user"))
            batch(name, name);
        start();
        service.budgetTweak().set(100_000);

        assertOneWarning(warningsOf(() -> load("syntax")), "ScriptData syntax failed", "scripts/syntax.lua:2:",
                "its fallback is used");
        // One line: the stack of the script is left to the DEBUG level of the scripts
        assertOneWarning(warningsOf(() -> load("runtime")),
                "ScriptData runtime failed: scripts/runtime.lua:3: boom, its fallback is used");
        assertOneWarning(warningsOf(() -> load("undeclared")), "scripts/undeclared.lua:1:", "missingGlobal");
        assertOneWarning(warningsOf(() -> load("compiled")), "scripts/compiled.lua", "compiled code is refused");
        assertOneWarning(warningsOf(() -> load("endless")), "scripts/endless.lua:2:", "ran too long");

        ScriptData syntax = data("syntax");
        assertTrue(syntax.hasFailed());
        assertFalse(syntax.isLoaded());
        assertNull(syntax.value());
        // The script used in its place returns an empty table: no function
        ScriptData fallback = resources.getFallback(ScriptData.class);
        assertSame(fallback, resources.usable(ScriptData.class, syntax));
        assertNotNull(fallback.value());
        assertNull(fallback.function("anything"));

        // A script that requires it receives that empty table
        assertEquals(List.of(), warningsOf(() -> load("user")));
        assertEquals("table", call("user", "kind"));
        assertEquals("true", call("user", "empty"));
        // Read-only: shared by every script that requires a failed one, what one writes the others would read
        String written = call("user", "write");
        assertTrue(written.contains("read-only") && written.contains("scripts/user.lua:"), written);
        assertEquals("true", call("user", "empty"));
    }

    @Test
    void aFileThatFailsIsAnExceptionInStrictMode() throws Exception {
        script("broken", "return {");
        batch("game", "broken");
        start();
        resources.setStrict(true);

        IllegalStateException failure = assertThrows(IllegalStateException.class, () -> load("game"));

        assertTrue(failure.getMessage().contains("ScriptData broken failed"), failure.getMessage());
        assertTrue(failure.getMessage().contains("scripts/broken.lua:1:"), failure.getMessage());
        resources.setStrict(false);
    }

    // ---- Sources ----

    @Test
    void aHigherSourceReplacesTheScript() throws Exception {
        script("lever", "return {name = function() return \"game\" end}");
        script("only", "local lever = require(\"lever\")\nreturn {name = function() return \"only\" end}");
        Path mod = folder.resolve("mod");
        write(mod.resolve("scripts/lever.lua"), "return {name = function() return \"mod\" end}");
        write(mod.resolve("scripts/added.lua"), "return {name = function() return \"added\" end}");
        batch("game", "lever", "only", "added");
        start(ResourceSources.builder().add(ResourceSources.GAME_OWNER, new FolderSource(folder))
                .add("mod", new FolderSource(mod)).build());
        load("game");

        assertEquals("mod", call("lever", "name"));
        assertEquals("only", call("only", "name"));
        assertEquals("added", call("added", "name"));
    }

    @Test
    void aScriptOfAJar() throws Exception {
        Path jar = folder.resolve("plugin.jar");
        try (OutputStream file = Files.newOutputStream(jar); ZipOutputStream zip = new ZipOutputStream(file)) {
            for (String entry : List.of("assets/", "assets/plugin/", "assets/plugin/scripts/",
                    "assets/plugin/scripts/packed/")) {
                zip.putNextEntry(new ZipEntry(entry));
                zip.closeEntry();
            }
            zip.putNextEntry(new ZipEntry("assets/plugin/scripts/packed/effect.lua"));
            zip.write("return {name = \"packed\"}".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        script("lever", "local effect = require(\"packed/effect\")\nreturn {name = function() return effect.name end}");
        batch("game", "lever");

        try (URLClassLoader loader = new URLClassLoader(new URL[] {jar.toUri().toURL()}, null)) {
            ResourceSources sources = ResourceSources.builder()
                    .add("plugin", new ClasspathSource(loader, "assets/plugin/"))
                    .add(ResourceSources.GAME_OWNER, new FolderSource(folder)).build();
            try {
                start(sources);
                load("game");

                assertEquals("packed", call("lever", "name"));
                assertTrue(data("packed/effect").isLoaded());
            } finally {
                resources.unload();
                resources = null;
                sources.close();
            }
        }
    }

    // ---- Unload, reload ----

    @Test
    void theSourceChangedIsTheTextOfTheFileAgainstItsReading() throws Exception {
        script("lever", "return {}");
        startAndLoad("lever");
        assertFalse(data("lever").sourceChanged(), "just read");

        script("lever", "return {}");
        assertFalse(data("lever").sourceChanged(), "written again, the same text");

        script("lever", "return {on = true}");
        assertTrue(data("lever").sourceChanged());

        resources.reload(data("lever"));
        pumpUntil(() -> true);
        assertFalse(data("lever").sourceChanged(), "read again");

        Files.delete(folder.resolve("scripts/lever.lua"));
        assertFalse(data("lever").sourceChanged(), "a file that cannot be read");
    }

    // A script creates entities of another one, which creates entities of the first, and of itself: no script waits
    // for another, all are loaded without being listed, and unloaded once nothing else wants one of them
    @Test
    void theScriptsNamedBySpawnAreLoadedAlongEvenInACycle() throws Exception {
        script("mobs/spitter", "return {shoot = function(self) return self:spawn(\"mobs/spit\", 0, 0) end}");
        script("mobs/spit", "return {split = function(self)\n self:spawn(\"mobs/spit\", 1, 0)\n"
                + " self:spawn('mobs/spitter', 2, 0)\n self:spawn(\"mobs/nowhere\", 0, 0) end}");
        script("room", "local unused = require(\"mobs/spitter\")\nreturn {name = \"room\"}");
        batch("room", "room");
        batch("spit", "mobs/spit");
        startAndLoad("mobs/spitter");

        assertTrue(data("mobs/spitter").isLoaded());
        assertTrue(data("mobs/spit").isLoaded(), "named by spawn: loaded without being listed");
        assertFalse(data("mobs/spit").hasFailed(), "a name no script has is left to the call");

        resources.unloadBatch("game");
        pumpUntil(() -> true);
        assertFalse(data("mobs/spitter").isLoaded(), "the cycle keeps nothing");
        assertFalse(data("mobs/spit").isLoaded());

        // What waits for a script (a require) waits for what the script creates too
        resources.loadBatch("room");
        pumpUntil(() -> data("room").isLoaded());
        assertTrue(data("mobs/spit").isLoaded(), "loaded before the script that requires its creator");

        // Wanted by two: kept by the one that stays, through the cycle
        resources.loadBatch("spit");
        pumpUntil(() -> true);
        resources.unloadBatch("room");
        pumpUntil(() -> true);
        assertFalse(data("room").isLoaded());
        assertTrue(data("mobs/spit").isLoaded());
        assertTrue(data("mobs/spitter").isLoaded(), "still created by the spit that stays");
        resources.unloadBatch("spit");
        pumpUntil(() -> true);
        assertFalse(data("mobs/spit").isLoaded());
        assertFalse(data("mobs/spitter").isLoaded());
    }

    // A module creates the script that requires it (directly, or through a third one): the script does not wait for
    // itself among what its module creates, which would never end
    @Test
    void aModuleThatCreatesTheScriptRequiringItLoads() throws Exception {
        script("pickups/drops", "return {drop = function(self) return self:spawn(\"pickups/coin\", 0, 0) end}");
        script("pickups/coin", "local drops = require(\"pickups/drops\")\nreturn {name = \"coin\"}");
        script("chain/a", "local b = require(\"chain/b\")\nreturn {name = \"a\"}");
        script("chain/b", "return {make = function(self) return self:spawn(\"chain/c\", 0, 0) end}");
        script("chain/c", "local a = require(\"chain/a\")\nreturn {name = \"c\"}");
        startAndLoad("pickups/coin", "chain/a");

        assertTrue(data("pickups/coin").isLoaded());
        assertTrue(data("pickups/drops").isLoaded());
        assertTrue(data("chain/a").isLoaded());
        assertTrue(data("chain/b").isLoaded());
        assertTrue(data("chain/c").isLoaded());

        // The cycle through the require keeps nothing either
        resources.unloadBatch("game");
        pumpUntil(() -> true);
        for (String name : List.of("pickups/coin", "pickups/drops", "chain/a", "chain/b", "chain/c"))
            assertFalse(data(name).isLoaded(), name);
    }

    // A script that creates is not run again when what it creates is reloaded, and keeps it loaded across its own
    // reload
    @Test
    void aReloadOfAScriptCreatedDoesNotReloadItsCreator() throws Exception {
        script("gun", "return {fire = function(self) return self:spawn(\"shot\", 0, 0) end}");
        script("shot", "return {name = \"shot\"}");
        startAndLoad("gun");
        int gunVersion = data("gun").getVersion();
        int shotVersion = data("shot").getVersion();

        script("shot", "return {name = \"shot again\"}");
        resources.reload(data("shot"));
        pumpUntil(() -> data("shot").getVersion() != shotVersion);
        assertEquals(gunVersion, data("gun").getVersion());

        script("gun", "return {fire = function(self) return self:spawn(\"shot\", 1, 1) end}");
        resources.reload(data("gun"));
        pumpUntil(() -> data("gun").getVersion() != gunVersion);
        assertTrue(data("shot").isLoaded(), "kept across the reload of its creator");

        resources.unloadBatch("game");
        pumpUntil(() -> true);
        assertFalse(data("shot").isLoaded());
    }

    @Test
    void unloadingGivesBackEveryReference() throws Exception {
        script("common/effect", "return {name = \"effect\"}");
        script("lever", "local effect = require(\"common/effect\")\n"
                + "return {name = function() return effect.name end, other = function() return \"other\" end}");
        batch("game", "lever");
        start();
        // The script used in place of the failed ones
        int atStart = service.liveReferences();

        load("game");
        IScriptRef value = data("lever").value();
        IScriptFunction name = data("lever").function("name");
        assertEquals("other", call("lever", "other"));
        // Two values and two functions
        assertEquals(atStart + 4, service.liveReferences());

        resources.unloadBatch("game");
        pumpUntil(() -> true);

        assertEquals(atStart, service.liveReferences());
        assertTrue(value.isReleased());
        assertTrue(name.isReleased());
        assertNull(data("lever").value());
        assertNull(data("lever").function("name"));

        // Loaded again: run again
        load("game");
        assertEquals("effect", call("lever", "name"));
        assertNotSame(name, data("lever").function("name"));
    }

    @Test
    void aReloadRunsTheFileAgainAndReplacesItsValue() throws Exception {
        script("lever", "return {name = function() return \"first\" end}");
        startAndLoad("lever");
        ScriptData lever = data("lever");
        IScriptRef value = lever.value();
        IScriptFunction name = lever.function("name");
        int version = lever.getVersion();
        int references = service.liveReferences();

        script("lever", "return {name = function() return \"second\" end, more = function() return \"more\" end}");
        resources.reload(lever);
        pumpUntil(() -> lever.getVersion() != version);

        assertSame(lever, data("lever"));
        assertEquals("second", call("lever", "name"));
        assertEquals("more", call("lever", "more"));
        // What was read before is given back
        assertTrue(value.isReleased());
        assertTrue(name.isReleased());
        assertEquals(references + 1, service.liveReferences());
    }

    @Test
    void theScriptsThatRequireAReloadedScriptRunAgain() throws Exception {
        script("common/effect", "return {name = \"first\"}");
        script("lever", "local effect = require(\"common/effect\")\nlocal name = effect.name\n"
                + "return {name = function() return name end}");
        startAndLoad("lever");
        ScriptData lever = data("lever");
        assertEquals("first", call("lever", "name"));
        int version = lever.getVersion();

        script("common/effect", "return {name = \"second\"}");
        resources.reload(data("common/effect"));
        pumpUntil(() -> lever.getVersion() != version);

        assertEquals("second", call("lever", "name"));
    }

    @Test
    void aBrokenFileKeepsThePreviousValue() throws Exception {
        script("lever", "return {name = function() return \"first\" end}");
        startAndLoad("lever");
        ScriptData lever = data("lever");
        IScriptFunction name = lever.function("name");
        int version = lever.getVersion();

        script("lever", "return {name = function() return \"second\" end");
        List<String> warnings = new CopyOnWriteArrayList<>();
        warnings.addAll(warningsOf(() -> {
            resources.reload(lever);
            long end = System.currentTimeMillis() + TIMEOUT_MILLISECONDS;
            while (DataTypeTestAccess.isReloading(lever) && System.currentTimeMillis() < end) {
                resources.process(2);
                MainThreadTestAccess.processAll();
                Thread.sleep(1);
            }
        }));

        assertOneWarning(warnings, "ScriptData lever failed", "scripts/lever.lua:1:", "the previous version is kept");
        assertEquals(version, lever.getVersion());
        assertSame(name, lever.function("name"));
        assertFalse(name.isReleased());
        assertEquals("first", call("lever", "name"));

        // Fixed: read again
        script("lever", "return {name = function() return \"third\" end}");
        resources.reload(lever);
        pumpUntil(() -> lever.getVersion() != version);
        assertEquals("third", call("lever", "name"));
    }

    @Test
    void aScriptCreatedLaterIsFound() throws Exception {
        script("lever", "return {}");
        startAndLoad("lever");
        assertNull(resources.getResource(ScriptData.class, "added/later"));

        script("added/later", "return {name = function() return \"later\" end}");
        DataTypeTestAccess.discoverNewFiles(resources);
        MainThreadTestAccess.processAll();
        resources.process(2);

        assertNotNull(resources.getResource(ScriptData.class, "added/later"));
    }
}
