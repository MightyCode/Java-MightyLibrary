package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityComponent;
import io.github.mightycode.mightylib.entities.internal.EngineEntityScripting;
import io.github.mightycode.mightylib.algorithms.OutputCapture;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.main.WorkersTestAccess;
import io.github.mightycode.mightylib.main.internal.EngineScriptModules;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.registry.Registrations;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.internal.BatchLoader;
import io.github.mightycode.mightylib.resources.script.ScriptData;
import io.github.mightycode.mightylib.resources.script.ScriptDataLoader;
import io.github.mightycode.mightylib.resources.source.FolderSource;
import io.github.mightycode.mightylib.resources.source.ResourceSources;
import io.github.mightycode.mightylib.scripting.EScriptFieldType;
import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.HostFunction;
import io.github.mightycode.mightylib.scripting.HostModule;
import io.github.mightycode.mightylib.scripting.IScriptService;
import io.github.mightycode.mightylib.scripting.NoScriptService;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.scripting.ScriptFields;
import io.github.mightycode.mightylib.scripting.ScriptSignature;
import io.github.mightycode.mightylib.scripting.internal.LuaScriptService;
import io.github.mightycode.mightylib.scripting.internal.ScriptTestAccess;
import io.github.mightycode.mightylib.utils.enginecommand.CommandOwner;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.Commands;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.ICommandSource;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The command lua on a real Lua service without engine: eval, info, gc, the service that runs no script
@ExtendWith(BareEngineExtension.class)
class LuaGenComTest {
    @TempDir
    Path folder;

    private LuaScriptService service;
    // What the command reads: the Lua service, or one that runs no script
    private IScriptService current;
    private Resources resources;
    private final List<EntityWorld> worlds = new ArrayList<>();
    private Commands commands;

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
        HostFunction add = new HostFunction("test", "add", ScriptSignature.of("The sum of two numbers")
                .argument("a", EScriptType.NUMBER).argument("b", EScriptType.NUMBER)
                .returns("sum", EScriptType.NUMBER), call -> call.result(call.number(0) + call.number(1)), "game");
        HostFunction ping = new HostFunction("test", "ping", ScriptSignature.of("Does nothing"), call -> {}, "game");
        service = ScriptTestAccess.open(new HostModule("test", "game", List.of(add, ping)));
        current = service;

        commands = new Commands(ECommandLevel.DEV, ECommandLevel.DEV);
        commands.register(new LuaGenCom(() -> current, service::modules, () -> resources, () -> worlds),
                CommandOwner.Plugin(Identifier.ENGINE_NAMESPACE));
    }

    @AfterEach
    void tearDown() {
        if (resources != null)
            resources.unload();
        service.terminate();
    }

    private CommandResult run(String line) {
        return commands.execute(line);
    }

    private String answer(String line) {
        CommandResult result = run(line);
        assertTrue(result.isSuccess(), result.getMessage());
        return result.getMessage();
    }

    private String refusal(String line) {
        CommandResult result = run(line);
        assertFalse(result.isSuccess(), result.getMessage());
        return result.getMessage();
    }

    static class Player extends Entity {}

    static class Hero extends Player {}

    static class Lamp extends EntityComponent {}

    // The API of the engine, and of a game: a method of a class and its subclass, a component, a callback
    private Commands apiCommands() {
        IPlugin engine = new IPlugin() {
            @Override
            public String namespace() {
                return Identifier.ENGINE_NAMESPACE;
            }

            @Override
            public void register(EngineRegistry registry) {
                EngineEntityScripting.Register(registry.scripting());
                EngineScriptModules.Register(registry.scripting());
            }
        };
        IPlugin game = new IPlugin() {
            @Override
            public String namespace() {
                return "game";
            }

            @Override
            public void register(EngineRegistry registry) {
                registry.scripting()
                        .entityMethod(Player.class, "takeStone", ScriptSignature.of("Takes the stone")
                                .returns("taken", EScriptType.BOOLEAN), (player, call) -> call.result(true))
                        .entityMethod(Hero.class, "fly", ScriptSignature.of("Flies"), (hero, call) -> {})
                        .callback("onInteract", ScriptSignature.of("Someone interacts")
                                .argument("who", EScriptType.ENTITY));
                registry.scripting().component(Lamp.class, "lamp").function("light", ScriptSignature.of("Lights")
                        .optional("strength", EScriptType.NUMBER), (lamp, call) -> {});
                registry.scripting().declarable("lamp", ScriptFields.of("A lamp of the game")
                        .field("strength", EScriptFieldType.NUMBER, "Its strength, 1 by default")
                        .field("colors", EScriptFieldType.STRINGS, "Its colors"), (entity, fields) -> new Lamp());
            }
        };
        Registrations registrations = EngineRegistry.Collect(engine, List.of(game));
        Commands api = new Commands(ECommandLevel.DEV, ECommandLevel.DEV);
        api.register(new LuaGenCom(() -> current, registrations::scriptModules, () -> null, () -> worlds,
                registrations::entityScripting, () -> folder), CommandOwner.Plugin(Identifier.ENGINE_NAMESPACE));
        return api;
    }

    @Test
    void theApiListsWhatThePluginsDeclare() {
        Commands api = apiCommands();
        CommandResult text = api.execute("lua api");
        assertTrue(text.isSuccess(), text.getMessage());
        for (String line : new String[]{"log.info(message: string)", "entities.byScript(script: string, out?: "
                + "entities) -> entities: entities", "self:attachTo(carrier: entity, offsetX?: number, offsetY?: "
                + "number)", "self:takeStone() -> taken: boolean [Player]", "self.props", "self.sprite:setVisible(",
                "self.lamp:light(strength?: number) [Lamp]", "onSignal(name: string, value?: any, sender?: entity)",
                "onInteract(who: entity)", "camera.shake(", "sound.play(", "time.freeze(seconds: number)", "components.lamp  -- A lamp of the game",
                "  colors?: string[]  -- Its colors", "tweaks.declare(values: table) -> values: table",
                "tweaks.watch(name: string, read: function)"})
            assertTrue(text.getMessage().contains(line), line + " in " + text.getMessage());

        CommandResult json = api.execute("lua api --json");
        assertTrue(json.isSuccess(), json.getMessage());
        JSONObject data = json.getData();
        assertEquals(15, data.getJSONArray("modules").length(),
                "tweaks, commands, random, options, achievements, save, log, input, entities, tiles, physics, sound, "
                        + "music, time, camera");
        JSONObject takeStone = data.getJSONArray("methods").getJSONObject(data.getJSONArray("methods").length() - 2);
        assertEquals("takeStone", takeStone.getString("name"));
        assertEquals(Player.class.getName(), takeStone.getString("class"));
        assertEquals("game", takeStone.getString("plugin"));
        assertEquals("boolean", takeStone.getJSONArray("results").getJSONObject(0).getString("type"));
        JSONObject lamp = data.getJSONArray("declarables").getJSONObject(data.getJSONArray("declarables").length() - 1);
        assertEquals("lamp", lamp.getString("name"));
        assertEquals("game", lamp.getString("plugin"));
        assertEquals("string[]", lamp.getJSONArray("fields").getJSONObject(1).getString("type"));
    }

    @Test
    void theDefinitionsOfLuaLsAreWrittenIntoTheWorkingFolder() throws IOException {
        CommandResult result = apiCommands().execute("lua api --luals");
        assertTrue(result.isSuccess(), result.getMessage());
        Path file = folder.resolve(LuaGenCom.LUALS_FILE);
        assertEquals(file.toString(), result.getData().getString("file"));
        String lua = Files.readString(file);
        for (String line : new String[]{"---@meta", "---@class mightylib.Entity", "---@field sprite? mightylib.sprite",
                "---@field lamp? game.lamp", "---@param carrier mightylib.Entity", "---@param offsetX? number",
                "function Entity:attachTo(carrier, offsetX, offsetY) end", "---@return mightylib.Entity[] entities",
                "---@return mightylib.Entity? entity", "---@class game.Player : mightylib.Entity",
                "---@class game.Hero : game.Player", "function Player:takeStone() end",
                "---@field onInteract? fun(self: mightylib.Entity, who: mightylib.Entity)",
                "---@field onSignal? fun(self: mightylib.Entity, name: string, value: any?, sender: mightylib.Entity?)",
                "---@class mightylib.module.log", "log = {}", "function log.info(message) end",
                "function Component_lamp:light(strength) end",
                "---@field components? mightylib.Components|fun(props: table): mightylib.Components",
                "---@class mightylib.Components", "---@field lamp? game.declare.lamp A lamp of the game",
                "---@class game.declare.lamp", "---@field colors? string[] Its colors"})
            assertTrue(lua.contains(line), line + " in\n" + lua);
    }

    @Test
    void jsonAndLuaLsTogetherAreRefused() {
        CommandResult result = apiCommands().execute("lua api --json --luals");
        assertFalse(result.isSuccess());
        assertTrue(result.getMessage().contains("not both"), result.getMessage());
        assertFalse(Files.exists(folder.resolve(LuaGenCom.LUALS_FILE)));
    }

    @Test
    void anExpressionAnswersItsValues() {
        CommandResult result = run("lua eval 1 + 1");
        assertTrue(result.isSuccess(), result.getMessage());
        assertEquals("2", result.getMessage());
        assertEquals("2", result.getData().getString("value"));

        // The code is the rest of the line as typed: quotes and spaces kept
        assertEquals("2, \"a  b\"", answer("lua eval 1 + 1, \"a  b\""));
        assertEquals("\"ab\"", answer("lua   eval   'a' .. \"b\""));
        assertEquals("3.0", answer("lua eval test.add(1, 2)"));
        assertEquals("true", answer("lua eval -- --[[ a comment first ]] true"));
        // A quote alone is a character of the code, not one of the line
        assertEquals("1", answer("lua eval #'\"'"));
        assertEquals("\"a  b\", 1", answer("lua eval 'a  b', #'\"'"));
    }

    @Test
    void statementsRunAndAnswerNoValue() {
        assertEquals("(no value)", answer("lua eval local total = 0 for i = 1, 3 do total = total + i end"));
        assertEquals("", run("lua eval test.ping()").getData().getString("value"));
    }

    @Test
    void aGlobalWrittenByEvalStaysForTheNextOne() {
        assertEquals("(no value)", answer("lua eval x = 3"));
        assertEquals("4", answer("lua eval x + 1"));
        // Of the console only: the scripts do not see it
        ScriptException unseen = assertThrows(ScriptException.class,
                () -> service.load("scripts/test.lua", "return x".getBytes(StandardCharsets.UTF_8)));
        assertTrue(unseen.getMessage().startsWith("scripts/test.lua:1: undeclared global 'x'"), unseen.getMessage());
    }

    @Test
    void anErrorIsTheAnswerWithItsLine() {
        String runtime = refusal("lua eval error(\"boom\")");
        assertTrue(runtime.contains(":1: boom"), runtime);
        String syntax = refusal("lua eval 1 +");
        assertTrue(refusal("lua eval \"open").contains("unfinished string"), "said by Lua");
        assertTrue(syntax.contains(":1:"), syntax);
        String typed = refusal("lua eval test.add(1, \"two\")");
        assertTrue(typed.contains("test.add: argument 2 (b): number expected, got string"), typed);
        // The engine goes on
        assertEquals("2", answer("lua eval 1 + 1"));
        assertTrue(refusal("lua eval").startsWith("Incomplete command"));
    }

    @Test
    void codeThatNeverEndsIsStopped() {
        service.budgetTweak().set(100_000);

        String stopped = refusal("lua eval while true do end");

        assertTrue(stopped.contains("ran too long"), stopped);
        assertEquals("2", answer("lua eval 1 + 1"));
    }

    @Test
    void infoDescribesTheState() {
        CommandResult result = run("lua info");

        assertTrue(result.isSuccess(), result.getMessage());
        JSONObject data = result.getData();
        assertEquals("Lua 5.4", data.getString("language"));
        assertTrue(data.getBoolean("available"));
        assertTrue(data.getLong("memoryBytes") > 0);
        assertEquals(service.liveReferences(), data.getInt("liveReferences"));
        assertEquals(100_000_000, data.getInt("budget"));
        assertFalse(data.has("scripts"));
        JSONObject module = data.getJSONArray("modules").getJSONObject(0);
        assertEquals("test", module.getString("name"));
        assertEquals("game", module.getString("plugin"));
        assertEquals(2, module.getJSONArray("functions").length());
        JSONObject add = module.getJSONArray("functions").getJSONObject(0);
        assertEquals("add", add.getString("name"));
        assertEquals("(a: number, b: number) -> sum: number", add.getString("signature"));

        String[] lines = result.getMessage().split("\n");
        assertEquals(3, lines.length, result.getMessage());
        assertTrue(lines[0].matches("Lua 5\\.4: \\d+ KB, " + service.liveReferences() + " reference\\(s\\) alive"),
                lines[0]);
        assertEquals("Modules: test (2 functions)", lines[1]);
        assertEquals("Budget: 100000000 instructions per call (tweak scripting.budget)", lines[2]);

        service.budgetTweak().set(0);
        assertTrue(answer("lua info").endsWith("Budget: no limit (tweak scripting.budget)"));
    }

    // lua reload

    // The scripts door and lever loaded from the folder of the test
    private void loadDoorAndLever() throws IOException {
        WorkersTestAccess.ensureThreads(2);
        Files.createDirectories(folder.resolve("scripts"));
        Files.writeString(folder.resolve("scripts/door.lua"), "return {name = \"door\"}");
        Files.writeString(folder.resolve("scripts/lever.lua"), "return {name = \"lever\"}");
        resources = new Resources(new Resources.AllResourcesMethod(), 2,
                ResourceSources.builder().add(ResourceSources.GAME_OWNER, new FolderSource(folder)).build(),
                List.of(new ScriptDataLoader(() -> service), new BatchLoader()));
        resources.init();
        resources.load();
    }

    private int version(String script) {
        return resources.getResource(ScriptData.class, script).getVersion();
    }

    // The reloads asked done
    private void pump() throws InterruptedException {
        long end = System.currentTimeMillis() + 10_000;
        do {
            if (System.currentTimeMillis() > end)
                throw new AssertionError("still reloading after 10 s");
            resources.process(2);
            MainThreadTestAccess.processAll();
            Thread.sleep(1);
        } while (!resources.finishedCurrentLoading());
        resources.process(2);
        MainThreadTestAccess.processAll();
    }

    @Test
    void reloadWithoutScriptRunsTheFilesChangedOnly() throws Exception {
        loadDoorAndLever();
        int door = version("door");
        int lever = version("lever");
        assertTrue(answer("lua reload").startsWith("No script changed since it was read"));

        Files.writeString(folder.resolve("scripts/door.lua"), "return {name = \"door 2\"}");
        CommandResult result = run("lua reload");
        assertTrue(result.isSuccess(), result.getMessage());
        assertEquals("Reloading 1 script (door): 0 entities run the new version from its next update",
                result.getMessage());
        assertEquals("door", result.getData().getJSONArray("scripts").getJSONObject(0).getString("script"));
        pump();

        assertEquals(door + 1, version("door"));
        assertEquals(lever, version("lever"));
        assertTrue(answer("lua reload").startsWith("No script changed since it was read"), "read again: unchanged");
    }

    @Test
    void reloadOfAScriptOrOfAllRunsThemUnchanged() throws Exception {
        loadDoorAndLever();
        int door = version("door");
        int lever = version("lever");

        assertTrue(answer("lua reload lever").startsWith("Reloading 1 script (lever)"));
        pump();
        assertEquals(lever + 1, version("lever"));
        assertEquals(door, version("door"));

        CommandResult all = run("lua reload --all --restart");
        assertTrue(all.isSuccess(), all.getMessage());
        assertTrue(all.getMessage().startsWith("Reloading 2 scripts (door, lever)"), all.getMessage());
        assertTrue(all.getMessage().endsWith(", init run again"), all.getMessage());
        assertTrue(all.getData().getBoolean("restart"));
        pump();
        assertEquals(door + 1, version("door"));
        assertEquals(lever + 2, version("lever"));
    }

    @Test
    void reloadCountsTheEntitiesOfTheScripts() throws Exception {
        loadDoorAndLever();
        EntityWorld world = new EntityWorld("level");
        worlds.add(world);
        for (int i = 0; i < 2; ++i) {
            Entity door = new Entity("door");
            door.add(new ScriptComponent("door"));
            world.add(door);
        }

        CommandResult result = run("lua reload door --restart");
        assertTrue(result.isSuccess(), result.getMessage());
        assertEquals(2, result.getData().getInt("entities"));
        assertTrue(result.getMessage().contains("2 entities run the new version"), result.getMessage());
        pump();
        world.clear();
    }

    @Test
    void reloadRefusesAnUnknownScript() throws Exception {
        loadDoorAndLever();
        assertEquals("No script loaded named window (scripts/window.lua); lua info lists the scripts",
                refusal("lua reload window"));
        assertEquals("A script or --all, not both", refusal("lua reload door --all"));
        List<String> names = new ArrayList<>(commands.complete("lua reload ", ICommandSource.API).getCandidates());
        assertTrue(names.containsAll(List.of("door", "lever")), names.toString());

        resources.unload();
        resources = null;
        assertEquals("No resources: no script to reload", refusal("lua reload"));
    }

    @Test
    void infoCountsTheScriptsLoadedAndFailed() throws IOException {
        WorkersTestAccess.ensureThreads(2);
        Files.createDirectories(folder.resolve("scripts/mechanisms"));
        Files.writeString(folder.resolve("scripts/mechanisms/lever.lua"), "return {}");
        Files.writeString(folder.resolve("scripts/door.lua"), "return {}");
        Files.writeString(folder.resolve("scripts/broken.lua"), "return {");
        resources = new Resources(new Resources.AllResourcesMethod(), 2,
                ResourceSources.builder().add(ResourceSources.GAME_OWNER, new FolderSource(folder)).build(),
                List.of(new ScriptDataLoader(() -> service), new BatchLoader()));
        OutputCapture.of(() -> OutputCapture.errorsOf(() -> {
            resources.init();
            resources.load();
        }));

        CommandResult result = run("lua info");

        assertTrue(result.isSuccess(), result.getMessage());
        JSONObject scripts = result.getData().getJSONObject("scripts");
        assertEquals(3, scripts.getInt("known"));
        assertEquals(2, scripts.getInt("loaded"));
        assertEquals(List.of("broken"), scripts.getJSONArray("failed").toList());
        assertEquals("Scripts: 2 loaded of 3, 1 failed (broken)", result.getMessage().split("\n")[1]);
    }

    @Test
    void gcFreesWhatNoScriptReaches() {
        answer("lua eval big = string.rep(\"x\", 4000000)");
        answer("lua eval big = nil");

        CommandResult result = run("lua gc");

        assertTrue(result.isSuccess(), result.getMessage());
        long before = result.getData().getLong("beforeBytes");
        long after = result.getData().getLong("afterBytes");
        assertTrue(before - after >= 4_000_000, before + " -> " + after);
        assertTrue(result.getMessage().matches("Memory of the scripts: \\d+ KB -> \\d+ KB"), result.getMessage());
        assertEquals(service.memoryBytes(), after);
    }

    @Test
    void absentBelowTheDeveloperLevel() {
        ICommandSource user = ICommandSource.Named("user", ECommandLevel.USER);
        CommandResult asUser = commands.execute("lua info", user);
        CommandResult unknown = commands.execute("nocommand info", user);

        assertFalse(asUser.isSuccess());
        assertEquals(unknown.getMessage().replace("nocommand", "lua"), asUser.getMessage());
        assertTrue(commands.complete("lu", user).isEmpty());
        List<String> branches = new ArrayList<>(commands.complete("lua ", ICommandSource.API).getCandidates());
        branches.sort(null);
        assertEquals(List.of("api", "eval", "gc", "info", "reload"), branches);
    }

    @Test
    void theServiceThatRunsNoScriptAnswersWhy() {
        current = new NoScriptService("mightylib.scripting=off");

        assertEquals("no script runs in this engine (mightylib.scripting=off)", refusal("lua eval 1 + 1"));
        assertEquals("No script runs in this engine (mightylib.scripting=off)", refusal("lua gc"));
        CommandResult info = run("lua info");
        assertTrue(info.isSuccess(), info.getMessage());
        assertFalse(info.getData().getBoolean("available"));
        assertEquals("none", info.getData().getString("language"));
        assertEquals(0, info.getData().getLong("memoryBytes"));
        assertFalse(info.getData().has("budget"));
        assertTrue(info.getMessage().startsWith("No script runs in this engine (mightylib.scripting=off)\n"),
                info.getMessage());
    }

    @Test
    void infoCountsTheScriptsOfTheEntities() {
        EntityWorld world = new EntityWorld("level");
        worlds.add(world);
        for (int i = 0; i < 2; ++i) {
            Entity lever = new Entity("lever");
            lever.add(new ScriptComponent("mechanisms/lever"));
            world.add(lever);
        }
        world.add(new Entity("plain"));

        CommandResult result = run("lua info");
        assertTrue(result.isSuccess(), result.getMessage());
        assertTrue(result.getMessage().contains("Entity scripts: 2 entities of 1 script, 2 disabled"),
                result.getMessage());
        assertTrue(result.getMessage().contains("lever\" (mechanisms/lever): the engine has no resources"), result.getMessage());
        JSONObject scripts = result.getData().getJSONObject("entityScripts");
        JSONObject lever = scripts.getJSONArray("scripts").getJSONObject(0);
        assertEquals("mechanisms/lever", lever.getString("script"));
        assertEquals(2, lever.getInt("entities"));
        assertEquals(2, lever.getInt("disabled"), "no resources in this engine: disabled");
        assertEquals("level", scripts.getJSONArray("disabled").getJSONObject(0).getString("world"));
        world.clear();
    }
}
