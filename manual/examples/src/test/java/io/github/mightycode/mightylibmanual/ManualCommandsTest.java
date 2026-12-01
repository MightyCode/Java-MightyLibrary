package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The data of the page Commands of the manual (reference/commands.md): every command of the engine without a game
 * (no plugin, no window), its help in JSON as a developer sees it, sorted by identifier, written to
 * commands.json of the folder given by -Dmightylib.manual.out (tools/manual.py build). Off without it: it checks
 * nothing else.
 */
@EnabledIfSystemProperty(named = ManualCommandsTest.OUT_PROPERTY, matches = ".+")
class ManualCommandsTest {
    static final String OUT_PROPERTY = "mightylib.manual.out";

    @Test
    void writeTheCommands() throws IOException {
        EngineConfig config = new ManualTestConfig().get()
                .setMaxCommandAccess(ECommandLevel.DEV)
                .setCommandAccess(ECommandLevel.DEV);

        JSONArray commands = new JSONArray();
        try (TestEngine engine = MightyTest.headless(config).start()) {
            List<BaseCommand> all = new ArrayList<>(engine.engine().commands().getCommands());
            all.sort(Comparator.comparing(command -> command.getId().toString()));
            for (BaseCommand command : all) {
                CommandResult help = command.helpResult();
                assertTrue(help.isSuccess(), command.getId() + " : " + help);
                commands.put(help.getData());
            }
        }
        assertFalse(commands.isEmpty());

        Path out = Paths.get(System.getProperty(OUT_PROPERTY));
        Files.createDirectories(out);
        Files.write(out.resolve("commands.json"),
                new JSONObject().put("commands", commands).toString(2).getBytes(StandardCharsets.UTF_8));
    }
}
