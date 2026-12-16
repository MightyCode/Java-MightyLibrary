package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.algorithms.OutputCapture;
import io.github.mightycode.mightylib.main.ManualExecutor;
import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.main.PlayerDataTestAccess;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.utils.enginecommand.CommandOwner;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.Commands;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class PlayerDataGenComTest {
    @TempDir
    Path folder;

    private final ManualExecutor executor = new ManualExecutor();

    private static CommandResult execute(PlayerData data) {
        Commands commands = new Commands(ECommandLevel.DEV, ECommandLevel.DEV);
        commands.register(new PlayerDataGenCom(() -> data), CommandOwner.Plugin(Identifier.ENGINE_NAMESPACE));
        return commands.execute("playerdata");
    }

    @Test
    void nothingWaitingNorFailed() {
        PlayerData data = PlayerDataTestAccess.withExecutor(folder, executor);
        CommandResult result = execute(data);

        assertTrue(result.isSuccess(), result.getMessage());
        assertEquals("Player data: " + data.folder() + "\nNo operation waiting\nNo failure", result.getMessage());
        assertEquals(data.folder().toString(), result.getData().getString("folder"));
        assertEquals(0, result.getData().getJSONArray("pending").length());
        assertEquals(0, result.getData().getJSONArray("failures").length());
    }

    @Test
    void anOperationWaitingAndAFailure() throws IOException {
        Files.writeString(folder.resolve("blocker"), "a file, not a folder");
        PlayerData data = PlayerDataTestAccess.withExecutor(folder, executor);
        data.write("blocker/x.json", "{}");
        OutputCapture.errorsOf(executor::runAll);
        data.write("saves/slot1.json", "{}");

        CommandResult result = execute(data);
        assertTrue(result.isSuccess(), result.getMessage());
        String[] lines = result.getMessage().split("\n");
        assertEquals("1 operation(s) waiting:", lines[1]);
        assertEquals("  write saves/slot1.json", lines[2]);
        assertEquals("1 last failure(s):", lines[3]);
        assertTrue(lines[4].contains("write blocker/x.json: "), lines[4]);

        JSONObject resultData = result.getData();
        JSONArray pending = resultData.getJSONArray("pending");
        assertEquals(1, pending.length());
        assertEquals("saves/slot1.json", pending.getJSONObject(0).getString("path"));
        assertEquals("write", pending.getJSONObject(0).getString("operation"));
        JSONObject failure = resultData.getJSONArray("failures").getJSONObject(0);
        assertEquals("blocker/x.json", failure.getString("path"));
        assertTrue(failure.has("message") && failure.has("date"));
    }

    @Test
    void reservedToTheDeveloper() {
        PlayerData data = PlayerDataTestAccess.withExecutor(folder, executor);
        assertEquals(ECommandLevel.DEV, new PlayerDataGenCom(() -> data).getLevel());
    }
}
