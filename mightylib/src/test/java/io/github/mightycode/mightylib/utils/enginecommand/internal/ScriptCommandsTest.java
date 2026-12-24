package io.github.mightycode.mightylib.utils.enginecommand.internal;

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
import io.github.mightycode.mightylib.scripting.internal.LuaScriptService;
import io.github.mightycode.mightylib.scripting.internal.ScriptTestAccess;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.enginecommand.CommandOwner;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.Commands;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.ICommandSource;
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
 * The module commands of the scripts: a command declared with typed arguments and sub-commands, run by its function
 * (message, data), its level respected, an error of run that fails the command at its line, removed and declared
 * again at each version of the script, removed when it is unloaded, an identifier taken refused, help and completion.
 */
@ExtendWith(BareEngineExtension.class)
class ScriptCommandsTest {
    private static final long TIMEOUT_MILLISECONDS = 10_000;

    private static final String SPAWNER = "local count = 0\n"
            + "commands.declare { name = \"spawn\", level = \"cheat\", description = \"Spawns things\",\n"
            + "  args = { { \"count\", \"int\", optional = true, description = \"How many\" },\n"
            + "           { \"kind\", \"choice\", optional = true, choices = { \"crate\", \"gem\" } } },\n"
            + "  sub = { reset = { description = \"Back to zero\", run = function(args, out) count = 0\n"
            + "                     return \"reset\" end } },\n"
            + "  run = function(args, out)\n"
            + "    if args.count == 13 then error(\"unlucky\") end\n"
            + "    count = count + (args.count or 1)\n"
            + "    out.message = \"spawned \" .. (args.kind or \"crate\")\n"
            + "    out.data.count = count\n"
            + "  end }\n"
            + "return {}\n";

    @TempDir
    Path folder;

    private final List<LogEntry> logs = new CopyOnWriteArrayList<>();
    private final ILogListener listener = logs::add;
    private LuaScriptService service;
    private Resources resources;
    private Commands commands;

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
                ScriptCommands.Register(registry.scripting());
            }
        };
        Registrations registrations = EngineRegistry.Collect(engine, List.of());
        service = ScriptTestAccess.open(registrations.scriptModules().toArray(new HostModule[0]));
        commands = new Commands(ECommandLevel.DEV, ECommandLevel.DEV);
        commands.register(new HelpGenCom(), CommandOwner.ENGINE);
        // The scripts declare their commands after the plugins
        commands.freezePluginCommands();
        ScriptCommands.UseCommands(service, commands);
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
        resources.reload(resources.getResource(ScriptData.class, name));
        pump();
    }

    private CommandResult run(String line) {
        return commands.execute(line);
    }

    private String answer(String line) {
        CommandResult result = run(line);
        assertTrue(result.isSuccess(), line + ": " + result.getMessage());
        return result.getMessage();
    }

    private String warnings() {
        return logs.stream().filter(entry -> entry.level() == ELogLevel.WARNING).map(LogEntry::message)
                .collect(Collectors.joining("\n"));
    }

    @Test
    void aCommandRunsWithItsArgumentsAndSubCommands() throws Exception {
        write("demo/spawner", SPAWNER);
        start();

        assertEquals("demo:spawn", commands.findCommand("spawn").getId().toString());
        assertEquals("spawned crate", answer("spawn"));
        CommandResult result = run("spawn 3 gem");
        assertTrue(result.isSuccess(), result.getMessage());
        assertEquals("spawned gem", result.getMessage());
        assertEquals(4, result.getData().getInt("count"));
        assertEquals("reset", answer("spawn reset"));
        assertEquals(1, run("demo:spawn").getData().getInt("count"));

        assertFalse(run("spawn three").isSuccess(), "an integer");
        assertFalse(run("spawn 2 stone").isSuccess(), "a choice");
    }

    // Above 59 characters Lua shortens the name of a file: the commands are the ones of the whole path
    @Test
    void theCommandsOfADeepScriptFollowItsVersions() throws Exception {
        String name = "demo/sanctuary/mechanisms/doors/great_door_of_the_vision_stone";
        write(name, SPAWNER);
        start();

        assertEquals("demo:spawn", commands.findCommand("spawn").getId().toString());
        String failed = run("spawn 13").getMessage();
        assertTrue(failed.startsWith("scripts/" + name + ".lua:8: unlucky"), failed);
        reload(name, SPAWNER.replace("\"spawned \"", "\"made \""));
        assertEquals("made crate", answer("spawn"));
        reload(name, "return {}");
        assertNull(commands.findCommand("spawn"), "a version that declares nothing");
        assertEquals("", warnings());
    }

    @Test
    void theLevelOfTheCommandIsRespected() throws Exception {
        write("demo/spawner", SPAWNER);
        start();

        assertFalse(commands.execute("spawn", ICommandSource.Named("player", ECommandLevel.USER)).isSuccess());
        assertTrue(commands.execute("spawn", ICommandSource.Named("cheater", ECommandLevel.CHEAT)).isSuccess());
    }

    @Test
    void anErrorOfRunFailsTheCommandAtItsLine() throws Exception {
        write("demo/spawner", SPAWNER);
        start();

        CommandResult failed = run("spawn 13");
        assertFalse(failed.isSuccess());
        assertTrue(failed.getMessage().startsWith("scripts/demo/spawner.lua:8: unlucky"), failed.getMessage());
        assertEquals("spawned crate", answer("spawn"), "the script still runs");
    }

    @Test
    void helpAndCompletion() throws Exception {
        write("demo/spawner", SPAWNER);
        start();

        List<String> words = List.copyOf(commands.complete("spawn ", ICommandSource.API).getCandidates());
        assertTrue(words.contains("reset"), words.toString());
        List<String> kinds = List.copyOf(commands.complete("spawn 2 ", ICommandSource.API).getCandidates());
        assertTrue(kinds.containsAll(List.of("crate", "gem")), kinds.toString());
        String help = answer("help spawn");
        assertTrue(help.contains("Spawns things") && help.contains("Back to zero") && help.contains("How many"),
                help);
    }

    @Test
    void theCommandsFollowTheVersionsOfTheScript() throws Exception {
        write("demo/spawner", SPAWNER);
        start();

        reload("demo/spawner", SPAWNER.replace("\"spawned \"", "\"made \""));
        assertEquals("made crate", answer("spawn"));
        assertEquals(1, commands.getCommands().stream().filter(command -> command.getId().toString()
                .equals("demo:spawn")).count(), "declared again, once");

        reload("demo/spawner", "return {}");
        assertNull(commands.findCommand("spawn"), "no longer declared");

        reload("demo/spawner", SPAWNER);
        assertNotNull(commands.findCommand("spawn"));
        resources.unload();
        resources = null;
        assertNull(commands.findCommand("spawn"), "removed with its script");
    }

    @Test
    void aVersionThatFailsGivesTheCommandsBack() throws Exception {
        String other = "commands.declare { name = \"other\", description = \"Another\", run = function() end }\n";
        write("demo/spawner", other + SPAWNER);
        start();
        assertEquals(1, run("spawn").getData().getInt("count"));

        // After its declarations, one of the same name and a new one
        String added = "commands.declare { name = \"added\", description = \"Added\", run = function() end }\n";
        reload("demo/spawner", added + SPAWNER.replace("\"spawned \"", "\"made \"")
                .replace("return {}\n", "error(\"broken\")\n"));
        assertTrue(warnings().contains("broken"), warnings());
        assertNotNull(commands.findCommand("spawn"), "given back");
        CommandResult result = run("spawn");
        assertEquals("spawned crate", result.getMessage(), "the version that runs");
        assertEquals(2, result.getData().getInt("count"), "its state");
        assertNotNull(commands.findCommand("other"), "not declared again by the version refused");
        assertNull(commands.findCommand("added"), "a command of the version refused");

        // In a declaration, and before any
        reload("demo/spawner", other + "commands.declare { name = \"bad\", description = \"Bad\", args = { "
                + "{ \"n\", \"float\" } }, run = function() end }\nreturn {}");
        assertEquals(3, run("spawn").getData().getInt("count"));
        assertNotNull(commands.findCommand("other"));
        assertNull(commands.findCommand("bad"));
        reload("demo/spawner", "error(\"early\")");
        assertEquals(4, run("spawn").getData().getInt("count"));
        reload("demo/spawner", "return {");
        assertEquals(5, run("spawn").getData().getInt("count"));

        // The version fixed declares them again, once
        reload("demo/spawner", added + SPAWNER);
        assertEquals(1, run("spawn").getData().getInt("count"));
        assertNotNull(commands.findCommand("added"));
        assertNull(commands.findCommand("other"));
    }

    @Test
    void anIdentifierTakenIsRefusedAtTheLine() throws Exception {
        write("demo/first", "commands.declare { name = \"take\", description = \"Taken\", run = function() end }\n"
                + "return {}");
        write("demo/second", "commands.declare { name = \"take\", description = \"Taken again\", "
                + "run = function() end }\nreturn {}");
        write("demo/bad", "commands.declare { name = \"bad\", description = \"Bad\", args = { { \"n\", \"float\" } }, "
                + "run = function() end }\nreturn {}");
        write("demo/leveled", "commands.declare { name = \"leveled\", description = \"Leveled\", sub = { "
                + "on = { level = \"cheat\", run = function() end } } }\nreturn {}");
        start();

        String all = warnings();
        assertTrue(all.contains(".lua:1: commands.declare: demo:take: A command ->demo:take<- already exists"), all);
        assertTrue(all.contains("scripts/demo/bad.lua:1: commands.declare: bad.args[1]: unknown type 'float'"), all);
        assertTrue(all.contains("scripts/demo/leveled.lua:1: commands.declare: leveled.sub.on.level: unknown field"),
                all);
        assertNull(commands.findCommand("leveled"), "a sub-command takes the level of its command");
        assertNotNull(commands.findCommand("take"), "the first one stays");
    }

    @Test
    void theNamespaceOfAScript() {
        assertEquals("demo", ScriptCommands.NamespaceOf("scripts/demo/spawner.lua"));
        assertEquals("scripts", ScriptCommands.NamespaceOf("scripts/spawner.lua"));
        assertEquals("scripts", ScriptCommands.NamespaceOf("scripts/Bad Folder/spawner.lua"));
    }
}
