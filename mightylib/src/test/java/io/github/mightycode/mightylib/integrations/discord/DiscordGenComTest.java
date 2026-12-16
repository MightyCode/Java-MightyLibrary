package io.github.mightycode.mightylib.integrations.discord;

import io.github.mightycode.mightylib.algorithms.OutputCapture;
import io.github.mightycode.mightylib.integrations.discord.internal.DiscordClient;
import io.github.mightycode.mightylib.integrations.discord.internal.FakeDiscord;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.utils.enginecommand.CommandOwner;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.Commands;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The command discord: state (the account of the player in the data only), set, clear, enable and disable, the
// texts out of their limits refused with the usage
@ExtendWith(BareEngineExtension.class)
class DiscordGenComTest {
    private IDiscordService service;
    private Commands commands;

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
        service = DiscordPresenceService.disabled("123", "run by the test kit", null);
        commands = new Commands(ECommandLevel.DEV, ECommandLevel.DEV);
        commands.register(new DiscordGenCom(() -> service), CommandOwner.Plugin(DiscordPlugin.NAMESPACE));
    }

    @Test
    void stateOfADisabledPresence() {
        CommandResult result = commands.execute("discord");
        assertTrue(result.isSuccess(), result.getMessage());
        assertEquals("Discord disabled (run by the test kit), no activity", result.getMessage());
        assertEquals("disabled", result.getData().getString("state"));
        assertEquals("123", result.getData().getString("applicationId"));
        assertFalse(result.getData().getBoolean("running"));
    }

    @Test
    void setClearEnableDisable() {
        CommandResult result = commands.execute("discord set --details \"Level 3\" --state Boss --large map");
        assertTrue(result.isSuccess(), result.getMessage());
        DiscordActivity activity = service.activity();
        assertEquals("Level 3", activity.details());
        assertEquals("Boss", activity.state());
        assertEquals("map", activity.largeImage());
        assertNotNull(activity.startedAt());

        assertTrue(commands.execute("discord clear").isSuccess());
        assertNull(service.activity());

        assertTrue(commands.execute("discord disable").isSuccess());
        assertFalse(service.isEnabled());
        assertTrue(commands.execute("discord").getMessage().contains("disabled by the game"));
        assertTrue(commands.execute("discord enable").isSuccess());
        assertTrue(service.isEnabled());
    }

    @Test
    void textOutOfItsLimitsIsRefusedWithTheUsage() {
        CommandResult result = commands.execute("discord set --details x");
        assertFalse(result.isSuccess());
        assertTrue(result.getMessage().contains("2 to 128 characters"), result.getMessage());
        assertTrue(result.getMessage().contains("discord set"), result.getMessage());
        assertNull(service.activity());
    }

    @Test
    void completion() {
        assertTrue(commands.complete("discord ").getCandidates()
                .containsAll(List.of("set", "clear", "enable", "disable")));
    }

    @Test
    void connectedStateGivesTheAccountInTheDataOnly() {
        FakeDiscord discord = new FakeDiscord("pipe-0");
        long[] now = {0};
        DiscordClient client = new DiscordClient("123", discord, () -> List.of("pipe-0"), 0, () -> now[0], 1);
        service = DiscordPresenceService.forClient(client);
        OutputCapture.of(() -> {
            client.step(now[0]);
            client.step(now[0]);
        });

        CommandResult result = commands.execute("discord");
        assertTrue(result.isSuccess(), result.getMessage());
        assertEquals("connected", result.getData().getString("state"));
        assertEquals("pipe-0", result.getData().getString("path"));
        assertEquals("fake Discord", result.getData().getString("transport"));
        assertEquals("player", result.getData().getJSONObject("user").getString("username"));
        assertFalse(result.getMessage().contains("player"), result.getMessage());
    }
}
