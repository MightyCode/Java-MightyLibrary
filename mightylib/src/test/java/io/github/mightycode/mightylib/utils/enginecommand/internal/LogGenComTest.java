package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.enginecommand.CommandOwner;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.Commands;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LogGenComTest {
    private final Commands commands = newCommands();

    private static Commands newCommands() {
        Commands created = new Commands(ECommandLevel.DEV, ECommandLevel.DEV);
        created.register(new LogGenCom(), CommandOwner.Plugin(Identifier.ENGINE_NAMESPACE));
        return created;
    }

    @AfterEach
    void reset() {
        Logger.ResetLevels();
    }

    @Test
    void listTheThresholds() {
        Logger.SetLevel("gl", ELogLevel.DEBUG);
        CommandResult result = commands.execute("log level");
        assertTrue(result.isSuccess(), result.getMessage());
        assertEquals("Global threshold: info\n  gl: debug", result.getMessage());

        JSONObject data = result.getData();
        assertEquals("info", data.getString("global"));
        assertEquals("debug", data.getJSONObject("categories").getString("gl"));
        assertTrue(data.getJSONArray("known").toList().contains(Logger.CATEGORY_RESOURCES));
    }

    @Test
    void setGlobalAndCategoryThresholds() {
        CommandResult global = commands.execute("log level warning");
        assertTrue(global.isSuccess(), global.getMessage());
        assertEquals(ELogLevel.WARNING, Logger.GetLevel());

        CommandResult category = commands.execute("log level debug --category gl");
        assertTrue(category.isSuccess(), category.getMessage());
        assertEquals("Threshold of gl: debug", category.getMessage());
        assertEquals(ELogLevel.DEBUG, Logger.GetLevel("gl"));
        assertEquals(ELogLevel.WARNING, Logger.GetLevel("sound"));

        // A category no message used yet: its messages may come later
        assertTrue(commands.execute("log level error --category mymod").isSuccess());
        assertEquals(ELogLevel.ERROR, Logger.GetLevel("mymod"));
    }

    @Test
    void resetOneCategoryOrAll() {
        Logger.SetLevel(ELogLevel.WARNING);
        Logger.SetLevel("gl", ELogLevel.DEBUG);
        Logger.SetLevel("sound", ELogLevel.ERROR);

        CommandResult one = commands.execute("log level reset --category gl");
        assertTrue(one.isSuccess(), one.getMessage());
        assertEquals(ELogLevel.WARNING, Logger.GetLevel("gl"));
        assertEquals(ELogLevel.ERROR, Logger.GetLevel("sound"));

        assertTrue(commands.execute("log level reset").isSuccess());
        assertEquals(Logger.DEFAULT_LEVEL, Logger.GetLevel());
        assertTrue(Logger.CategoryLevels().isEmpty());
    }

    @Test
    void anInvalidLevelIsRefused() {
        CommandResult result = commands.execute("log level verbose");
        assertFalse(result.isSuccess());
        assertEquals(Logger.DEFAULT_LEVEL, Logger.GetLevel());
    }

    @Test
    void completionOfTheLevelsAndTheKnownCategories() {
        assertTrue(commands.complete("log level ").getCandidates()
                .containsAll(List.of("reset", "debug", "info", "warning", "error")));
        Logger.SetLevel("mymod", ELogLevel.DEBUG);
        assertTrue(commands.complete("log level debug --category ").getCandidates()
                .containsAll(List.of(Logger.CATEGORY_GL, Logger.CATEGORY_RESOURCES, "mymod")));
    }
}
