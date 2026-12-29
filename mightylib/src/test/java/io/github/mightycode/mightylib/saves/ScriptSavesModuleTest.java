package io.github.mightycode.mightylib.saves;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.main.ManualExecutor;
import io.github.mightycode.mightylib.main.PlayerDataTestAccess;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.saves.internal.ScriptSaves;
import io.github.mightycode.mightylib.scripting.HostModule;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.IScriptFunction;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.scripting.internal.LuaScriptService;
import io.github.mightycode.mightylib.scripting.internal.ScriptTestAccess;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

// The module save of the scripts: the values of the save played by their type, what is refused at its line
@ExtendWith(BareEngineExtension.class)
class ScriptSavesModuleTest {
    private static final int CALLS = 4000;

    @TempDir
    Path folder;

    private GameSaves saves;
    private LuaScriptService service;

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
        saves = GameSavesTestAccess.of(PlayerDataTestAccess.withExecutor(folder, new ManualExecutor()));
        IPlugin engine = new IPlugin() {
            @Override
            public String namespace() {
                return Identifier.ENGINE_NAMESPACE;
            }

            @Override
            public void register(EngineRegistry registry) {
                ScriptSaves.Register(registry.scripting(), () -> saves, 
                        () -> List.of(Identifier.ENGINE_NAMESPACE, "game", "mod"));
            }
        };
        service = ScriptTestAccess.open(EngineRegistry.Collect(engine, List.of()).scriptModules()
                .toArray(new HostModule[0]));
    }

    @AfterEach
    void tearDown() {
        service.terminate();
    }

    private void run(String source) {
        service.load("scripts/test.lua", source.getBytes(StandardCharsets.UTF_8));
    }

    private String refusal(String source) {
        return assertThrows(ScriptException.class, () -> run(source + "\nreturn 1"), source).getMessage();
    }

    @Test
    void aValueKeepsItsType() {
        SavedValues values = saves.create("one").section("game").values();
        assertEquals("true", service.eval("save.get('game:gems') == nil"));
        run("save.set('game:gems', 12) save.set('game:open', true) save.set('game:closed', false)"
                + " save.set('game:speed', 0.5) save.set('game:whole', 2.0) save.set('game:name', 'Ada')"
                + " save.set('game:room:3 left', -1) save.set('mod:gems', 4) return 1");
        assertEquals(12, values.get("gems"));
        assertEquals(true, values.get("open"));
        assertEquals(false, values.get("closed"));
        assertEquals(0.5f, values.get("speed"));
        assertEquals(2f, values.get("whole"));
        assertEquals("Ada", values.get("name"));
        assertEquals(-1, values.get("room:3 left"), "any name after the first :");
        assertEquals(4, saves.current().section("mod").values().get("gems"));

        assertEquals("true", service.eval("math.type(save.get('game:gems')) == 'integer' and save.get('game:gems') == 12"
                + " and save.get('game:open') == true and save.get('game:closed') == false"
                + " and math.type(save.get('game:whole')) == 'float' and save.get('game:speed') == 0.5"
                + " and save.get('game:name') == 'Ada' and save.get('mod:gems') == 4"));

        // What the code of the game writes, an integer of 64 bits too
        values.setInt("gems", 13).setLong("seed", 1L << 40);
        assertEquals("true", service.eval("save.get('game:gems') == 13 and save.get('game:seed') == 1 << 40"));

        run("save.set('game:gems', nil) return 1");
        assertFalse(values.has("gems"));
        assertEquals("true", service.eval("save.get('game:gems') == nil"));
    }

    // What the module keeps of a name is not the values of a save
    @Test
    void anotherSavePlayedIsReadAtTheNextCall() {
        saves.create("one");
        run("save.set('game:gems', 1) return 1");
        saves.create("two");
        assertEquals("true", service.eval("save.get('game:gems') == nil"));
        run("save.set('game:gems', 2) return 1");
        assertEquals(2, saves.current().section("game").values().get("gems"));

        saves.close();
        assertEquals("false", service.eval("save.exists()"));
        String none = refusal("\nlocal gems = save.get('game:gems')");
        assertTrue(none.startsWith("scripts/test.lua:2: save.get: no save is played"), none);
        none = refusal("save.set('game:gems', 1)");
        assertTrue(none.startsWith("scripts/test.lua:1: save.set: no save is played"), none);
        saves.create("three");
        assertEquals("true", service.eval("save.exists() and save.get('game:gems') == nil"));
    }

    @Test
    void aWrongCallIsRefusedAtItsLine() {
        GameSave save = saves.create("one");
        String unknown = refusal("\nsave.set('gaem:gems', 1)");
        assertTrue(unknown.startsWith("scripts/test.lua:2: save.set: no plugin has the namespace of gaem:gems (game, "
                + "mod)"), unknown);
        assertTrue(refusal("save.get('gaem:gems')").contains("save.get: no plugin has the namespace"));
        assertTrue(refusal("save.set('mightylib:gems', 1)").contains("the namespace of mightylib:gems (game, mod)"),
                "the engine keeps nothing there");
        assertEquals(Set.of(), save.sections().keySet(), "a wrong name makes no section");

        for (String name : List.of("gems", ":gems", "game:", ""))
            assertTrue(refusal("save.get('" + name + "')").contains("save.get: ->" + name + "<- is not an identifier"));
        assertTrue(refusal("save.get()").startsWith("scripts/test.lua:1: save.get: argument 1 (name): string expected, "
                + "got nil"));
        assertTrue(refusal("save.set(12, 1)").contains("save.set: argument 1 (name): string expected, got number"));

        String table = refusal("save.set('game:gems', {})");
        assertTrue(table.startsWith("scripts/test.lua:1: save.set: game:gems: a table cannot be saved"), table);
        String large = refusal("save.set('game:gems', 1 << 40)");
        assertTrue(large.startsWith("scripts/test.lua:1: save.set: game:gems: 1099511627776 is beyond the integers kept"),
                large);
        assertTrue(refusal("save.set('game:gems', 0/0)").startsWith("scripts/test.lua:1: "));
        assertTrue(save.section("game").values().isEmpty());
    }

    @Test
    void aReadAllocatesNothing() {
        saves.create("one").section("game").values().setInt("gems", 100_000).setFloat("speed", 0.5f)
                .setBool("open", true);
        IScriptFunction loop = service.load("scripts/loop.lua", ("return { loop = function(count)\n"
                + "  local sum = 0\n"
                + "  for _ = 1, count do\n"
                + "    if save.exists() and save.get('game:open') and save.get('game:absent') == nil then\n"
                + "      sum = sum + save.get('game:gems') + save.get('game:speed')\n"
                + "    end\n"
                + "  end\n"
                + "  return sum\n"
                + "end }").getBytes(StandardCharsets.UTF_8)).function("loop");
        double[] sum = new double[1];
        Allocations.assertNoAllocationPerOperation(count -> {
            IScriptCall call = loop.call().arg(count);
            if (!call.invoke(1))
                throw new IllegalStateException("the call failed");
            sum[0] = call.number(0) / count;
        }, CALLS);
        assertEquals(100_000.5, sum[0]);
    }
}
