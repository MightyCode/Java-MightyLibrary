package io.github.mightycode.mightylib.tweaks.internal;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.main.WorkersTestAccess;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.registry.Registrations;
import io.github.mightycode.mightylib.resources.ResourceReaders;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.script.ScriptData;
import io.github.mightycode.mightylib.resources.script.ScriptDataLoader;
import io.github.mightycode.mightylib.resources.source.FolderSource;
import io.github.mightycode.mightylib.resources.source.ResourceSources;
import io.github.mightycode.mightylib.scripting.HostModule;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.IScriptFunction;
import io.github.mightycode.mightylib.scripting.internal.LuaScriptService;
import io.github.mightycode.mightylib.scripting.internal.ScriptTestAccess;
import io.github.mightycode.mightylib.tweaks.ITweakEntry;
import io.github.mightycode.mightylib.tweaks.Tweak;
import io.github.mightycode.mightylib.tweaks.TweakButton;
import io.github.mightycode.mightylib.tweaks.TweakGroup;
import io.github.mightycode.mightylib.tweaks.TweakMonitor;
import io.github.mightycode.mightylib.tweaks.Tweaks;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/*
 * The module tweaks of the scripts: the values a script declares (forms, bounds, choices), read by the script as the
 * table the engine keeps up to date, refused to the script in writing; monitors and buttons; the group made again at
 * each version of the script (value changed by hand kept, new default taken, name gone), closed when the script is
 * unloaded or no longer declares; the errors at the line of the script.
 */
@ExtendWith(BareEngineExtension.class)
class ScriptTweaksTest {
    private static final long TIMEOUT_MILLISECONDS = 10_000;

    @TempDir
    Path folder;

    private final List<LogEntry> logs = new CopyOnWriteArrayList<>();
    private final ILogListener listener = logs::add;
    private LuaScriptService service;
    private Resources resources;

    @BeforeEach
    void setUp() {
        Logger.AddListener(listener);
        MainThreadTestAccess.setCurrentAsMain();
        WorkersTestAccess.ensureThreads(2);
        IPlugin engine = new IPlugin() {
            @Override
            public String namespace() {
                return Identifier.ENGINE_NAMESPACE;
            }

            @Override
            public void register(EngineRegistry registry) {
                ScriptTweaks.Register(registry.scripting());
            }
        };
        Registrations registrations = EngineRegistry.Collect(engine, List.of());
        service = ScriptTestAccess.open(registrations.scriptModules().toArray(new HostModule[0]));
    }

    @AfterEach
    void tearDown() {
        if (resources != null)
            resources.unload();
        service.terminate();
        Logger.RemoveListener(listener);
    }

    private void write(String name, String source) throws IOException {
        Path file = folder.resolve("scripts/" + name + ".lua");
        Files.createDirectories(file.getParent());
        Files.writeString(file, source, StandardCharsets.UTF_8);
    }

    private void pump() throws InterruptedException {
        long end = System.currentTimeMillis() + TIMEOUT_MILLISECONDS;
        do {
            if (System.currentTimeMillis() > end)
                fail("still loading after " + TIMEOUT_MILLISECONDS + " ms");
            resources.process(2);
            MainThreadTestAccess.processAll();
            Thread.sleep(1);
        } while (!resources.finishedCurrentLoading());
        resources.process(2);
        MainThreadTestAccess.processAll();
    }

    private void start() throws InterruptedException {
        resources = new Resources(new Resources.AllResourcesMethod(), 2, ResourceSources.builder()
                .add(ResourceSources.GAME_OWNER, new FolderSource(folder)).build(),
                List.of(new ScriptDataLoader(() -> service)), ResourceReaders.of(List.of()));
        resources.init();
        resources.load();
        pump();
    }

    private void reload(String name, String source) throws Exception {
        write(name, source);
        ScriptData data = resources.getResource(ScriptData.class, name);
        resources.reload(data);
        pump();
    }

    private ScriptData data(String name) {
        return resources.getResource(ScriptData.class, name);
    }

    // What the function get of the script returns for this value, as text
    private String get(String script, String name) {
        IScriptFunction get = data(script).function("get");
        assertNotNull(get, "get");
        IScriptCall call = get.call().arg(name);
        assertTrue(call.invoke(1), service.lastError());
        return call.isNone(0) ? "nil" : call.string(0);
    }

    private TweakGroup group(String name) {
        for (TweakGroup group : Tweaks.groups()) {
            if (group.name().equals(name))
                return group;
        }
        return null;
    }

    private Tweak<?> tweak(String group, String name) {
        TweakGroup found = group(group);
        assertNotNull(found, group + " in " + Tweaks.groups());
        Tweak<?> tweak = found.find(name);
        assertNotNull(tweak, name);
        return tweak;
    }

    private List<String> warnings() {
        return logs.stream().filter(entry -> entry.level() == ELogLevel.WARNING).map(LogEntry::message)
                .collect(Collectors.toList());
    }

    private static final String GET = "\nreturn { get = function(name) return tostring(T[name]) end }\n";

    private static final String MOVER = "local T = tweaks.declare { speed = 9, lives = { 3, int = true, min = 1, "
            + "max = 5, description = \"Lives at the start\" }, fly = false, title = \"hi\", mode = { \"once\", "
            + "choices = { \"once\", \"toggle\" } }, jump = { 2.5, step = 0.5 } }" + GET;

    // Above 59 characters Lua shortens the name of a file: the group is the one of the whole path
    @Test
    void theGroupOfADeepScriptFollowsItsVersions() throws Exception {
        String name = "world/sanctuary/mechanisms/doors/great_door_of_the_vision_stone";
        String group = "script." + name.replace('/', '.');
        write(name, MOVER);
        start();

        Tweak<?> speed = tweak(group, "speed");
        assertEquals("scripts/" + name + ".lua:1", speed.site());
        speed.setText("12.5");
        reload(name, MOVER.replace("speed = 9", "speed = 7"));
        assertEquals("12.5", get(name, "speed"), "the value changed by hand is kept");
        reload(name, "return {}");
        assertNull(group(group), "a version that declares nothing");
        assertEquals(List.of(), warnings());
    }

    @Test
    void theScriptReadsItsValuesAndTheirChanges() throws Exception {
        write("mover", MOVER);
        start();

        assertEquals("9.0", get("mover", "speed"), "a float");
        assertEquals("3", get("mover", "lives"));
        assertEquals("false", get("mover", "fly"));
        assertEquals("hi", get("mover", "title"));
        assertEquals("once", get("mover", "mode"));

        Tweak<?> speed = tweak("script.mover", "speed");
        assertEquals("scripts/mover.lua:1", speed.site());
        speed.setText("12.5");
        assertEquals("12.5", get("mover", "speed"));
        Tweak<?> lives = tweak("script.mover", "lives");
        assertEquals("1..5", lives.constraints());
        assertEquals("Lives at the start", lives.description());
        lives.setText("4");
        assertEquals("4", get("mover", "lives"), "an integer");
        assertThrows(IllegalArgumentException.class, () -> lives.setText("6"));
        tweak("script.mover", "fly").setText("true");
        assertEquals("true", get("mover", "fly"));
        Tweak<?> mode = tweak("script.mover", "mode");
        assertEquals(List.of("once", "toggle"), mode.suggestions());
        mode.setText("toggle");
        assertEquals("toggle", get("mover", "mode"));
        assertThrows(IllegalArgumentException.class, () -> mode.setText("twice"));
        assertTrue(tweak("script.mover", "jump").constraints().contains("step 0.5"),
                tweak("script.mover", "jump").constraints());
    }

    @Test
    void theScriptCannotWriteItsValues() throws Exception {
        write("mover", "local T = tweaks.declare { speed = 9 }\nreturn { write = function() T.speed = 1 end, "
                + "raw = function() rawset(T, \"speed\", 1) end }\n");
        start();

        IScriptCall write = data("mover").function("write").call();
        assertFalse(write.invoke());
        assertTrue(service.lastError().contains("scripts/mover.lua:2: tweaks: 'speed' is set by the debug tools"),
                service.lastError());
        assertFalse(data("mover").function("raw").call().invoke());
    }

    @Test
    void theDeclarationIsCheckedAtTheLineOfTheScript() throws Exception {
        write("twice", "local T = tweaks.declare { a = 1 }\nlocal U = tweaks.declare { b = 1 }\nreturn {}");
        write("inner", "local function f() local T = tweaks.declare { a = 1 } return T end\nlocal T = f()\n"
                + "return {}");
        write("field", "local T = tweaks.declare { a = { 1, maximum = 2 } }\nreturn {}");
        write("kind", "local T = tweaks.declare { a = {} }\nreturn {}");
        write("bounds", "local T = tweaks.declare { a = { 9, min = 0, max = 5 } }\nreturn {}");
        write("name", "local T = tweaks.declare { Speed = 1 }\nreturn {}");
        write("watch", "tweaks.watch(\"a\", function() return 1 end)\nreturn {}");
        start();

        String all = String.join("\n", warnings());
        assertTrue(all.contains("scripts/twice.lua:2: tweaks.declare: once per script"), all);
        assertTrue(all.contains("scripts/inner.lua:1: tweaks.declare is called at the top of the file"), all);
        assertTrue(all.contains("scripts/field.lua:1: tweaks.declare: a.maximum: unknown field"), all);
        assertTrue(all.contains("scripts/kind.lua:1: tweaks.declare: a: a number, a boolean, a string"), all);
        assertTrue(all.contains("scripts/bounds.lua:1: tweaks.declare: a: "), all);
        assertTrue(all.contains("scripts/name.lua:1: tweaks.declare: Speed: "), all);
        assertTrue(all.contains("scripts/watch.lua:1: tweaks.watch: tweaks.declare comes first"), all);
    }

    @Test
    void aReloadKeepsTheValuesChangedByHand() throws Exception {
        write("mover", "local T = tweaks.declare { speed = 9, lives = 3, gone = true }" + GET);
        start();
        tweak("script.mover", "speed").setText("12");

        reload("mover", "local T = tweaks.declare { speed = 10, lives = 4, added = \"new\" }" + GET);

        assertEquals("12.0", get("mover", "speed"), "changed by hand: kept");
        assertEquals("4.0", get("mover", "lives"), "the new default");
        assertEquals("new", get("mover", "added"));
        assertEquals("nil", get("mover", "gone"));
        assertNull(group("script.mover").find("gone"));
        assertEquals("10", tweak("script.mover", "speed").defaultText());
        assertEquals(1, ScriptTweaks.GroupCount(service));
        assertNull(group("script.mover#2"), "one group for the script");

        // The script no longer declares: its group goes
        reload("mover", "return {}");
        assertNull(group("script.mover"));
        assertEquals(0, ScriptTweaks.GroupCount(service));
    }

    @Test
    void aVersionThatFailsKeepsTheGroup() throws Exception {
        write("mover", "local T = tweaks.declare { speed = 9 }" + GET);
        start();

        reload("mover", "error(\"broken\")\nreturn {}");
        assertNotNull(group("script.mover"));
        assertEquals("9.0", get("mover", "speed"));
    }

    @Test
    void aVersionThatFailsAfterItsDeclarationGivesTheGroupBack() throws Exception {
        write("mover", "local T = tweaks.declare { speed = 9, lives = 3 }\n"
                + "tweaks.watch(\"double\", function() return T.speed * 2 end)" + GET);
        start();
        tweak("script.mover", "speed").setText("12");

        reload("mover", "local T = tweaks.declare { speed = 12, lives = 5, added = 1 }\nerror(\"broken\")");
        assertTrue(String.join("\n", warnings()).contains("scripts/mover.lua:2: broken"), warnings().toString());
        assertEquals("12.0", get("mover", "speed"), "the version that runs keeps its value");
        assertEquals("3.0", get("mover", "lives"));
        assertNull(group("script.mover").find("added"), "a value of the version refused");
        assertEquals("9", tweak("script.mover", "speed").defaultText());
        assertEquals(1, ScriptTweaks.GroupCount(service));
        assertNull(group("script.mover#2"), "one group for the script");

        // The debug tools still reach the version that runs
        tweak("script.mover", "speed").setText("14");
        assertEquals("14.0", get("mover", "speed"));
        assertEquals("28.0", ((TweakMonitor) group("script.mover").findEntry("double")).text());

        // A declaration refused half way
        reload("mover", "local T = tweaks.declare { lives = 5, speed = { 9, min = 10 } }" + GET);
        tweak("script.mover", "speed").setText("15");
        assertEquals("15.0", get("mover", "speed"));
        assertEquals("3.0", get("mover", "lives"));

        // The version fixed takes the values from there
        reload("mover", "local T = tweaks.declare { speed = 10, lives = 4 }" + GET);
        assertEquals("15.0", get("mover", "speed"));
        assertEquals("4.0", get("mover", "lives"));
        assertEquals(1, ScriptTweaks.GroupCount(service));
    }

    @Test
    void aFirstVersionThatFailsLeavesNoGroup() throws Exception {
        write("mover", "local T = tweaks.declare { speed = 9 }\nerror(\"broken\")");
        start();

        assertNull(group("script.mover"));
        assertEquals(0, ScriptTweaks.GroupCount(service));
    }

    @Test
    void monitorsAndButtons() throws Exception {
        write("mover", "local T = tweaks.declare { speed = 9 }\nlocal height, jumps = 3, 0\n"
                + "tweaks.watch(\"height\", function() return height * 2 end)\n"
                + "tweaks.button(\"jump\", function() jumps = jumps + 1 end)\n"
                + "return { jumps = function() return jumps end }\n");
        start();

        TweakGroup group = group("script.mover");
        ITweakEntry height = group.findEntry("height");
        assertInstanceOf(TweakMonitor.class, height);
        assertEquals("6", ((TweakMonitor) height).text());
        assertEquals("scripts/mover.lua:1", height.site());
        ITweakEntry jump = group.findEntry("jump");
        ((TweakButton) jump).press();
        ((TweakButton) jump).press();
        IScriptCall jumps = data("mover").function("jumps").call();
        assertTrue(jumps.invoke(1));
        assertEquals(2, jumps.integer(0));
    }

    @Test
    void theGroupIsClosedWithItsScript() throws Exception {
        write("mover", "local T = tweaks.declare { speed = 9 }" + GET);
        start();
        assertNotNull(group("script.mover"));

        resources.unload();
        resources = null;
        assertNull(group("script.mover"));
        assertEquals(0, ScriptTweaks.GroupCount(service));
    }

    @Test
    void theNameOfTheGroupOfAFile() {
        assertEquals("script.demo.platformer.lever",
                ScriptTweaks.GroupName("scripts/demo/platformer/lever.lua"));
        assertEquals("script.demo.platformer.brokenlever",
                ScriptTweaks.GroupName("scripts/demo/platformer/brokenLever.lua"));
        assertEquals("script.a_b", ScriptTweaks.GroupName("scripts/a b.lua"));
    }
}
