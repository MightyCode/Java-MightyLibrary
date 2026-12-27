package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The data of the page Lua API of the manual (reference/lua-api.md): what the engine alone declares for the scripts
 * (no plugin), as the command lua api --json gives it, written to lua-api.json of the folder given by
 * -Dmightylib.manual.out (tools/manual.py build). Off without it: it checks nothing else.
 */
@EnabledIfSystemProperty(named = ManualCommandsTest.OUT_PROPERTY, matches = ".+")
class ManualLuaApiTest {
    @Test
    void writeTheApi() throws IOException {
        EngineConfig config = new ManualTestConfig().get()
                .setMaxCommandAccess(ECommandLevel.DEV)
                .setCommandAccess(ECommandLevel.DEV);

        CommandResult api;
        try (TestEngine engine = MightyTest.headless(config).start()) {
            api = engine.execute("lua api --json");
        }
        assertTrue(api.isSuccess(), api.getMessage());
        assertFalse(api.getData().getJSONArray("modules").isEmpty(), api.getMessage());

        Path out = Paths.get(System.getProperty(ManualCommandsTest.OUT_PROPERTY));
        Files.createDirectories(out);
        Files.write(out.resolve("lua-api.json"), api.getData().toString(2).getBytes(StandardCharsets.UTF_8));
    }
}
