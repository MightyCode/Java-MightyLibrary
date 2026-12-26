package io.github.mightycode.mightylib.options;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.main.ManualExecutor;
import io.github.mightycode.mightylib.main.PlayerDataTestAccess;
import io.github.mightycode.mightylib.options.internal.OptionsAccess;
import io.github.mightycode.mightylib.options.internal.ScriptOptions;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.scripting.HostModule;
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
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The module options of the scripts: the values of the player read by their type, a wrong name refused at its line
@ExtendWith(BareEngineExtension.class)
class ScriptOptionsModuleTest {
    private enum EDifficulty { STORY, VERY_HARD }

    private static final Option<Boolean> SUBTITLES = Option.toggle("game:subtitles", true);
    private static final Option<Float> SHAKE = Option.range("game:shake", 1f, 0f, 1f, 0.05f);
    private static final Option<Integer> LIVES = Option.integer("game:lives", 3, 1, 9);
    private static final Option<EDifficulty> DIFFICULTY = Option.choice("game:difficulty", EDifficulty.STORY);

    @TempDir
    Path folder;

    private EngineOptions options;
    private LuaScriptService service;

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
        List<OptionDeclaration<?>> declarations = new ArrayList<>();
        for (Option<?> option : List.of(SUBTITLES, SHAKE, LIVES, DIFFICULTY))
            declarations.add(new OptionDeclaration<>(option, null, "game"));
        options = OptionsAccess.options().create(Engine.current(), declarations,
                PlayerDataTestAccess.withExecutor(folder, new ManualExecutor()), true);

        IPlugin engine = new IPlugin() {
            @Override
            public String namespace() {
                return Identifier.ENGINE_NAMESPACE;
            }

            @Override
            public void register(EngineRegistry registry) {
                ScriptOptions.Register(registry.scripting(), () -> options);
            }
        };
        service = ScriptTestAccess.open(EngineRegistry.Collect(engine, List.of()).scriptModules()
                .toArray(new HostModule[0]));
    }

    @AfterEach
    void tearDown() {
        service.terminate();
    }

    private String refusal(String source) {
        return assertThrows(ScriptException.class, () -> service.load("scripts/test.lua",
                source.getBytes(StandardCharsets.UTF_8))).getMessage();
    }

    @Test
    void aValueHasTheTypeOfItsOption() {
        assertEquals("true", service.eval("options.get('game:subtitles') == true"));
        assertEquals("true", service.eval("math.type(options.get('game:shake')) == 'float'"));
        assertEquals("true", service.eval("math.type(options.get('game:lives')) == 'integer'"));
        assertEquals("true", service.eval("options.get('game:difficulty') == '"
                + DIFFICULTY.type().write(EDifficulty.STORY) + "'"));
    }

    // The same expressions read again: what the glue keeps of an option is not its value
    @Test
    void aChangeOfThePlayerIsReadAtTheNextCall() {
        String all = "options.get('game:subtitles') == false and options.get('game:shake') == 0.35 "
                + "and options.get('game:lives') == 5 and options.get('game:difficulty') == '"
                + DIFFICULTY.type().write(EDifficulty.VERY_HARD) + "'";
        assertEquals("false", service.eval(all));
        options.set(SUBTITLES, false);
        options.set(SHAKE, 0.35f);
        options.set(LIVES, 5);
        options.set(DIFFICULTY, EDifficulty.VERY_HARD);
        assertEquals("true", service.eval(all));
    }

    @Test
    void aWrongCallIsRefusedAtItsLine() {
        String unknown = refusal("\nlocal value = options.get('game:absent')\nreturn value");
        assertTrue(unknown.startsWith("scripts/test.lua:2: options.get: no option game:absent"), unknown);
        String invalid = refusal("local value = options.get('subtitles')\nreturn value");
        assertTrue(invalid.startsWith("scripts/test.lua:1: options.get: the option ->subtitles<- is not an identifier"),
                invalid);
        String unnamed = refusal("local value = options.get()\nreturn value");
        assertTrue(unnamed.startsWith("scripts/test.lua:1: options.get: argument 1 (option): string expected, got nil"),
                unnamed);
    }
}
