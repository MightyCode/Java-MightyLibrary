package io.github.mightycode.mightylib.integrations.discord;

import io.github.mightycode.mightylib.algorithms.OutputCapture;
import io.github.mightycode.mightylib.integrations.discord.internal.DiscordFrames;
import io.github.mightycode.mightylib.integrations.discord.internal.FakeDiscord;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.HeadlessEngineTestAccess;
import io.github.mightycode.mightylib.main.ListError;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.options.Option;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

// The service of DiscordPlugin in an engine without GL: off under the test kit (no thread, no connection) and with
// the property, one engine of the process at a time, a fake Discord given by the tests: the activity set from
// another thread sent by the thread of the client, cleared at the shutdown of the engine
class DiscordServiceTest {
    private static final String PATH = "pipe-0";

    @TempDir
    Path resources;
    private final List<Engine> started = new ArrayList<>();
    private final List<LogEntry> logs = new CopyOnWriteArrayList<>();
    private final ILogListener listener = entry -> {
        if (DiscordPlugin.LOG_CATEGORY.equals(entry.category()))
            logs.add(entry);
    };

    @AfterEach
    void stop() {
        Logger.RemoveListener(listener);
        System.clearProperty(DiscordPlugin.PROPERTY);
        for (Engine engine : started)
            shutdown(engine);
    }

    private static void shutdown(Engine engine) {
        OutputCapture.of(() -> assertEquals(ListError.NO_ERROR, HeadlessEngineTestAccess.shutdown(engine)));
    }

    @BeforeEach
    void listen() {
        Logger.AddListener(listener);
    }

    // Run by the test kit, its own folder of the player
    private Engine start(Path player, IPlugin... plugins) {
        EngineConfig config = new EngineConfig().setLogLevel(ELogLevel.INFO).setPlayerDataFolder(player.toString());
        for (IPlugin plugin : plugins)
            config.addPlugin(plugin);
        Engine[] engine = new Engine[1];
        OutputCapture.of(() -> engine[0] = HeadlessEngineTestAccess.start(config, resources, true));
        assertNotNull(engine[0]);
        started.add(engine[0]);
        return engine[0];
    }

    // What a tick of the engine does to its service
    private static void tick(Engine engine) {
        DiscordPlugin.service(engine).update();
    }

    private static DiscordPlugin plugin(FakeDiscord discord) {
        return new DiscordPlugin("123").withTransport(discord, () -> List.of(PATH)).withMinInterval(Duration.ZERO);
    }

    private static void await(BooleanSupplier condition, String what) {
        long until = System.nanoTime() + 5_000_000_000L;
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() > until)
                fail("Not " + what + " in 5 s");
            Thread.onSpinWait();
        }
    }

    private List<String> informations() {
        List<String> found = new ArrayList<>();
        for (LogEntry entry : logs) {
            if (entry.level() == ELogLevel.INFO)
                found.add(entry.message());
        }
        return found;
    }

    @Test
    void underTheTestKitNothingRuns(@TempDir Path player) {
        DiscordActivity menu = DiscordActivity.builder().state("Menu").build();
        Engine engine = start(player, new DiscordPlugin("123").withStartActivity(menu));
        IDiscordService service = DiscordPlugin.service(engine);

        assertNotNull(service);
        assertEquals(EDiscordState.DISABLED, service.state());
        assertFalse(((DiscordPresenceService) service).isRunning());
        assertNull(((DiscordPresenceService) service).thread());
        assertTrue(informations().contains("Run by the test kit: no Discord presence"), informations().toString());

        // The values are kept
        assertEquals(menu, service.activity());
        service.clearActivity();
        assertNull(service.activity());
        service.setEnabled(false);
        assertFalse(service.isEnabled());
    }

    @Test
    void propertyOffSwitchesItOff(@TempDir Path player) {
        System.setProperty(DiscordPlugin.PROPERTY, "off");
        FakeDiscord discord = new FakeDiscord(PATH);
        Engine engine = start(player, plugin(discord));
        assertEquals(EDiscordState.DISABLED, DiscordPlugin.service(engine).state());
        assertEquals(0, discord.openedCount());
    }

    @Test
    void withoutThePluginThereIsNoService(@TempDir Path player) {
        Engine[] engine = new Engine[1];
        OutputCapture.of(() -> engine[0] = HeadlessEngineTestAccess.start(new EngineConfig()
                .setPlayerDataFolder(player.toString()), resources, true));
        started.add(engine[0]);
        assertNull(DiscordPlugin.service(engine[0]));
    }

    @Test
    void activitySetFromAnotherThreadIsSentThenClearedAtTheShutdown(@TempDir Path player) throws InterruptedException {
        FakeDiscord discord = new FakeDiscord(PATH);
        DiscordActivity menu = DiscordActivity.builder().state("Menu").build();
        Engine engine = start(player, plugin(discord).withStartActivity(menu));
        IDiscordService service = DiscordPlugin.service(engine);
        Thread thread = ((DiscordPresenceService) service).thread();
        assertEquals("MightyLibrary-Discord", thread.getName());
        tick(engine);

        await(() -> service.state() == EDiscordState.CONNECTED, "connected");
        await(() -> !discord.activities().isEmpty(), "start activity sent");
        assertEquals("Menu", ((JSONObject) discord.activities().get(0)).getString("state"));

        DiscordActivity level = DiscordActivity.builder().details("Level 2").build();
        Thread game = new Thread(() -> service.setActivity(level), "game");
        game.start();
        game.join();
        await(() -> discord.activities().size() == 2, "activity of the other thread sent");
        assertEquals("Level 2", ((JSONObject) discord.activities().get(1)).getString("details"));

        // The service and the command are listed (the code of a view runs them)
        try (Views.Scope ignored = Views.enter(engine)) {
            CommandResult services = engine.commands().execute("services");
            assertTrue(services.isSuccess(), services.getMessage());
            assertTrue(services.getMessage().contains("mightylib_discord:presence"), services.getMessage());
            CommandResult discordCommand = engine.commands().execute("discord");
            assertTrue(discordCommand.isSuccess(), discordCommand.getMessage());
            assertEquals("connected", discordCommand.getData().getString("state"));
        }

        shutdown(engine);
        List<Object> activities = discord.activities();
        assertEquals(JSONObject.NULL, activities.get(activities.size() - 1));
        assertEquals(1, discord.received(DiscordFrames.CLOSE).size());
        assertFalse(thread.isAlive());
        assertTrue(logs.stream().noneMatch(entry -> entry.level().isProblem()), logs.toString());
    }

    // The effects of the options come after the creation of the services: a presence that connects at its creation shows
    // the start activity of a player who switched it off
    @Test
    void presenceSwitchedOffByAnOptionAtTheStartNeverConnects(@TempDir Path player) {
        FakeDiscord discord = new FakeDiscord(PATH);
        DiscordActivity menu = DiscordActivity.builder().state("Menu").build();
        Option<Boolean> shown = Option.toggle("game:presence", false);
        List<Boolean> aliveAtTheEffect = new ArrayList<>();
        IPlugin game = new IPlugin() {
            @Override
            public String namespace() { return "game"; }

            @Override
            public void register(EngineRegistry registry) {
                registry.options().register(shown, (engine, value) -> {
                    DiscordPresenceService service = (DiscordPresenceService) DiscordPlugin.service(engine);
                    aliveAtTheEffect.add(service.thread().isAlive());
                    service.setEnabled(value);
                });
            }
        };
        Engine engine = start(player, plugin(discord).withStartActivity(menu), game);
        IDiscordService service = DiscordPlugin.service(engine);
        assertEquals(List.of(false), aliveAtTheEffect);

        tick(engine);
        await(() -> service.state() == EDiscordState.DISABLED, "disabled");
        assertEquals(0, discord.openedCount());

        // Switched on by the player: the activity wanted is shown
        service.setEnabled(true);
        await(() -> !discord.activities().isEmpty(), "activity sent");
        assertEquals("Menu", ((JSONObject) discord.activities().get(0)).getString("state"));
    }

    // A start that fails before the first tick, or a game closed at once
    @Test
    void stoppedBeforeTheFirstTickNothingWasConnected(@TempDir Path player) {
        FakeDiscord discord = new FakeDiscord(PATH);
        Engine engine = start(player, plugin(discord));
        Thread thread = ((DiscordPresenceService) DiscordPlugin.service(engine)).thread();
        shutdown(engine);
        assertEquals(Thread.State.NEW, thread.getState());
        assertEquals(0, discord.openedCount());
    }

    @Test
    void oneEngineOfTheProcessHasThePresenceUntilItsShutdown(@TempDir Path playerA, @TempDir Path playerB,
                                                             @TempDir Path playerC) {
        FakeDiscord first = new FakeDiscord(PATH);
        Engine engine = start(playerA, plugin(first));
        tick(engine);
        await(() -> DiscordPlugin.service(engine).state() == EDiscordState.CONNECTED, "connected");

        FakeDiscord second = new FakeDiscord(PATH);
        Engine other = start(playerB, plugin(second));
        tick(other);
        assertEquals(EDiscordState.DISABLED, DiscordPlugin.service(other).state());
        assertEquals(0, second.openedCount());
        assertTrue(informations().stream().anyMatch(message -> message.startsWith("Another engine of the process")),
                informations().toString());

        // Released at the shutdown of the first
        shutdown(engine);
        FakeDiscord third = new FakeDiscord(PATH);
        Engine next = start(playerC, plugin(third));
        tick(next);
        await(() -> DiscordPlugin.service(next).state() == EDiscordState.CONNECTED, "the next one connected");
    }

    @Test
    void wrongApplicationIdentifierIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> new DiscordPlugin(""));
        assertThrows(IllegalArgumentException.class, () -> new DiscordPlugin("12a"));
        assertThrows(IllegalArgumentException.class,
                () -> new DiscordPlugin("1").withMinInterval(Duration.ofSeconds(-1)));
        assertEquals("1581765744063025174", new DiscordPlugin("1581765744063025174").applicationId());
    }
}
