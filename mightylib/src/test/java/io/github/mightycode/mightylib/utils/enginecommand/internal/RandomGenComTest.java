package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.random.RandomStreams;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.utils.enginecommand.CommandOwner;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.Commands;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The command random: the seeds and the states in text, every stream started again by a new seed
@ExtendWith(BareEngineExtension.class)
class RandomGenComTest {
    private final RandomStreams random = new RandomStreams(7);
    private Commands commands;

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
        commands = new Commands(ECommandLevel.DEV, ECommandLevel.DEV);
        commands.register(new RandomGenCom(() -> random), CommandOwner.Plugin(Identifier.ENGINE_NAMESPACE));
    }

    private JSONObject run(String line) {
        CommandResult result = commands.execute(line);
        assertTrue(result.isSuccess(), line + ": " + result.getMessage());
        return result.getData();
    }

    @Test
    void describesTheStreams() {
        random.stream(Identifier.of("mygame", "loot")).nextLong();
        JSONObject data = run("random");
        assertEquals("7", data.get("seed"));

        JSONArray streams = data.getJSONArray("streams");
        assertEquals(4, streams.length());
        assertEquals("mightylib:game", streams.getJSONObject(0).get("name"));
        assertEquals(Long.toString(random.game().seed()), streams.getJSONObject(0).get("seed"));
        JSONObject loot = streams.getJSONObject(3);
        assertEquals("mygame:loot", loot.get("name"));
        assertEquals(Long.toString(random.stream(Identifier.of("mygame", "loot")).state()), loot.get("state"));

        String message = commands.execute("random").getMessage();
        assertTrue(message.startsWith("seed 7\n  mightylib:game : seed "), message);
    }

    @Test
    void aSeedStartsEveryStreamAgain() {
        random.game().nextLong();
        assertEquals("-9007199254740993", run("random seed -9007199254740993").get("seed"));
        assertEquals(-9007199254740993L, random.seed());
        assertEquals(random.game().seed(), random.game().state());
        assertEquals(new RandomStreams(-9007199254740993L).game().nextLong(), random.game().nextLong());
    }

    @Test
    void aSeedIsAnInteger() {
        assertFalse(commands.execute("random seed lucky").isSuccess());
        assertFalse(commands.execute("random seed").isSuccess());
        assertEquals(7, random.seed());
    }
}
